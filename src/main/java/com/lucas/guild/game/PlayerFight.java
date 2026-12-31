package com.lucas.guild.game;

import com.lucas.guild.model.Adventurer;
import com.lucas.guild.model.Arme;

/**
 * Ce que fait le joueur pendant un combat, sans interface : son endurance, ses coups (rythme et coût selon le poids
 * de l'arme, coup chargé), sa garde (bloquer, parer au bon moment) et son esquive. L'écran transmet les touches et
 * demande ici si une action est possible ; {@link Combat#monsterHit} demande ici comment le coup est reçu.
 *
 * <p>Les compétences de combat (skills.json) changent ces chiffres : Esquive, Garde, Coup puissant, Souffle. Au
 * niveau 3, trois d'entre elles apprennent une <b>botte</b> : la riposte (Garde), le coup circulaire (Coup puissant)
 * et le pas de côté (Esquive).</p>
 */
public final class PlayerFight {

    // ------------------------------------------------------------------ réglages (voir docs/REGLAGE-COMBATS.md)

    /** Endurance de base (la compétence Endurance en ajoute). */
    public static final float BASE_STAMINA = 100f;
    /** L'endurance remonte de tant par seconde (la compétence Souffle l'accélère)... */
    public static final float STAMINA_REGEN = 35f;
    /** ...mais seulement après ce temps sans effort (ni coup, ni esquive, ni coup bloqué). */
    public static final float REGEN_DELAY = 0.3f;
    /** Poids d'arme quand on se bat à mains nues, en kg. */
    public static final float BARE_HANDS_KG = 0.5f;

    /** Temps entre deux coups : {@code SWING_BASE + SWING_PER_KG * poids de l'arme}, en secondes. */
    public static final float SWING_BASE = 0.38f;
    public static final float SWING_PER_KG = 0.08f;
    /** Coût d'un coup : {@code COST_BASE + COST_PER_KG * poids de l'arme}. */
    public static final float COST_BASE = 6f;
    public static final float COST_PER_KG = 4f;

    /** Garder le clic au moins ce temps donne un coup chargé (Coup puissant le raccourcit, jamais sous le minimum). */
    public static final float CHARGE_TIME = 0.6f;
    public static final float CHARGE_TIME_MIN = 0.3f;
    /** Un coup chargé fait {@code CHARGE_BASE + CHARGE_PER_KG * poids} fois les dégâts, et coûte 50 % de plus. */
    public static final float CHARGE_BASE = 1.5f;
    public static final float CHARGE_PER_KG = 0.15f;
    public static final float CHARGE_COST_FACTOR = 1.5f;
    /** Un coup chargé fait chanceler un monstre ordinaire ce temps-là (pas un adversaire nommé). */
    public static final float CHARGE_STAGGER = 0.8f;

    /** L'esquive : un bond de {@code DODGE_SPEED} m/s pendant {@code DODGE_TIME} s, intouchable pendant {@code DODGE_SAFE} s. */
    public static final float DODGE_COST = 25f;
    public static final float DODGE_TIME = 0.25f;
    public static final float DODGE_SPEED = 14f;
    public static final float DODGE_SAFE = 0.3f;
    public static final float DODGE_COOLDOWN = 0.6f;

    /** La garde : on ne prend que ce pourcentage des dégâts... */
    public static final float BLOCK_KEEP = 0.25f;
    /** ...mais chaque coup bloqué coûte {@code BLOCK_COST_PER_DAMAGE} fois ses dégâts en endurance. */
    public static final float BLOCK_COST_PER_DAMAGE = 1.0f;
    /** Lever la garde juste avant le coup (moins de ce temps) : une parade, sans dégât, et le monstre chancelle. */
    public static final float PARRY_WINDOW = 0.2f;
    public static final float PARRY_STAGGER = 1.2f;
    /** Un adversaire nommé chancelle moins longtemps après une parade. */
    public static final float PARRY_STAGGER_BOSS = 0.7f;
    /** Garde brisée (plus assez d'endurance) : on ne peut plus la lever pendant ce temps. */
    public static final float GUARD_BROKEN_TIME = 1.0f;
    /** En garde, on avance à cette fraction de sa vitesse. */
    public static final float BLOCK_SPEED_FACTOR = 0.5f;

