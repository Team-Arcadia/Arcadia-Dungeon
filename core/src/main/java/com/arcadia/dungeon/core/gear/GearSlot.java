package com.arcadia.dungeon.core.gear;

import java.util.Locale;

/** Emplacement d'équipement de donjon. L'ordre est celui de l'écran et du réseau. */
public enum GearSlot {
    WEAPON, ARMOR, CHARM, RING;

    private static final GearSlot[] VALUES = values();

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static GearSlot byId(String id) {
        for (GearSlot slot : VALUES) {
            if (slot.id().equals(id)) {
                return slot;
            }
        }
        return null;
    }

    /** {@code null} hors bornes (réseau, sauvegarde). */
    public static GearSlot byOrdinal(int ordinal) {
        return ordinal >= 0 && ordinal < VALUES.length ? VALUES[ordinal] : null;
    }

    public static int count() {
        return VALUES.length;
    }
}
