package com.arcadia.dungeon.core.image;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Bornes de l'éditeur d'image : formes hors de l'image, lasso long, bruit négatif, opacité invalide, calque retiré. */
class ImageBoundsTest {

    private static final Duration SOON = Duration.ofSeconds(2);

    @Test
    void rectangleEtEllipseRognesAImage() {
        Mask rect = new Mask(8, 8);
        assertTimeoutPreemptively(SOON, () -> rect.rect(-100_000, -100_000, Integer.MAX_VALUE, Integer.MAX_VALUE,
                Mask.REPLACE));
        assertEquals(64, rect.count());
        Mask ellipse = new Mask(8, 8);
        assertTimeoutPreemptively(SOON, () -> ellipse.ellipse(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE,
                Integer.MAX_VALUE, Mask.REPLACE));
        assertEquals(64, ellipse.count());
        // Une ellipse qui déborde un peu garde la même forme que le calcul pixel par pixel.
        Mask partial = new Mask(8, 8).ellipse(-3, -2, 10, 9, Mask.REPLACE);
        double cx = (-3 + 10 + 1) / 2.0, cy = (-2 + 9 + 1) / 2.0, rx = 14 / 2.0, ry = 12 / 2.0;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                double dx = (x + 0.5 - cx) / rx, dy = (y + 0.5 - cy) / ry;
                assertEquals(dx * dx + dy * dy <= 1.0001, partial.contains(x, y), x + "," + y);
            }
        }
    }

    /** Ancien calcul du lasso (chaque pixel contre chaque arête), gardé ici comme référence. */
    private static boolean inside(int[] xs, int[] ys, int n, int x, int y) {
        double px = x + 0.5, py = y + 0.5;
        boolean inside = false;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            if ((ys[i] > py) != (ys[j] > py) && px < (double) (xs[j] - xs[i]) * (py - ys[i]) / (ys[j] - ys[i]) + xs[i]) {
                inside = !inside;
            }
        }
        return inside;
    }

    @Test
    void lassoParLignesIdentiqueAuCalculPixelParPixel() {
        Random random = new Random(7);
        for (int round = 0; round < 200; round++) {
            int n = 3 + random.nextInt(12);
            int[] xs = new int[n], ys = new int[n];
            for (int i = 0; i < n; i++) {
                xs[i] = random.nextInt(40) - 8;
                ys[i] = random.nextInt(40) - 8;
            }
            Mask m = new Mask(24, 20).polygon(xs, ys, Mask.REPLACE);
            for (int y = 0; y < 20; y++) {
                for (int x = 0; x < 24; x++) {
                    assertEquals(inside(xs, ys, n, x, y), m.contains(x, y), "tour " + round + " pixel " + x + "," + y);
                }
            }
        }
    }

    @Test
    void lassoTresLongBorne() {
        int n = 200_000;
        int[] xs = new int[n], ys = new int[n];
        Random random = new Random(3);
        for (int i = 0; i < n; i++) {
            xs[i] = random.nextInt(512);
            ys[i] = random.nextInt(512);
        }
        Mask m = new Mask(512, 512);
        assertTimeoutPreemptively(SOON, () -> m.polygon(xs, ys, Mask.REPLACE));
        // Seuls les premiers points comptent : même résultat que le lasso coupé à la borne.
        int[] cx = java.util.Arrays.copyOf(xs, Mask.MAX_POLYGON_POINTS), cy = java.util.Arrays.copyOf(ys,
                Mask.MAX_POLYGON_POINTS);
        assertEquals(new Mask(512, 512).polygon(cx, cy, Mask.REPLACE).count(), m.count());
    }

    @Test
    void masqueCompteSesChangements() {
        Mask m = new Mask(4, 4);
        int v = m.version();
        m.rect(0, 0, 1, 1, Mask.ADD);
        assertTrue(m.version() != v);
        v = m.version();
        m.rect(0, 0, 1, 1, Mask.ADD);
        assertEquals(v, m.version(), "rien n'a changé");
    }

    @Test
    void bruitNegatifSansErreur() {
        int[] px = {0xFF808080, 0xFF202020};
        assertEquals(0, assertDoesNotThrow(() -> ImageOps.noise(px, 2, 1, null, -5, 1L)));
        assertEquals(0xFF808080, px[0]);
        assertDoesNotThrow(() -> ImageOps.noise(px, 2, 1, null, Integer.MAX_VALUE, 1L));
    }

    @Test
    void echelleBornee() {
        int[] px = {1, 2, 3, 4};
        assertThrows(IllegalArgumentException.class, () -> ImageOps.scale(px, 2, 2, 65536, 65536));
        assertThrows(IllegalArgumentException.class, () -> ImageOps.scale(px, 2, 2, 0, 4));
        Region r = new Region(0, 0, 2, 2, px);
        assertSame(r, r.resize(65536, 65536), "morceau laissé tel quel au-delà de la borne");
        assertEquals(16, r.resize(4, 4).pixels().length);
    }

    @Test
    void opaciteInvalide() {
        // Au-dessus de 1 : bornée, l'alpha ne déborde pas sur les autres canaux.
        assertEquals(0xFF112233, Blend.NORMAL.apply(0, 0xFF112233, 2f));
        assertEquals(0xFF112233, Blend.NORMAL.apply(0xFF000000, 0xFF112233, 7f));
        assertEquals(0xFF445566, Blend.NORMAL.apply(0xFF445566, 0xFF112233, Float.NaN));
        assertEquals(0xFF445566, Blend.NORMAL.apply(0xFF445566, 0xFF112233, -1f));
        Layers layers = new Layers(2, 2, new int[4]);
        layers.current().opacity = Float.NaN;
        Layers back = Layers.load(layers.save(), 2, 2);
        assertEquals(1f, back.current().opacity);
        layers.current().opacity = 9f;
        assertEquals(1f, Layers.load(layers.save(), 2, 2).current().opacity);
    }

    @Test
    void retirerUnCalqueSousLActifGardeLActif() {
        Layers layers = new Layers(2, 2, new int[4]);
        layers.add("a", null);
        layers.add("b", null);
        assertEquals("b", layers.current().name);
        assertTrue(layers.remove(0));
        assertEquals("b", layers.current().name);
        assertEquals(1, layers.active());
        // Retirer l'actif : le voisin du dessous (ou le nouveau fond) devient l'actif.
        assertTrue(layers.remove(1));
        assertEquals("a", layers.current().name);
    }

    @Test
    void rectanglesPosesCommeLeCalculPixelParPixel() {
        Random random = new Random(11);
        for (int round = 0; round < 100; round++) {
            int w = 20, h = 14;
            java.util.List<int[]> boxes = new java.util.ArrayList<>();
            int[] naive = new int[w * h];
            Mask mask = round % 3 == 0 ? new Mask(w, h).rect(2, 2, 15, 9, Mask.REPLACE) : null;
            for (int k = random.nextInt(6); k >= 0; k--) {
                int x0 = random.nextInt(30) - 5, y0 = random.nextInt(24) - 5;
                int[] b = {x0, y0, x0 + random.nextInt(12) - 1, y0 + random.nextInt(12) - 1};
                boxes.add(b);
                for (int y = Math.max(0, b[1]); y < Math.min(h, b[3]); y++) {
                    for (int x = Math.max(0, b[0]); x < Math.min(w, b[2]); x++) {
                        if (mask == null || mask.allows(x, y)) {
                            naive[y * w + x] = 0xFF010203;
                        }
                    }
                }
            }
            int[] px = new int[w * h];
            int[] box = ImageOps.boxes(px, w, h, mask, boxes, 0xFF010203, false);
            org.junit.jupiter.api.Assertions.assertArrayEquals(naive, px, "tour " + round);
            for (int i = 0; i < px.length; i++) {
                if (px[i] != 0) {
                    assertTrue(box != null && i % w >= box[0] && i % w < box[2] && i / w >= box[1] && i / w < box[3]);
                }
            }
        }
    }

    @Test
    void pinceauLargeSurBeaucoupDePointsBorne() {
        // 262 144 points au pinceau de 64 : un milliard de poses au calcul naïf, une passe sur l'image ici.
        int w = 512, h = 512;
        java.util.List<int[]> boxes = new java.util.ArrayList<>();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                boxes.add(new int[] {x - 31, y - 31, x + 33, y + 33});
            }
        }
        int[] px = new int[w * h];
        assertTimeoutPreemptively(SOON, () -> ImageOps.boxes(px, w, h, null, boxes, 0xFFFFFFFF, false));
        for (int p : px) {
            assertEquals(0xFFFFFFFF, p);
        }
        assertEquals(null, ImageOps.boxes(px, w, h, null, java.util.List.of(new int[] {600, 600, 700, 700}), 0, false));
    }

    @Test
    void fondDeMauvaiseTailleRefuse() {
        assertThrows(IllegalArgumentException.class, () -> new Layers(4, 4, new int[15]));
    }
}
