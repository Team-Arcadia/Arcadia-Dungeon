package com.arcadia.dungeon.core.fx;

/**
 * Fonctions d'âge des effets visuels, pures et sans allocation : une valeur entre 0 et 1 à partir de
 * l'âge d'un effet (en ticks, fractions comprises) et de sa durée. Partagées par le client et les tests.
 */
public final class FxCurves {

    private FxCurves() {}

    /** Progression linéaire bornée : 0 au départ, 1 à la fin. Durée nulle ou négative : 1. */
    public static float progress(float age, float duration) {
        if (duration <= 0) {
            return 1;
        }
        return clamp(age / duration);
    }

    /** Vrai tant que l'effet n'a pas fini. */
    public static boolean alive(float age, float duration) {
        return age >= 0 && age < duration;
    }

    public static float easeOutCubic(float t) {
        float u = 1 - clamp(t);
        return 1 - u * u * u;
    }

    public static float easeInCubic(float t) {
        float c = clamp(t);
        return c * c * c;
    }

    public static float easeInOutSine(float t) {
        return (float) (0.5 - 0.5 * Math.cos(Math.PI * clamp(t)));
    }

    /**
     * Enveloppe d'opacité : monte en {@code fadeIn} ticks, tient, descend sur les {@code fadeOut} derniers.
     * Vaut 0 hors de [0, duration).
     */
    public static float envelope(float age, float duration, float fadeIn, float fadeOut) {
        if (!alive(age, duration)) {
            return 0;
        }
        float in = fadeIn <= 0 ? 1 : clamp(age / fadeIn);
        float out = fadeOut <= 0 ? 1 : clamp((duration - age) / fadeOut);
        return Math.min(easeOutCubic(in), easeOutCubic(out));
    }

    /** Pulsation douce entre {@code low} et 1, période en ticks ; jamais de clignotement brutal. */
    public static float pulse(float age, float period, float low) {
        if (period <= 0) {
            return 1;
        }
        float wave = (float) (0.5 + 0.5 * Math.sin(2 * Math.PI * age / period));
        return low + (1 - low) * wave;
    }

    /** Tremblement « trauma² » : l'intensité perçue croît comme le carré du trauma, atténuée par la distance. */
    public static float shake(float trauma, float distance, float range) {
        float t = clamp(trauma);
        float falloff = range <= 0 ? 0 : clamp(1 - distance / range);
        return t * t * falloff;
    }

    /** Hermite entre {@code edge0} et {@code edge1}, bornée. */
    public static float smoothstep(float edge0, float edge1, float x) {
        if (edge0 == edge1) {
            return x < edge0 ? 0 : 1;
        }
        float t = clamp((x - edge0) / (edge1 - edge0));
        return t * t * (3 - 2 * t);
    }

    /** Sortie avec léger dépassement (pop d'apparition) : vaut 0 puis 1, culmine vers 1,1. */
    public static float easeOutBack(float t) {
        float c = clamp(t) - 1;
        return 1 + c * c * (2.70158f * c + 1.70158f);
    }

    /** Sortie exponentielle : très rapide au départ (impacts). */
    public static float easeOutExpo(float t) {
        float c = clamp(t);
        return c >= 1 ? 1 : (float) (1 - Math.pow(2, -10 * c));
    }

    /**
     * Fenêtre d'un temps de timeline : 0 avant {@code start}, monte jusqu'à 1 en {@code start..end}
     * (linéaire), 1 ensuite. Sert à découper anticipation, impact et rémanence.
     */
    public static float window(float age, float start, float end) {
        return end <= start ? (age >= start ? 1 : 0) : clamp((age - start) / (end - start));
    }

    /** Vaut 1 seulement pendant {@code [start, end)}, avec des bords de {@code soft} ticks. */
    public static float during(float age, float start, float end, float soft) {
        if (age < start - soft || age >= end + soft) {
            return 0;
        }
        float in = soft <= 0 ? (age >= start ? 1 : 0) : clamp((age - start + soft) / soft);
        float out = soft <= 0 ? (age < end ? 1 : 0) : clamp((end + soft - age) / soft);
        return Math.min(in, out);
    }

    public static float clamp(float value) {
        return value < 0 ? 0 : (value > 1 ? 1 : value);
    }
}
