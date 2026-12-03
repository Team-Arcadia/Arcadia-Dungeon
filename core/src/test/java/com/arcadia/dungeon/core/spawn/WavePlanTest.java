package com.arcadia.dungeon.core.spawn;

import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.kit.marker.MarkerValidator;
import com.arcadia.dungeon.core.kit.marker.MarkerWriter;
import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Marqueur d'apparition enrichi : lecture, rétrocompatibilité, échelle, rythme et règles. */
class WavePlanTest {

    private static final String ZONE = "{ \"id\": \"z\", \"type\": \"trigger_zone\", \"pos\": [1, 5, 1], \"links\": [\"w\"] }";

    @Test
    void anOldWaveTriggerKeepsTheOldPlan() {
        Marker wave = parse("[" + ZONE + ", { \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8],"
                + " \"params\": { \"group\": \"minecraft:zombie\", \"count\": 4 } }]").get(1);
        WavePlan plan = WavePlan.of(wave.params());
        assertTrue(plan.legacy());
        assertEquals(WavePlan.Mode.IMMEDIATE, plan.mode());
        assertEquals(WavePlan.Start.LINKED, plan.start());
        assertEquals(4, plan.waveSize(3), "pas d'échelle par joueur par défaut");
        assertEquals("minecraft:zombie", plan.entryAt(3, 1).entity());
        assertEquals(1, plan.waves());
        assertTrue(problems("[" + ZONE + ", { \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8] }]").isEmpty());
    }

    @Test
    void entriesAreReadWrittenAndRotated() {
        String json = "[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"box\": { \"min\": [2, 5, 2], \"max\": [9, 5, 9] },"
                + " \"params\": { \"trigger\": \"room\", \"entries\": ["
                + "{ \"entity\": \"arcadia_dungeon:sanctum_soldier\", \"count\": 2, \"level\": 3 },"
                + "{ \"entity\": \"minecraft:skeleton\", \"count\": 1 }] } }]";
        Marker wave = parse(json).getFirst();
        WavePlan plan = WavePlan.of(wave.params());
        assertFalse(plan.legacy());
        assertEquals(3, plan.waveSize(1));
        assertEquals("arcadia_dungeon:sanctum_soldier", plan.entryAt(1, 1).entity());
        assertEquals(3, plan.entryAt(1, 1).level());
        assertEquals("minecraft:skeleton", plan.entryAt(2, 1).entity());
        assertEquals("arcadia_dungeon:sanctum_soldier", plan.entryAt(3, 1).entity(), "le flux continu reprend la suite");
        JsonArray again = new JsonArray();
        again.add(MarkerWriter.write(wave));
        assertEquals(wave, MarkerParser.parse(again, "p").getFirst(), "relecture identique");
        assertTrue(problems(json).isEmpty(), problems(json).toString());
    }

    @Test
    void entriesAreBounded() {
        assertReason("marker_param_entry_number|count|minecraft:zombie|20", "{ \"entity\": \"minecraft:zombie\", \"count\": 21 }");
        assertReason("marker_param_entry_number|level|minecraft:zombie|5", "{ \"entity\": \"minecraft:zombie\", \"level\": 6 }");
        assertReason("marker_param_entity_id", "{ \"entity\": \"zombie\" }");
        assertReason("marker_param_entry_field|hp", "{ \"entity\": \"minecraft:zombie\", \"hp\": 3 }");
        StringBuilder nine = new StringBuilder();
        for (int i = 0; i < 9; i++) {
            nine.append(i == 0 ? "" : ",").append("{ \"entity\": \"minecraft:zombie\" }");
        }
        assertReason("marker_param_entries_max|8", nine.toString());
    }

    @Test
    void scalingFollowsPlayers() {
        WavePlan plan = WavePlan.of(parse("[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8], \"params\": {"
                + " \"trigger\": \"room\", \"count\": 4, \"per_player\": 0.5, \"depth_scaling\": true } }]")
                .getFirst().params());
        assertEquals(4, plan.waveSize(1));
        assertEquals(6, plan.waveSize(2));
        assertEquals(10, plan.waveSize(4));
        assertTrue(plan.depthScaling());
        assertEquals(1.5, WavePlan.levelHealth(3), 1e-9);
        assertEquals(1.3, WavePlan.levelDamage(3), 1e-9);
    }

