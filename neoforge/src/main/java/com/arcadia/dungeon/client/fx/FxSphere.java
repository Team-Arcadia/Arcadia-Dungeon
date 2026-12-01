package com.arcadia.dungeon.client.fx;

/**
 * Sphère unité en quads (méridiens et parallèles), calculée une fois : vrai volume pour les orbes, cœurs et
 * projectiles, lisible sous tous les angles. {@link #RINGS} × {@link #SEGS} quads (96), quatre sommets par quad,
 * chaque sommet donné par sa normale (= sa position sur la sphère unité). Les pôles sont des quads dont deux sommets
 * coïncident. Partagée par {@link FxDraw#sphere} (monde) et par le rendu des têtes de sceptre (repère de l'objet).
 */
public final class FxSphere {

    public static final int RINGS = 8;
    public static final int SEGS = 12;
    public static final int QUADS = RINGS * SEGS;
    /** {@code QUADS * 4} sommets, trois composantes chacun. */
    public static final float[] N = new float[QUADS * 12];

    static {
        int o = 0;
        for (int r = 0; r < RINGS; r++) {
            double t0 = Math.PI * r / RINGS;
            double t1 = Math.PI * (r + 1) / RINGS;
            for (int s = 0; s < SEGS; s++) {
                double p0 = 2 * Math.PI * s / SEGS;
                double p1 = 2 * Math.PI * (s + 1) / SEGS;
                o = put(o, t0, p0);
                o = put(o, t1, p0);
                o = put(o, t1, p1);
                o = put(o, t0, p1);
            }
        }
    }

    private FxSphere() {}

    private static int put(int o, double theta, double phi) {
        N[o] = (float) (Math.sin(theta) * Math.cos(phi));
        N[o + 1] = (float) Math.cos(theta);
        N[o + 2] = (float) (Math.sin(theta) * Math.sin(phi));
        return o + 3;
    }

    /**
     * Mélange fresnel : 0 face à l'observateur, 1 au bord ({@code facing} = |n·vue| de 0 à 1). Bord lumineux, centre
     * transparent : le volume se lit même en additif.
     */
    public static float rim(float facing) {
        float e = 1 - Math.min(1, Math.abs(facing));
        return e * e;
    }
}
