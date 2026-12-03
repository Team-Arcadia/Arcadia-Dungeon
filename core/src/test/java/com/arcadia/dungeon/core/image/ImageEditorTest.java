package com.arcadia.dungeon.core.image;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Éditeur d'image : calques, fusion, sélections, transformations, réglages, palette. */
class ImageEditorTest {

    private static int[] plain(int n, int c) {
        int[] out = new int[n];
        java.util.Arrays.fill(out, c);
        return out;
    }

    @Test
    void blendModes() {
        int grey = 0xFF808080, red = 0xFFFF0000;
        assertEquals(red, Blend.NORMAL.apply(grey, red, 1f));
        assertEquals(0xFF800000, Blend.MULTIPLY.apply(grey, red, 1f));
        assertEquals(0xFFFF8080, Blend.SCREEN.apply(grey, red, 1f));
        assertEquals(0xFFFF8080, Blend.ADD.apply(grey, red, 1f));
        assertEquals(grey, Blend.NORMAL.apply(grey, red, 0f));
        assertEquals(0xFFC04040, Blend.NORMAL.apply(grey, red, 0.5f));
        // Rien dessous : la couleur du calque passe, alpha multiplié par l'opacité.
        assertEquals(0x80FF0000, Blend.MULTIPLY.apply(0, red, 0.5f) & 0xFFFFFFFF | 0);
        assertEquals(Blend.SCREEN, Blend.of("screen"));
        assertEquals(Blend.NORMAL, Blend.of("??"));
    }

    @Test
    void layersCompositeMergeReorderAndUndo() {
        Layers layers = new Layers(2, 1, new int[] {0xFF808080, 0xFF808080});
        assertTrue(layers.add("haut", new int[] {0xFFFF0000, 0}));
        layers.current().blend = Blend.MULTIPLY;
        assertArrayEquals(new int[] {0xFF800000, 0xFF808080}, layers.flatten());
        layers.current().visible = false;
        assertArrayEquals(new int[] {0xFF808080, 0xFF808080}, layers.flatten());
        layers.current().visible = true;
        // L'étape d'annulation ne copie rien ; la retouche copie le calque.
        Layers before = layers.snapshot();
        layers.editable(1)[1] = 0xFF00FF00;
        assertEquals(0, before.get(1).pixels()[1]);
        assertTrue(layers.move(1, 0));
        assertEquals("haut", layers.get(0).name);
        assertTrue(layers.move(0, 1));
        assertTrue(layers.mergeDown(1));
        assertEquals(1, layers.size());
        assertEquals(0xFF800000, layers.get(0).pixels()[0]);
        assertFalse(layers.remove(0));
        for (int i = 1; i < Layers.MAX_LAYERS; i++) {
            assertTrue(layers.add("l" + i, null));
        }
        assertFalse(layers.add("trop", null));
    }

    @Test
    void layersSaveAndLoad() {
        Layers layers = new Layers(4, 4, plain(16, 0xFF112233));
        layers.add("calque", plain(16, 0x80FF00FF));
        layers.current().opacity = 0.5f;
        layers.current().blend = Blend.ADD;
        byte[] saved = layers.save();
        assertNotNull(saved);
        Layers back = Layers.load(saved, 4, 4);
        assertNotNull(back);
        assertEquals(2, back.size());
        assertEquals(Blend.ADD, back.get(1).blend);
        assertEquals(0.5f, back.get(1).opacity);
        assertArrayEquals(layers.flatten(), back.flatten());
        assertNull(Layers.load(saved, 8, 8));
        assertNull(Layers.load(new byte[] {1, 2, 3}, 4, 4));
    }

    @Test
    void selections() {
        Mask m = new Mask(8, 8).rect(1, 1, 3, 2, Mask.REPLACE);
        assertEquals(6, m.count());
        assertArrayEquals(new int[] {1, 1, 4, 3}, m.bounds());
        m.rect(2, 1, 2, 2, Mask.SUBTRACT);
        assertEquals(4, m.count());
        m.invert();
        assertEquals(60, m.count());
        Mask e = new Mask(8, 8).ellipse(0, 0, 7, 7, Mask.REPLACE);
        assertTrue(e.contains(4, 4));
        assertFalse(e.contains(0, 0));
        Mask lasso = new Mask(8, 8).polygon(new int[] {0, 8, 0}, new int[] {0, 0, 8}, Mask.REPLACE);
        assertTrue(lasso.contains(1, 1));
        assertFalse(lasso.contains(7, 7));
        int[] px = plain(64, 0xFF000000);
        px[0] = px[1] = 0xFF101010;
        px[63] = 0xFF0A0A0A;
        assertEquals(2, new Mask(8, 8).wand(px, 0, 0, 0, true, Mask.REPLACE).count());
        assertEquals(64, new Mask(8, 8).wand(px, 0, 0, 16, true, Mask.REPLACE).count());
        assertEquals(3, new Mask(8, 8).wand(px, 0, 0, 6, false, Mask.REPLACE).count());
        assertTrue(new Mask(4, 4).allows(2, 2));
    }

