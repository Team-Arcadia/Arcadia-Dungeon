package com.arcadia.dungeon.core.gear;

import java.util.Locale;

/**
 * Effet spécial des pièces rares et au-delà, valeur fixée par la rareté : vol de vie (pour cent des dégâts infligés),
 * énergie rendue à chaque ennemi vaincu, vitesse de déplacement (pour cent). Le total porté est plafonné.
 */
public enum GearSpecial {
    LIFESTEAL(3, 5, 8, 20),
    ENERGY_ON_KILL(4, 6, 10, 25),
    SWIFTNESS(5, 8, 12, 30);

    private static final GearSpecial[] VALUES = values();

    private final int rare;
    private final int epic;
    private final int legendary;
    private final int cap;

    GearSpecial(int rare, int epic, int legendary, int cap) {
        this.rare = rare;
        this.epic = epic;
        this.legendary = legendary;
        this.cap = cap;
    }

    /** Valeur pour une rareté ; 0 sous « rare ». */
    public int value(Rarity rarity) {
        return switch (rarity) {
            case RARE -> rare;
            case EPIC -> epic;
            case LEGENDARY -> legendary;
            default -> 0;
        };
    }

    public int cap() {
        return cap;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static GearSpecial byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : null;
    }

    public static int count() {
        return VALUES.length;
    }
}
