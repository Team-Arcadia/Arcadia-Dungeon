package com.arcadia.dungeon.client.atelier;

/**
 * Jetons du thème de l'Atelier (« Magie et mécanique ») : une seule matière d'encre bleutée, des filets cuivrés
 * éclairés par le haut, et un rôle par accent : bleu arcane pour ce qu'on manipule (sélection, outil actif, focus),
 * ambre pour ce qu'on touche (survol, tête de lecture, valeur glissée), bronze pour la structure (filets, titres,
 * action principale). Aucune couleur n'est écrite ailleurs dans l'Atelier.
 */
final class AtelierTheme {

    // Fonds.
    static final int INK = 0xFF070A11;
    static final int INK_LOW = 0xFF0D121C;
    static final int PANEL = 0xF20B1019;
    static final int PANEL_LIGHT = 0x14FFD08A;
    static final int HEADER = 0xFF121824;
    static final int FLOAT = 0xF7101622;
    static final int CONTROL = 0x1AFFE8C8;
    static final int CONTROL_HOVER = 0x33FFE8C8;
    static final int WELL = 0x99050709;
    static final int STRIPE = 0x08FFFFFF;
    static final int ROW_HOVER = 0x14FFE8C8;
    static final int SHADOW = 0x1E000000;

    // Filets.
    static final int EDGE_TOP = 0x66C8874A;
    static final int EDGE_BOTTOM = 0x26C8874A;
    static final int SEPARATOR = 0x1FC8874A;

    // Accents.
    static final int ARCANE = 0xFF6FA8FF;
    static final int ARCANE_DEEP = 0xFF3D6FD6;
    static final int ARCANE_SOFT = 0x406FA8FF;
    static final int ARCANE_ROW = 0x2E6FA8FF;
    static final int ARCANE_EDGE = 0xCC6FA8FF;
    static final int AMBER = 0xFFFFD08A;
    static final int BRONZE = 0xFFC8874A;
    static final int GOLD_TOP = 0xFFD9A05A;
    static final int GOLD_BOTTOM = 0xFFB8773C;
    static final int ON_GOLD = 0xFF1A1206;
    static final int DANGER = 0xFFFF5A4E;
    static final int SUCCESS = 0xFF7CFF9B;
    static final int WARNING = 0xFFF2B544;

    // Texte.
    static final int TEXT = 0xFFF2E6D0;
    static final int TEXT_DIM = 0xFF9AA3B5;
    static final int TEXT_FAINT = 0xFF5E6778;
    static final int TEXT_OFF = 0xFF6B7385;

    // Axes de la vue 3D : X, Y, Z, puis libre.
    static final int[] AXIS = {0xFFFF5A4E, 0xFF7CE06A, 0xFF6FA8FF, 0xFFE0D8C8};

    // Tailles (pixels d'interface).
    static final int MENU = 14;
    static final int TABS = 15;
    static final int TOOLS = 20;
    static final int HEAD = 14;
    static final int ROW = 12;
    static final int CONTROL_H = 16;
    static final int FIELD_H = 14;
    static final int STATUS = 16;
    static final int GAP = 2;
    static final int PAD = 6;

    // Durées (millisecondes).
    static final float HOVER_MS = 120;
    static final float TOGGLE_MS = 200;
    static final int TIP_DELAY_MS = 400;
    static final int TOAST_MS = 3000;

    private AtelierTheme() {}

    static int alpha(int argb, float a) {
        return Math.round((argb >>> 24) * Math.max(0, Math.min(1, a))) << 24 | argb & 0xFFFFFF;
    }

    static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int ca = a >>> shift & 0xFF, cb = b >>> shift & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }
}
