package com.arcadia.dungeon.core.gear;

import java.util.Locale;

/**
 * Statistique d'une pièce, en valeur entière : dégâts, recharge et critique en pour cent, vie en points de vie
 * (2 par cœur), énergie en points. Le total porté est plafonné.
 *
 * @see GearBonuses
 */
public enum GearStat {
    DAMAGE(4, 100, true),
    HEALTH(3, 40, false),
    ENERGY(6, 60, false),
    COOLDOWN(3, 35, true),
    CRIT(3, 40, true);

    private static final GearStat[] VALUES = values();

    private final int base;
    private final int cap;
    private final boolean percent;

    GearStat(int base, int cap, boolean percent) {
        this.base = base;
        this.cap = cap;
        this.percent = percent;
    }

    /** Valeur d'un tirage maximal au niveau d'objet 1, rareté commune. */
    public int base() {
        return base;
    }

    /** Plafond du total porté. */
    public int cap() {
        return cap;
    }

    public boolean percent() {
        return percent;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static GearStat byId(String id) {
        for (GearStat stat : VALUES) {
            if (stat.id().equals(id)) {
                return stat;
            }
        }
        return null;
    }

    public static GearStat byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : null;
    }
}
