package com.arcadia.dungeon.client.ui;

import com.arcadia.dungeon.client.fx.FxColors;

/**
 * Direction artistique « Magie et mécanique » : encre très sombre bleutée, verre fumé, filets cuivrés
 * fins, lumière chaude ; une couleur signature par classe (voir {@link FxColors}).
 */
public final class Theme {

    /** Fond d'encre, très sombre et légèrement bleuté. */
    public static final int INK = 0xFF070A11;
    public static final int INK_2 = 0xFF0D121C;
    /** Verre fumé : panneaux translucides. */
    public static final int GLASS = 0xD00B1019;
    public static final int GLASS_HI = 0xE0141B28;
    /** Panneau du HUD, plus transparent pour laisser voir le jeu. */
    public static final int GLASS_HUD = 0xA60B1019;
    public static final int COPPER = 0xFFC8874A;
    public static final int COPPER_DIM = 0x80C8874A;
    public static final int COPPER_FAINT = 0x40C8874A;
    /** Lumière chaude : survol, accents, titres. */
    public static final int WARM = 0xFFFFD08A;
    public static final int TEXT = 0xFFF2E6D0;
    public static final int TEXT_DIM = 0xFF9AA3B5;
    public static final int TEXT_FAINT = 0xFF5E6778;
    public static final int DANGER = FxColors.DANGER;
    public static final int HEAL = FxColors.HEAL;
    /** Fond d'une jauge vide. */
    public static final int TRACK = 0xFF151B27;

    /** Durées des animations d'interface, en millisecondes. */
    public static final int FAST = 150;
    public static final int NORMAL = 200;
    public static final int SLOW = 250;

    /** Hauteur d'une ligne de texte, d'un bouton, d'une rangée. */
    public static final int LINE = 10;
    public static final int BUTTON = 16;
    public static final int ROW = 20;

    private Theme() {}

    /** Couleur signature d'une classe ; cuivre si inconnue. */
    public static int classColor(String classId) {
        int color = FxColors.ofClass(classId);
        return color == FxColors.WHITE ? COPPER : color;
    }

    public static int alpha(int argb, float alpha) {
        return FxColors.withAlpha(argb, alpha);
    }

    /** Mélange linéaire de deux couleurs ARGB. */
    public static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int aa = a >>> 24, ar = a >> 16 & 0xFF, ag = a >> 8 & 0xFF, ab = a & 0xFF;
        int ba = b >>> 24, br = b >> 16 & 0xFF, bg = b >> 8 & 0xFF, bb = b & 0xFF;
        return Math.round(aa + (ba - aa) * t) << 24 | Math.round(ar + (br - ar) * t) << 16
                | Math.round(ag + (bg - ag) * t) << 8 | Math.round(ab + (bb - ab) * t);
    }
}
