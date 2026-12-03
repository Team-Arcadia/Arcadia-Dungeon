package com.arcadia.dungeon.core.image;

import java.util.ArrayDeque;

/**
 * Sélection de l'éditeur d'image : un masque d'un octet par pixel (0 hors sélection, 255 dedans). Formes : rectangle,
 * ellipse, lasso (polygone), baguette magique (tolérance, contiguë ou non), rectangles (île d'UV) ; combinaison
 * remplacer, ajouter, retirer ; inversion. Une sélection vide veut dire « toute l'image » pour les outils.
 */
public final class Mask {

    public static final int REPLACE = 0, ADD = 1, SUBTRACT = 2;
    /** Nombre de points d'un lasso pris en compte ; les suivants sont ignorés. */
    public static final int MAX_POLYGON_POINTS = 4096;

    public final int width, height;
    private final boolean[] in;
    private int count;
    private int version;

    public Mask(int width, int height) {
        this.width = width;
        this.height = height;
        this.in = new boolean[width * height];
    }

    public boolean empty() {
        return count == 0;
    }

    public int count() {
        return count;
    }

    /** Change à chaque modification de la sélection (un contour gardé en cache n'est refait qu'à ce moment). */
    public int version() {
        return version;
    }

    /** Vrai si le pixel est sélectionné, ou si rien ne l'est (les outils agissent alors partout). */
    public boolean allows(int x, int y) {
        return count == 0 || x >= 0 && y >= 0 && x < width && y < height && in[y * width + x];
    }

    public boolean contains(int x, int y) {
        return x >= 0 && y >= 0 && x < width && y < height && in[y * width + x];
    }

    public void clear() {
        if (count != 0) {
            java.util.Arrays.fill(in, false);
            count = 0;
            version++;
        }
    }

    private void set(int i, boolean value) {
        if (in[i] != value) {
            in[i] = value;
            count += value ? 1 : -1;
            version++;
        }
    }

    private void begin(int mode) {
        if (mode == REPLACE) {
            clear();
        }
    }

    private void mark(int x, int y, int mode) {
        if (x >= 0 && y >= 0 && x < width && y < height) {
            set(y * width + x, mode != SUBTRACT);
        }
    }

    /** Rectangle (bornes comprises) ; seule sa partie dans l'image est parcourue. */
    public Mask rect(int x0, int y0, int x1, int y1, int mode) {
        begin(mode);
        int xa = Math.max(0, Math.min(x0, x1)), xb = Math.min(width - 1, Math.max(x0, x1));
        int ya = Math.max(0, Math.min(y0, y1)), yb = Math.min(height - 1, Math.max(y0, y1));
        for (int y = ya; y <= yb; y++) {
            for (int x = xa; x <= xb; x++) {
                mark(x, y, mode);
            }
        }
        return this;
    }

    /** Ellipse inscrite dans le rectangle donné (bornes comprises). */
    public Mask ellipse(int x0, int y0, int x1, int y1, int mode) {
        begin(mode);
        // Calcul en double (pas de débordement d'entier), parcours borné à l'image.
        double cx = ((double) x0 + x1 + 1) / 2.0, cy = ((double) y0 + y1 + 1) / 2.0;
        double rx = (Math.abs((double) x1 - x0) + 1) / 2.0, ry = (Math.abs((double) y1 - y0) + 1) / 2.0;
        int xa = Math.max(0, Math.min(x0, x1)), xb = Math.min(width - 1, Math.max(x0, x1));
        int ya = Math.max(0, Math.min(y0, y1)), yb = Math.min(height - 1, Math.max(y0, y1));
        for (int y = ya; y <= yb; y++) {
            for (int x = xa; x <= xb; x++) {
                double dx = (x + 0.5 - cx) / rx, dy = (y + 0.5 - cy) / ry;
                if (dx * dx + dy * dy <= 1.0001) {
                    mark(x, y, mode);
                }
            }
        }
        return this;
    }

