package com.arcadia.dungeon.core.fx;

import java.util.Locale;

/**
 * Interpolation entre une clé et la suivante d'une piste d'effet ({@link FxTrack}). Le nom JSON est le nom en
 * minuscules : {@code step}, {@code linear}, {@code in}, {@code out}, {@code smooth}, {@code back}.
 */
public enum FxEase {
    /** Garde la valeur de la clé jusqu'à la suivante. */
    STEP,
    LINEAR,
    /** Départ lent (cubique). */
    IN,
    /** Arrivée douce (cubique). */
    OUT,
    /** Départ et arrivée doux (sinus). */
    SMOOTH,
    /** Dépasse un peu puis revient (rebond d'apparition). */
    BACK;

    private static final FxEase[] VALUES = values();

    /** Fraction d'avancée (0 à 1) transformée par l'interpolation. */
    public float apply(float t) {
        float x = t <= 0 ? 0 : t >= 1 ? 1 : t;
        return switch (this) {
            case STEP -> x >= 1 ? 1 : 0;
            case LINEAR -> x;
            case IN -> FxCurves.easeInCubic(x);
            case OUT -> FxCurves.easeOutCubic(x);
            case SMOOTH -> FxCurves.easeInOutSine(x);
            case BACK -> FxCurves.easeOutBack(x);
        };
    }

    public String json() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Interpolation de ce nom JSON, {@code null} si inconnue. */
    public static FxEase of(String name) {
        for (FxEase ease : VALUES) {
            if (ease.json().equals(name)) {
                return ease;
            }
        }
        return null;
    }

    static FxEase at(int ordinal) {
        return VALUES[ordinal];
    }
}
