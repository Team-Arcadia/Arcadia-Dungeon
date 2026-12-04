package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelLimits;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Format des effets en données : lecture stricte, bornes, budget, écriture relue à l'identique, effets livrés. */
class FxEffectJsonTest {

    private static final String RING = "{\"type\": \"ring\", \"keys\": {\"size\": [{\"t\": 0, \"v\": 1},"
            + " {\"t\": 10, \"v\": 3, \"e\": \"out\"}], \"color\": [{\"t\": 0, \"v\": \"#ff6fa8ff\"}]}}";

    private static String effect(String layers) {
        return "{\"schema_version\": 1, \"length\": 40, \"layers\": [" + layers + "]}";
    }

    private static String refusal(String json) {
        DataException e = assertThrows(DataException.class, () -> FxEffectJson.parse(json));
        assertNotNull(e.getMessage());
        return e.getMessage();
    }

    @Test
    void minimalEffectReadsWithDefaults() {
        FxEffect fx = FxEffectJson.parse(effect(RING));
        assertEquals(40, fx.length());
        assertEquals(40, fx.life());
        assertFalse(fx.loop());
        FxLayer ring = fx.layers().get(0);
        assertEquals(FxLayerType.RING, ring.type);
        assertEquals(0, ring.start);
        assertEquals(40, ring.end);
        assertEquals(48, ring.params.segments());
        assertEquals(1, ring.prop(FxProp.SIZE, 0), 1e-6);
        assertEquals(3, ring.prop(FxProp.SIZE, 10), 1e-6);
        assertEquals(3, ring.prop(FxProp.SIZE, 30), 1e-6);
        assertEquals(FxProp.WIDTH.fallback, ring.prop(FxProp.WIDTH, 5), 1e-6);
        assertEquals(0xff6fa8ff, ring.color(5));
        assertEquals(48, fx.cost());
    }

    @Test
    void writtenEffectReadsBackIdentical() throws IOException {
        for (Path file : shipped()) {
            FxEffect fx = FxEffectJson.parse(Files.readAllBytes(file));
            FxEffect again = FxEffectJson.parse(FxEffectWriter.bytes(fx));
            assertEquals(fx, again, file.getFileName().toString());
        }
        FxEffect simple = FxEffectJson.parse(effect(RING));
        assertEquals(simple, FxEffectJson.parse(FxEffectWriter.write(simple)));
    }

    @Test
    void shippedEffectsMatchTheBuiltinListAndFitTheBudget() throws IOException {
        TreeSet<String> ids = new TreeSet<>();
        for (Path file : shipped()) {
            String name = file.getFileName().toString();
            String id = name.substring(0, name.length() - 5);
            assertTrue(FxEffectLimits.validId(id), id);
            ids.add(id);
            FxEffect fx = FxEffectJson.parse(Files.readAllBytes(file));
            assertEquals("", FxEffectLimits.budget(fx), id);
            assertTrue(fx.cost() <= FxEffectLimits.MAX_COST / 2, id + " coûte " + fx.cost());
        }
        assertEquals(new TreeSet<>(FxEffectLimits.BUILTIN), ids);
        // Le cercle magique d'exemple est assemblé et porte un motif peint.
        FxEffect circle = FxEffectJson.parse(Files.readAllBytes(dir().resolve("magic_circle.json")));
        assertEquals(1, circle.motifs().size());
        List<FxLayerType> types = circle.layers().stream().map(layer -> layer.type).toList();
        for (FxLayerType type : List.of(FxLayerType.RING, FxLayerType.RUNES, FxLayerType.POLYGON, FxLayerType.GLYPHS,
                FxLayerType.MOTIF)) {
            assertTrue(types.contains(type), "cercle sans " + type);
        }
        assertTrue(circle.caster());
    }

    @Test
    void loopRepeatsTheTimeline() {
        FxEffect fx = FxEffectJson.parse("{\"schema_version\": 1, \"length\": 20, \"loop\": true, \"life\": 100,"
                + " \"layers\": [" + RING + "]}");
        assertEquals(100, fx.life());
        assertEquals(5, fx.timeAt(45), 1e-6);
        assertTrue(refusal("{\"schema_version\": 1, \"length\": 20, \"life\": 100, \"layers\": [" + RING + "]}")
                .contains("fx_life_without_loop"));
    }

