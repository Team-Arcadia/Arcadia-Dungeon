package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.image.RadialSymmetry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Outils de peinture sur les pixels ARGB du document : crayon, gomme, pot, pipette, trait, rectangle ; taille de
 * pinceau, opacité, miroir horizontal de la planche, palette et couleurs récentes. L'appelant ouvre l'étape
 * d'annulation ({@link AtelierDoc#pushPaint()}) au début du geste.
 */
public final class AtelierPaint {

    public static final int PENCIL = 0;
    public static final int ERASER = 1;
    public static final int FILL = 2;
    public static final int PIPETTE = 3;
    public static final int LINE = 4;
    public static final int RECT = 5;
    public static final String[] TOOLS = {"pencil", "eraser", "fill", "pipette", "line", "rect"};
    /** Palette de la DA : encre, cuivre, chaud, pierre, braise, patine, cristal. */
    public static final int[] PALETTE = {0xFF070A11, 0xFF2A3140, 0xFF5E6778, 0xFF9AA3B5, 0xFFF2E6D0, 0xFFC8874A,
            0xFFFFD08A, 0xFF8A4A2A, 0xFFD9452E, 0xFFFF9A3C, 0xFF3F8F7A, 0xFF6FD6C0, 0xFF3C6FD9, 0xFF9B6BFF, 0xFFFFFFFF,
            0xFF000000};

    public int tool = PENCIL;
    public int size = 1;
    public int color = 0xFFC8874A;
    public float opacity = 1f;
    public boolean mirror;
    /** Symétrie radiale : parts égales autour du centre de l'image (0 : aucune), voir {@link RadialSymmetry}. */
    public int radial;
    public final List<Integer> recents = new ArrayList<>();
    /** Couleur secondaire (échangée avec X dans l'éditeur d'image). */
    public int secondary = 0xFF070A11;
    /** Sélection de l'éditeur d'image qui borne le pinceau, ou {@code null}. */
    public com.arcadia.dungeon.core.image.Mask mask;
    /** Tailles de pinceau proposées, de 1 à {@value #MAX_SIZE} pixels. */
    public static final int[] SIZES = {1, 2, 3, 4, 5, 6, 8, 10, 12, 16, 20, 24, 32, 40, 48, 64};
    public static final int MAX_SIZE = 64;

    /** Taille suivante ({@code step} 1) ou précédente (-1) de la liste {@link #SIZES}. */
    public void stepSize(int step) {
        int at = 0;
        while (at < SIZES.length - 1 && SIZES[at] < size) {
            at++;
        }
        size = SIZES[Math.max(0, Math.min(SIZES.length - 1, SIZES[at] == size || step < 0 ? at + step : at))];
    }

    /** Échange couleurs principale et secondaire. */
    public void swap() {
        int c = color;
        color = secondary;
        secondary = c;
    }

    public void color(int argb) {
        color = argb | 0xFF000000;
        recents.remove((Integer) color);
        recents.add(0, color);
        while (recents.size() > 8) {
            recents.remove(recents.size() - 1);
        }
    }

    private int blend(int under) {
        if (tool == ERASER) {
            return opacity >= 1f ? 0 : (int) ((under >>> 24) * (1 - opacity)) << 24 | under & 0xFFFFFF;
        }
        if (opacity >= 1f || under >>> 24 == 0) {
            return color;
        }
        int r = (int) ((color >> 16 & 255) * opacity + (under >> 16 & 255) * (1 - opacity));
        int g = (int) ((color >> 8 & 255) * opacity + (under >> 8 & 255) * (1 - opacity));
        int b = (int) ((color & 255) * opacity + (under & 255) * (1 - opacity));
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    private void dot(AtelierDoc doc, int x, int y) {
        int w = doc.width();
        int h = doc.height();
        int[] px = doc.paintTarget();
        boolean lock = AtelierLayers.alphaLock(doc);
        for (int j = y - (size - 1) / 2; j <= y + size / 2; j++) {
            for (int i = x - (size - 1) / 2; i <= x + size / 2; i++) {
                if (i >= 0 && j >= 0 && i < w && j < h && (mask == null || mask.allows(i, j))) {
                    com.arcadia.dungeon.core.image.ImageOps.put(px, j * w + i, blend(px[j * w + i]), lock);
                }
            }
        }
        // Seul le carré du pinceau repart vers la carte graphique (recomposé depuis les calques s'il y en a).
        AtelierLayers.touch(doc, x - (size - 1) / 2, y - (size - 1) / 2, x + size / 2 + 1, y + size / 2 + 1);
    }

    /** Un coup de pinceau (et son reflet si le miroir est actif). */
    public void stamp(AtelierDoc doc, int x, int y) {
        mirrored(doc, x, y);
        if (radial > 1) {
            int[] copies = RadialSymmetry.copies(x, y, doc.width(), doc.height(), radial);
            for (int i = 0; i < copies.length; i += 2) {
                mirrored(doc, copies[i], copies[i + 1]);
            }
        }
    }

    private void mirrored(AtelierDoc doc, int x, int y) {
        dot(doc, x, y);
        if (mirror) {
            dot(doc, doc.width() - 1 - x, y);
        }
    }

    public void line(AtelierDoc doc, int x0, int y0, int x1, int y1) {
        int dx = Math.abs(x1 - x0);
        int dy = -Math.abs(y1 - y0);
        int sx = x0 < x1 ? 1 : -1;
        int sy = y0 < y1 ? 1 : -1;
        int err = dx + dy;
        for (int guard = 0; guard < 4096; guard++) {
            stamp(doc, x0, y0);
            if (x0 == x1 && y0 == y1) {
                break;
            }
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
    }

    public void rect(AtelierDoc doc, int x0, int y0, int x1, int y1) {
        line(doc, x0, y0, x1, y0);
        line(doc, x1, y0, x1, y1);
        line(doc, x1, y1, x0, y1);
        line(doc, x0, y1, x0, y0);
    }

    /** Pot de peinture : zone de même couleur, voisinage à quatre côtés. */
    public void fill(AtelierDoc doc, int x, int y) {
        int w = doc.width();
        int h = doc.height();
        if (x < 0 || y < 0 || x >= w || y >= h) {
            return;
        }
        int[] px = doc.paintTarget();
        int from = px[y * w + x];
        int to = blend(from);
        if (from == to || mask != null && !mask.allows(x, y)) {
            return;
        }
        if (mask != null && !mask.empty() || AtelierLayers.alphaLock(doc)) {
            com.arcadia.dungeon.core.image.ImageOps.fill(px, w, h, mask, x, y, to, 0, AtelierLayers.alphaLock(doc));
            AtelierLayers.whole(doc);
            return;
        }
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        queue.add(y * w + x);
        px[y * w + x] = to;
        while (!queue.isEmpty()) {
            int at = queue.poll();
            int cx = at % w;
            int cy = at / w;
            for (int k = 0; k < 4; k++) {
                int nx = cx + (k == 0 ? 1 : k == 1 ? -1 : 0);
                int ny = cy + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx >= 0 && ny >= 0 && nx < w && ny < h && px[ny * w + nx] == from) {
                    px[ny * w + nx] = to;
                    queue.add(ny * w + nx);
                }
            }
        }
        AtelierLayers.whole(doc);
    }

    public void pick(AtelierDoc doc, int x, int y) {
        if (x >= 0 && y >= 0 && x < doc.width() && y < doc.height() && doc.pixels()[y * doc.width() + x] >>> 24 != 0) {
            color(doc.pixels()[y * doc.width() + x]);
        }
    }
}
