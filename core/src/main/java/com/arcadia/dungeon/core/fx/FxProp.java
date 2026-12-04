package com.arcadia.dungeon.core.fx;

import java.util.Locale;

/**
 * Propriété numérique animable d'un calque d'effet, avec ses bornes et sa valeur par défaut (calque sans clé). La
 * couleur est à part ({@link FxColorTrack}). Positions et tailles en blocs, rotation en degrés, le reste de 0 à 1
 * (intensité jusqu'à 4).
 */
public enum FxProp {
    /** Rayon (cercles, ondes, sphères, lueurs) ou taille de particule. */
    SIZE(0, 64, 1),
    OPACITY(0, 1, 1),
    /** Rotation dans le plan du calque, en degrés (clés 0 puis 360 : un tour). */
    ROTATION(-36000, 36000, 0),
    /** Hauteur : longueur d'un faisceau, d'une colonne ou d'un éclair. */
    HEIGHT(-64, 64, 0),
    /** Décalage à droite du lanceur. */
    X(-64, 64, 0),
    /** Décalage vers le haut. */
    Y(-64, 64, 0),
    /** Décalage devant le lanceur. */
    Z(-64, 64, 0),
    /** Épaisseur d'un trait, taille d'une rune ou d'un glyphe. */
    WIDTH(0, 8, 0.15f),
    /** Part tracée (0 : rien, 1 : tout) : cercle qui se dessine, arc qui avance. */
    PROGRESS(0, 1, 1),
    /** Force d'une secousse, d'un éclair d'écran, d'une lumière. */
    INTENSITY(0, 4, 1);

    private static final FxProp[] VALUES = values();
    public static final int COUNT = VALUES.length;

    public final float min;
    public final float max;
    public final float fallback;

    FxProp(float min, float max, float fallback) {
        this.min = min;
        this.max = max;
        this.fallback = fallback;
    }

    public String json() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static FxProp at(int ordinal) {
        return VALUES[ordinal];
    }
}
