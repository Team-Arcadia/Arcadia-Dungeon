package com.arcadia.dungeon.core.gear;

import java.util.Locale;

/**
 * Rareté d'une pièce : nombre de statistiques, effet spécial (rare et au-delà), puissance des valeurs et couleur de
 * la DA (parchemin, vert de patine, bleu arcane, violet, or forgé).
 */
public enum Rarity {
    COMMON(1, false, 1.0, 0xFFC9C2B4),
    UNCOMMON(2, false, 1.25, 0xFF6FD38A),
    RARE(2, true, 1.55, 0xFF5FA8FF),
    EPIC(3, true, 1.9, 0xFFC07CFF),
    LEGENDARY(4, true, 2.4, 0xFFFFB347);

    private static final Rarity[] VALUES = values();

    private final int statCount;
    private final boolean special;
    private final double power;
    private final int color;

    Rarity(int statCount, boolean special, double power, int color) {
        this.statCount = statCount;
        this.special = special;
        this.power = power;
        this.color = color;
    }

    public int statCount() {
        return statCount;
    }

    public boolean hasSpecial() {
        return special;
    }

    public double power() {
        return power;
    }

    /** Couleur ARGB opaque. */
    public int color() {
        return color;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Rarity byId(String id) {
        for (Rarity rarity : VALUES) {
            if (rarity.id().equals(id)) {
                return rarity;
            }
        }
        return null;
    }

    public static Rarity byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : null;
    }
}
