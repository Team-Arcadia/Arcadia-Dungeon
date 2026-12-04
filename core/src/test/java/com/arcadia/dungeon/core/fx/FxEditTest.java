package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.image.RadialSymmetry;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Retouches de l'éditeur d'effets : pures, bornées, et l'effet retouché se relit à l'identique. */
class FxEditTest {

    private static FxEffect reread(FxEffect effect) {
        byte[] json = FxEffectWriter.bytes(effect);
        assertEquals("", FxEffectJson.check(json) == null ? "" : FxEffectJson.check(json),
                new String(json, StandardCharsets.UTF_8));
        return FxEffectJson.parse(json);
    }

    @Test
    void everyTemplateAndStartingLayerIsPublishable() {
        for (String name : FxPresets.TEMPLATES) {
            FxEffect fx = FxPresets.template(name, "arcadia_dungeon:ui.click");
            assertEquals("", FxEffectLimits.budget(fx), name);
            assertEquals(fx, reread(fx), name);
        }
        for (FxLayerType type : FxLayerType.values()) {
            if (type == FxLayerType.MOTIF) {
                continue;
            }
            FxEffect fx = FxEdit.addLayer(FxPresets.template("empty", ""), 1,
                    FxPresets.layer(type, 40, "arcadia_dungeon:ui.click"));
            assertEquals(fx, reread(fx), type.json());
        }
    }

    @Test
    void layersAddMoveDuplicateRemoveWithoutTouchingTheOriginal() {
        FxEffect base = FxPresets.template("circle", "");
        int n = base.layers().size();
        FxEffect moved = FxEdit.moveLayer(base, 0, n - 1);
        assertSame(base.layers().get(0), moved.layers().get(n - 1));
        assertEquals(n, base.layers().size());
        FxEffect dup = FxEdit.duplicateLayer(base, 1);
        assertEquals(n + 1, dup.layers().size());
        assertEquals(dup.layers().get(1), dup.layers().get(2));
        FxEffect one = FxPresets.template("empty", "");
        assertSame(one, FxEdit.removeLayer(one, 0), "le dernier calque reste");
        assertEquals(n - 1, FxEdit.removeLayer(base, 2).layers().size());
    }

    @Test
    void keysAreInsertedReplacedMovedAndRemoved() {
        FxTrack t = FxEdit.setKey(null, FxProp.SIZE, 10, 2, null);
        t = FxEdit.setKey(t, FxProp.SIZE, 0, 1, FxEase.OUT);
        t = FxEdit.setKey(t, FxProp.SIZE, 10.2f, 3, null);
        assertEquals(2, t.size());
        assertEquals(0, t.time(0));
        assertEquals(3, t.value(1));
        assertEquals(FxEase.OUT, t.ease(0));
        t = FxEdit.setKey(t, FxProp.SIZE, 5, 999, null);
        assertEquals(64, t.value(1), "valeur bornée à celle de la propriété");
        t = FxEdit.moveKey(t, 1, 20, 40);
        assertEquals(9, t.time(1), "une clé ne passe pas sa voisine");
        t = FxEdit.ease(t, 0, FxEase.BACK);
        assertEquals(FxEase.BACK, t.ease(0));
        t = FxEdit.removeKey(FxEdit.removeKey(t, 2), 1);
        assertEquals(1, t.size());
        assertNull(FxEdit.removeKey(t, 0));
    }

    @Test
    void shorterTimelineCutsLayersAndKeys() {
        FxEffect fx = FxPresets.template("circle", "");
        FxEffect short20 = FxEdit.length(fx, 20);
        for (FxLayer layer : short20.layers()) {
            assertTrue(layer.end <= 20);
            for (FxProp prop : FxProp.values()) {
                FxTrack track = layer.track(prop);
                assertTrue(track == null || track.time(track.size() - 1) <= layer.span());
            }
        }
        assertEquals(short20, reread(short20));
        FxLayer rep = FxEdit.timing(fx.layers().get(0), 20, 5, 10, 8, 4);
        assertTrue(rep.startOf(rep.repeat - 1) < 20, "copies dans la ligne de temps");
    }

    @Test
    void paramsStayInBoundsAndStarsStayValid() {
        FxParams p = FxPresets.layer(FxLayerType.POLYGON, 40, "").params;
        FxParams q = FxPresets.param(p, FxLayerType.POLYGON, "sides", 4);
        q = FxPresets.param(q, FxLayerType.POLYGON, "step", 9);
        assertEquals(2, q.step());
        assertEquals(128, FxPresets.param(p, FxLayerType.RING, "segments", 5000).segments());
        assertEquals("AB C-1", FxPresets.choice(p, "text", "AB C-1!?").text());
        FxLayer star = FxEdit.params(FxPresets.layer(FxLayerType.POLYGON, 40, ""), q);
        FxEffect fx = FxEdit.setLayer(FxPresets.template("empty", ""), 0, star);
        assertEquals(fx, reread(fx));
    }

    @Test
    void valueSetsAConstantOrAKey() {
        FxLayer ring = FxPresets.layer(FxLayerType.RING, 40, "");
        FxLayer a = FxEdit.value(ring, FxProp.SIZE, 12, 2.5f);
        assertEquals(1, a.track(FxProp.SIZE).size());
        assertEquals(2.5f, a.prop(FxProp.SIZE, 30));
        FxLayer b = FxEdit.track(ring, FxProp.SIZE, FxEdit.setKey(FxTrack.constant(1), FxProp.SIZE, 20, 2, null));
        b = FxEdit.value(b, FxProp.SIZE, 10, 4);
        assertEquals(3, b.track(FxProp.SIZE).size());
        FxLayer c = FxEdit.colorValue(ring, 0, 0xFF112233);
        assertEquals(0xFF112233, c.color(5));
    }

    @Test
    void radialCopiesTurnAroundTheCentre() {
        assertArrayEquals(new int[0], RadialSymmetry.copies(3, 0, 8, 8, 1));
        // Image 9 × 9, centre (4, 4) : le point du haut tourne en quatre.
        assertArrayEquals(new int[] {8, 4, 4, 8, 0, 4}, RadialSymmetry.copies(4, 0, 9, 9, 4));
        assertEquals(3, RadialSymmetry.next(0));
        assertEquals(0, RadialSymmetry.next(12));
    }
}
