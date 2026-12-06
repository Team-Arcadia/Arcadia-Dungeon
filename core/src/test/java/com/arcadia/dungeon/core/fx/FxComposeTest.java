package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lot FX3 : zones d'annonce, calques effet et composition, échelle liée au contexte, préréglages par calque. */
class FxComposeTest {

    private static FxEffect parse(String layers) {
        return FxEffectJson.parse("{\"schema_version\": 1, \"length\": 40, \"layers\": [" + layers + "]}");
    }

    @Test
    void shortLayerIsCrossedExactlyOnceWhenCompressed() {
        // Calque de 2 ticks commençant au tick 5, ligne comprimée à stretch 0,25 : un échantillon tous les 4 ticks.
        int crossed = 0;
        int prev = -1;
        for (int age = 0; age < 8; age++) {
            int t = age * 4;
            if (FxEffect.crossed(prev, t, 5, 2)) {
                crossed++;
            }
            prev = t;
        }
        assertEquals(1, crossed);
        assertTrue(FxEffect.crossed(-1, 0, 0, 2), "un début au tick 0 est franchi au premier échantillon");
        assertFalse(FxEffect.crossed(0, 4, 0, 2));
        assertFalse(FxEffect.crossed(-1, 9, 5, 0), "un exemplaire vide n'est jamais franchi");
    }

    @Test
    void fitScaleMatchesTheContextInBlocks() {
        FxEffect e = parse("{\"type\": \"zone\", \"fit\": \"radius\", \"keys\": {\"size\": [{\"t\": 0, \"v\": 4},"
                + " {\"t\": 20, \"v\": 5}]}},"
                + "{\"type\": \"light\", \"fit\": \"range\", \"path\": {\"points\": [{\"y\": 1}, {\"x\": 3, \"z\": 4}]}},"
                + "{\"type\": \"zone\"}");
        FxLayer zone = e.layers().get(0);
        assertEquals(4, zone.fitReference, 1e-6);
        assertEquals(2.5f / 4, zone.fitScale(2.5f), 1e-6);
        assertEquals(1, zone.fitScale(0), 1e-6);
        assertEquals(1, zone.fitScale(Float.NaN), 1e-6);
        FxLayer path = e.layers().get(1);
        assertEquals(5, path.fitReference, 1e-6);
        assertEquals(9f / 5, path.fitScale(9), 1e-6);
        assertEquals(1, e.layers().get(2).fitScale(9), 1e-6);
        assertEquals(FxLayer.MAX_FIT_SCALE, parse("{\"type\": \"zone\", \"fit\": \"radius\", \"keys\": {\"size\":"
                + " [{\"t\": 0, \"v\": 0}]}}").layers().get(0).fitScale(64), 1e-6);
    }

    @Test
    void pathProgressReachesTheEndAtTheLastTick() {
        FxPath path = parse("{\"type\": \"light\", \"path\": {\"points\": [{\"y\": 1}, {\"z\": 6}]}}").layers()
                .get(0).path;
        assertEquals(0, path.progress(0, 16), 1e-6);
        assertEquals(0.5f, path.progress(8, 16), 1e-6);
        assertEquals(1, path.progress(16, 16), 1e-6);
    }

    @Test
    void zoneSpawnAndFitRoundTrip() {
        FxEffect e = FxEffectJson.parse("{\"schema_version\": 1, \"length\": 40, \"fit_time\": true, \"layers\": ["
                + "{\"type\": \"zone\", \"fit\": \"radius\", \"zone\": {\"form\": \"cone\", \"angle\": 90,"
                + " \"inner\": 0.2, \"segments\": 24}},"
                + "{\"type\": \"effect\", \"spawn\": {\"fx\": \"rune_burst\", \"at\": \"end\"},"
                + " \"path\": {\"points\": [{\"y\": 1}, {\"z\": 6}]}}]}");
        assertTrue(e.fitTime());
        FxLayer zone = e.layers().get(0);
        assertEquals("radius", zone.fit);
        assertEquals("cone", zone.zone.form());
        assertEquals(90, zone.zone.angle(), 1e-6);
        assertEquals(4 * 24 + 2, zone.cost());
        FxLayer spawn = e.layers().get(1);
        assertEquals("rune_burst", spawn.spawn.fx());
        assertTrue(spawn.spawn.atEnd());
        assertEquals(0, spawn.cost());
        assertEquals(e, FxEffectJson.parse(FxEffectWriter.bytes(e)));
        // Défauts : rien d'écrit en trop, l'effet garde son sens.
        FxEffect plain = parse("{\"type\": \"zone\"}");
        assertEquals(FxZone.DEFAULT, plain.layers().get(0).zone);
        assertFalse(FxEffectWriter.write(plain).contains("\"segments\""));
        assertFalse(FxEffectWriter.write(plain).contains("fit"));
    }

