package com.arcadia.dungeon.core.gear;

import java.util.Collection;

/**
 * Total des pièces portées qui servent à la classe jouée, plafonné. Appliqué en donjon seulement.
 *
 * @param damage   dégâts infligés en plus, pour cent
 * @param health   points de vie en plus
 * @param energy   énergie maximale en plus
 * @param cooldown recharges réduites, pour cent
 * @param crit     chance de coup critique (dégâts x1,5), pour cent
 */
public record GearBonuses(int damage, int health, int energy, int cooldown, int crit, int lifesteal,
                          int energyOnKill, int swiftness) {

    public static final GearBonuses NONE = new GearBonuses(0, 0, 0, 0, 0, 0, 0, 0);
    public static final double CRIT_MULTIPLIER = 1.5;

    public static GearBonuses of(Collection<GearPiece> worn, String classId) {
        int[] stats = new int[GearStat.values().length];
        int[] specials = new int[GearSpecial.count()];
        for (GearPiece piece : worn) {
            if (!piece.fits(classId)) {
                continue;
            }
            for (StatRoll roll : piece.stats()) {
                stats[roll.stat().ordinal()] += roll.value();
            }
            if (piece.special() != null) {
                specials[piece.special().ordinal()] += piece.specialValue();
            }
        }
        return new GearBonuses(cap(stats, GearStat.DAMAGE), cap(stats, GearStat.HEALTH), cap(stats, GearStat.ENERGY),
                cap(stats, GearStat.COOLDOWN), cap(stats, GearStat.CRIT),
                Math.min(GearSpecial.LIFESTEAL.cap(), specials[GearSpecial.LIFESTEAL.ordinal()]),
                Math.min(GearSpecial.ENERGY_ON_KILL.cap(), specials[GearSpecial.ENERGY_ON_KILL.ordinal()]),
                Math.min(GearSpecial.SWIFTNESS.cap(), specials[GearSpecial.SWIFTNESS.ordinal()]));
    }

    private static int cap(int[] stats, GearStat stat) {
        return Math.min(stat.cap(), stats[stat.ordinal()]);
    }

    public int get(GearStat stat) {
        return switch (stat) {
            case DAMAGE -> damage;
            case HEALTH -> health;
            case ENERGY -> energy;
            case COOLDOWN -> cooldown;
            case CRIT -> crit;
        };
    }

    public int get(GearSpecial special) {
        return switch (special) {
            case LIFESTEAL -> lifesteal;
            case ENERGY_ON_KILL -> energyOnKill;
            case SWIFTNESS -> swiftness;
        };
    }

    /** Multiplicateur de dégâts (hors critique). */
    public double damageFactor() {
        return 1 + damage / 100.0;
    }

    /** Recharge réduite, jamais sous un tick. */
    public int cooldownTicks(int ticks) {
        return ticks <= 0 ? ticks : Math.max(1, (int) Math.round(ticks * (100 - cooldown) / 100.0));
    }
}
