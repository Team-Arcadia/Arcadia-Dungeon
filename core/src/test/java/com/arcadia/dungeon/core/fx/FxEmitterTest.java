package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Émetteur libre et calque image (lot FX2) : lecture, bornes, budget, écriture relue, anciens effets inchangés. */
class FxEmitterTest {

    private static final String FREE = "{\"type\": \"particles\", \"rate\": 4, \"life\": 20,"
            + " \"emitter\": {\"shape\": \"cone\", \"pitch\": 45, \"yaw\": -30, \"spread\": 25, \"burst\": 12,"
            + " \"drag\": 0.1, \"spin\": 6, \"size_end\": 2.5, \"color_end\": \"#40ff2000\", \"facing\": \"velocity\"},"
            + " \"image\": {\"sprite\": \"smoke\", \"blend\": \"normal\"}}";

    private static String effect(String motifs, String layers) {
        return "{\"schema_version\": 1, \"length\": 40, " + motifs + "\"layers\": [" + layers + "]}";
    }

    private static String refusal(String json) {
        DataException e = assertThrows(DataException.class, () -> FxEffectJson.parse(json));
        assertNotNull(e.getMessage());
        return e.getMessage();
    }

    @Test
    void freeEmitterReadsAndWritesBack() {
        FxEffect fx = FxEffectJson.parse(effect("", FREE));
        FxLayer l = fx.layers().get(0);
        assertTrue(l.free());
        assertEquals("cone", l.emitter.shape());
        assertEquals(45, l.emitter.pitch(), 1e-6);
        assertEquals(12, l.emitter.burst());
        assertEquals(0x40ff2000, l.emitter.colorEnd());
        assertEquals("velocity", l.emitter.facing());
        assertEquals("smoke", l.image.sprite());
        assertFalse(l.image.additive());
        // Vie au plus 20 × 1,3 = 26 ticks : 4 × 26 + 12 de rafale.
        assertEquals(4 * 26 + 12, l.particles());
        assertEquals(fx, FxEffectJson.parse(FxEffectWriter.write(fx)));
    }

    @Test
    void classicParticlesStayClassic() {
        FxEffect fx = FxEffectJson.parse(effect("", "{\"type\": \"particles\", \"rate\": 2, \"life\": 20}"));
        FxLayer l = fx.layers().get(0);
        assertFalse(l.free());
        assertNull(l.emitter);
        assertNull(l.image);
        assertEquals(2 * 20, l.particles());
        assertFalse(FxEffectWriter.write(fx).contains("emitter"));
    }

    @Test
    void imageLayerPlaysItsSheet() {
        String png = java.util.Base64.getEncoder().encodeToString(FxTestPng.square(64));
        FxEffect fx = FxEffectJson.parse(effect("\"motifs\": [\"" + png + "\"], ",
                "{\"type\": \"image\", \"plane\": \"camera\", \"image\": {\"motif\": 0, \"cols\": 4, \"rows\": 2,"
                        + " \"frames\": 6, \"fps\": 10}}"));
        FxImage img = fx.layers().get(0).image;
        assertEquals(6, img.frames());
        assertEquals(0, img.frame(0, 0, 0));
        assertEquals(1, img.frame(2, 0, 0));
        assertEquals(0, img.frame(12, 0, 0));
        FxImage spread = img.with("fps", 0);
        assertEquals(3, spread.frame(0, 0.55f, 0));
        assertEquals(1, fx.layers().get(0).cost());
        assertEquals(fx, FxEffectJson.parse(FxEffectWriter.write(fx)));
        // Sans objet image : forme intégrée par défaut.
        FxEffect plain = FxEffectJson.parse(effect("", "{\"type\": \"image\"}"));
        assertEquals(FxImage.DEFAULT, plain.layers().get(0).image);
        assertEquals(plain, FxEffectJson.parse(FxEffectWriter.write(plain)));
    }

    @Test
    void hostileValuesAreRefused() {
        assertTrue(refusal(effect("", "{\"type\": \"ring\", \"emitter\": {}}")).contains("fx_layer_field"));
        assertTrue(refusal(effect("", "{\"type\": \"wave\", \"image\": {}}")).contains("fx_layer_field"));
        assertTrue(refusal(effect("", "{\"type\": \"particles\", \"emitter\": {\"shape\": \"torus\"}}"))
                .contains("fx_choice"));
        assertTrue(refusal(effect("", "{\"type\": \"particles\", \"emitter\": {\"burst\": 9999}}"))
                .contains("fx_range"));
        assertTrue(refusal(effect("", "{\"type\": \"particles\", \"emitter\": {\"spin\": 1e400}}")) != null);
        assertTrue(refusal(effect("", "{\"type\": \"particles\", \"emitter\": {\"wind\": 1}}")) != null);
        assertTrue(refusal(effect("", "{\"type\": \"image\", \"image\": {\"motif\": 0}}"))
                .contains("fx_motif_missing"));
        assertTrue(refusal(effect("", "{\"type\": \"image\", \"image\": {\"cols\": 2, \"rows\": 2, \"frames\": 5}}"))
                .contains("fx_range"));
        assertTrue(refusal(effect("", "{\"type\": \"image\", \"image\": {\"blend\": \"multiply\"}}"))
                .contains("fx_choice"));
        // Rafales trop nombreuses : le budget de particules refuse.
        String many = "{\"type\": \"particles\", \"repeat\": 8, \"every\": 4, \"emitter\": {\"burst\": 128}}";
        assertTrue(refusal(effect("", many)).contains("fx_particles"));
    }

    @Test
    void editsAreBounded() {
        FxEmitter e = FxEmitter.DEFAULT.with("spread", 999).with("burst", -4).with("shape", "box")
                .with("color_end", "#ff0000");
        assertEquals(180, e.spread(), 1e-6);
        assertEquals(0, e.burst());
        assertEquals("box", e.shape());
        assertEquals(0xFFFF0000, e.colorEnd());
        FxImage i = FxImage.DEFAULT.with("cols", 40).with("rows", 3).with("sprite", "rays").with("blend", "normal");
        assertEquals(16, i.cols());
        assertEquals(48, i.frames());
        assertEquals(15, i.cell());
        assertFalse(i.additive());
        FxLayer layer = FxPresets.layer(FxLayerType.PARTICLES, 40, "");
        assertTrue(layer.free());
        FxLayer back = FxEdit.timing(FxEdit.emitter(layer, e), 40, 2, 30, 1, 0);
        assertEquals(e, back.emitter);
        assertEquals(layer.image, back.image);
        // Les modèles de départ d'origine gardent leurs particules d'avant.
        for (FxLayer l : FxPresets.template("burst", "").layers()) {
            assertFalse(l.free());
        }
    }
}
