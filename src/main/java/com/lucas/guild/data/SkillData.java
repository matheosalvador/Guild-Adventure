package com.lucas.guild.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Une compétence telle qu'écrite dans {@code skills.json}. Elle se gagne par la pratique. */
public class SkillData {

    /** Les effets connus du jeu : nom dans le JSON -> {libellé affiché, unité}. */
    public static final Map<String, String[]> EFFECTS = new LinkedHashMap<>();

    static {
        EFFECTS.put("speedPercent", new String[] {"Vitesse de déplacement", " %"});
        EFFECTS.put("carryKg", new String[] {"Charge portable", " kg"});
        EFFECTS.put("buyDiscountPercent", new String[] {"Réduction à l'achat", " %"});
        EFFECTS.put("sellBonusPercent", new String[] {"Bonus à la revente", " %"});
        EFFECTS.put("healBonusPercent", new String[] {"Soins des potions", " %"});
        EFFECTS.put("healthBonus", new String[] {"Vie maximale", " PV"});
        EFFECTS.put("meleePercent", new String[] {"Dégâts de mêlée", " %"});
        EFFECTS.put("defenseBonus", new String[] {"Défense", ""});
        EFFECTS.put("staminaBonus", new String[] {"Endurance maximale", ""});
        EFFECTS.put("dodgeSavingPercent", new String[] {"Esquive moins coûteuse", " %"});
        EFFECTS.put("dodgeSafeMs", new String[] {"Intouchable plus longtemps", " ms"});
        EFFECTS.put("blockSavingPercent", new String[] {"Blocage moins coûteux", " %"});
        EFFECTS.put("parryWindowMs", new String[] {"Parade plus facile à placer", " ms"});
        EFFECTS.put("chargePercent", new String[] {"Dégâts des coups chargés", " %"});
        EFFECTS.put("chargeSpeedPercent", new String[] {"Charge plus rapide", " %"});
        EFFECTS.put("staminaRegenPercent", new String[] {"Endurance qui remonte plus vite", " %"});
    }

    /** Les bottes que le jeu sait faire (voir {@code PlayerFight}) : identifiant -> rien de plus pour l'instant. */
    public static final java.util.Set<String> TECHNIQUES = new java.util.LinkedHashSet<>(
            java.util.Arrays.asList("riposte", "sweep", "sidestep"));

    /** Une botte : un geste spécial appris en atteignant un niveau de la compétence. */
    public static class Technique {
        /** Identifiant (voir {@link #TECHNIQUES}). */
        public String id;
        public String label;
        public String description;
        /** Le niveau de la compétence où on l'apprend. */
        public int level;
    }

    public String id;
    public String label;
    public String description;
    /** Ce qui fait progresser la compétence (texte affiché au joueur). */
    public String trainedBy;
    /** Unité de pratique (m, Po, potions...), pour l'affichage de la progression. */
    public String unit = "";
    /** Pratique cumulée nécessaire pour atteindre le niveau 1, 2, 3... (croissante). */
    public List<Double> thresholds = new ArrayList<>();
    /** Effet gagné à chaque niveau : nom de l'effet (voir {@link #EFFECTS}) -> valeur par niveau. */
    public Map<String, Double> effects = new LinkedHashMap<>();
    /** La botte apprise à un niveau de cette compétence, ou null. */
    public Technique technique;

    public int maxLevel() {
        return thresholds.size();
    }

    /** Niveau atteint avec {@code practice} points de pratique (0 = pas encore débloquée). */
    public int levelFor(double practice) {
        int level = 0;
        for (double threshold : thresholds) {
            if (practice + 1e-9 >= threshold) {
                level++;
            }
        }
        return level;
    }
}
