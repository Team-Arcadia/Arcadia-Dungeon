package com.arcadia.dungeon.core.fx;

import java.util.Arrays;

/**
 * Piste de couleur d'un calque : clés ARGB, chaque canal interpolé à part. Lecture sans allocation. Sur le fil JSON,
 * une couleur s'écrit {@code #RRGGBB} (opaque) ou {@code #AARRGGBB}.
 */
public final class FxColorTrack {

    public static final int WHITE = 0xFFFFFFFF;

    private final float[] times;
    private final int[] colors;
    private final byte[] eases;

    public FxColorTrack(float[] times, int[] colors, FxEase[] eases) {
        if (times.length == 0 || times.length != colors.length || times.length != eases.length) {
            throw new IllegalArgumentException("piste vide ou tableaux de tailles différentes");
        }
        this.times = times.clone();
        this.colors = colors.clone();
        this.eases = new byte[eases.length];
        for (int i = 0; i < eases.length; i++) {
            this.eases[i] = (byte) eases[i].ordinal();
        }
    }

    public static FxColorTrack constant(int argb) {
        return new FxColorTrack(new float[] {0}, new int[] {argb}, new FxEase[] {FxEase.LINEAR});
    }

    public int size() {
        return times.length;
    }

    public float time(int i) {
        return times[i];
    }

    public int color(int i) {
        return colors[i];
    }

    public FxEase ease(int i) {
        return FxEase.at(eases[i]);
    }

    /** Couleur ARGB au temps {@code t}. */
    public int sample(float t) {
        int last = times.length - 1;
        if (t <= times[0] || last == 0) {
            return colors[0];
        }
        if (t >= times[last]) {
            return colors[last];
        }
        int i = 0;
        while (i < last - 1 && t >= times[i + 1]) {
            i++;
        }
        float span = times[i + 1] - times[i];
        float f = span <= 0 ? 1 : (t - times[i]) / span;
        float e = Math.max(0, Math.min(1, FxEase.at(eases[i]).apply(f)));
        return mix(colors[i], colors[i + 1], e);
    }

    /** Mélange canal par canal. */
    public static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = a >>> shift & 0xFF;
            int cb = b >>> shift & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }

    /** Lit {@code #RRGGBB} ou {@code #AARRGGBB} ; {@code null} si la forme est fausse. */
    public static Integer parse(String text) {
        if (text == null || !text.startsWith("#") || text.length() != 7 && text.length() != 9) {
            return null;
        }
        long value = 0;
        for (int i = 1; i < text.length(); i++) {
            int digit = Character.digit(text.charAt(i), 16);
            if (digit < 0) {
                return null;
            }
            value = value << 4 | digit;
        }
        return text.length() == 7 ? (int) (0xFF000000L | value) : (int) value;
    }

    /** Écrit {@code #AARRGGBB} en minuscules. */
    public static String format(int argb) {
        return String.format(java.util.Locale.ROOT, "#%08x", argb);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FxColorTrack other && Arrays.equals(times, other.times)
                && Arrays.equals(colors, other.colors) && Arrays.equals(eases, other.eases);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(times) * 31 + Arrays.hashCode(colors);
    }
}
