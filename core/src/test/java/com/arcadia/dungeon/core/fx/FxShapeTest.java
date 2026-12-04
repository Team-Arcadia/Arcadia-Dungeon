package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Formes 3D et calque modèle (lot FX2) : lecture, coût, croissance, bornes, édition, écriture relue. */
class FxShapeTest {

    private static String effect(String layers) {
        return "{\"schema_version\": 1, \"length\": 40, \"layers\": [" + layers + "]}";
    }

    @Test
    void shapeReadsCostsAndWritesBack() {
        FxEffect fx = FxEffectJson.parse(effect("{\"type\": \"shape\", \"shape\": {\"form\": \"tornado\","
                + " \"sides\": 10, \"tile_u\": 2, \"scroll_v\": 1.5, \"tilt_x\": 30, \"spin_y\": 6, \"grow\": 0.25,"
                + " \"count\": 3, \"array\": \"line\", \"spacing\": 1.5, \"stagger\": 0.5},"
                + " \"image\": {\"sprite\": \"smoke\", \"blend\": \"normal\"}}"));
        FxLayer l = fx.layers().get(0);
        FxShape s = l.shape;
        assertEquals("tornado", s.form);
        assertEquals("line", s.array);
        assertEquals(10, s.sides());
        assertEquals(2, s.tileU());
        assertEquals(1.5f, s.scrollV(), 1e-6);
        assertEquals(3, s.count());
        assertEquals("smoke", l.image.sprite());
        // Tornade : 4 étages de 10 quads, doublés par la texture qui défile, trois copies.
        assertEquals(10 * 4 * 2 * 3, l.cost());
        assertEquals(fx, FxEffectJson.parse(FxEffectWriter.write(fx)));
        FxEffect plain = FxEffectJson.parse(effect("{\"type\": \"shape\"}"));
        assertEquals(FxShape.DEFAULT, plain.layers().get(0).shape);
        assertNull(plain.layers().get(0).image);
        assertEquals(6, plain.layers().get(0).cost());
        assertFalse(FxEffectWriter.write(plain).contains("\"shape\":"));
    }

    @Test
    void everyFormHasABoundedCost() {
        for (String form : FxShape.FORMS) {
            FxShape s = FxShape.DEFAULT.with("form", form).with("sides", 32).with("scroll_u", 1);
            assertTrue(s.quads(true) > 0 && s.quads(true) <= 512, form + " " + s.quads(true));
            assertTrue(s.quads(false) <= s.quads(true));
        }
    }

    @Test
    void modelLayerNeedsAKnownLookingId() {
        FxEffect fx = FxEffectJson.parse(effect("{\"type\": \"model\", \"shape\": {\"model\": \"my_relic\","
                + " \"count\": 4, \"spin_x\": 3}}"));
        FxLayer l = fx.layers().get(0);
        assertEquals("my_relic", l.shape.model);
        assertEquals(FxLayer.MODEL_COST * 4, l.cost());
        assertEquals(fx, FxEffectJson.parse(FxEffectWriter.write(fx)));
        assertTrue(FxEffectWriter.write(fx).contains("my_relic"));
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect("{\"type\": \"model\"}")));
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"model\", \"shape\": {\"model\": \"Bad Id\"}}")));
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"model\", \"shape\": {\"model\": \"fx\"}}")));
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"shape\", \"shape\": {\"model\": \"my_relic\"}}")));
        FxLayer fresh = FxPresets.layer(FxLayerType.MODEL, 40, "");
        assertEquals(FxShape.DEFAULT_MODEL, fresh.shape.model);
    }

    @Test
    void hostileShapesAreRefused() {
        for (String bad : new String[] {"{\"form\": \"teapot\"}", "{\"sides\": 2}", "{\"sides\": 99}",
                "{\"tile_u\": 0}", "{\"scroll_u\": 1e9}", "{\"spin_x\": 46}", "{\"count\": 17}",
                "{\"spacing\": -1}", "{\"array\": \"grid\"}", "{\"grow\": 2}"}) {
            assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                    "{\"type\": \"shape\", \"shape\": " + bad + "}")), bad);
        }
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect("{\"type\": \"ring\", \"shape\": {}}")));
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"model\", \"shape\": {\"model\": \"a\"}, \"image\": {}}")));
        // 16 anneaux 3D de 32 côtés qui défilent dépassent le budget de l'effet.
        DataException heavy = assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"shape\", \"shape\": {\"form\": \"torus\", \"sides\": 32, \"scroll_u\": 1,"
                + " \"count\": 16}}")));
        assertTrue(heavy.getMessage().contains("fx_cost"), heavy.getMessage());
        assertThrows(DataException.class, () -> FxEffectJson.parse(effect(
                "{\"type\": \"model\", \"shape\": {\"model\": \"a\", \"count\": 16}, \"repeat\": 8, \"every\": 4}")));
    }

    @Test
    void editingClampsAndKeepsShape() {
        FxShape s = FxShape.DEFAULT.with("sides", 99).with("spin_z", -999).with("grow", Float.NaN);
        assertEquals(32, s.sides());
        assertEquals(-45, s.spinZ(), 1e-6);
        assertEquals(0, s.grow(), 1e-6);
        assertThrows(IllegalArgumentException.class, () -> s.with("form", "teapot"));
        assertThrows(IllegalArgumentException.class, () -> s.with("model", "Bad"));
        assertThrows(IllegalArgumentException.class, () -> s.with("nope", 1));
        FxLayer l = FxPresets.layer(FxLayerType.SHAPE, 40, "");
        assertEquals("crystal", l.shape.form);
        FxLayer edited = FxEdit.shape(l, l.shape.with("count", 5));
        assertEquals(5, edited.shape.count());
        // Les autres retouches gardent la forme.
        assertEquals(edited.shape, FxEdit.timing(edited, 40, 2, 30, 1, 0).shape);
        assertEquals(edited.shape, FxEdit.image(edited, FxImage.DEFAULT.with("sprite", "hex")).shape);
        assertEquals(edited.shape, FxEdit.name(edited, "x").shape);
    }

    @Test
    void growthJumpsThenSettles() {
        FxShape s = FxShape.DEFAULT.with("grow", 0.5f);
        assertEquals(0, s.growth(0, 40, 0), 1e-6);
        assertTrue(s.growth(10, 40, 0) > 0.5f);
        assertEquals(1, s.growth(20, 40, 0), 1e-5);
        assertEquals(1, s.growth(39, 40, 0), 1e-5);
        assertEquals(1, FxShape.DEFAULT.growth(0, 40, 0), 1e-6);
        FxShape staggered = s.with("count", 4).with("stagger", 1);
        assertTrue(staggered.growth(5, 40, 3) < staggered.growth(5, 40, 0));
    }

    @Test
    void oldEffectsHaveNoShape() {
        FxEffect fx = FxEffectJson.parse(effect("{\"type\": \"ring\"}, {\"type\": \"image\"}"));
        assertNull(fx.layers().get(0).shape);
        assertNull(fx.layers().get(1).shape);
        assertFalse(FxEffectWriter.write(fx).contains("shape"));
    }
}
