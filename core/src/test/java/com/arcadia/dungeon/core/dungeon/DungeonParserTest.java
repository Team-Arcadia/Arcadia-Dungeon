package com.arcadia.dungeon.core.dungeon;

import com.arcadia.dungeon.core.TestData;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static com.arcadia.dungeon.core.TestData.assertRejected;
import static com.arcadia.dungeon.core.TestData.edit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DungeonParserTest {

    private static void rejects(String from, String to, String expected) {
        String json = edit(TestData.dungeonJson(), from, to);
        assertRejected(expected, () -> TestData.dungeon(json));
    }

    @Test
    void readsTheBundledDungeon() {
        DungeonDefinition dungeon = TestData.bundledDungeon();
        assertEquals("arcadia_dungeon:test", dungeon.id());
        assertEquals("arcadia_dungeon:test", dungeon.kit());
        assertEquals(new PlayerRange(1, 4), dungeon.players());
        assertEquals(3, dungeon.lives());
        assertEquals(100, dungeon.respawnDelayTicks());
        assertEquals(36_000, dungeon.maxDurationTicks());
        assertEquals(3, dungeon.mobGroups().size());
        assertEquals("minecraft:husk", dungeon.boss().entity());
        assertEquals(2, dungeon.boss().phaseTwo().effects().size());
        assertEquals(1, dungeon.boss().phaseTwo().reinforcements().size());
        assertEquals(15, dungeon.rewards().xpPerRoom());
        assertEquals(0.5, dungeon.rewards().defeatXpFraction());
        assertEquals(new ItemReward("minecraft:emerald", 4), dungeon.rewards().items().get(0));
        assertTrue(dungeon.players().contains(1));
        assertFalse(dungeon.players().contains(5));
        assertFalse(dungeon.players().contains(0));
    }

    @Test
    void multipliersGrowWithPlayersAndDepth() {
        DungeonDefinition dungeon = TestData.bundledDungeon();
        assertEquals(1.0, dungeon.healthMultiplier(1, 0), 1e-9);
        assertEquals(1.0 + 0.25 * 3 + 0.03 * 5, dungeon.healthMultiplier(4, 5), 1e-9);
        assertEquals(1.0 + 0.05 + 0.02 * 2, dungeon.damageMultiplier(2, 2), 1e-9);
        assertEquals(3, dungeon.mobCount(3, 1, 0));
        assertEquals(6, dungeon.mobCount(3, 4, 0));
        assertEquals(4, dungeon.mobCount(3, 1, 10));
        assertEquals(1, dungeon.mobCount(1, 1, 0));
        assertEquals(160, dungeon.bossHealth(1), 1e-9);
        assertEquals(280, dungeon.bossHealth(4), 1e-9);
        assertEquals(7 * 1.15, dungeon.bossDamage(4), 1e-9);
    }

    @Test
    void bossHealthStaysWithinTheAttributeLimit() {
        DungeonDefinition dungeon = TestData.dungeon(
                edit(TestData.dungeonJson(), "\"health\": 160", "\"health\": 1000"));
        assertEquals(1024, dungeon.bossHealth(4));
    }

    @Test
    void phaseTwoStartsAtTheThreshold() {
        PhaseTwo phase = TestData.bundledDungeon().boss().phaseTwo();
        assertFalse(phase.isReached(81, 160));
        assertTrue(phase.isReached(80, 160));
    }

    @Test
    void roomGroupsDependOnlyOnSeedAndRoom() {
        DungeonDefinition dungeon = TestData.bundledDungeon();
        Set<MobGroup> seen = new HashSet<>();
        for (int room = 0; room < 100; room++) {
            MobGroup group = dungeon.mobGroup(42, room);
            assertEquals(group, TestData.bundledDungeon().mobGroup(42, room));
            seen.add(group);
        }
        assertEquals(new HashSet<>(dungeon.mobGroups()), seen);
    }

    @Test
    void blocksListedCommandsWhateverTheirForm() {
        DungeonDefinition dungeon = TestData.bundledDungeon();
        assertTrue(dungeon.blocksCommand("tp Steve"));
        assertTrue(dungeon.blocksCommand("/home"));
        assertTrue(dungeon.blocksCommand("  /minecraft:teleport 0 0 0"));
        assertTrue(dungeon.blocksCommand("SPAWN"));
        assertFalse(dungeon.blocksCommand("arcadia_dungeon leave"));
        assertFalse(dungeon.blocksCommand("msg Steve tp"));
        assertFalse(dungeon.blocksCommand("tpx"));
        assertFalse(dungeon.blocksCommand(""));
        assertFalse(dungeon.blocksCommand("/"));
    }

    @Test
    void rejectsBadStructure() {
        assertRejected("json_unreadable", () -> TestData.dungeon("{ pas du json"));
        rejects("\"schema_version\": 1", "\"schema_version\": 7", "json_schema_unsupported|7");
        rejects("\"lives\": 3,", "", "lives");
        rejects("\"lives\": 3", "\"lives\": null", "lives");
        rejects("\"lives\": 3", "\"lives\": 3, \"commands\": []", "json_field_unknown|commands");
        rejects("\"xp_boss\": 100", "\"xp_boss\": \"100\"", "rewards.xp_boss");
        rejects("\"min\": 1", "\"min\": 1, \"avg\": 2", "players.avg");
        rejects("\"tp\", ", "5, ", "blocked_commands[0]");
    }

    @Test
    void rejectsBadRules() {
        rejects("\"min\": 1", "\"min\": 0", "players");
        rejects("\"max\": 4", "\"max\": 5", "players");
        rejects("\"min\": 1, \"max\": 4", "\"min\": 3, \"max\": 2", "players");
        rejects("\"lives\": 3", "\"lives\": 0", "lives");
        rejects("\"respawn_delay_seconds\": 5", "\"respawn_delay_seconds\": -5", "respawn_delay_seconds");
        rejects("\"max_duration_seconds\": 1800", "\"max_duration_seconds\": 0", "max_duration_seconds");
        rejects("\"tp\", ", "\"/tp\", ", "blocked_commands");
        rejects("\"kit\": \"arcadia_dungeon:test\"", "\"kit\": \"test\"", "kit");
    }

    @Test
    void rejectsBadMobs() {
        String empty = TestData.dungeonJson().replaceAll("(?s)\"mob_groups\": \\[.*?\\],", "\"mob_groups\": [],");
        assertRejected("mob_groups", () -> TestData.dungeon(empty));
        rejects("minecraft:skeleton", "skeleton", "skeleton");
        rejects("\"count\": 3, \"weight\": 10", "\"count\": 0, \"weight\": 10", "count");
        rejects("\"count\": 3, \"weight\": 10", "\"count\": 3, \"weight\": 0", "weight");
        rejects("\"count\": 0.35", "\"count\": -1", "per_extra_player");
        rejects("\"count\": 0.04", "\"count\": 11", "per_depth");
    }

    @Test
    void rejectsABadBoss() {
        rejects("minecraft:husk", "husk", "boss");
        rejects("\"health\": 160", "\"health\": 0", "health");
        rejects("\"damage\": 7", "\"damage\": -1", "damage");
        rejects("\"scale\": 1.8", "\"scale\": 40", "scale");
        rejects("\"health_threshold\": 0.5", "\"health_threshold\": 1", "health_threshold");
        rejects("minecraft:speed", "speed", "speed");
        rejects("\"minecraft:speed\", \"amplifier\": 0", "\"minecraft:speed\", \"amplifier\": 300", "amplifier");
        rejects("\"minecraft:zombie\", \"count\": 2 }", "\"minecraft:zombie\", \"count\": 99 }", "count");
    }

    @Test
    void rejectsBadRewards() {
        rejects("\"xp_per_room\": 15", "\"xp_per_room\": -1", "rewards_xp");
        rejects("\"defeat_xp_fraction\": 0.5", "\"defeat_xp_fraction\": 1.5", "defeat_xp_fraction");
        rejects("minecraft:diamond", "diamond", "diamond");
        rejects("\"minecraft:emerald\", \"count\": 4", "\"minecraft:emerald\", \"count\": 0", "count");
    }

    @Test
    void acceptsEmptyOptionalLists() {
        String json = TestData.dungeonJson()
                .replaceAll("(?s)\"items\": \\[.*?\\]", "\"items\": []")
                .replaceAll("(?s)\"blocked_commands\": \\[.*?\\]", "\"blocked_commands\": []");
        DungeonDefinition dungeon = TestData.dungeon(json);
        assertTrue(dungeon.rewards().items().isEmpty());
        assertFalse(dungeon.blocksCommand("tp"));
    }
}
