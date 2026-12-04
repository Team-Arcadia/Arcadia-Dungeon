package com.arcadia.dungeon.core.fx;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Aperçu en chiffres et aide du format servis au MCP. */
class FxMcpTest {

    @Test
    void sampleListsActiveLayersWithTheirValues() {
        FxEffect circle = FxPresets.template("circle", "");
        JsonObject at = FxMcpSample.at(circle, 1);
        assertTrue(at.get("active_count").getAsInt() > 0, at.toString());
        JsonObject row = at.getAsJsonArray("active").get(0).getAsJsonObject();
        assertTrue(row.get("color").getAsString().matches("#[0-9A-F]{8}"));
        assertTrue(row.has("props"));
    }

    @Test
    void sampleAfterTheEndHasNothingActive() {
        FxEffect circle = FxPresets.template("circle", "");
        if (circle.loop()) {
            return;
        }
        JsonObject at = FxMcpSample.at(circle, circle.length() + 5);
        assertEquals(0, at.get("active_count").getAsInt());
        assertTrue(at.get("ended").getAsBoolean());
    }

    @Test
    void helpCoversEveryTypePropertyAndEase() {
        JsonObject help = FxMcpHelp.describe();
        assertEquals(FxLayerType.values().length, help.getAsJsonObject("layer_types").size());
        assertEquals(FxProp.values().length, help.getAsJsonObject("properties").size());
        assertEquals(FxEase.values().length, help.getAsJsonArray("eases").size());
        assertFalse(help.getAsJsonObject("bindings").getAsJsonArray("anchors").isEmpty());
    }
}
