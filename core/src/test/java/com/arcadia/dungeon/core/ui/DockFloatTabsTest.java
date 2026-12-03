package com.arcadia.dungeon.core.ui;

import com.arcadia.dungeon.core.ui.DockTree.Zone;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Onglets empilés sur un panneau flottant : ajout, onglet montré, départ de l'hôte, texte relu, fermeture. */
class DockFloatTabsTest {

    private static final Set<String> ALL = Set.of("a", "b", "c");
    private static final DockTree.Metrics M = new DockTree.Metrics(2, 14, 120, 80, 100, 100);

    private static DockLayout twoTabs() {
        DockLayout d = DockLayout.parse("H(0.300,S(a,b,c),C);;;1;perspective,front,side,top;0.500,0.500", ALL);
        assertNotNull(d);
        assertTrue(d.floatPanel("a", 50, 40, 200, 150));
        assertTrue(d.dock("b", "a", Zone.TAB));
        return d;
    }

    @Test
    void tabOnAFloatingPanelStacksInItsWindow() {
        DockLayout d = twoTabs();
        assertEquals(List.of("a", "b"), d.stackmates("b"));
        assertTrue(d.isFloating("b"));
        assertTrue(d.isShown("b"));
        assertFalse(d.isShown("a"));
        assertEquals(List.of("b"), d.floating());
        assertArrayEquals(d.floatRect("a"), d.floatRect("b"));
        DockTree.Frame f = d.compute(0, 0, 800, 600, M);
        assertNotNull(f.panels().get("b"));
        assertFalse(f.panels().containsKey("a"), "l'onglet caché n'a pas de place");
        assertFalse(d.dock("c", "a", Zone.LEFT), "pas de bord sur un flottant");
    }

    @Test
    void activateAndMoveActOnTheWholeWindow() {
        DockLayout d = twoTabs();
        assertTrue(d.activate("a"));
        assertTrue(d.isShown("a"));
        assertTrue(d.moveFloat("b", 70, 60, 220, 160));
        assertArrayEquals(new int[] {70, 60, 220, 160}, d.floatRect("a"));
    }

    @Test
    void hostLeavingKeepsTheWindowForItsMates() {
        DockLayout d = twoTabs();
        assertTrue(d.dock("a", DockTree.ROOT, Zone.LEFT));
        assertFalse(d.isFloating("a"));
        assertTrue(d.isFloating("b"));
        assertArrayEquals(new int[] {50, 40, 200, 150}, d.floatRect("b"));
        assertTrue(d.close("b"));
        assertTrue(d.floating().isEmpty());
        assertTrue(d.open("b"));
        assertTrue(d.isFloating("b"), "rouvert à sa place flottante");
    }

    @Test
    void closedTabReopensInItsWindow() {
        DockLayout d = twoTabs();
        assertTrue(d.close("b"));
        assertEquals(List.of("a"), d.stackmates("a"));
        assertTrue(d.open("b"));
        assertEquals(List.of("a", "b"), d.stackmates("a"));
    }

    @Test
    void textKeepsTabsAndActiveOne() {
        DockLayout d = twoTabs();
        d.activate("a");
        d.activate("b");
        String text = d.save();
        assertTrue(text.contains("a+b@1:50:40:200:150"), text);
        DockLayout back = DockLayout.parse(text, ALL);
        assertNotNull(back);
        assertEquals(List.of("a", "b"), back.stackmates("a"));
        assertTrue(back.isShown("b"));
        assertEquals(text, back.copy().save());
        DockLayout old = DockLayout.parse("H(0.300,S(c),C);a:1:2:300:200;;1;perspective,front,side,top;0.500,0.500",
                ALL);
        assertNotNull(old);
        assertEquals(List.of("a"), old.stackmates("a"));
    }

    @Test
    void foldedWindowKeepsItsHeight() {
        DockLayout d = twoTabs();
        d.fold("b", true);
        assertEquals(14, d.compute(0, 0, 800, 600, M).panels().get("b")[3]);
        d.fold("b", false);
        assertEquals(150, d.compute(0, 0, 800, 600, M).panels().get("b")[3]);
    }
}
