package com.arcadia.dungeon.core.image;

/**
 * Symétrie radiale d'un coup de pinceau : les copies d'un point tourné autour du centre de l'image, en {@code n}
 * parts égales (motifs de cercles magiques). Calcul pur, sans allocation hors du tableau rendu.
 */
public final class RadialSymmetry {

    /** Nombres de parts proposés (0 : aucune symétrie radiale). */
    public static final int[] COUNTS = {0, 3, 4, 5, 6, 8, 12};

    private RadialSymmetry() {}

    /**
     * Copies du point {@code (x, y)} d'une image {@code w × h} tourné de {@code k × 360 / n} degrés pour {@code k}
     * de 1 à {@code n - 1} : {@code [x1, y1, x2, y2, …]}, arrondies au pixel ; vide si {@code n < 2}. Les copies
     * hors de l'image restent (le pinceau les ignore).
     */
    public static int[] copies(int x, int y, int w, int h, int n) {
        if (n < 2) {
            return new int[0];
        }
        double cx = (w - 1) / 2.0;
        double cy = (h - 1) / 2.0;
        double dx = x - cx;
        double dy = y - cy;
        int[] out = new int[(n - 1) * 2];
        for (int k = 1; k < n; k++) {
            double a = Math.PI * 2 * k / n;
            double cos = Math.cos(a);
            double sin = Math.sin(a);
            out[(k - 1) * 2] = (int) Math.round(cx + dx * cos - dy * sin);
            out[(k - 1) * 2 + 1] = (int) Math.round(cy + dx * sin + dy * cos);
        }
        return out;
    }

    /** Nombre de parts suivant dans {@link #COUNTS} (après le dernier : aucune). */
    public static int next(int n) {
        for (int i = 0; i < COUNTS.length; i++) {
            if (COUNTS[i] == n) {
                return COUNTS[(i + 1) % COUNTS.length];
            }
        }
        return COUNTS[1];
    }
}
