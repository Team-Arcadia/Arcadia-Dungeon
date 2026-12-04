package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Trajectoires et calque traînée (lot FX2) : lecture, courbe, bornes, édition, écriture relue, anciens effets. */
class FxPathTest {

    private static String effect(String layers) {
        return "{\"schema_version\": 1, \"length\": 40, \"layers\": [" + layers + "]}";
    }

    private static final String ARC = "{\"type\": \"light\", \"path\": {\"points\": [{\"y\": 1}, {\"y\": 3, \"z\": 2},"
            + " {\"y\": 1, \"z\": 4}], \"smooth\": true, \"orient\": true, \"target\": true, \"loops\": 2}}";

    @Test
    void pathReadsSamplesAndWritesBack() {
        FxEffect fx = FxEffectJson.parse(effect(ARC));
        FxPath p = fx.layers().get(0).path;
        assertEquals(3, p.count());
        assertTrue(p.smooth && p.orient && p.target);
        assertFalse(p.closed);
        assertEquals(2, p.loops, 1e-6);
        assertEquals(4, p.reach(), 1e-6);
        float[] out = new float[3];
        p.sample(0, out);
        assertEquals(1, out[1], 1e-5);
        p.sample(0.5f, out);
        // La courbe lisse passe par ses points.
        assertEquals(3, out[1], 1e-5);
        assertEquals(2, out[2], 1e-5);
        p.sample(1, out);
        assertEquals(4, out[2], 1e-5);
        // Deux tours par exemplaire : à mi-durée, la courbe recommence.
        assertEquals(0, p.progress(20, 40), 1e-5);
        assertEquals(0.5f, p.progress(10, 40), 1e-5);
        assertEquals(fx, FxEffectJson.parse(FxEffectWriter.write(fx)));
    }

    @Test
    void linearPathIsStraightBetweenPoints() {
        FxPath p = new FxPath(new float[] {0, 0, 0, 0, 0, 6}, false, false, false, false, 1);
        float[] out = new float[3];
        p.sample(0.25f, out);
        assertEquals(1.5f, out[2], 1e-5);
        float[] t = new float[3];
        p.tangent(0.5f, t, out);
        assertTrue(t[2] > 0);
        assertEquals(0, t[0], 1e-6);
    }

    @Test
    void closedOrbitComesBack() {
        FxPath p = FxPath.preset("orbit");
        assertTrue(p.closed);
        float[] a = new float[3];
        float[] b = new float[3];
        p.sample(0, a);
        p.sample(1, b);
        for (int c = 0; c < 3; c++) {
            assertEquals(a[c], b[c], 1e-4);
        }
        for (String name : FxPath.PRESETS) {
            FxPath preset = FxPath.preset(name);
            assertTrue(preset.count() >= FxPath.MIN_POINTS && preset.count() <= FxPath.MAX_POINTS, name);
        }
    }

    @Test
    void editingKeepsBounds() {
        FxPath p = FxPath.preset("line");
        FxPath more = p.insert(0);
        assertEquals(3, more.count());
        assertEquals(3, more.z(1), 1e-5);
        assertEquals(2, more.remove(1).count());
        assertEquals(2, p.remove(0).count());
        assertEquals(FxPath.REACH, p.move(1, 0, 0, 999).z(1), 1e-6);
        assertEquals(3, p.with("points", "0,0,0; 1,2,3; 4,5,6").count());
        assertThrows(IllegalArgumentException.class, () -> p.with("points", "0,0,0"));
        assertTrue(p.with("smooth", "true").smooth);
        assertEquals(FxPath.MAX_LOOPS, p.with("loops", "99").loops, 1e-6);
    }

    @Test
    void hostilePathsAreRefused() {
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"ring\", \"path\": {\"points\": [{\"x\": 1}]}}")));
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"ring\", \"path\": {\"points\": [{\"x\": 1}, {\"x\": 99}]}}")));
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"ring\", \"path\": {\"points\": [{\"x\": 1}, {\"w\": 1}]}}")));
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"shake\", \"path\": {\"points\": [{\"x\": 1}, {\"x\": 2}]}}")));
        StringBuilder many = new StringBuilder();
        for (int i = 0; i <= FxPath.MAX_POINTS; i++) {
            many.append(i == 0 ? "" : ", ").append("{\"x\": ").append(i % 5).append('}');
        }
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"ring\", \"path\": {\"points\": [" + many + "]}}")));
    }

    @Test
    void trailLayerReadsCostsAndWritesBack() {
        FxEffect fx = FxEffectJson.parse(effect("{\"type\": \"trail\", \"trail\": {\"source\": \"bone\","
                + " \"bone\": \"blade\", \"length\": 12, \"width_end\": 0.3, \"fade\": 0.8,"
                + " \"color_end\": \"#ff2040ff\"}}"));
        FxLayer l = fx.layers().get(0);
        assertTrue(l.trail.followsBone());
        assertEquals("blade", l.trail.bone());
        assertEquals(24, l.cost());
        assertEquals(0xff2040ff, l.trail.colorEnd());
        assertEquals(fx, FxEffectJson.parse(FxEffectWriter.write(fx)));
        FxEffect plain = FxEffectJson.parse(effect("{\"type\": \"trail\"}"));
        assertEquals(FxTrail.DEFAULT, plain.layers().get(0).trail);
        assertEquals(FxTrail.MAX_SAMPLES, new FxTrail("layer", "", 40, 0, 1, 0).segments());
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"trail\", \"trail\": {\"source\": \"bone\"}}")));
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"trail\", \"trail\": {\"bone\": \"a b\"}}")));
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"ring\", \"trail\": {}}")));
    }

    @Test
    void oldEffectsHaveNoPathNorTrail() {
        FxEffect fx = FxEffectJson.parse(effect("{\"type\": \"ring\"}"));
        assertNull(fx.layers().get(0).path);
        assertNull(fx.layers().get(0).trail);
        String json = FxEffectWriter.write(fx);
        assertFalse(json.contains("path"));
        assertFalse(json.contains("trail"));
        FxLayer trail = FxPresets.layer(FxLayerType.TRAIL, 40, "");
        assertEquals(FxPath.preset("orbit"), trail.path);
        assertEquals(trail.path, FxEdit.timing(trail, 40, 2, 30, 1, 0).path);
        assertNull(FxEdit.path(trail, null).path);
    }
}
