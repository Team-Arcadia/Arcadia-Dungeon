package com.arcadia.dungeon.core.enemy;

/**
 * Une attaque d'ennemi, en trois temps : anticipation ({@code windupTicks}, la zone est annoncée au sol), coup, puis
 * reprise ({@code recoverTicks}, l'ennemi est ouvert). Entre deux usages, {@code cooldownTicks}.
 *
 * @param id       nom de l'attaque, propre à l'entité ({@code strike}, {@code charge}…)
 * @param range    distance à la cible à partir de laquelle l'attaque est tentée, en blocs
 * @param radius   rayon ou demi-largeur de la zone touchée, en blocs
 * @param damage   multiplicateur des dégâts d'attaque de l'entité
 */
public record EnemyAttack(String id, int windupTicks, int recoverTicks, int cooldownTicks, double range,
                          double radius, double damage) {

    public static final int MAX_TICKS = 400;
    public static final double MAX_RANGE = 48;
    /** Enchaînement à plusieurs coups du soldat : ses coups 2 et 3 tombent pendant la reprise. */
    public static final String COMBO = "combo";
    /** Reprise minimale de {@link #COMBO} : dernier coup 24 ticks après l'anticipation (2 × 12), plus une marge. */
    public static final int COMBO_MIN_RECOVER = 26;

    /** Durée totale d'une attaque, anticipation et reprise comprises. */
    public int totalTicks() {
        return windupTicks + recoverTicks;
    }
}