    /** La riposte (botte de la Garde) : le premier coup porté dans ce temps après une parade fait autant de fois les dégâts. */
    public static final float RIPOSTE_TIME = 1.5f;
    public static final float RIPOSTE_FACTOR = 2f;
    /** Le souffle s'entraîne d'un point pour tant d'endurance dépensée. */
    public static final float BREATH_PER_POINT = 10f;

    /** Les bottes : identifiants dans skills.json ({@code "technique"}). */
    public static final String RIPOSTE = "riposte";
    public static final String SWEEP = "sweep";
    public static final String SIDESTEP = "sidestep";

    /** Comment un coup de monstre a été reçu. */
    public enum Outcome {
        /** En plein. */
        HIT,
        /** Bloqué : dégâts réduits. */
        BLOCKED,
        /** La garde a cédé : dégâts entiers, garde impossible un instant. */
        GUARD_BROKEN,
        /** Paré : aucun dégât, le monstre chancelle. */
        PARRIED,
        /** Esquivé : aucun dégât. */
        DODGED
    }

    /** Le personnage qui se bat (ses compétences changent les chiffres) ; null avant le premier {@link #refill}. */
    private Adventurer player;
    private float stamina = BASE_STAMINA;
    private float sinceEffort = REGEN_DELAY;
    private float swingCooldown;
    private boolean charging;
    private float chargeTime;
    private boolean blocking;
    private float blockTime;
    private float guardBroken;
    private float dodgeTime;
    private float dodgeSafe;
    private float dodgeCooldown;
    /** Le pas de côté : la seconde esquive d'affilée est encore permise. */
    private boolean secondDodge;
    private float riposteLeft;
    /** Endurance dépensée pas encore comptée pour la compétence Souffle. */
    private float spentForBreath;
    private boolean lastCharged;
    private boolean lastRiposte;

    // ------------------------------------------------------------------ le temps passe

    /** Fait avancer les délais et l'endurance de {@code dt} secondes. */
    public void update(float dt, Adventurer player) {
        this.player = player;
        swingCooldown = Math.max(0f, swingCooldown - dt);
        dodgeTime = Math.max(0f, dodgeTime - dt);
        dodgeSafe = Math.max(0f, dodgeSafe - dt);
        dodgeCooldown = Math.max(0f, dodgeCooldown - dt);
        guardBroken = Math.max(0f, guardBroken - dt);
        riposteLeft = Math.max(0f, riposteLeft - dt);
        if (dodgeCooldown <= 0f) {
            secondDodge = false;
        }
        if (charging) {
            chargeTime += dt;
        }
        while (spentForBreath >= BREATH_PER_POINT) {
            spentForBreath -= BREATH_PER_POINT;
            player.train("breath", 1);
        }
        if (blocking) {
            blockTime += dt;
            return;   // en garde, on ne reprend pas son souffle
        }
        sinceEffort += dt;
        if (sinceEffort >= REGEN_DELAY) {
            stamina = Math.min(maxStamina(player), stamina + regen() * dt);
        }
    }

    private void spend(float amount) {
        float spent = Math.min(stamina, amount);
        stamina -= spent;
        spentForBreath += spent;
        sinceEffort = 0f;
    }

    /** Un bonus de compétence (0 sans personnage). */
    private float bonus(String effect) {
        return player != null ? (float) player.getSkillBonus(effect) : 0f;
    }

    private boolean knows(String technique) {
        return player != null && player.hasTechnique(technique);
    }

    // ------------------------------------------------------------------ endurance

    public static float maxStamina(Adventurer player) {
        return BASE_STAMINA + (float) player.getSkillBonus("staminaBonus");
    }

    /** Endurance regagnée par seconde, avec le Souffle. */
    public float regen() {
        return STAMINA_REGEN * (1f + bonus("staminaRegenPercent") / 100f);
    }

