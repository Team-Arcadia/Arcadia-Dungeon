package com.arcadia.dungeon.core.image;

/**
 * Morceau d'image détaché d'une sélection (presse-papiers, déplacement) : position d'origine, taille et pixels ARGB
 * (transparents hors de la sélection). Retourner, tourner d'un quart, redimensionner, puis recoller où l'on veut.
 */
public record Region(int x, int y, int w, int h, int[] pixels) {

    /** Copie les pixels sélectionnés (ou toute l'image si la sélection est vide). */
    public static Region copy(int[] px, int width, int height, Mask mask) {
        int[] b = mask == null ? new int[] {0, 0, width, height} : mask.bounds();
        int w = Math.max(0, b[2] - b[0]), h = Math.max(0, b[3] - b[1]);
        int[] out = new int[w * h];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (mask == null || mask.allows(b[0] + x, b[1] + y)) {
                    out[y * w + x] = px[(b[1] + y) * width + b[0] + x];
                }
            }
        }
        return new Region(b[0], b[1], w, h, out);
    }

    /** Efface (rend transparents) les pixels sélectionnés. */
    public static void clear(int[] px, int width, int height, Mask mask) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (mask == null || mask.allows(x, y)) {
                    px[y * width + x] = 0;
                }
            }
        }
    }

    public Region at(int nx, int ny) {
        return new Region(nx, ny, w, h, pixels);
    }

    public Region flip(boolean horizontal) {
        int[] out = new int[pixels.length];
        for (int yy = 0; yy < h; yy++) {
            for (int xx = 0; xx < w; xx++) {
                out[yy * w + xx] = horizontal ? pixels[yy * w + (w - 1 - xx)] : pixels[(h - 1 - yy) * w + xx];
            }
        }
        return new Region(x, y, w, h, out);
    }

    /** Quart de tour dans le sens des aiguilles d'une montre (autour du coin haut-gauche d'origine). */
    public Region rotate() {
        int[] out = new int[pixels.length];
        for (int yy = 0; yy < h; yy++) {
            for (int xx = 0; xx < w; xx++) {
                out[xx * h + (h - 1 - yy)] = pixels[yy * w + xx];
            }
        }
        return new Region(x, y, h, w, out);
    }

    /** Morceau redimensionné ; inchangé si la taille demandée est nulle ou hors bornes ({@link ImageOps#scalable}). */
    public Region resize(int nw, int nh) {
        if (!ImageOps.scalable(nw, nh) || w == 0 || h == 0) {
            return this;
        }
        return new Region(x, y, nw, nh, ImageOps.scale(pixels, w, h, nw, nh));
    }

    /** Colle sur l'image (pixels transparents du morceau laissés tels quels) ; rend le nombre de pixels posés. */
    public int paste(int[] px, int width, int height, boolean alphaLock) {
        int changed = 0;
        for (int yy = 0; yy < h; yy++) {
            for (int xx = 0; xx < w; xx++) {
                int tx = x + xx, ty = y + yy, c = pixels[yy * w + xx];
                if (c >>> 24 != 0 && tx >= 0 && ty >= 0 && tx < width && ty < height
                        && ImageOps.put(px, ty * width + tx, c, alphaLock)) {
                    changed++;
                }
            }
        }
        return changed;
    }
}
