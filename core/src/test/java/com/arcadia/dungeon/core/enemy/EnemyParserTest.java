package com.arcadia.dungeon.core.enemy;

import com.arcadia.dungeon.core.TestData;
import org.junit.jupiter.api.Test;

import static com.arcadia.dungeon.core.TestData.assertRejected;
import static com.arcadia.dungeon.core.TestData.edit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EnemyParserTest {

    private static final String[] BUNDLED = {"sanctum_soldier", "sanctum_marksman", "sanctum_arcanist",
            "sanctum_colossus", "sanctum_regent"};

    private static String json(String name) {
        return TestData.read("dungeon_enemy/" + name + ".json");
    }

    private static EnemyDefinition parse(String text) {
        return EnemyParser.parse("arcadia_dungeon:sanctum_soldier", text);
    }

    @Test
    void readsEveryBundledEnemy() {
        for (String name : BUNDLED) {
            EnemyDefinition enemy = EnemyParser.parse("arcadia_dungeon:" + name, json(name));
            assertTrue(enemy.health() > 0 && !enemy.attacks().isEmpty(), name);
            for (EnemyAttack attack : enemy.attacks()) {
                assertTrue(attack.windupTicks() >= 1, name + " " + attack.id());
            }
        }
    }

    @Test
    void readsTheSoldier() {
        EnemyDefinition soldier = parse(json("sanctum_soldier"));
        assertEquals(26, soldier.health());
        assertEquals(5, soldier.attacks().size());
        EnemyAttack strike = soldier.attack("strike").orElseThrow();
        assertEquals(12, strike.windupTicks());
        assertEquals(24, strike.totalTicks());
        assertTrue(soldier.attack("absent").isEmpty());
    }

    @Test
    void theBossHasFourAttacksAndItsEruptions() {
        EnemyDefinition boss = EnemyParser.parse("arcadia_dungeon:sanctum_regent", json("sanctum_regent"));
        for (String name : new String[] {"slam", "charge", "volley", "summon", "eruption"}) {
            assertTrue(boss.attack(name).isPresent(), name);
        }
    }

    @Test
    void rejectsOutOfBoundsValues() {
        assertRejected("health", () -> parse(edit(json("sanctum_soldier"), "\"health\": 26", "\"health\": 0")));
        assertRejected("speed", () -> parse(edit(json("sanctum_soldier"), "\"speed\": 0.26", "\"speed\": 3")));
        assertRejected("windup_ticks", () -> parse(edit(json("sanctum_soldier"), "\"windup_ticks\": 12",
                "\"windup_ticks\": 0")));
        assertRejected("windup_ticks", () -> parse(edit(json("sanctum_soldier"), "\"windup_ticks\": 12",
                "\"windup_ticks\": 9000")));
    }

    @Test
    void theComboKeepsRoomForItsLastHits() {
        assertRejected("recover_ticks", () -> parse(edit(json("sanctum_soldier"), "\"recover_ticks\": 34",
                "\"recover_ticks\": " + (EnemyAttack.COMBO_MIN_RECOVER - 1))));
        parse(edit(json("sanctum_soldier"), "\"recover_ticks\": 34", "\"recover_ticks\": " + EnemyAttack.COMBO_MIN_RECOVER));
    }

    @Test
    void rejectsDuplicatedAttacksAndUnknownFields() {
        assertRejected("enemy_attack_duplicate", () -> parse(edit(json("sanctum_soldier"), "\"id\": \"sweep\"", "\"id\": \"strike\"")));
        assertRejected("bonus", () -> parse(edit(json("sanctum_soldier"), "\"health\": 26", "\"health\": 26, \"bonus\": 1")));
        assertRejected("json_schema_unsupported|2", () -> parse(edit(json("sanctum_soldier"), "\"schema_version\": 1",
                "\"schema_version\": 2")));
    }
}
