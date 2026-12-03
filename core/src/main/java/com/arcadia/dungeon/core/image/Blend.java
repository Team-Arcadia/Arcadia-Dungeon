package com.arcadia.dungeon.core.image;

import java.util.Locale;

/**
 * Mode de fusion d'un calque sur ce qu'il recouvre : normal, multiplier, écran, addition. Les couleurs sont en ARGB
 * non prémultiplié ; l'alpha du calque (multiplié par son opacité) mélange le résultat du mode avec le dessous.
 */
public enum Blend {
    NORMAL, MULTIPLY, SCREEN, ADD;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Mode d'après son identifiant ({@code normal}, {@code multiply}, {@code screen}, {@code add}) ; normal sinon. */
    public static Blend of(String id) {
        for (Blend b : values()) {
            if (b.id().equals(id)) {
                return b;
            }
        }
        return NORMAL;
    }

    private int channel(int under, int over) {
        return switch (this) {
            case NORMAL -> over;
            case MULTIPLY -> under * over / 255;
            case SCREEN -> 255 - (255 - under) * (255 - over) / 255;
            case ADD -> Math.min(255, under + over);
        };
    }

    /** Pose {@code over} (avec l'opacité {@code opacity}, 0 à 1) sur {@code under}. */
    public int apply(int under, int over, float opacity) {
        // Opacité bornée ici aussi (champ public du calque) : au-dessus de 1 l'alpha déborderait ; NaN ne pose rien.
        if (!(opacity > 0)) {
            return under;
        }
        float a = (over >>> 24) / 255f * Math.min(1f, opacity);
        if (a <= 0) {
            return under;
        }
        int ua = under >>> 24;
        if (ua == 0) {
            // Rien dessous : le mode n'a rien sur quoi agir, la couleur du calque passe telle quelle.
            return Math.round(a * 255) << 24 | over & 0xFFFFFF;
        }
        float ub = ua / 255f;
        float outA = a + ub * (1 - a);
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int u = under >> shift & 255, o = over >> shift & 255;
            int mixed = channel(u, o);
            float c = (mixed * a + u * ub * (1 - a)) / outA;
            out |= Math.max(0, Math.min(255, Math.round(c))) << shift;
        }
        return Math.round(outA * 255) << 24 | out;
    }
}
