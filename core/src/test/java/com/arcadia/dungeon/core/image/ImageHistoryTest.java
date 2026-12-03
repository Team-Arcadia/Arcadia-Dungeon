package com.arcadia.dungeon.core.image;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Annulation par zones de l'éditeur d'image : chaque étape ne garde que les zones changées, et annuler puis
 * rétablir rend exactement les états d'avant (calques, fusion, taille, sélection, déplacement), sans qu'un tableau
 * partagé ne soit écrit par erreur.
 */
class ImageHistoryTest {

    /** Document minimal, comme celui de l'Atelier : modèle (ici un texte), image composée, calques. */
    private static final class Doc {
        final ImageHistory<String> history;
        String model = "m0";
        int w, h;
        int[] pixels;
        Layers layers;

        Doc(int w, int h, long maxBytes) {
            this.w = w;
            this.h = h;
            this.pixels = new int[w * h];
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = 0xFF000000 | (i * 7919) & 0xFFFFFF;
            }
            this.history = new ImageHistory<>(128, maxBytes);
        }

        void push(String name) {
            history.push(model, pixels, layers, name);
        }

        /** Étape d'image : comme {@code AtelierDoc.pushPaint}, on peint sur une copie de l'image composée. */
        void step(String name) {
            push(name);
            pixels = pixels.clone();
        }

        Layers ensure() {
            if (layers == null) {
                layers = new Layers(w, h, pixels);
            }
            return layers;
        }

        int[] target() {
            return layers == null ? pixels : layers.editable(layers.active());
        }

        void recomposite() {
            if (layers != null) {
                layers.composite(pixels, 0, 0, w, h);
            }
        }

        boolean move(boolean back) {
            ImageHistory.State<String> s = history.step(back, model, pixels, layers);
            if (s == null) {
                return false;
            }
            model = s.model();
            pixels = s.pixels();
            layers = s.layers();
            return true;
        }

