package com.arcadia.dungeon.core.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Modèles de départ sans cercle et bouton « Faire tourner ». */
class FxStartersTest {

    @Test
    void startersHaveNoCircleLayerAndFitTheBudgets() {
        for (String name : FxStarters.NAMES) {
            assertTrue(FxPresets.TEMPLATES.contains(name), name);
            FxEffect fx = FxPresets.template(name, "arcadia_dungeon:ui.click");
            assertEquals("", FxEffectLimits.budget(fx), name);
            assertTrue(fx.layers().size() >= 3, name);
            for (FxLayer l : fx.layers()) {
                assertFalse(l.type.kind == FxLayerType.Kind.CIRCLE, name + " " + l.type);
            }
            assertEquals(fx, FxEffectJson.parse(FxEffectWriter.bytes(fx)), name);
        }
    }

    @Test
    void startersUseTheFreeLayers() {
        assertTrue(FxPresets.template("projectile", "").layers().stream().anyMatch(l -> l.path != null));
        assertTrue(FxPresets.template("ice", "").layers().stream().anyMatch(l -> l.type == FxLayerType.SHAPE));
        assertTrue(FxPresets.template("slash", "").layers().stream().anyMatch(l -> l.type == FxLayerType.TRAIL));
        assertTrue(FxPresets.template("fire", "").layers().stream().anyMatch(l -> l.emitter != null));
    }

    /** Le projectile vise la cible : chaque calque sur une trajectoire la suit, impact compris (posé au bout). */
    @Test
    void projectileFollowsTheTarget() {
        FxEffect fx = FxPresets.template("projectile", "");
        long onPath = fx.layers().stream().filter(l -> l.path != null).count();
        assertTrue(onPath >= 6, "calques sur trajectoire : " + onPath);
        for (FxLayer l : fx.layers()) {
            if (l.path != null) {
                assertTrue(l.path.target, l.type + " ne suit pas la cible");
                assertEquals(6, l.path.reach(), 1e-3);
            }
        }
    }

    @Test
    void spinPutsKeysAndStretchesAShortEffect() {
        FxEffect e = FxEdit.length(FxPresets.template("empty", ""), 5);
        assertFalse(FxSpin.frozen(e, 0));
        FxEffect spun = FxSpin.spin(e, 0, -2);
        assertEquals(FxSpin.MIN_SPAN, spun.length());
        FxLayer l = spun.layers().get(0);
        assertEquals(FxSpin.MIN_SPAN, l.span());
        assertEquals(0, l.prop(FxProp.ROTATION, 0), 1e-3);
        assertEquals(-720, l.prop(FxProp.ROTATION, l.span()), 1e-3);
        assertEquals(-360, l.prop(FxProp.ROTATION, l.span() / 2f), 1e-3);
        assertEquals(0, FxSpin.spin(spun, 0, 0).layers().get(0).prop(FxProp.ROTATION, 10), 1e-3);
        assertSame(e, FxSpin.spin(e, 7, 1));
    }

    @Test
    void oneTickLayerIsFrozen() {
        FxEffect e = FxEdit.length(FxPresets.template("empty", ""), 1);
        assertTrue(FxSpin.frozen(e, 0));
        assertEquals(FxSpin.MIN_SPAN, FxSpin.spin(e, 0, 1).length());
    }
}
