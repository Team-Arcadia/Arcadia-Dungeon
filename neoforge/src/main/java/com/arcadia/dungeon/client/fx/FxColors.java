package com.arcadia.dungeon.client.fx;

/** Couleurs de la direction artistique, en ARGB opaque. */
public final class FxColors {

    public static final int GUARDIAN = 0xFFF2B544;
    public static final int MAGE = 0xFF6FA8FF;
    public static final int ENGINEER = 0xFF5CF2B0;
    public static final int HUNTER = 0xFFFF7A6B;
    public static final int DANGER = 0xFFFF5A4E;
    public static final int HEAL = 0xFF7CFF9B;
    public static final int WHITE = 0xFFFFFFFF;

    private FxColors() {}

    /** Couleur signature d'une classe d'après son identifiant ; blanc si inconnue. */
    public static int ofClass(String classId) {
        if (classId == null) {
            return WHITE;
        }
        if (classId.endsWith(":guardian")) {
            return GUARDIAN;
        }
        if (classId.endsWith(":mage")) {
            return MAGE;
        }
        if (classId.endsWith(":engineer")) {
            return ENGINEER;
        }
        if (classId.endsWith(":hunter")) {
            return HUNTER;
        }
        return WHITE;
    }

    /** Même couleur, opacité multipliée par {@code alpha} (0 à 1). */
    public static int withAlpha(int argb, float alpha) {
        int a = Math.round(((argb >>> 24) & 0xFF) * Math.max(0, Math.min(1, alpha)));
        return (a << 24) | (argb & 0xFFFFFF);
    }
}
