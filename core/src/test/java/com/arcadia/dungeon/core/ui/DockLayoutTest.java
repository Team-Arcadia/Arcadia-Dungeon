package com.arcadia.dungeon.core.ui;

import com.arcadia.dungeon.core.ui.DockTree.Frame;
import com.arcadia.dungeon.core.ui.DockTree.Metrics;
import com.arcadia.dungeon.core.ui.DockTree.Zone;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Arbre d'ancrage : insérer, retirer, onglets, flottants, scinder la vue, texte, tailles minimales. */
class DockLayoutTest {

    private static final Set<String> ALL = Set.of("textures", "uv", "element", "structure", "history");
    private static final Metrics M = new Metrics(2, 14, 80, 40, 120, 90);
    private static final String BASE = "H(140,V(52,S(textures),S(uv)),H(-150,C,V(138,S(element),S(structure))));;;1;"
            + "perspective,front,side,top;0.500,0.500";

    private static DockLayout base() {
        DockLayout d = DockLayout.parse(BASE, ALL);
        assertNotNull(d);
        return d;
    }

    @Test
    void readsAndWritesTheSameText() {
        assertEquals(BASE, base().save());
        assertEquals(BASE, base().copy().save());
    }

    @Test
    void placesColumnsInPixels() {
        Frame f = base().compute(0, 20, 1280, 680, M);
        assertArrayEquals(new int[] {0, 20, 140, 52}, f.panels().get("textures"));
        assertArrayEquals(new int[] {0, 74, 140, 626}, f.panels().get("uv"));
        assertArrayEquals(new int[] {1130, 20, 150, 138}, f.panels().get("element"));
        assertArrayEquals(new int[] {142, 20, 986, 680}, f.view());
        assertEquals(1, f.views().size());
    }

    @Test
    void movesAPanelFromLeftToRightThenStacksItAsTab() {
        DockLayout d = base();
        assertTrue(d.dock("textures", "element", Zone.TOP));
        Frame f = d.compute(0, 0, 1280, 700, M);
        assertTrue(f.panels().get("textures")[0] > 1000, "textures à droite");
        assertArrayEquals(new int[] {0, 0, 140, 700}, f.panels().get("uv"), "uv prend toute la colonne gauche");
        assertTrue(d.dock("textures", "structure", Zone.TAB));
        assertEquals(List.of("structure", "textures"), d.stackmates("textures"));
        assertTrue(d.isShown("textures"));
        assertFalse(d.isShown("structure"));
        assertTrue(d.activate("structure"));
        assertFalse(d.isShown("textures"));
        assertFalse(d.dock("textures", DockLayout.VIEW, Zone.TAB), "pas d'onglet sur la vue");
        assertFalse(d.dock("inconnu", "uv", Zone.LEFT));
    }

    @Test
    void removingTheLastPanelOfAColumnCollapsesIt() {
        DockLayout d = base();
        assertTrue(d.close("textures"));
        assertTrue(d.close("uv"));
        Frame f = d.compute(0, 0, 1000, 600, M);
        assertEquals(0, f.view()[0], "la vue prend la place de la colonne gauche");
        assertFalse(d.isOpen("uv"));
        assertTrue(d.open("uv"));
        assertTrue(d.isOpen("uv"));
        assertTrue(d.compute(0, 0, 1000, 600, M).panels().get("uv")[0] == 0, "rouvert à sa place, à gauche");
    }

    @Test
    void floatsStayOnScreenWithMinimumSize() {
        DockLayout d = base();
        assertTrue(d.floatPanel("history", 5000, -300, 10, 10));
        Frame f = d.compute(0, 20, 640, 340, M);
        int[] r = f.panels().get("history");
        assertTrue(r[0] >= 0 && r[0] + r[2] <= 640 && r[1] >= 20 && r[1] + r[3] <= 360, "dans l'écran");
        assertTrue(r[2] >= 80 && r[3] >= 40, "taille minimale");
        assertEquals(List.of("history"), f.floating());
        assertTrue(d.dock("history", DockLayout.ROOT, Zone.BOTTOM));
        assertFalse(d.isFloating("history"));
    }

