package com.arcadia.dungeon.core.anim;

/**
 * Mélange de poses rangées par os ({@code os × 9 + canal}, écarts au repos) : fondu entre deux clips, couche limitée
 * à un masque d'os (haut du corps…), couche additive. Une valeur NaN dans la pose du dessus = « pas de clé » : celle
 * du dessous passe. Aucune allocation ; {@code out} peut être l'une des deux entrées.
 */
public final class AnimBlend {

    private AnimBlend() {}

    /** Fondu : {@code out = a + (b − a) × w}. */
    public static void crossfade(float[] a, float[] b, float w, float[] out) {
        for (int i = 0; i < out.length; i++) {
            float vb = b[i];
            out[i] = Float.isNaN(vb) ? a[i] : Float.isNaN(a[i]) ? vb : a[i] + (vb - a[i]) * w;
        }
    }

    /** Couche qui remplace, sur les os du masque seulement ({@code null} : tous), avec un poids. */
    public static void layer(float[] base, float[] over, boolean[] mask, float w, float[] out) {
        for (int i = 0; i < out.length; i++) {
            float v = over[i];
            boolean on = (mask == null || mask[i / AnimClip.CHANNEL_COUNT]) && !Float.isNaN(v);
            out[i] = on ? base[i] + (v - base[i]) * w : base[i];
        }
    }

    /** Couche additive : les rotations et décalages s'ajoutent, les échelles se multiplient. */
    public static void additive(float[] base, float[] add, boolean[] mask, float w, float[] out) {
        for (int i = 0; i < out.length; i++) {
            float v = add[i];
            if (mask != null && !mask[i / AnimClip.CHANNEL_COUNT] || Float.isNaN(v)) {
                out[i] = base[i];
            } else if (i % AnimClip.CHANNEL_COUNT >= 6) {
                out[i] = base[i] * (1 + (v - 1) * w);
            } else {
                out[i] = base[i] + v * w;
            }
        }
    }

    /** Masque « cet os et toute sa descendance » (ex. le buste pour le haut du corps). */
    public static boolean[] subtree(Skeleton sk, String rootBone) {
        boolean[] mask = new boolean[sk.size()];
        int root = sk.index(rootBone);
        for (int i = 0; i < mask.length; i++) {
            mask[i] = i == root || sk.parent[i] >= 0 && mask[sk.parent[i]];
        }
        return mask;
    }
}
