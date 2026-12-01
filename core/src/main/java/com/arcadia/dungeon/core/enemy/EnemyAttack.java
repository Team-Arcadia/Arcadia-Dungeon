package com.arcadia.dungeon.core.enemy;

import java.util.Map;

/**
 * Une attaque d'ennemi, en trois temps : anticipation ({@code windupTicks}, la zone est annoncée au sol), coup, puis
 * reprise ({@code recoverTicks}, l'ennemi est ouvert). Entre deux usages, {@code cooldownTicks}.
 *
 * @param id       nom de l'attaque, propre à l'entité ({@code strike}, {@code charge}…)
 * @param range    distance à la cible à partir de laquelle l'attaque est tentée, en blocs
 * @param radius   rayon ou demi-largeur de la zone touchée, en blocs
 * @param damage   multiplicateur des dégâts d'attaque de l'entité
 * @param enabled  faux : l'IA ne la lance jamais (réglage du monde ou du datapack)
 */
public record EnemyAttack(String id, int windupTicks, int recoverTicks, int cooldownTicks, double range,
                          double radius, double damage, boolean enabled) {

    public static final int MAX_TICKS = 400;
    public static final double MAX_RANGE = 48;
    /** Anticipation minimale : aucun coup sans alerte lisible au sol (6 ticks, 0,3 s). */
    public static final int MIN_WINDUP = 6;
    /** Enchaînement à plusieurs coups du soldat : ses coups 2 et 3 tombent pendant la reprise. */
    public static final String COMBO = "combo";
    /** Reprise minimale de {@link #COMBO} : dernier coup 24 ticks après l'anticipation (2 × 12), plus une marge. */
    public static final int COMBO_MIN_RECOVER = 26;
    /**
     * Reprises minimales des gestes dont la suite tombe pendant la reprise : enchaînement, onde du colosse (5 cercles à
     * 3 ticks), saisie (tenue 12 ticks puis projection), bond et croix du régent (14 ticks), et aux Cimes pluie de rochers du golem, riposte du piquier, bond du molosse,
     * piliers brisés après l'onde du champion. Plus courte, la suite
     * serait coupée.
     */
    private static final Map<String, Integer> MIN_RECOVER = Map.of(
            COMBO, COMBO_MIN_RECOVER, "wave", 14, "grab", 14, "leap", 16, "cross", 16,
            "barrage", 14, "backstep", 12, "pounce", 10, "shockwave", 10);

    /** Attaque active. */
    public EnemyAttack(String id, int windupTicks, int recoverTicks, int cooldownTicks, double range, double radius,
                       double damage) {
        this(id, windupTicks, recoverTicks, cooldownTicks, range, radius, damage, true);
    }

    /** Reprise minimale de l'attaque {@code id}, 0 si aucune suite n'en dépend. */
    public static int minRecover(String id) {
        return MIN_RECOVER.getOrDefault(id, 0);
    }

    /** Durée totale d'une attaque, anticipation et reprise comprises. */
    public int totalTicks() {
        return windupTicks + recoverTicks;
    }
}
