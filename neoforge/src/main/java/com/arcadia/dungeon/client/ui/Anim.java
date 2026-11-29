package com.arcadia.dungeon.client.ui;

import net.minecraft.Util;

/** Courbes d'atténuation et petites animations en temps réel (millisecondes), sans allocation par image. */
public final class Anim {

    private Anim() {}

    public static long now() {
        return Util.getMillis();
    }

    public static float clamp(float t) {
        return t < 0 ? 0 : t > 1 ? 1 : t;
    }

    public static float easeOut(float t) {
        t = clamp(t);
        float u = 1 - t;
        return 1 - u * u * u;
    }

    public static float easeInOut(float t) {
        t = clamp(t);
        return t < 0.5f ? 4 * t * t * t : 1 - (float) Math.pow(-2 * t + 2, 3) / 2;
    }

    /** Léger dépassement puis retour : apparition d'un badge. */
    public static float easeOutBack(float t) {
        t = clamp(t);
        float c1 = 1.70158f;
        float c3 = c1 + 1;
        float u = t - 1;
        return 1 + c3 * u * u * u + c1 * u * u;
    }

    /** Avancement de 0 à 1 d'une animation commencée à {@code startMs}. */
    public static float progress(long startMs, int durationMs) {
        return durationMs <= 0 ? 1 : clamp((now() - startMs) / (float) durationMs);
    }

    /**
     * Valeur qui suit sa cible en douceur (approche exponentielle), indépendante du nombre d'images.
     * {@link #snap} la place directement.
     */
    public static final class Smooth {
        private final float timeMs;
        private float value;
        private long last = -1;

        /** @param timeMs temps pour couvrir ~95 % de l'écart */
        public Smooth(float timeMs) {
            this.timeMs = timeMs;
        }

        public float update(float target) {
            long now = now();
            if (last < 0) {
                value = target;
            } else {
                float dt = Math.min(250, now - last);
                float k = 1 - (float) Math.exp(-3 * dt / timeMs);
                value += (target - value) * k;
                if (Math.abs(target - value) < 1e-4f) {
                    value = target;
                }
            }
            last = now;
            return value;
        }

        public void snap(float target) {
            value = target;
            last = now();
        }

        public float value() {
            return value;
        }
    }
}
