package com.lucas.guild;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.lucas.guild.game.Combat;
import com.lucas.guild.game.GameSession;
import com.lucas.guild.game.Monster;
import com.lucas.guild.game.PlayerFight;
import com.lucas.guild.model.Adventurer;

/** Les compétences de combat (Esquive, Garde, Coup puissant, Souffle), leurs bottes et le lien avec les classes. */
class CombatSkillsTest {

    private static Adventurer newPlayer() {
        return GameSession.newGame("normale").getPlayer();
    }

    private static PlayerFight fresh(Adventurer p) {
        PlayerFight f = new PlayerFight();
        f.refill(p);
        return f;
    }

    private static void pass(PlayerFight f, Adventurer p, float seconds) {
        for (float t = 0f; t < seconds - 1e-4f; t += 0.01f) {
            f.update(0.01f, p);
        }
    }

    private static void level(Adventurer p, String skill, int level) {
        p.getSkills().setLevel(skill, level);
        p.refreshBonuses();
    }

    // ------------------------------------------------------------------ s'entraîner

    @Test
    void eachWayOfFightingTrainsItsSkill() {
        Adventurer p = newPlayer();
        PlayerFight f = fresh(p);
        Monster wolf = Monster.spawn("wolf", 0, 1f);

        f.dodge();
        Combat.monsterHit(wolf, p, f);
        assertEquals(1, p.getSkills().getPractice("dodging"), 1e-9, "un coup esquivé");

        pass(f, p, 1f);
        f.raiseGuard();
        Combat.monsterHit(wolf, p, f);
        assertEquals(2, p.getSkills().getPractice("guarding"), 1e-9, "une parade : 2 points");
        pass(f, p, 0.5f);
        Combat.monsterHit(wolf, p, f);
        assertEquals(3, p.getSkills().getPractice("guarding"), 1e-9, "un blocage : 1 point");
        f.lowerGuard();

        Combat.playerHit(p, Monster.spawn("garrison_soldier", 0, 0), 1.6f, true);
        assertEquals(1, p.getSkills().getPractice("power"), 1e-9, "un coup chargé");
        Combat.playerHit(p, Monster.spawn("garrison_soldier", 0, 0), 2f, false);
        assertEquals(1, p.getSkills().getPractice("power"), 1e-9, "une riposte n'est pas un coup chargé");
    }

    @Test
    void spendingStaminaTrainsBreath() {
        Adventurer p = newPlayer();
        PlayerFight f = fresh(p);
        float kg = PlayerFight.weaponKg(p);
        for (int i = 0; i < 5; i++) {   // 5 coups à 8 = 40 d'endurance
            f.startCharge();
            assertTrue(f.release(kg) > 0f);
            pass(f, p, 0.5f);
        }
        assertEquals(4, p.getSkills().getPractice("breath"), 1e-9);
    }

    // ------------------------------------------------------------------ les effets

    @Test
    void skillsChangeTheNumbers() {
        Adventurer p = newPlayer();
        PlayerFight f = fresh(p);
        assertEquals(PlayerFight.DODGE_COST, f.dodgeCost(), 1e-4);
        assertEquals(PlayerFight.PARRY_WINDOW, f.parryWindow(), 1e-4);
        assertEquals(PlayerFight.CHARGE_TIME, f.chargeTime(), 1e-4);
        assertEquals(PlayerFight.STAMINA_REGEN, f.regen(), 1e-4);

        level(p, "dodging", 5);
        level(p, "guarding", 5);
        level(p, "power", 5);
        level(p, "breath", 5);
        assertEquals(PlayerFight.DODGE_COST * 0.7f, f.dodgeCost(), 1e-3, "Esquive 5 : -30 %");
        assertEquals(PlayerFight.DODGE_SAFE + 0.15f, f.dodgeSafeTime(), 1e-4, "Esquive 5 : +150 ms");
        assertEquals(PlayerFight.BLOCK_COST_PER_DAMAGE * 0.7f, f.blockCostPerDamage(), 1e-4, "Garde 5 : -30 %");
        assertEquals(PlayerFight.PARRY_WINDOW + 0.075f, f.parryWindow(), 1e-4, "Garde 5 : +75 ms");
        assertEquals(PlayerFight.chargeFactor(3f) * 1.4f, f.chargedFactor(3f), 1e-4, "Coup puissant 5 : +40 %");
        assertEquals(PlayerFight.CHARGE_TIME * 0.7f, f.chargeTime(), 1e-4, "Coup puissant 5 : charge 30 % plus courte");
        assertEquals(PlayerFight.STAMINA_REGEN * 1.4f, f.regen(), 1e-3, "Souffle 5 : +40 %");
    }

    @Test
    void aWiderParryWindowCatchesALaterGuard() {
        Adventurer p = newPlayer();
        PlayerFight f = fresh(p);
        Monster wolf = Monster.spawn("wolf", 0, 1f);
        f.raiseGuard();
        pass(f, p, 0.24f);   // trop tôt pour parer sans entraînement
        assertEquals(PlayerFight.Outcome.BLOCKED, f.receive(wolf.getDamage()));
        level(p, "guarding", 4);   // +60 ms
        f.lowerGuard();
        f.raiseGuard();
        pass(f, p, 0.24f);
        assertEquals(PlayerFight.Outcome.PARRIED, f.receive(wolf.getDamage()));
    }

