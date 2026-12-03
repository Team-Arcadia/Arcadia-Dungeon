package com.arcadia.dungeon.client.fx;

import net.minecraft.util.Mth;

/**
 * Trajet de caméra par clés : spline de Catmull-Rom passant par des lignes {@code {t, v0, v1, ...}} triées par
 * temps. Commun au voyage dans la brume ({@code client.mist.MistCamera}) et à l'introduction mise en scène d'un boss
 * ({@link BossIntro}). Rien d'alloué : sortie dans un tableau.
 */
public final class CameraPath {

    private CameraPath() {}

    /**
     * Valeurs du trajet au temps {@code t} (borné aux clés), rangées dans {@code out} (colonne 1 des clés en
     * {@code out[0]}...). {@code easeFirst} : départ en douceur sur le premier tronçon.
     */
    public static void sample(float[][] keys, float t, double[] out, boolean easeFirst) {
        int n = keys.length;
        int i = 0;
        while (i < n - 2 && t > keys[i + 1][0]) {
            i++;
        }
        float t0 = keys[i][0];
        float t1 = keys[i + 1][0];
        float u = Mth.clamp((t - t0) / (t1 - t0), 0, 1);
        if (easeFirst && i == 0) {
            u = u * u * (2 - u) * 0.5f + u * 0.5f;
        }
        float[] a = keys[Math.max(0, i - 1)];
        float[] b = keys[i];
        float[] c = keys[i + 1];
        float[] d = keys[Math.min(n - 1, i + 2)];
        int columns = Math.min(out.length, b.length - 1);
        for (int k = 0; k < columns; k++) {
            out[k] = catmull(a[1 + k], b[1 + k], c[1 + k], d[1 + k], u);
        }
    }

    private static double catmull(float p0, float p1, float p2, float p3, float u) {
        float u2 = u * u;
        float u3 = u2 * u;
        return 0.5 * (2 * p1 + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u2 + (-p0 + 3 * p1 - 3 * p2 + p3) * u3);
    }

    /** Courbe en S de 0 à 1. */
    public static float smooth(float t) {
        float c = Mth.clamp(t, 0, 1);
        return c * c * (3 - 2 * c);
    }
}