    @Test
    void repeatsStartEveryInterval() {
        FxEffect fx = FxEffectJson.parse(effect("{\"type\": \"wave\", \"start\": 4, \"end\": 14, \"repeat\": 3,"
                + " \"every\": 10}"));
        FxLayer wave = fx.layers().get(0);
        assertEquals(24, wave.startOf(2));
        assertEquals(10, wave.span());
        assertEquals(3 * 32, fx.cost());
        assertTrue(refusal(effect("{\"type\": \"wave\", \"repeat\": 5, \"every\": 10}")).contains("fx_repeat_outside"));
        assertTrue(refusal(effect("{\"type\": \"wave\", \"repeat\": 2}")).contains("json_field_missing"));
    }

    @Test
    void hostileOrOutOfBoundsEffectsAreRefused() {
        List<String> bad = new ArrayList<>();
        bad.add("{");
        bad.add("[]");
        bad.add("[".repeat(100_000));
        bad.add("{\"schema_version\": 2, \"length\": 40, \"layers\": [" + RING + "]}");
        bad.add("{\"schema_version\": 1, \"length\": 0, \"layers\": [" + RING + "]}");
        bad.add("{\"schema_version\": 1, \"length\": 601, \"layers\": [" + RING + "]}");
        bad.add("{\"schema_version\": 1, \"length\": 40, \"layers\": []}");
        bad.add("{\"schema_version\": 1, \"length\": 40, \"extra\": 1, \"layers\": [" + RING + "]}");
        bad.add(effect("{\"type\": \"nuke\"}"));
        bad.add(effect("{\"type\": \"ring\", \"segments\": 999}"));
        bad.add(effect("{\"type\": \"ring\", \"start\": 30, \"end\": 20}"));
        bad.add(effect("{\"type\": \"ring\", \"end\": 41}"));
        bad.add(effect("{\"type\": \"ring\", \"keys\": {\"size\": [{\"t\": 5, \"v\": 1}, {\"t\": 5, \"v\": 2}]}}"));
        bad.add(effect("{\"type\": \"ring\", \"keys\": {\"size\": [{\"t\": 0, \"v\": 99}]}}"));
        bad.add(effect("{\"type\": \"ring\", \"keys\": {\"size\": [{\"t\": 50, \"v\": 1}]}}"));
        bad.add(effect("{\"type\": \"ring\", \"keys\": {\"size\": [{\"t\": 0, \"v\": 1, \"e\": \"warp\"}]}}"));
        bad.add(effect("{\"type\": \"ring\", \"keys\": {\"color\": [{\"t\": 0, \"v\": \"red\"}]}}"));
        bad.add(effect("{\"type\": \"ring\", \"keys\": {\"spin\": [{\"t\": 0, \"v\": 1}]}}"));
        bad.add(effect("{\"type\": \"ring\", \"keys\": {\"size\": []}}"));
        bad.add(effect("{\"type\": \"polygon\", \"sides\": 5, \"step\": 3}"));
        bad.add(effect("{\"type\": \"glyphs\", \"text\": \"\"}"));
        bad.add(effect("{\"type\": \"glyphs\", \"text\": \"<script>\"}"));
        bad.add(effect("{\"type\": \"motif\", \"motif\": 0}"));
        bad.add(effect("{\"type\": \"sphere\", \"mode\": \"cube\"}"));
        bad.add(effect("{\"type\": \"ring\", \"mode\": \"flame\"}"));
        bad.add(effect("{\"type\": \"particles\", \"kind\": \"tnt\"}"));
        bad.add(effect("{\"type\": \"sound\", \"sound\": \"minecraft:entity.wither.spawn\"}"));
        bad.add(effect("{\"type\": \"sound\"}"));
        bad.add(effect("{\"type\": \"ring\", \"sound\": \"arcadia_dungeon:mage_cast\"}"));
        bad.add("{\"schema_version\": 1, \"length\": 40, \"motifs\": [\"!!pas du base64!!\"], \"layers\": [" + RING
                + "]}");
        bad.add("{\"schema_version\": 1, \"length\": 40, \"motifs\": [\"aGVsbG8=\"], \"layers\": [" + RING + "]}");
        for (String json : bad) {
            String message = refusal(json);
            assertTrue(message.length() < 4096, json);
        }
        String big = effect(RING) + " ".repeat(FxEffectLimits.MAX_JSON_BYTES);
        assertThrows(DataException.class, () -> FxEffectJson.parse(big.getBytes()));
        assertTrue(FxEffectJson.check(new byte[0]).startsWith("fx_size"));
    }