    public float getStamina() {
        return stamina;
    }

    /** Remet l'endurance au plein (nouvelle scène, repos) et lie le personnage. */
    public void refill(Adventurer player) {
        this.player = player;
        stamina = maxStamina(player);
    }

    // ------------------------------------------------------------------ les coups du joueur

    /** Poids de l'arme tenue, en kg (mains nues : {@link #BARE_HANDS_KG}). */
    public static float weaponKg(Adventurer player) {
        Arme weapon = player.getInventaire() != null ? player.getInventaire().getWeapon() : null;
        return weapon != null ? (float) weapon.getPoids() : BARE_HANDS_KG;
    }

    /** Temps entre deux coups avec cette arme, en secondes. */
    public static float swingTime(float kg) {
        return SWING_BASE + SWING_PER_KG * kg;
    }

    /** Endurance que coûte un coup avec cette arme. */
    public static float swingCost(float kg, boolean charged) {
        float cost = COST_BASE + COST_PER_KG * kg;
        return charged ? cost * CHARGE_COST_FACTOR : cost;
    }

    /** Ce que multiplie un coup chargé avec cette arme (sans compétence). */
    public static float chargeFactor(float kg) {
        return CHARGE_BASE + CHARGE_PER_KG * kg;
    }

    /** Ce que multiplie un coup chargé avec cette arme, Coup puissant compris. */
    public float chargedFactor(float kg) {
        return chargeFactor(kg) * (1f + bonus("chargePercent") / 100f);
    }

    /** Le temps à garder le clic pour un coup chargé, Coup puissant compris. */
    public float chargeTime() {
        return Math.max(CHARGE_TIME_MIN, CHARGE_TIME * (1f - bonus("chargeSpeedPercent") / 100f));
    }

    /** Le clic est enfoncé : le coup se prépare (il part au relâchement). */
    public void startCharge() {
        charging = true;
        chargeTime = 0f;
    }

    /** Le coup en préparation est perdu (un menu s'est ouvert). */
    public void cancelCharge() {
        charging = false;
        chargeTime = 0f;
    }

    public boolean isCharging() {
        return charging;
    }

    /** Le coup en préparation est-il assez long pour être chargé ? */
    public boolean isCharged() {
        return charging && chargeTime >= chargeTime();
    }

    /** La part de la charge déjà faite (0 à 1), pour l'affichage. */
    public float chargeShare() {
        return charging ? Math.min(1f, chargeTime / chargeTime()) : 0f;
    }

    /** Peut-on frapper maintenant (délai écoulé, pas en garde, assez d'endurance) ? */
    public boolean canSwing(float kg, boolean charged) {
        return swingCooldown <= 0f && !blocking && stamina >= swingCost(kg, charged);
    }

    /**
     * Le clic est relâché : le coup part s'il le peut (normal ou chargé selon le temps gardé ; doublé par une
     * riposte).
     *
     * @return 0 si aucun coup ne part, sinon ce par quoi multiplier les dégâts (1 = coup normal)
     */
    public float release(float kg) {
        boolean charged = isCharged();
        charging = false;
        chargeTime = 0f;
        if (!canSwing(kg, charged)) {
            return 0f;
        }
        swingCooldown = swingTime(kg);
        spend(swingCost(kg, charged));
        lastCharged = charged;
        lastRiposte = riposteLeft > 0f;
        riposteLeft = 0f;
        float factor = charged ? chargedFactor(kg) : 1f;
        return lastRiposte ? factor * RIPOSTE_FACTOR : factor;
    }

    /** Le dernier coup parti était-il chargé ? */
    public boolean lastWasCharged() {
        return lastCharged;
    }

    /** Le dernier coup parti était-il une riposte ? */
    public boolean lastWasRiposte() {
        return lastRiposte;
    }

    /** Le dernier coup parti était-il un coup circulaire (chargé, avec la botte) : il touche tout autour ? */
    public boolean lastWasSweep() {
        return lastCharged && knows(SWEEP);
    }

