package com.arcadia.dungeon.core.dungeon;

import com.arcadia.dungeon.core.TestData;
import org.junit.jupiter.api.Test;

import static com.arcadia.dungeon.core.TestData.assertRejected;
import static com.arcadia.dungeon.core.TestData.edit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AtmosphereParserTest {

    private static final String PEAKS = "\"atmosphere\": { \"sky\": \"peaks\", \"fog_color\": \"#8C96AA\","
            + " \"fog_start\": 32, \"fog_end\": 180, \"sky_top\": \"#141B2E\", \"sky_horizon\": \"#D08A52\","
            + " \"ambient_particles\": \"snow\", \"altitude_fog\": true },\n  \"kit\":";

    private static String with(String block) {
        return edit(TestData.dungeonJson(), "\"kit\":", block);
    }

    @Test
    void aDungeonWithoutTheBlockKeepsTheUsualRendering() {
        assertSame(Atmosphere.NONE, TestData.bundledDungeon().atmosphere());
        assertFalse(DungeonWriter.json(TestData.bundledDungeon()).has("atmosphere"));
    }

    @Test
    void readsTheBlock() {
        Atmosphere a = TestData.dungeon(with(PEAKS)).atmosphere();
        assertEquals(Atmosphere.SKY_PEAKS, a.sky());
        assertEquals(0x8C96AA, a.fogColor());
        assertEquals(32, a.fogStart());
        assertEquals(180, a.fogEnd());
        assertEquals(0x141B2E, a.skyTop());
        assertEquals(0xD08A52, a.skyHorizon());
        assertEquals(Atmosphere.PARTICLES_SNOW, a.ambientParticles());
        assertTrue(a.altitudeFog());
    }

    @Test
    void onlyTheSkyIsRequired() {
        Atmosphere a = TestData.dungeon(with("\"atmosphere\": { \"sky\": \"none\" },\n  \"kit\":")).atmosphere();
        assertFalse(a.isNone());
        assertEquals(Atmosphere.PARTICLES_NONE, a.ambientParticles());
        assertTrue(a.fogEnd() > a.fogStart());
    }

    @Test
    void writesWhatItReads() {
        DungeonDefinition d = TestData.dungeon(with(PEAKS));
        assertEquals(d, TestData.dungeon(DungeonWriter.write(d)));
    }

    @Test
    void rejectsOutOfBounds() {
        assertRejected("atmosphere_sky", () -> TestData.dungeon(with(PEAKS.replace("\"peaks\"", "\"rain\""))));
        assertRejected("ambient_particles", () -> TestData.dungeon(with(PEAKS.replace("\"snow\"", "\"ash\""))));
        assertRejected("fog_start", () -> TestData.dungeon(with(PEAKS.replace("\"fog_end\": 180", "\"fog_end\": 10"))));
        assertRejected("fog_start", () -> TestData.dungeon(with(PEAKS.replace("180", "9000"))));
        assertRejected("atmosphere_color", () -> TestData.dungeon(with(PEAKS.replace("#8C96AA", "bleu"))));
    }
}
