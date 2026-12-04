package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Lot FX3 T3 : calque de déformation d'écran (onde de choc, chaleur), bornes et préréglages. */
class FxDistortTest {

    private static FxEffect parse(String layers) {
        return FxEffectJson.parse("{\"schema_version\": 1, \"length\": 40, \"layers\": [" + layers + "]}");
    }

    private static String distort(String mode, float intensity) {
        return "{\"type\": \"distort\", \"mode\": \"" + mode + "\", \"keys\": {\"intensity\": [{\"t\": 0, \"v\": "
                + intensity + "}]}}";
    }

    @Test
    void readsBothModesAndRoundTrips() {
        FxEffect e = parse("{\"type\": \"distort\"}," + distort("heat", 0.5f));
        assertEquals(FxLayerType.DISTORT, e.layers().get(0).type);
        assertEquals("shock", e.layers().get(0).params.mode());
        assertEquals("heat", e.layers().get(1).params.mode());
        assertEquals(0, e.cost());
        assertEquals(0, e.particles());
        FxEffect again = FxEffectJson.parse(FxEffectWriter.write(e));
        assertEquals(e.layers(), again.layers());
        assertFalse(FxEffectWriter.write(e).contains("\"mode\": \"shock\""));
    }

    @Test
    void refusesUnknownModesStrongAndTooManyLayers() {
        assertThrows(DataException.class, () -> parse(distort("swirl", 0.5f)));
        DataException strong = assertThrows(DataException.class, () -> parse(distort("shock", 1.5f)));
        assertTrue(strong.getMessage().contains("fx_screen_strong"), strong.getMessage());
        assertNotNull(parse(distort("shock", FxEffectLimits.MAX_DISTORT)));
        StringBuilder many = new StringBuilder();
        for (int i = 0; i <= FxEffectLimits.MAX_DISTORT_LAYERS; i++) {
            many.append(i == 0 ? "" : ",").append(distort("heat", 0.3f));
        }
        DataException count = assertThrows(DataException.class, () -> parse(many.toString()));
        assertTrue(count.getMessage().contains("fx_distorts"), count.getMessage());
    }

    @Test
    void newLayerAndPresetsStayInBudget() {
        FxLayer fresh = FxPresets.layer(FxLayerType.DISTORT, 40, "");
        assertEquals("shock", fresh.params.mode());
        assertFalse(FxPresets.colored(FxLayerType.DISTORT));
        assertTrue(FxPresets.props(FxLayerType.DISTORT).contains(FxProp.INTENSITY));
        assertTrue(fresh.peak(FxProp.INTENSITY) <= FxEffectLimits.MAX_DISTORT);
        for (String name : new String[] {"screen_shock", "heat_haze"}) {
            assertTrue(FxLayerPresets.NAMES.contains(name));
            FxLayer l = FxLayerPresets.of(name, 40);
            assertNotNull(l, name);
            assertEquals(FxLayerType.DISTORT, l.type);
            FxEffect e = new FxEffect("", 40, false, 40, 0, false, java.util.List.of(), java.util.List.of(l));
            assertEquals("", FxEffectLimits.budget(e), name);
            assertEquals(e.layers(), FxEffectJson.parse(FxEffectWriter.write(e)).layers(), name);
        }
        assertEquals("heat", FxLayerPresets.of("heat_haze", 40).params.mode());
    }
}