    @Test
    void misplacedOrBadFieldsAreRefused() {
        assertThrows(DataException.class, () -> parse("{\"type\": \"ring\", \"zone\": {}}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"ring\", \"spawn\": {\"fx\": \"a\"}}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"effect\"}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"effect\", \"spawn\": {\"fx\": \"Bad Id\"}}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"effect\", \"spawn\": {\"fx\": \"bindings\"}}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"effect\", \"spawn\": {\"fx\": \"a\","
                + " \"at\": \"middle\"}}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"zone\", \"zone\": {\"form\": \"square\"}}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"zone\", \"zone\": {\"angle\": 2}}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"zone\", \"zone\": {\"segments\": 500}}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"zone\", \"zone\": {\"extra\": 1}}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"ring\", \"fit\": \"huge\"}"));
        assertThrows(DataException.class, () -> parse("{\"type\": \"shake\", \"fit\": \"radius\"}"));
    }

    @Test
    void oldEffectsReadAsBefore() {
        FxEffect e = parse("{\"type\": \"ring\"}");
        assertFalse(e.fitTime());
        assertEquals("none", e.layers().get(0).fit);
        assertNull(e.layers().get(0).zone);
        assertNull(e.layers().get(0).spawn);
        assertEquals(1, e.stretch(200), 1e-6);
    }

    @Test
    void stretchFollowsTheContextDurationWithinBounds() {
        FxEffect e = FxEdit.fitTime(parse("{\"type\": \"ring\"}"), true);
        assertEquals(1, e.stretch(0), 1e-6);
        assertEquals(2, e.stretch(80), 1e-6);
        assertEquals(FxEffect.MIN_STRETCH, e.stretch(1), 1e-6);
        // 40 ticks × 4 = 160, dans les 600 ticks.
        assertEquals(FxEffect.MAX_STRETCH, e.stretch(100000), 1e-6);
        FxEffect longer = FxEdit.length(e, 400);
        assertTrue(longer.life() * longer.stretch(1600) <= FxEffectLimits.MAX_TICKS + 1e-3);
    }

    private static FxCompose.Node node(int cost, String... children) {
        return new FxCompose.Node(cost, 0, 0, java.util.Arrays.stream(children)
                .map(c -> new FxCompose.Ref(c, 1)).toList());
    }

    @Test
    void cyclesDepthAndUnknownChildrenAreRefused() {
        Map<String, FxCompose.Node> lib = new HashMap<>();
        lib.put("a", node(10, "b"));
        lib.put("b", node(10, "c"));
        lib.put("c", node(10));
        assertEquals("", FxCompose.check(lib, "a", true));
        lib.put("c", node(10, "a"));
        assertTrue(FxCompose.check(lib, "a", true).startsWith("fx_spawn_cycle"));
        lib.put("self", node(10, "self"));
        assertTrue(FxCompose.check(lib, "self", true).startsWith("fx_spawn_cycle"));
        lib.clear();
        lib.put("a", node(1, "b"));
        lib.put("b", node(1, "c"));
        lib.put("c", node(1, "d"));
        lib.put("d", node(1, "e"));
        lib.put("e", node(1));
        assertTrue(FxCompose.check(lib, "a", true).startsWith("fx_spawn_depth"));
        assertEquals("", FxCompose.check(lib, "b", true));
        lib.put("x", node(1, "ghost"));
        assertTrue(FxCompose.check(lib, "x", true).startsWith("fx_spawn_unknown"));
        assertEquals("", FxCompose.check(lib, "x", false));
    }

    @Test
    void wholeTreeBudgetIsCountedWithCopies() {
        Map<String, FxCompose.Node> lib = new HashMap<>();
        lib.put("child", new FxCompose.Node(700, 100, 1, List.of()));
        lib.put("root", new FxCompose.Node(100, 0, 0, List.of(new FxCompose.Ref("child", 3))));
        assertTrue(FxCompose.check(lib, "root", true).startsWith("fx_spawn_cost"));
        lib.put("root", new FxCompose.Node(100, 0, 0, List.of(new FxCompose.Ref("child", 2))));
        assertEquals("", FxCompose.check(lib, "root", true));
        lib.put("child", new FxCompose.Node(10, 400, 1, List.of()));
        assertTrue(FxCompose.check(lib, "root", true).startsWith("fx_spawn_particles"));
        lib.put("child", new FxCompose.Node(10, 10, 5, List.of()));
        assertTrue(FxCompose.check(lib, "root", true).startsWith("fx_spawn_sounds"));
        // Lancements vides mais trop nombreux : 6 × (1 + 6) = 42.
        lib.put("empty", new FxCompose.Node(0, 0, 0, List.of()));
        lib.put("mid", new FxCompose.Node(0, 0, 0, List.of(new FxCompose.Ref("empty", 6))));
        lib.put("root", new FxCompose.Node(0, 0, 0, List.of(new FxCompose.Ref("mid", 6))));
        assertTrue(FxCompose.check(lib, "root", true).startsWith("fx_spawn_many"));
        lib.put("root", new FxCompose.Node(0, 0, 0, List.of(new FxCompose.Ref("mid", 4))));
        assertEquals("", FxCompose.check(lib, "root", true));
    }

