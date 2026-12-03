package com.arcadia.dungeon.core.ui;

import com.arcadia.dungeon.core.ui.DockTree.Zone;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Passe 4 : onglet actif gardé quand un voisin part, parts de grille illisibles, copie d'un arbre très profond. */
class DockLayoutE4Test {

    private static final Set<String> ALL = Set.of("a", "b", "c", "d");

    @Test
    void closingATabBeforeTheActiveOneKeepsTheActiveOne() {
        DockLayout d = DockLayout.parse("H(140,S(a,b,c,d@2),C);;;1;perspective,front,side,top;0.500,0.500", ALL);
        assertNotNull(d);
        assertTrue(d.isShown("c"));
        assertTrue(d.close("a"));
        assertTrue(d.isShown("c"), "l'onglet actif reste c quand a part");
        assertFalse(d.isShown("d"));
    }

    @Test
    void closingTheActiveTabShowsItsNeighbour() {
        DockLayout d = DockLayout.parse("H(140,S(a,b,c@1),C);;;1;perspective,front,side,top;0.500,0.500", ALL);
        assertNotNull(d);
        assertTrue(d.close("b"));
        assertTrue(d.isShown("c"));
        DockLayout last = DockLayout.parse("H(140,S(a,b,c@2),C);;;1;perspective,front,side,top;0.500,0.500", ALL);
        assertNotNull(last);
        assertTrue(last.close("c"));
        assertTrue(last.isShown("b"));
    }

    @Test
    void unreadableGridSharesFallBackToHalf() {
        DockLayout d = DockLayout.parse("H(140,S(a),C);;;4;perspective,front,side,top;NaN,NaN", ALL);
        assertNotNull(d);
        String text = d.save();
        assertFalse(text.contains("NaN"), text);
        assertTrue(text.endsWith(";0.500,0.500"), text);
    }

    @Test
    void copiesATreeDeeperThanTheTextAllows() {
        Set<String> many = new LinkedHashSet<>();
        for (int i = 0; i < 24; i++) {
            many.add("p" + i);
        }
        DockLayout d = new DockLayout(many);
        String previous = DockLayout.ROOT;
        int i = 0;
        for (String p : many) {
            assertTrue(d.dock(p, previous, i++ % 2 == 0 ? Zone.RIGHT : Zone.BOTTOM), p);
            previous = p;
        }
        DockLayout copy = d.copy();
        assertNotNull(copy);
        assertEquals(d.save(), copy.save());
        assertTrue(copy.close("p3"));
        assertTrue(d.isOpen("p3"), "la copie est indépendante");
    }
}
