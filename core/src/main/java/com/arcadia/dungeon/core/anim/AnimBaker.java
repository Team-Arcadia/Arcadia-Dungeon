package com.arcadia.dungeon.core.anim;

/**
 * « Créer depuis le code » : échantillonne une animation codée tick par tick et la cuit en clés, puis retire les
 * clés qu'une interpolation linéaire entre leurs voisines redonne à la tolérance près. Le clip obtenu, rejoué,
 * redonne la pose du code à chaque tick ; seuls les canaux que le code fait bouger reçoivent des clés.
 */
public final class AnimBaker {

    /** Pose de l'animation codée à un tick : remplit {@code out} ({@code os × 9}, écarts au repos, unités du clip). */
    @FunctionalInterface
    public interface Source {
        void pose(int tick, float[] out);
    }

    private AnimBaker() {}

    /**
     * @param names     os du modèle, dans l'ordre de la pose
     * @param length    durée en ticks (le clip a {@code length + 1} échantillons)
     * @param tolerance écart toléré après réduction, dans l'unité du canal (0 : une clé par tick)
     */
    public static AnimClip bake(String model, String[] names, int length, double tolerance, Source source) {
        return reduce(model, names, sample(names, length, source), tolerance);
    }

    /** Première moitié de la cuisson : les poses du code, une par tick (à faire là où le code peut être appelé). */
    public static float[][] sample(String[] names, int length, Source source) {
        float[][] frames = new float[length + 1][names.length * AnimClip.CHANNEL_COUNT];
        for (int t = 0; t <= length; t++) {
            Skeleton.reset(frames[t]);
            source.pose(t, frames[t]);
        }
        return frames;
    }

    /** Seconde moitié, sans rien du jeu (peut tourner hors du fil de rendu) : les poses réduites en clés. */
    public static AnimClip reduce(String model, String[] names, float[][] frames, double tolerance) {
        int n = names.length * AnimClip.CHANNEL_COUNT, length = frames.length - 1;
        AnimClip clip = new AnimClip();
        clip.model = model;
        clip.length = length;
        boolean[] keep = new boolean[length + 1];
        for (int i = 0; i < n; i++) {
            float neutral = i % AnimClip.CHANNEL_COUNT >= 6 ? 1 : 0;
            boolean moves = false;
            for (int t = 0; t <= length && !moves; t++) {
                float v = frames[t][i];
                moves = !Float.isNaN(v) && Math.abs(v - neutral) > 1.0e-4;
            }
            if (!moves) {
                continue;
            }
            java.util.Arrays.fill(keep, false);
            keep[0] = keep[length] = true;
            reduce(frames, i, 0, length, tolerance, keep);
            AnimCurve curve = clip.base().curve(names[i / AnimClip.CHANNEL_COUNT], i % AnimClip.CHANNEL_COUNT, true);
            for (int t = 0; t <= length; t++) {
                if (keep[t]) {
                    float v = frames[t][i];
                    AnimCurve.Key k = new AnimCurve.Key(t, Float.isNaN(v) ? neutral : v);
                    k.interp = AnimCurve.LINEAR;
                    curve.keys().add(k);
                }
            }
            curve.recalc();
        }
        return clip;
    }

    /** Garde le tick le plus éloigné de la corde [a, b] s'il dépasse la tolérance, puis recommence de chaque côté. */
    private static void reduce(float[][] frames, int channel, int a, int b, double tolerance, boolean[] keep) {
        if (b - a < 2) {
            return;
        }
        float va = frames[a][channel], vb = frames[b][channel];
        int worst = -1;
        double error = tolerance;
        for (int t = a + 1; t < b; t++) {
            double line = va + (vb - va) * (double) (t - a) / (b - a);
            double e = Math.abs(frames[t][channel] - line);
            if (e > error) {
                error = e;
                worst = t;
            }
        }
        if (worst >= 0) {
            keep[worst] = true;
            reduce(frames, channel, a, worst, tolerance, keep);
            reduce(frames, channel, worst, b, tolerance, keep);
        }
    }
}
