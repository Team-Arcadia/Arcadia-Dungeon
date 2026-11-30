package com.arcadia.dungeon.mist;

import java.util.Locale;

/** Quatre teintes de la boule de cristal : couleur de la flamme et du liseré (ARGB). */
public enum OrbTint {
    GREEN(0xFF5CF2A0, 0xFFD8FFE8),
    RED(0xFFFF5A46, 0xFFFFD8C8),
    BLUE(0xFF6FA8FF, 0xFFD8E8FF),
    BLACK(0xFF3A2A5A, 0xFFC8B8FF);

    public final int flame;
    public final int rim;

    OrbTint(int flame, int rim) {
        this.flame = flame;
        this.rim = rim;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public OrbTint next() {
        return values()[(ordinal() + 1) % values().length];
    }

    /** Teinte d'index donné ; hors bornes : bleu. */
    public static OrbTint byIndex(int index) {
        return index >= 0 && index < values().length ? values()[index] : BLUE;
    }

    public static OrbTint byId(String id) {
        for (OrbTint tint : values()) {
            if (tint.id().equals(id)) {
                return tint;
            }
        }
        return null;
    }
}