    @Test
    void publishingAChildThatBreaksAParentIsRefused() {
        Map<String, FxCompose.Node> lib = new HashMap<>();
        lib.put("parent", new FxCompose.Node(100, 0, 0, List.of(new FxCompose.Ref("child", 4))));
        lib.put("child", node(100));
        assertEquals("", FxCompose.checkLibrary(lib, "child"));
        lib.put("child", node(600));
        assertTrue(FxCompose.checkLibrary(lib, "child").startsWith("fx_spawn_breaks"));
        lib.put("child", node(10, "parent"));
        assertFalse(FxCompose.checkLibrary(lib, "child").isEmpty());
    }

    @Test
    void nodeCountsSpawnCopies() {
        FxEffect e = parse("{\"type\": \"effect\", \"repeat\": 3, \"every\": 5, \"spawn\": {\"fx\": \"boom\"}},"
                + "{\"type\": \"effect\", \"spawn\": {\"fx\": \"boom\", \"at\": \"end\"}},"
                + "{\"type\": \"sound\", \"sound\": \"arcadia_dungeon:ui.click\"}");
        FxCompose.Node node = FxCompose.node(e);
        assertEquals(List.of(new FxCompose.Ref("boom", 4)), node.refs());
        assertEquals(1, node.sounds());
        assertEquals(List.of("boom"), FxCompose.children(e));
    }

    @Test
    void layerPresetsAreValidAndInsertable() {
        FxEffect base = FxPresets.template("empty", "");
        for (String name : FxLayerPresets.NAMES) {
            FxLayer l = FxLayerPresets.of(name, 40);
            assertNotNull(l, name);
            FxEffect e = FxEdit.addLayer(base, 1, l);
            assertEquals("", FxEffectLimits.budget(e), name);
            assertEquals(e, FxEffectJson.parse(FxEffectWriter.bytes(e)), name);
            // Une ligne de temps courte : le calque s'y range.
            FxEffect shorter = FxEdit.addLayer(FxEdit.length(base, 8), 1, FxLayerPresets.of(name, 8));
            assertEquals(shorter, FxEffectJson.parse(FxEffectWriter.bytes(shorter)), name);
        }
        assertNull(FxLayerPresets.of("nope", 40));
    }

    @Test
    void personalPresetBringsItsMotif() {
        byte[] png = FxTestPng.square(16);
        FxLayer painted = FxEdit.image(FxPresets.layer(FxLayerType.IMAGE, 60, ""),
                FxImage.DEFAULT.with("motif", 0f));
        FxEffect target = FxEdit.motif(FxPresets.template("empty", ""), 0, FxTestPng.square(32));
        FxEffect out = FxLayerPresets.insert(target, 1, painted, List.of(png));
        assertNotNull(out);
        assertEquals(2, out.motifs().size());
        FxLayer inserted = out.layers().get(1);
        assertEquals(1, inserted.image.motif());
        assertEquals(target.length(), inserted.span());
        assertEquals(out, FxEffectJson.parse(FxEffectWriter.bytes(out)));
        // Plus de place pour le motif : refusé.
        FxEffect full = target;
        for (int i = 1; i < FxEffectLimits.MAX_MOTIFS; i++) {
            full = FxEdit.motif(full, i, png);
        }
        assertNull(FxLayerPresets.insert(full, 1, painted, List.of(png)));
    }

    @Test
    void announcesHaveExactDimensionsAndFitTheContext() {
        for (String name : FxAnnounces.NAMES) {
            assertTrue(FxPresets.TEMPLATES.contains(name), name);
            FxEffect e = FxPresets.template(name, "");
            assertEquals("", FxEffectLimits.budget(e), name);
            assertTrue(e.fitTime(), name);
            FxLayer fill = e.layers().get(0);
            assertEquals(FxLayerType.ZONE, fill.type, name);
            assertFalse(fill.fit.equals("none"), name);
            assertEquals(0, fill.prop(FxProp.PROGRESS, 0), 1e-6);
            assertEquals(1, fill.prop(FxProp.PROGRESS, fill.span()), 1e-6);
            assertEquals(e, FxEffectJson.parse(FxEffectWriter.bytes(e)), name);
        }
        assertEquals(4, FxAnnounces.of("zone_circle").layers().get(0).prop(FxProp.SIZE, 0), 1e-6);
        FxLayer line = FxAnnounces.of("zone_line").layers().get(0);
        assertEquals(8, line.prop(FxProp.SIZE, 0), 1e-6);
        assertEquals(2, line.prop(FxProp.WIDTH, 0), 1e-6);
        assertEquals(60, FxAnnounces.of("zone_cone").layers().get(0).zone.angle(), 1e-6);
    }
}
