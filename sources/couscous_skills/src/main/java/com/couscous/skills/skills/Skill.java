package com.couscous.skills.skills;

/**
 * Les compétences achetables.
 * ATTENTION : l'ordre est important (l'index est utilisé dans la sauvegarde et le réseau).
 * Pour ajouter une compétence, ajoute-la À LA FIN.
 */
public enum Skill {
    SPEED("Vitesse de course", "Marche/course plus vite (touche V)", 40.0),
    MINING("Minage rapide", "Casse les blocs plus vite", 40.0),
    DAMAGE("Dégâts aux mobs", "Plus de dégâts sur les mobs", 60.0),
    CRAFT("Crafts doublés", "Chance de craft en double", 250.0);

    /** Bonus de chaque niveau : niveau 1 = +1 %, niveau 2 = +2 %, ... niveau 8 = +100 %. */
    public static final double[] BONUS = {0.01, 0.02, 0.04, 0.08, 0.16, 0.32, 0.64, 1.00};
    public static final int MAX_LEVEL = BONUS.length;

    /** Chaque niveau coûte 2,3 fois plus cher que le précédent. */
    public static final double COST_GROWTH = 2.3;

    public final String title;
    public final String description;
    /** Prix du niveau 1. */
    public final double baseCost;

    Skill(String title, String description, double baseCost) {
        this.title = title;
        this.description = description;
        this.baseCost = baseCost;
    }

    /** Bonus (0.04 = +4 %) pour un niveau donné. */
    public double bonusAt(int level) {
        if (level <= 0) return 0.0;
        return BONUS[Math.min(level, MAX_LEVEL) - 1];
    }

    /** Prix pour passer du niveau "level" au niveau "level + 1". */
    public double costForNext(int level) {
        double raw = baseCost * Math.pow(COST_GROWTH, level);
        return Math.round(raw * 100.0) / 100.0;
    }

    public static String percent(double bonus) {
        return Math.round(bonus * 100.0) + " %";
    }
}