    /**
     * Lasso : polygone fermé {@code xs, ys} (en pixels), règle pair-impair au centre des pixels. Rempli ligne par
     * ligne (croisements des arêtes triés), sur au plus {@value #MAX_POLYGON_POINTS} points : le coût est en
     * hauteur × points, pas en surface × points.
     */
    public Mask polygon(int[] xs, int[] ys, int mode) {
        begin(mode);
        int n = Math.min(MAX_POLYGON_POINTS, Math.min(xs.length, ys.length));
        if (n < 3) {
            return this;
        }
        double[] cross = new double[n];
        for (int y = 0; y < height; y++) {
            double py = y + 0.5;
            int m = 0;
            for (int i = 0, j = n - 1; i < n; j = i++) {
                if ((ys[i] > py) != (ys[j] > py)) {
                    cross[m++] = (double) (xs[j] - xs[i]) * (py - ys[i]) / (ys[j] - ys[i]) + xs[i];
                }
            }
            java.util.Arrays.sort(cross, 0, m);
            // Dedans entre un croisement pair et l'impair suivant : centre du pixel dans [c0, c1[.
            for (int k = 0; k + 1 < m; k += 2) {
                int xa = (int) Math.max(0, Math.ceil(cross[k] - 0.5));
                int xb = (int) Math.min(width, Math.ceil(cross[k + 1] - 0.5));
                for (int x = xa; x < xb; x++) {
                    mark(x, y, mode);
                }
            }
        }
        return this;
    }

    /** Écart entre deux couleurs ARGB : le plus grand écart de canal (0 à 255). */
    public static int distance(int a, int b) {
        int d = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            d = Math.max(d, Math.abs((a >> shift & 255) - (b >> shift & 255)));
        }
        return d;
    }

    /** Baguette magique : pixels proches de la couleur du point ({@code tolerance} 0 à 255), contigus ou partout. */
    public Mask wand(int[] pixels, int x, int y, int tolerance, boolean contiguous, int mode) {
        begin(mode);
        if (x < 0 || y < 0 || x >= width || y >= height) {
            return this;
        }
        int ref = pixels[y * width + x];
        if (!contiguous) {
            for (int i = 0; i < pixels.length; i++) {
                if (distance(pixels[i], ref) <= tolerance) {
                    set(i, mode != SUBTRACT);
                }
            }
            return this;
        }
        boolean[] seen = new boolean[width * height];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(y * width + x);
        seen[y * width + x] = true;
        while (!queue.isEmpty()) {
            int at = queue.poll();
            set(at, mode != SUBTRACT);
            int cx = at % width, cy = at / width;
            for (int k = 0; k < 4; k++) {
                int nx = cx + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = cy + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx >= 0 && ny >= 0 && nx < width && ny < height && !seen[ny * width + nx]
                        && distance(pixels[ny * width + nx], ref) <= tolerance) {
                    seen[ny * width + nx] = true;
                    queue.add(ny * width + nx);
                }
            }
        }
        return this;
    }

    /** Inverse la sélection. */
    public Mask invert() {
        for (int i = 0; i < in.length; i++) {
            set(i, !in[i]);
        }
        return this;
    }

    /** Boîte englobante {@code x0, y0, x1, y1} (bornes hautes exclues), ou toute l'image si la sélection est vide. */
    public int[] bounds() {
        if (count == 0) {
            return new int[] {0, 0, width, height};
        }
        int x0 = width, y0 = height, x1 = 0, y1 = 0;
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (in[y * width + x]) {
                    x0 = Math.min(x0, x);
                    y0 = Math.min(y0, y);
                    x1 = Math.max(x1, x + 1);
                    y1 = Math.max(y1, y + 1);
                }
            }
        }
        return new int[] {x0, y0, x1, y1};
    }

    public Mask copy() {
        Mask m = new Mask(width, height);
        System.arraycopy(in, 0, m.in, 0, in.length);
        m.count = count;
        return m;
    }
}
