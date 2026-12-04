package com.arcadia.dungeon.client.fx;

/**
 * Sources de déformation d'écran d'une image (calques {@code distort}) : au plus {@value #MAX} à la fois, tous effets
 * confondus, les plus fortes gardées. Positions relatives à la caméra du lot qui les pose (monde, ou vue de
 * l'Atelier) ; {@link FxPost} les projette à l'écran avec les matrices de ce lot. Tableaux fixes, aucune allocation.
 */
public final class FxDistort {

    /** Sources à la fois (autant de jeux d'uniformes dans {@code fx_composite}). */
    public static final int MAX = 4;
    /** Au-delà (blocs de la caméra), une source est ignorée. */
    private static final float RANGE = 64;

    static final float[] X = new float[MAX];
    static final float[] Y = new float[MAX];
    static final float[] Z = new float[MAX];
    static final float[] RADIUS = new float[MAX];
    static final float[] WIDTH = new float[MAX];
    static final float[] STRENGTH = new float[MAX];
    static final boolean[] HEAT = new boolean[MAX];
    /** Onde couchée au sol : vue en biais, elle s'aplatit comme le sol. */
    static final boolean[] GROUND = new boolean[MAX];
    static int count;
    /** Vrai pendant un lot qui recueille les sources (monde, vue de l'Atelier) ; ailleurs, rien n'est gardé. */
    static boolean capturing;
    /** Vue de l'Atelier : un trait léger montre aussi où porte la déformation (aide d'édition, jamais en jeu). */
    static boolean hint;

    private FxDistort() {}

    /** Ouvre un lot : les sources de l'image d'avant sont oubliées. */
    static void begin() {
        count = 0;
        capturing = true;
    }

    static void end() {
        capturing = false;
    }

    /** Nombre de sources recueillies par le dernier lot. */
    public static int count() {
        return count;
    }

    /**
     * Ajoute une source ({@code rx, ry, rz} : centre relatif à la caméra du lot, en blocs). {@code strength} borné à
     * 0..1 ; nulle, trop loin ou non finie : ignorée. Pleine : remplace la plus faible si elle est plus forte.
     */
    static void add(float rx, float ry, float rz, float radius, float width, float strength, boolean heat,
                    boolean ground) {
        if (!capturing || !(strength > 0.001f) || !(radius > 0.01f) || !Float.isFinite(rx + ry + rz + radius + width)
                || rx * rx + ry * ry + rz * rz > RANGE * RANGE) {
            return;
        }
        int slot = count;
        if (count == MAX) {
            slot = 0;
            for (int i = 1; i < MAX; i++) {
                if (STRENGTH[i] < STRENGTH[slot]) {
                    slot = i;
                }
            }
            if (STRENGTH[slot] >= strength) {
                return;
            }
        } else {
            count++;
        }
        X[slot] = rx;
        Y[slot] = ry;
        Z[slot] = rz;
        RADIUS[slot] = Math.min(64, radius);
        WIDTH[slot] = Math.max(0.05f, Math.min(16, width));
        STRENGTH[slot] = Math.min(1, strength);
        HEAT[slot] = heat;
        GROUND[slot] = ground && !heat;
    }
}