    @Test
    void wavesAdvanceOnKillsOrDelay() {
        WavePlan plan = WavePlan.of(parse("[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8], \"params\": {"
                + " \"trigger\": \"room\", \"mode\": \"waves\", \"waves\": 3, \"next_at_percent\": 50,"
                + " \"wave_delay_seconds\": 10 } }]").getFirst().params());
        assertEquals(3, plan.waves());
        assertFalse(plan.nextWaveDue(20, 4, 1));
        assertTrue(plan.nextWaveDue(20, 4, 2), "50 % morts");
        assertTrue(plan.nextWaveDue(200, 4, 0), "délai écoulé");
    }

    @Test
    void continuousRespectsCadenceCapAndStop() {
        WavePlan plan = WavePlan.of(parse("[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8], \"params\": {"
                + " \"trigger\": \"room\", \"mode\": \"continuous\", \"interval_seconds\": 1, \"max_alive\": 2,"
                + " \"total\": 5 } }]").getFirst().params());
        assertFalse(plan.continuousMaySpawn(10, 10, 0, 0, 1), "cadence");
        assertTrue(plan.continuousMaySpawn(20, 20, 1, 1, 1));
        assertFalse(plan.continuousMaySpawn(40, 20, 2, 2, 1), "plafond");
        assertFalse(plan.continuousMaySpawn(200, 20, 0, 5, 1), "total atteint");
        assertTrue(plan.continuousOver(0, 5));
    }

    @Test
    void validatorExplainsWaveProblems() {
        assertProblem("marker_wave_no_zone",
                "[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8] }]");
        assertProblem("marker_wave_no_lever",
                "[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8], \"params\": { \"trigger\": \"lever\" } }]");
        assertProblem("marker_wave_param_needs|interval_seconds|mode: continuous",
                "[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8],"
                        + " \"params\": { \"trigger\": \"room\", \"interval_seconds\": 2 } }]");
        assertProblem("marker_wave_param_needs|waves|mode: waves",
                "[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8],"
                        + " \"params\": { \"trigger\": \"room\", \"waves\": 2 } }]");
        assertProblem("marker_wave_unused_entries|group",
                "[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8], \"params\": { \"trigger\": \"room\","
                        + " \"group\": \"minecraft:zombie\", \"entries\": [{ \"entity\": \"minecraft:husk\" }] } }]");
        assertProblem("marker_wave_never_next",
                "[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8], \"params\": { \"trigger\": \"room\","
                        + " \"mode\": \"waves\", \"next_at_percent\": 0 } }]");
        assertProblem("marker_wave_radius",
                "[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"box\": { \"min\": [1, 5, 1], \"max\": [3, 5, 3] },"
                        + " \"params\": { \"trigger\": \"room\", \"radius\": 4 } }]");
        assertProblem("marker_wave_too_big|41|40",
                "[{ \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8], \"params\": { \"trigger\": \"room\","
                        + " \"entries\": [{ \"entity\": \"minecraft:zombie\", \"count\": 20 },"
                        + " { \"entity\": \"minecraft:husk\", \"count\": 20 }, { \"entity\": \"minecraft:stray\", \"count\": 1 }] } }]");
        // Un levier et une autre vague peuvent viser une vague ; une vague liée à une vague est valide.
        assertTrue(problems("[{ \"id\": \"l\", \"type\": \"lever\", \"pos\": [1, 5, 1], \"links\": [\"w\"] },"
                + " { \"id\": \"w\", \"type\": \"wave_trigger\", \"pos\": [8, 5, 8], \"params\": { \"trigger\": \"lever\" },"
                + " \"links\": [\"v\"] },"
                + " { \"id\": \"v\", \"type\": \"wave_trigger\", \"pos\": [9, 5, 8] }]").isEmpty());
    }

    private static List<Marker> parse(String json) {
        return MarkerParser.parse(JsonParser.parseString(json), "p");
    }

    private static List<String> problems(String json) {
        return MarkerValidator.problems("p", parse(json), 16, 16, 16);
    }

    private static void assertProblem(String expected, String json) {
        List<String> problems = problems(json);
        assertTrue(problems.stream().anyMatch(p -> p.contains(expected)), problems.toString());
    }

    private static void assertReason(String expected, String entries) {
        KitException error = assertThrows(KitException.class, () -> parse("[{ \"id\": \"w\", \"type\": \"wave_trigger\","
                + " \"pos\": [8, 5, 8], \"params\": { \"trigger\": \"room\", \"entries\": [" + entries + "] } }]"));
        assertTrue(error.getMessage().contains(expected), error.getMessage());
    }
}