    @Test
    void splitsTheViewInFour() {
        DockLayout d = base();
        assertTrue(d.grid("4"));
        assertTrue(d.viewMode(3, "image"));
        assertFalse(d.grid("5"));
        Frame f = d.compute(0, 0, 1280, 700, M);
        assertEquals(4, f.views().size());
        int[] v = f.view();
        int area = 0;
        for (int[] r : f.views()) {
            assertTrue(r[0] >= v[0] && r[1] >= v[1] && r[0] + r[2] <= v[0] + v[2] && r[1] + r[3] <= v[1] + v[3]);
            area += r[2] * r[3];
        }
        assertTrue(area > v[2] * v[3] * 0.95);
        DockLayout back = DockLayout.parse(d.save(), ALL);
        assertEquals("4", back.grid());
        assertEquals("image", back.viewMode(3));
        assertTrue(d.dragSplit("gx", v[0] + v[2] / 4) > 0);
        assertTrue(d.compute(0, 0, 1280, 700, M).views().get(0)[2] < v[2] / 2 - 50);
    }

    @Test
    void minimumSizesHoldWhenTheWindowShrinks() {
        DockLayout d = base();
        assertEquals(-1, d.dragSplit("", 5000), "rien de calculé encore");
        Frame f = d.compute(0, 0, 640, 300, M);
        assertTrue(f.view()[2] >= 120, "vue assez large : " + f.view()[2]);
        assertTrue(f.panels().get("textures")[2] >= 80);
        Frame tiny = d.compute(0, 0, 200, 100, M);
        for (int[] r : tiny.panels().values()) {
            assertTrue(r[2] >= 0 && r[3] >= 0 && r[0] + r[2] <= 200 && r[1] + r[3] <= 100, "rien hors cadre");
        }
    }

    @Test
    void draggingKeepsPixelOrRatioSizes() {
        DockLayout d = base();
        d.compute(0, 0, 1280, 700, M);
        assertEquals(180, d.dragSplit("", 180));
        assertTrue(d.save().startsWith("H(180,"));
        d.compute(0, 0, 1280, 700, M);
        d.dragSplit("b", 1280 - 200 - 1);
        assertTrue(d.save().contains("H(-"), d.save());
    }

    @Test
    void foldedStackKeepsOnlyItsHeader() {
        DockLayout d = base();
        assertTrue(d.fold("textures", true));
        Frame f = d.compute(0, 0, 1280, 700, M);
        assertEquals(14, f.panels().get("textures")[3]);
        assertTrue(DockLayout.parse(d.save(), ALL).isFolded("textures"));
    }

    @Test
    void rejectsBadText() {
        assertNull(DockLayout.parse(null, ALL));
        assertNotNull(DockLayout.parse("C;;;1;perspective;0.5,0.5", ALL), "la vue seule");
        assertNull(DockLayout.parse("H(0.5,C,C);;;1;a;0.5,0.5", ALL), "deux vues");
        assertNull(DockLayout.parse("S(uv);;;1;a;0.5,0.5", ALL), "sans vue");
        assertNull(DockLayout.parse("H(0.5,C,S(uv);;;1;a;0.5,0.5", ALL), "parenthèse manquante");
        assertNull(DockLayout.parse("x".repeat(DockLayout.MAX_TEXT + 1), ALL));
        StringBuilder deep = new StringBuilder();
        for (int i = 0; i < 40; i++) {
            deep.append("H(0.5,S(uv),");
        }
        assertNull(DockLayout.parse(deep + "C" + ")".repeat(40) + ";;;1;a;0.5,0.5", ALL));
        DockLayout d = DockLayout.parse("H(0.3,S(evil,uv,uv),C);evil:1:1:1:1;evil;1;a;0.5,0.5", ALL);
        assertNotNull(d);
        assertEquals(List.of("uv"), d.open(), "inconnus et doublons ignorés");
    }
}