    // ------------------------------------------------------------------ les bottes

    @Test
    void techniquesAreLearntAtLevelThreeWithAMessage() {
        Adventurer p = newPlayer();
        List<String> messages = new ArrayList<>();
        p.setNotifier(messages::add);
        assertFalse(p.hasTechnique(PlayerFight.RIPOSTE));
        p.train("guarding", 79);   // juste sous le niveau 3 (80)
        assertFalse(p.hasTechnique(PlayerFight.RIPOSTE));
        p.train("guarding", 1);
        assertTrue(p.hasTechnique(PlayerFight.RIPOSTE));
        String last = messages.get(messages.size() - 1);
        assertTrue(last.contains("Botte apprise : Riposte"), last);
    }

    @Test
    void riposteDoublesTheFirstBlowAfterAParry() {
        Adventurer p = newPlayer();
        PlayerFight f = fresh(p);
        float kg = PlayerFight.weaponKg(p);
        Monster wolf = Monster.spawn("wolf", 0, 1f);
        f.raiseGuard();
        assertEquals(PlayerFight.Outcome.PARRIED, f.receive(wolf.getDamage()));
        assertFalse(f.isRiposteReady(), "sans la botte, pas de riposte");

        level(p, "guarding", 3);
        f.lowerGuard();
        pass(f, p, 0.1f);
        f.raiseGuard();
        assertEquals(PlayerFight.Outcome.PARRIED, f.receive(wolf.getDamage()));
        assertTrue(f.isRiposteReady());
        f.lowerGuard();
        f.startCharge();
        assertEquals(PlayerFight.RIPOSTE_FACTOR, f.release(kg), 1e-6, "le coup suivant : double");
        assertTrue(f.lastWasRiposte());
        pass(f, p, 1f);
        f.startCharge();
        assertEquals(1f, f.release(kg), 1e-6, "le suivant, normal");
    }

    @Test
    void theRiposteIsLostIfYouWaitTooLong() {
        Adventurer p = newPlayer();
        level(p, "guarding", 3);
        PlayerFight f = fresh(p);
        f.raiseGuard();
        f.receive(10);
        f.lowerGuard();
        pass(f, p, PlayerFight.RIPOSTE_TIME + 0.05f);
        assertFalse(f.isRiposteReady());
    }

    @Test
    void sweepComesWithChargedBlowsOnceLearnt() {
        Adventurer p = newPlayer();
        PlayerFight f = fresh(p);
        float kg = PlayerFight.weaponKg(p);
        f.startCharge();
        pass(f, p, 0.7f);
        f.release(kg);
        assertTrue(f.lastWasCharged());
        assertFalse(f.lastWasSweep(), "sans la botte");

        level(p, "power", 3);
        pass(f, p, 1f);
        f.startCharge();
        pass(f, p, 0.7f);
        f.release(kg);
        assertTrue(f.lastWasSweep(), "avec la botte, le coup chargé est circulaire");
        pass(f, p, 1f);
        f.startCharge();
        f.release(kg);
        assertFalse(f.lastWasSweep(), "un coup normal ne l'est pas");
    }

    @Test
    void sidestepAllowsOneSecondDodge() {
        Adventurer p = newPlayer();
        PlayerFight f = fresh(p);
        assertTrue(f.dodge());
        pass(f, p, PlayerFight.DODGE_TIME + 0.01f);
        assertFalse(f.dodge(), "sans la botte : attendre");

        level(p, "dodging", 3);
        pass(f, p, 1f);
        assertTrue(f.dodge());
        assertFalse(f.dodge(), "pas pendant le bond");
        pass(f, p, PlayerFight.DODGE_TIME + 0.01f);
        assertTrue(f.dodge(), "le pas de côté : une seconde esquive tout de suite");
        pass(f, p, PlayerFight.DODGE_TIME + 0.01f);
        assertFalse(f.dodge(), "pas une troisième");
    }

    // ------------------------------------------------------------------ les classes

    @Test
    void classesLearnCombatSkillsAtDifferentSpeeds() {
        Adventurer warrior = GameSession.newGame("normale", "G", "warrior", "veteran").getPlayer();
        Adventurer scout = GameSession.newGame("normale", "E", "scout", "veteran").getPlayer();
        warrior.train("guarding", 10);
        scout.train("guarding", 10);
        assertEquals(15, warrior.getSkills().getPractice("guarding"), 1e-9, "guerrier : +50 % en Garde");
        assertEquals(7, scout.getSkills().getPractice("guarding"), 1e-9, "éclaireur : -30 % en Garde");
        warrior.train("dodging", 10);
        scout.train("dodging", 10);
        assertEquals(7, warrior.getSkills().getPractice("dodging"), 1e-9);
        assertEquals(15, scout.getSkills().getPractice("dodging"), 1e-9);
        assertNotNull(warrior.getSkills().definition("breath"));
    }
}
