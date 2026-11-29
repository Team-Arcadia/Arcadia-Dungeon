package com.arcadia.dungeon.core.fx;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Une pose animée du joueur : images clés en ticks, chacune atteinte avec sa courbe (anticipation, frappe, retour),
 * mélangée à la pose vanilla par un poids qui monte au début et retombe à la fin. Pur calcul, sans Minecraft et
 * sans allocation à l'échantillonnage : le client l'applique au modèle (3e personne) et à l'objet (1re personne).
 *
 * <p>Angles en radians du modèle pour un joueur droitier ({@code MAIN_*} : bras qui tient l'arme, {@code OFF_*} :
 * l'autre, dans son propre repère) ; le client inverse lacet et roulis pour un gaucher. Canaux {@code FP_*} :
 * décalage de l'objet en 1re personne (blocs, degrés), nul au repos.
 */
public final class PoseClip {

    public static final int MAIN_X = 0;
    public static final int MAIN_Y = 1;
    public static final int MAIN_Z = 2;
    public static final int OFF_X = 3;
    public static final int OFF_Y = 4;
    public static final int OFF_Z = 5;
    public static final int BODY_Y = 6;
    public static final int FP_X = 7;
    public static final int FP_Y = 8;
    public static final int FP_Z = 9;
    public static final int FP_PITCH = 10;
    public static final int FP_YAW = 11;
    public static final int FP_ROLL = 12;
    public static final int CHANNELS = 13;

    /** Courbes d'arrivée sur une image clé. */
    public static final int LINEAR = 0;
    public static final int OUT_CUBIC = 1;
    public static final int IN_CUBIC = 2;
    public static final int IN_OUT_SINE = 3;
    public static final int OUT_BACK = 4;
    public static final int OUT_EXPO = 5;

    private final float[] times;
    private final float[][] keys;
    private final int[] eases;
    private final float blendIn;
    private final float blendOut;
    private final float strike;
    private final boolean twoHanded;

    private PoseClip(float[] times, float[][] keys, int[] eases, float blendIn, float blendOut, float strike,
                     boolean twoHanded) {
        this.times = times;
        this.keys = keys;
        this.eases = eases;
        this.blendIn = blendIn;
        this.blendOut = blendOut;
        this.strike = strike;
        this.twoHanded = twoHanded;
    }

    /** Durée totale en ticks (dernière image clé). */
    public float duration() {
        return times[times.length - 1];
    }

    /** Tick de la frappe (ou du lâcher du sort) : les effets d'impact s'y calent. */
    public float strike() {
        return strike;
    }

    /** Vrai si la pose mène aussi le bras libre (coup à deux mains, incantation) : sinon il reste vanilla. */
    public boolean twoHanded() {
        return twoHanded;
    }

    /** Poids de la pose par rapport à la pose vanilla, de 0 à 1. */
    public float weight(float age) {
        float duration = duration();
        if (age < 0 || age >= duration) {
            return 0;
        }
        float in = blendIn <= 0 ? 1 : FxCurves.clamp(age / blendIn);
        float out = blendOut <= 0 ? 1 : FxCurves.clamp((duration - age) / blendOut);
        return FxCurves.easeInOutSine(Math.min(in, out));
    }

    /** Remplit {@code out} ({@value #CHANNELS} valeurs) avec la pose à l'âge donné. */
    public void sample(float age, float[] out) {
        if (age <= times[0]) {
            System.arraycopy(keys[0], 0, out, 0, CHANNELS);
            return;
        }
        int last = times.length - 1;
        if (age >= times[last]) {
            System.arraycopy(keys[last], 0, out, 0, CHANNELS);
            return;
        }
        int i = 1;
        while (times[i] < age) {
            i++;
        }
        float t = ease(eases[i], (age - times[i - 1]) / (times[i] - times[i - 1]));
        float[] a = keys[i - 1];
        float[] b = keys[i];
        for (int c = 0; c < CHANNELS; c++) {
            out[c] = a[c] + (b[c] - a[c]) * t;
        }
    }

    static float ease(int curve, float t) {
        return switch (curve) {
            case OUT_CUBIC -> FxCurves.easeOutCubic(t);
            case IN_CUBIC -> FxCurves.easeInCubic(t);
            case IN_OUT_SINE -> FxCurves.easeInOutSine(t);
            case OUT_BACK -> FxCurves.easeOutBack(t);
            case OUT_EXPO -> FxCurves.easeOutExpo(t);
            default -> t;
        };
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Construit une pose image par image ; chaque image reprend les valeurs de la précédente. */
    public static final class Builder {
        private final List<Float> times = new ArrayList<>();
        private final List<float[]> keys = new ArrayList<>();
        private final List<Integer> eases = new ArrayList<>();
        private float blendIn = 1.5f;
        private float blendOut = 4;
        private float strike;
        private boolean twoHanded;
        private float[] current = new float[CHANNELS];

        private Builder() {}

        public Builder blend(float in, float out) {
            this.blendIn = in;
            this.blendOut = out;
            return this;
        }

        public Builder twoHanded() {
            this.twoHanded = true;
            return this;
        }

        /** Nouvelle image clé au tick {@code time}, atteinte avec la courbe {@code ease}. */
        public Builder key(float time, int ease) {
            if (!times.isEmpty() && time <= times.get(times.size() - 1)) {
                throw new IllegalArgumentException("Images clés hors d'ordre : " + time);
            }
            current = keys.isEmpty() ? new float[CHANNELS] : Arrays.copyOf(current, CHANNELS);
            times.add(time);
            keys.add(current);
            eases.add(ease);
            return this;
        }

        /** Marque l'image courante comme celle de la frappe. */
        public Builder strike() {
            strike = times.get(times.size() - 1);
            return this;
        }

        public Builder main(float x, float y, float z) {
            return set(MAIN_X, x, y, z);
        }

        public Builder off(float x, float y, float z) {
            return set(OFF_X, x, y, z);
        }

        public Builder body(float yaw) {
            current[BODY_Y] = yaw;
            return this;
        }

        /** Objet en 1re personne : décalage (blocs) puis tangage, lacet, roulis (degrés). */
        public Builder hand(float x, float y, float z, float pitch, float yaw, float roll) {
            set(FP_X, x, y, z);
            return set(FP_PITCH, pitch, yaw, roll);
        }

        /** Toutes les valeurs à zéro (retour au repos). */
        public Builder rest() {
            Arrays.fill(current, 0);
            return this;
        }

        private Builder set(int at, float a, float b, float c) {
            current[at] = a;
            current[at + 1] = b;
            current[at + 2] = c;
            return this;
        }

        public PoseClip build() {
            if (times.size() < 2) {
                throw new IllegalStateException("Une pose a au moins deux images clés");
            }
            float[] t = new float[times.size()];
            int[] e = new int[times.size()];
            for (int i = 0; i < t.length; i++) {
                t[i] = times.get(i);
                e[i] = eases.get(i);
            }
            return new PoseClip(t, keys.toArray(new float[0][]), e, blendIn, blendOut, strike, twoHanded);
        }
    }
}