    @Test
    void budgetCapsCostParticlesSoundsAndScreenEffects() {
        String heavyRing = "{\"type\": \"ring\", \"segments\": 128, \"repeat\": 16, \"every\": 2}";
        assertTrue(refusal(effect(heavyRing + "," + heavyRing)).startsWith("fx_cost"));
        assertEquals("", FxEffectLimits.budget(FxEffectJson.parse(effect(heavyRing))));
        assertTrue(refusal(effect("{\"type\": \"particles\", \"rate\": 16, \"life\": 80}")).startsWith("fx_particles"));
        String sound = "{\"type\": \"sound\", \"sound\": \"arcadia_dungeon:mage_cast\"}";
        assertTrue(refusal(effect(String.join(",", java.util.Collections.nCopies(9, sound))))
                .startsWith("fx_sounds"));
        assertTrue(refusal(effect("{\"type\": \"flash\", \"repeat\": 4, \"every\": 3}")).startsWith("fx_screen_gap"));
        assertTrue(refusal(effect("{\"type\": \"flash\", \"keys\": {\"intensity\": [{\"t\": 0, \"v\": 3}]}}"))
                .startsWith("fx_screen_strong"));
        assertTrue(refusal("{\"schema_version\": 1, \"length\": 5, \"loop\": true, \"life\": 50, \"layers\":"
                + " [{\"type\": \"shake\"}]}").startsWith("fx_screen_gap"));
    }

    @Test
    void tracksInterpolateWithoutLeavingTheirKeys() {
        FxTrack track = new FxTrack(new float[] {0, 10, 20}, new float[] {0, 10, 0},
                new FxEase[] {FxEase.LINEAR, FxEase.STEP, FxEase.LINEAR});
        assertEquals(0, track.sample(-5), 1e-6);
        assertEquals(5, track.sample(5), 1e-6);
        assertEquals(10, track.sample(15), 1e-6);
        assertEquals(0, track.sample(20), 1e-6);
        assertEquals(0, track.sample(99), 1e-6);
        assertEquals(10, track.peak(), 1e-6);
        FxTrack back = new FxTrack(new float[] {0, 10}, new float[] {0, 1}, new FxEase[] {FxEase.BACK, FxEase.LINEAR});
        assertTrue(back.sample(8) > 1, "le rebond dépasse");
        assertEquals(1, back.sample(10), 1e-6);
        FxColorTrack colors = new FxColorTrack(new float[] {0, 10}, new int[] {0xFF000000, 0xFFFFFFFF},
                new FxEase[] {FxEase.LINEAR, FxEase.LINEAR});
        int mid = colors.sample(5);
        assertEquals(0xFF, mid >>> 24);
        assertTrue((mid & 0xFF) >= 0x7F && (mid & 0xFF) <= 0x80);
        assertEquals(0xFFFF6FA8, FxColorTrack.parse("#ff6fa8"));
        assertEquals(0x80FF6FA8, FxColorTrack.parse("#80ff6fa8"));
        assertNull(FxColorTrack.parse("#zzzzzz"));
        assertEquals("#80ff6fa8", FxColorTrack.format(0x80FF6FA8));
    }

    @Test
    void identifiersKeysAndCasterCodes() {
        assertTrue(FxEffectLimits.validId("magic_circle"));
        assertFalse(FxEffectLimits.validId("Magic"));
        assertFalse(FxEffectLimits.validId("con"));
        assertFalse(FxEffectLimits.validId("history"));
        assertFalse(FxEffectLimits.validId("a".repeat(33)));
        assertEquals("magic_circle", FxEffectLimits.fromEffectId(FxEffectLimits.effectId("magic_circle")));
        assertNull(FxEffectLimits.fromEffectId("arcadia_dungeon:bolt"));
        assertEquals("magic_circle", FxEffectLimits.fromKey(FxEffectLimits.key("magic_circle")));
        assertNull(FxEffectLimits.fromKey("peaks_squire/walk"));
        assertNull(FxEffectLimits.fromKey("fx/../x"));
        assertEquals(2, FxEffectLimits.casterCode("arcadia_dungeon:mage"));
        assertEquals(4, FxEffectLimits.casterCode("arcadia_dungeon:hunter"));
        assertEquals(0, FxEffectLimits.casterCode(null));
        assertEquals(0, FxEffectLimits.casterCode("other:rogue"));
        // « fx » est réservé : un modèle personnalisé de ce nom ferait collision avec les clés d'effets.
        assertFalse(ModelLimits.custom("fx"));
    }

    private static Path dir() {
        String value = System.getProperty("arcadia.testFx");
        assertNotNull(value, "propriété arcadia.testFx absente");
        return Path.of(value);
    }

    private static List<Path> shipped() throws IOException {
        try (Stream<Path> list = Files.list(dir())) {
            return list.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
        }
    }
}