    @Test
    void regionTransforms() {
        int[] px = new int[16];
        px[0] = 0xFF000001;
        px[1] = 0xFF000002;
        Mask m = new Mask(4, 4).rect(0, 0, 1, 0, Mask.REPLACE);
        Region r = Region.copy(px, 4, 4, m);
        assertEquals(2, r.w());
        assertArrayEquals(new int[] {0xFF000002, 0xFF000001}, r.flip(true).pixels());
        Region turned = r.rotate();
        assertEquals(1, turned.w());
        assertEquals(2, turned.h());
        Region.clear(px, 4, 4, m);
        assertEquals(0, px[0]);
        assertEquals(2, turned.at(3, 2).paste(px, 4, 4, false));
        assertEquals(0xFF000001, px[2 * 4 + 3]);
        assertEquals(0xFF000002, px[3 * 4 + 3]);
        assertEquals(8, r.resize(4, 2).pixels().length);
    }

    @Test
    void adjustments() {
        int[] px = {0xFFFF0000, 0xFF00FF00, 0};
        assertEquals(2, ImageOps.hsl(px, 3, 1, null, 120, 0, 0));
        assertEquals(0xFF00FF00, px[0]);
        assertEquals(0xFF0000FF, px[1]);
        assertEquals(0, px[2]);
        int[] grey = {0xFF606060};
        ImageOps.contrast(grey, 1, 1, null, 1f);
        assertEquals(0xFF000000, grey[0]);
        int[] rep = {0xFF102030, 0xFF112131, 0xFFFFFFFF};
        assertEquals(2, ImageOps.replace(rep, 3, 1, null, 0xFF102030, 0xFF00FF00, 2));
        assertEquals(0xFF00FF00, rep[1]);
        int[] shape = new int[9];
        shape[4] = 0xFFFFFFFF;
        assertEquals(4, ImageOps.outline(shape, 3, 3, null, 0xFF000000));
        int[] d = plain(16, 0xFF7F7F7F);
        ImageOps.dither(d, 4, 4, null, new int[] {0xFF000000, 0xFFFFFFFF}, 1f);
        assertTrue(java.util.Arrays.stream(d).anyMatch(c -> c == 0xFFFFFFFF));
        assertTrue(java.util.Arrays.stream(d).anyMatch(c -> c == 0xFF000000));
        int[] n1 = plain(16, 0xFF808080), n2 = plain(16, 0xFF808080);
        ImageOps.noise(n1, 4, 4, null, 20, 7);
        ImageOps.noise(n2, 4, 4, null, 20, 7);
        assertArrayEquals(n1, n2);
        int[] g = new int[3];
        ImageOps.gradient(g, 3, 1, null, 0, 0, 2, 0, 0xFF000000, 0xFFFFFFFF, false);
        assertEquals(0xFF808080, g[1]);
        // Verrou d'alpha : un pixel transparent ne se remplit pas.
        int[] lock = {0, 0xFF000000};
        ImageOps.fill(lock, 2, 1, null, 1, 0, 0xFFFF0000, 0, true);
        assertEquals(0, lock[0]);
        assertEquals(0xFFFF0000, lock[1]);
        int[] pal = ImageOps.palette(new int[] {0xFF000001, 0xFF000002, 0xFF000002}, 4);
        assertArrayEquals(new int[] {0xFF000002, 0xFF000001}, pal);
        assertArrayEquals(pal, ImageOps.parsePalette(ImageOps.paletteText(pal)));
        int[] checker = ImageOps.checker(4, 4, 2);
        assertEquals(checker[0], checker[1]);
        assertTrue(checker[0] != checker[2]);
        int[] e = new int[25];
        assertTrue(ImageOps.ellipse(e, 5, 5, null, 0, 0, 4, 4, 0xFFFFFFFF, false, false) > 0);
        assertEquals(0, e[12]);
    }
}