    /** Une riposte est-elle prête (une parade vient d'avoir lieu, avec la botte) ? */
    public boolean isRiposteReady() {
        return riposteLeft > 0f;
    }

    /** Le joueur ne peut pas frapper pour l'instant (délai du dernier coup) : vrai tant que le délai court. */
    public boolean isRecovering() {
        return swingCooldown > 0f;
    }

    // ------------------------------------------------------------------ la garde

    /** Lève la garde (clic droit enfoncé), si elle n'est pas brisée. @return vrai si on est en garde */
    public boolean raiseGuard() {
        if (guardBroken > 0f || dodgeTime > 0f) {
            return false;
        }
        if (!blocking) {
            blocking = true;
            blockTime = 0f;
            charging = false;
        }
        return true;
    }

    /** Baisse la garde (clic droit relâché). */
    public void lowerGuard() {
        blocking = false;
    }

    public boolean isBlocking() {
        return blocking;
    }

    public boolean isGuardBroken() {
        return guardBroken > 0f;
    }

    /** Le temps avant le coup pendant lequel lever la garde est une parade, Garde comprise. */
    public float parryWindow() {
        return PARRY_WINDOW + bonus("parryWindowMs") / 1000f;
    }

    /** Endurance que coûte un coup bloqué, par point de dégâts, Garde comprise. */
    public float blockCostPerDamage() {
        return BLOCK_COST_PER_DAMAGE * (1f - bonus("blockSavingPercent") / 100f);
    }

    // ------------------------------------------------------------------ l'esquive

    /** Ce que coûte une esquive, Esquive comprise. */
    public float dodgeCost() {
        return DODGE_COST * (1f - bonus("dodgeSavingPercent") / 100f);
    }

    /** Le temps pendant lequel une esquive rend intouchable, Esquive comprise. */
    public float dodgeSafeTime() {
        return DODGE_SAFE + bonus("dodgeSafeMs") / 1000f;
    }

    /**
     * Tente une esquive. Sans attendre la fin du délai, une seconde esquive part si l'on connaît le pas de côté
     * (une seule, le bond précédent fini).
     *
     * @return vrai si elle part (assez d'endurance, pas trop tôt après la précédente)
     */
    public boolean dodge() {
        if (dodgeTime > 0f || stamina < dodgeCost()) {
            return false;
        }
        boolean chained = false;
        if (dodgeCooldown > 0f) {
            if (!secondDodge) {
                return false;
            }
            chained = true;
        }
        blocking = false;
        charging = false;
        dodgeTime = DODGE_TIME;
        dodgeSafe = dodgeSafeTime();
        dodgeCooldown = DODGE_COOLDOWN;
        secondDodge = !chained && knows(SIDESTEP);
        spend(dodgeCost());
        return true;
    }

    /** Le bond de l'esquive est-il en cours (le corps est lancé) ? */
    public boolean isDodging() {
        return dodgeTime > 0f;
    }

    // ------------------------------------------------------------------ recevoir un coup

    /**
     * Un monstre frappe : comment le coup est-il reçu ?
     * Le coût d'un blocage est payé ici ; les dégâts, eux, sont appliqués par {@link Combat#monsterHit}.
     *
     * @param damage les dégâts du monstre, avant la défense
     */
    public Outcome receive(int damage) {
        if (dodgeSafe > 0f) {
            return Outcome.DODGED;
        }
        if (!blocking) {
            return Outcome.HIT;
        }
        if (blockTime <= parryWindow()) {
            if (knows(RIPOSTE)) {
                riposteLeft = RIPOSTE_TIME;
            }
            return Outcome.PARRIED;
        }
        float cost = damage * blockCostPerDamage();
        if (stamina >= cost) {
            spend(cost);
            return Outcome.BLOCKED;
        }
        spend(stamina);
        blocking = false;
        guardBroken = GUARD_BROKEN_TIME;
        return Outcome.GUARD_BROKEN;
    }
}
