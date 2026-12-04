package com.arcadia.dungeon.core.fx;

import java.util.Arrays;

/**
 * Piste numérique d'un calque : clés triées par temps (ticks depuis le début du calque), interpolation de chaque clé
 * vers la suivante. Avant la première clé : sa valeur ; après la dernière : la sienne. Lecture sans allocation.
 */
public final class FxTrack {

    private final float[] times;
    private final float[] values;
    private final byte[] eases;

    public FxTrack(float[] times, float[] values, FxEase[] eases) {
        if (times.length == 0 || times.length != values.length || times.length != eases.length) {
            throw new IllegalArgumentException("piste vide ou tableaux de tailles différentes");
        }
        this.times = times.clone();
        this.values = values.clone();
        this.eases = new byte[eases.length];
        for (int i = 0; i < eases.length; i++) {
            this.eases[i] = (byte) eases[i].ordinal();
        }
    }

    /** Piste d'une seule valeur. */
    public static FxTrack constant(float value) {
        return new FxTrack(new float[] {0}, new float[] {value}, new FxEase[] {FxEase.LINEAR});
    }

    public int size() {
        return times.length;
    }

    public float time(int i) {
        return times[i];
    }

    public float value(int i) {
        return values[i];
    }

    public FxEase ease(int i) {
        return FxEase.at(eases[i]);
    }

    /** Valeur au temps {@code t} (ticks depuis le début du calque). */
    public float sample(float t) {
        int last = times.length - 1;
        if (t <= times[0] || last == 0) {
            return values[0];
        }
        if (t >= times[last]) {
            return values[last];
        }
        int i = 0;
        while (i < last - 1 && t >= times[i + 1]) {
            i++;
        }
        float span = times[i + 1] - times[i];
        float f = span <= 0 ? 1 : (t - times[i]) / span;
        float e = FxEase.at(eases[i]).apply(f);
        return values[i] + (values[i + 1] - values[i]) * e;
    }

    /** Plus grande valeur atteinte par les clés (le rebond {@code back} dépasse d'au plus 10 % l'écart). */
    public float peak() {
        float max = values[0];
        for (float v : values) {
            max = Math.max(max, v);
        }
        return max;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FxTrack other && Arrays.equals(times, other.times) && Arrays.equals(values, other.values)
                && Arrays.equals(eases, other.eases);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(times) * 31 + Arrays.hashCode(values);
    }
}