        /** Remplace l'image (changement de taille) : les calques sont aplatis, comme {@code AtelierDoc.replace}. */
        void replace(String next, int nw, int nh, int[] nextPixels) {
            push("taille");
            model = next;
            w = nw;
            h = nh;
            pixels = nextPixels;
            layers = null;
        }
    }

    /** Copie profonde de tout ce que l'annulation doit rendre. */
    private static List<Object> state(Doc d) {
        List<Object> out = new ArrayList<>();
        out.add(d.model);
        out.add(Arrays.toString(d.pixels));
        if (d.layers == null) {
            out.add("sans calques");
            return out;
        }
        out.add(d.layers.width + "x" + d.layers.height + " actif " + d.layers.active());
        for (Layer l : d.layers.all()) {
            out.add(l.name + "|" + l.visible + "|" + l.opacity + "|" + l.blend + "|" + l.alphaLock + "|"
                    + Arrays.toString(l.pixels()));
        }
        return out;
    }

    /** Annule tout en vérifiant chaque état gardé, puis rétablit tout en vérifiant de nouveau. */
    private static void roundTrip(Doc d, List<List<Object>> states) {
        for (int k = states.size() - 2; k >= 0; k--) {
            assertTrue(d.move(true), "annulation " + k);
            assertEquals(states.get(k), state(d), "après annulation vers l'état " + k);
        }
        assertFalse(d.move(true));
        for (int k = 1; k < states.size(); k++) {
            assertTrue(d.move(false), "rétablissement " + k);
            assertEquals(states.get(k), state(d), "après rétablissement vers l'état " + k);
        }
        assertFalse(d.move(false));
    }

    private static void dab(int[] px, int w, int cx, int cy, int r, int c) {
        int h = px.length / w;
        for (int y = Math.max(0, cy - r); y <= Math.min(h - 1, cy + r); y++) {
            for (int x = Math.max(0, cx - r); x <= Math.min(w - 1, cx + r); x++) {
                px[y * w + x] = c;
            }
        }
    }

    @Test
    void brushStrokesWithoutLayers() {
        Doc d = new Doc(30, 23, Long.MAX_VALUE);
        List<List<Object>> states = new ArrayList<>();
        states.add(state(d));
        for (int k = 0; k < 6; k++) {
            d.step("trait");
            dab(d.target(), d.w, 3 + k * 5, 2 + k * 3, 2, 0xFF00FF00 + k);
            states.add(state(d));
        }
        roundTrip(d, states);
        // Un trait au milieu de l'image ne garde que ses zones, pas l'image entière.
        assertTrue(d.history.bytes(d.pixels) < 6L * 4 * d.pixels.length);
    }

    @Test
    void layersAddPaintSettingsMoveMergeRemove() {
        Doc d = new Doc(30, 23, Long.MAX_VALUE);
        List<List<Object>> states = new ArrayList<>();
        states.add(state(d));
        d.step("calque");
        d.ensure().add("haut", null);
        d.recomposite();
        states.add(state(d));
        d.step("trait");
        dab(d.target(), d.w, 10, 10, 3, 0xFFFF0000);
        d.recomposite();
        states.add(state(d));
        d.step("réglages");
        d.layers.current().blend = Blend.MULTIPLY;
        d.layers.current().opacity = 0.5f;
        d.layers.current().alphaLock = true;
        d.recomposite();
        states.add(state(d));
        d.step("autre calque");
        d.layers.add("dessus", null);
        dab(d.target(), d.w, 20, 5, 2, 0xFF0000FF);
        d.recomposite();
        states.add(state(d));
        d.step("ordre");
        assertTrue(d.layers.move(2, 0));
        d.recomposite();
        states.add(state(d));
        d.step("fond touché");
        dab(d.layers.editable(1), d.w, 1, 1, 1, 0xFF123456);
        d.recomposite();
        states.add(state(d));
        d.step("fusion");
        assertTrue(d.layers.mergeDown(2));
        d.recomposite();
        states.add(state(d));
        d.step("suppression");
        assertTrue(d.layers.remove(0));
        d.recomposite();
        states.add(state(d));
        roundTrip(d, states);
        // Les calques intacts ne sont gardés qu'une fois, partagés : bien moins que 8 piles entières.
        assertTrue(d.history.bytes(d.pixels) < 8L * 3 * 4 * d.pixels.length);
    }

    @Test
    void resizeAndBack() {
        Doc d = new Doc(30, 23, Long.MAX_VALUE);
        List<List<Object>> states = new ArrayList<>();
        d.step("calque");
        d.ensure().add("haut", null);
        dab(d.target(), d.w, 5, 5, 2, 0xFFAA0000);
        d.recomposite();
        states.add(state(d));
        d.replace("m1", 60, 46, ImageOps.scale(d.pixels, 30, 23, 60, 46));
        states.add(state(d));
        d.step("trait agrandi");
        dab(d.target(), d.w, 50, 40, 3, 0xFF00AA00);
        states.add(state(d));
        d.replace("m2", 15, 12, ImageOps.scale(d.pixels, 60, 46, 15, 12));
        states.add(state(d));
        // L'état de départ est le premier gardé : la première étape (« calque ») reste annulable en plus.
        for (int k = states.size() - 2; k >= 0; k--) {
            assertTrue(d.move(true));
            assertEquals(states.get(k), state(d));
        }
        for (int k = 1; k < states.size(); k++) {
            assertTrue(d.move(false));
            assertEquals(states.get(k), state(d));
        }
    }

    @Test
    void selectionAndMove() {
        Doc d = new Doc(30, 23, Long.MAX_VALUE);
        Mask mask = new Mask(d.w, d.h).rect(4, 4, 12, 10, Mask.REPLACE).ellipse(18, 2, 27, 20, Mask.ADD);
        List<List<Object>> states = new ArrayList<>();
        states.add(state(d));
        d.step("teinte");
        ImageOps.hsl(d.target(), d.w, d.h, mask, 0.3f, 0.1f, -0.1f);
        states.add(state(d));
        d.step("calque");
        d.ensure().add("haut", d.pixels.clone());
        d.recomposite();
        states.add(state(d));
        d.step("remplir");
        ImageOps.fill(d.target(), d.w, d.h, mask, 6, 6, 0xFF336699, 255, false);
        d.recomposite();
        states.add(state(d));
        // Déplacement de la sélection de (+3, +2) : on vide la zone et on la recolle plus loin.
        d.step("déplacer");
        int[] px = d.target(), base = px.clone();
        for (int y = 0; y < d.h; y++) {
            for (int x = 0; x < d.w; x++) {
                if (mask.contains(x, y)) {
                    px[y * d.w + x] = 0;
                }
            }
        }
        for (int y = 0; y < d.h; y++) {
            for (int x = 0; x < d.w; x++) {
                int tx = x + 3, ty = y + 2;
                if (mask.contains(x, y) && tx < d.w && ty < d.h) {
                    px[ty * d.w + tx] = base[y * d.w + x];
                }
            }
        }
        d.recomposite();
        states.add(state(d));
        roundTrip(d, states);
    }

    @Test
    void sharedArraysAreNeverWrittenThrough() {
        Doc d = new Doc(30, 23, Long.MAX_VALUE);
        d.step("calque");
        d.ensure().add("haut", null);
        d.recomposite();
        List<Object> one = state(d);
        d.step("trait");
        dab(d.target(), d.w, 10, 10, 3, 0xFFFF0000);
        d.recomposite();
        List<Object> two = state(d);
        int[] heldPixels = d.pixels;
        Layers held = d.layers;
        assertTrue(d.move(true));
        assertEquals(one, state(d));
        assertNotSame(heldPixels, d.pixels);
        assertNotSame(held, d.layers);
        // Un geste resté sur l'ancienne pile écrit dedans : ni l'état repris ni le rétablissement ne bougent.
        dab(held.editable(0), d.w, 2, 2, 2, 0xFFFFFFFF);
        dab(held.editable(1), d.w, 2, 2, 2, 0xFFFFFFFF);
        assertEquals(one, state(d));
        assertTrue(d.move(false));
        assertEquals(two, state(d));
        // Une nouvelle étape après une annulation : peindre l'état repris ne touche pas l'étape gardée.
        assertTrue(d.move(true));
        d.step("autre trait");
        dab(d.target(), d.w, 25, 20, 2, 0xFF00FFFF);
        d.recomposite();
        assertTrue(d.move(true));
        assertEquals(one, state(d));
    }

    @Test
    void zonesKeepManyStepsUnderTheByteBound() {
        // 64 traits sur 512 × 512 avec calques : en copies entières, 128 Mio ; par zones, tout tient sous 8 Mio.
        Doc d = new Doc(512, 512, 8L * 1024 * 1024);
        d.step("calque");
        d.ensure().add("haut", null);
        for (int k = 0; k < 64; k++) {
            d.step("trait");
            dab(d.target(), d.w, 8 + k * 7, 8 + k * 7, 4, 0xFF000000 | k);
            d.layers.composite(d.pixels, 0, 0, d.w, d.h);
        }
        assertEquals(65, d.history.undoSize());
        assertTrue(d.history.bytes(d.pixels) <= 8L * 1024 * 1024);
    }

    @Test
    void modelOnlyStepsAndEmptyDrop() {
        Doc d = new Doc(30, 23, Long.MAX_VALUE);
        int[] before = d.pixels;
        d.push("bouger");
        d.model = "m1";
        d.model = "m0";
        assertTrue(d.history.dropUnchanged(d.model, d.pixels));
        assertEquals(0, d.history.undoSize());
        d.push("bouger");
        d.model = "m1";
        assertFalse(d.history.dropUnchanged(d.model, d.pixels));
        ImageHistory.State<String> s = d.history.step(true, d.model, d.pixels, d.layers);
        assertEquals("m0", s.model());
        assertFalse(s.image());
        assertEquals(List.of(), d.history.undoLabels());
        assertTrue(Arrays.equals(before, s.pixels()));
    }

    @Test
    void stepBoundAndLabels() {
        ImageHistory<String> h = new ImageHistory<>(3, Long.MAX_VALUE);
        int[] px = new int[4];
        for (int k = 0; k < 5; k++) {
            h.push("m" + k, px, null, "e" + k);
        }
        assertEquals(List.of("e4", "e3", "e2"), h.undoLabels());
    }
}
