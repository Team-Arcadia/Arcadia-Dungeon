package com.arcadia.dungeon.core.enemy;

import com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyParser;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyValidator;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyWriter;
import com.arcadia.dungeon.core.model.BodyShape;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static com.arcadia.dungeon.core.TestData.assertRejected;
import static com.arcadia.dungeon.core.TestData.edit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CustomEnemyParserTest {

    private static final String ID = "arcadia_dungeon:astral_colossus";

    /** L'exemple du plan : un colosse astral à deux phases. */
    private static final String COLOSSUS = """
            {
              "schema_version": 1,
              "name": "Colosse astral",
              "model": "astral_colossus", "scale": 3.0, "box_width": 1.6, "box_height": 3.2,
              "health": 900, "damage": 14, "armor": 8, "speed": 0.22, "knockback_resistance": 1.0, "follow_range": 40,
              "xp": 200, "loot_chance": 1.0,
              "movement": { "style": "melee", "keep": [2.0, 4.0], "strafe": false, "turn_speed": 6 },
              "attacks": [
                { "id": "slam", "action": "astral_slam", "windup_ticks": 30, "recover_ticks": 20, "cooldown_ticks": 80,
                  "range": [0, 6], "weight": 3, "phases": [1, 2], "needs_sight": true, "clip": "attack_slam" },
                { "id": "stomp", "windup_ticks": 12, "recover_ticks": 10, "cooldown_ticks": 40, "range": [0, 3] }
              ],
              "boss": {
                "bar": "blue", "intro_clip": "intro",
                "phases": [
                  { "at": 0.5, "clip": "roar", "clip_ticks": 60, "invulnerable_ticks": 60,
                    "reinforcements": [ { "entity": "arcadia_dungeon:sanctum_soldier", "count": 3 } ],
                    "speed_factor": 1.2 }
                ]
              }
            }
            """;

    private static CustomEnemyDefinition parse(String json) {
        return CustomEnemyParser.parse(ID, json);
    }

    @Test
    void readsTheColossus() {
        CustomEnemyDefinition d = parse(COLOSSUS);
        assertEquals("Colosse astral", d.name());
        assertEquals(new BodyShape(3, 1.6, 3.2), d.body());
        assertEquals(CustomEnemyDefinition.Style.MELEE, d.movement().style());
        assertEquals(2, d.phaseCount());
        assertEquals("custom:" + ID, d.key());
        CustomEnemyDefinition.Attack slam = d.attack("slam").orElseThrow();
        assertEquals("astral_slam", slam.action());
        assertEquals(3, slam.weight());
        assertEquals(List.of(1, 2), slam.phases());
        assertTrue(slam.needsSight());
        CustomEnemyDefinition.Attack stomp = d.attack("stomp").orElseThrow();
        assertFalse(stomp.hasAction());
        assertEquals("attack_stomp", stomp.clipOrDefault());
        assertEquals(1, stomp.weight());
        assertTrue(stomp.inPhase(2));
        assertEquals(3, d.boss().totalReinforcements());
        assertTrue(CustomEnemyValidator.problems(d).isEmpty());
    }

    @Test
    void roundTrip() {
        CustomEnemyDefinition d = parse(COLOSSUS);
        CustomEnemyDefinition again = parse(CustomEnemyWriter.write(d));
        assertEquals(d, again);
        assertEquals(CustomEnemyWriter.write(d), CustomEnemyWriter.write(again));
    }

    @Test
    void roundTripWithoutBossNorMovement() {
        String json = edit(edit(COLOSSUS, "\"movement\": { \"style\": \"melee\", \"keep\": [2.0, 4.0], "
                + "\"strafe\": false, \"turn_speed\": 6 },", ""), "\"phases\": [1, 2], ", "");
        json = json.substring(0, json.indexOf(",\n  \"boss\"")) + "\n}";
        CustomEnemyDefinition d = parse(json);
        assertFalse(d.isBoss());
        assertEquals(1, d.phaseCount());
        assertEquals(CustomEnemyDefinition.Movement.DEFAULT, d.movement());
        assertEquals(d, parse(CustomEnemyWriter.write(d)));
    }

    @Test
    void refusesStatisticsOutOfBounds() {
        assertRejected("health", () -> parse(edit(COLOSSUS, "\"health\": 900", "\"health\": 5000")));
        assertRejected("damage", () -> parse(edit(COLOSSUS, "\"damage\": 14", "\"damage\": -1")));
        assertRejected("armor", () -> parse(edit(COLOSSUS, "\"armor\": 8", "\"armor\": 31")));
        assertRejected("speed", () -> parse(edit(COLOSSUS, "\"speed\": 0.22", "\"speed\": 2")));
        assertRejected("knockback_resistance",
                () -> parse(edit(COLOSSUS, "\"knockback_resistance\": 1.0", "\"knockback_resistance\": 1.5")));
        assertRejected("follow_range", () -> parse(edit(COLOSSUS, "\"follow_range\": 40", "\"follow_range\": 2")));
        assertRejected("xp", () -> parse(edit(COLOSSUS, "\"xp\": 200", "\"xp\": 1001")));
        assertRejected("loot_chance", () -> parse(edit(COLOSSUS, "\"loot_chance\": 1.0", "\"loot_chance\": 2")));
        assertRejected("enemy_model_invalid", () -> parse(edit(COLOSSUS, "\"astral_colossus\"", "\"Bad Model\"")));
        assertRejected("custom_enemy_name", () -> parse(edit(COLOSSUS, "\"Colosse astral\"", "\" \"")));
        assertRejected("json_field_unknown", () -> parse(edit(COLOSSUS, "\"xp\": 200", "\"xp\": 200, \"hp\": 1")));
    }

    @Test
    void refusesAttacksOutOfBounds() {
        assertRejected("custom_enemy_attack_count", () -> parse(COLOSSUS.replaceAll(
                "(?s)\"attacks\": \\[.*?\\n  \\],", "\"attacks\": [],")));
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 13; i++) {
            many.append(i == 0 ? "" : ",").append("{ \"id\": \"a").append(i)
                    .append("\", \"windup_ticks\": 10, \"recover_ticks\": 0, \"cooldown_ticks\": 0, \"range\": [0, 2] }");
        }
        assertRejected("custom_enemy_attack_count", () -> parse(COLOSSUS.replaceAll(
                "(?s)\"attacks\": \\[.*?\\n  \\],", "\"attacks\": [" + many + "],")));
        assertRejected("windup_ticks", () -> parse(edit(COLOSSUS, "\"windup_ticks\": 30", "\"windup_ticks\": 5")));
        assertRejected("windup_ticks", () -> parse(edit(COLOSSUS, "\"windup_ticks\": 30", "\"windup_ticks\": 401")));
        assertRejected("custom_enemy_pair_range", () -> parse(edit(COLOSSUS, "[0, 6]", "[0, 49]")));
        assertRejected("custom_enemy_pair_range", () -> parse(edit(COLOSSUS, "[0, 6]", "[-1, 6]")));
        assertRejected("custom_enemy_pair_range", () -> parse(edit(COLOSSUS, "[0, 6]", "[7, 6]")));
        assertRejected("custom_enemy_pair", () -> parse(edit(COLOSSUS, "[0, 6]", "[6]")));
        assertRejected("weight", () -> parse(edit(COLOSSUS, "\"weight\": 3", "\"weight\": 0")));
        assertRejected("weight", () -> parse(edit(COLOSSUS, "\"weight\": 3", "\"weight\": 101")));
        assertRejected("custom_enemy_attack_phase", () -> parse(edit(COLOSSUS, "[1, 2]", "[1, 3]")));
        assertRejected("custom_enemy_attack_phase", () -> parse(edit(COLOSSUS, "[1, 2]", "[1, 1]")));
        assertRejected("enemy_attack_duplicate", () -> parse(edit(COLOSSUS, "\"id\": \"stomp\"", "\"id\": \"slam\"")));
        assertRejected("custom_enemy_action_invalid",
                () -> parse(edit(COLOSSUS, "\"astral_slam\"", "\"Astral Slam\"")));
        assertRejected("custom_enemy_clip_invalid", () -> parse(edit(COLOSSUS, "\"attack_slam\"", "\"a-b\"")));
        assertRejected("custom_enemy_style", () -> parse(edit(COLOSSUS, "\"melee\"", "\"flying\"")));
        assertRejected("custom_enemy_bar", () -> parse(edit(COLOSSUS, "\"blue\"", "\"black\"")));
    }

    @Test
    void phaseThresholdsMustDescendInsideZeroOne() {
        String two = edit(COLOSSUS, "\"speed_factor\": 1.2 }", "\"speed_factor\": 1.2 }, { \"at\": 0.25 }");
        assertEquals(3, parse(two).phaseCount());
        assertRejected("custom_enemy_phase_order",
                () -> parse(edit(COLOSSUS, "\"speed_factor\": 1.2 }", "\"speed_factor\": 1.2 }, { \"at\": 0.6 }")));
        assertRejected("custom_enemy_phase_order",
                () -> parse(edit(COLOSSUS, "\"speed_factor\": 1.2 }", "\"speed_factor\": 1.2 }, { \"at\": 0.5 }")));
        assertRejected("custom_enemy_threshold", () -> parse(edit(COLOSSUS, "\"at\": 0.5", "\"at\": 1")));
        assertRejected("custom_enemy_threshold", () -> parse(edit(COLOSSUS, "\"at\": 0.5", "\"at\": 0")));
        String five = edit(COLOSSUS, "\"speed_factor\": 1.2 }", "\"speed_factor\": 1.2 }, { \"at\": 0.4 }, "
                + "{ \"at\": 0.3 }, { \"at\": 0.2 }, { \"at\": 0.1 }");
        assertRejected("custom_enemy_phase_count", () -> parse(five));
    }

    @Test
    void reinforcementsAreBounded() {
        assertRejected("custom_enemy_phase_reinforcements", () -> parse(edit(COLOSSUS, "\"count\": 3 }",
                "\"count\": 5 }, { \"entity\": \"arcadia_dungeon:sanctum_marksman\", \"count\": 4 }")));
        assertRejected("count", () -> parse(edit(COLOSSUS, "\"count\": 3", "\"count\": 0")));
        assertRejected("custom_enemy_entity_invalid",
                () -> parse(edit(COLOSSUS, "\"arcadia_dungeon:sanctum_soldier\"", "\"Soldier\"")));
        String phase = "{ \"at\": %s, \"reinforcements\": [ { \"entity\": \"minecraft:zombie\", \"count\": 8 } ] }";
        String full = edit(COLOSSUS, "\"speed_factor\": 1.2 }", "\"speed_factor\": 1.2 }, "
                + phase.formatted("0.4") + ", " + phase.formatted("0.3") + ", " + phase.formatted("0.2"));
        assertRejected("custom_enemy_reinforcements", () -> parse(full));
    }

    @Test
    void sizeIsCappedAtTwelveHighSixWide() {
        // 3,2 × 4 = 12,8 blocs de haut
        assertRejected("custom_enemy_height", () -> parse(edit(COLOSSUS, "\"scale\": 3.0", "\"scale\": 4.0")));
        // 2 × 3 = 6 de large, 4 × 3 = 12 de haut : juste au plafond
        CustomEnemyDefinition edge = parse(edit(edit(COLOSSUS, "\"box_width\": 1.6", "\"box_width\": 2"),
                "\"box_height\": 3.2", "\"box_height\": 4"));
        assertEquals(12, edge.effectiveHeight(), 1e-9);
        assertEquals(6, edge.effectiveWidth(), 1e-9);
        assertRejected("custom_enemy_width", () -> parse(edit(COLOSSUS, "\"box_width\": 1.6", "\"box_width\": 2.1")));
        assertNull(CustomEnemyValidator.sizeProblem(new BodyShape(3, 1.6, 3.2)));
        assertTrue(CustomEnemyValidator.sizeProblem(new BodyShape(4, 2, 2)).startsWith("custom_enemy_width"));
    }

    @Test
    void validatorJudgesPublishedContent() {
        CustomEnemyDefinition d = parse(COLOSSUS);
        Map<String, CustomEnemyValidator.EnemyKind> enemies = Map.of(
                "arcadia_dungeon:sanctum_soldier", CustomEnemyValidator.EnemyKind.ENEMY,
                "arcadia_dungeon:sanctum_regent", CustomEnemyValidator.EnemyKind.BOSS,
                "custom:arcadia_dungeon:titan", CustomEnemyValidator.EnemyKind.BOSS);
        assertTrue(CustomEnemyValidator.problems(d, content(true, true, enemies)).isEmpty());

        List<String> missing = CustomEnemyValidator.problems(d, content(false, false, enemies));
        assertTrue(missing.stream().anyMatch(p -> p.startsWith("custom_enemy_model_missing")), missing.toString());
        assertTrue(missing.stream().anyMatch(p -> p.startsWith("custom_enemy_action_missing|slam")), missing.toString());

        for (String entity : List.of("arcadia_dungeon:sanctum_regent", "custom:arcadia_dungeon:titan", "custom:" + ID)) {
            CustomEnemyDefinition boss = parse(edit(COLOSSUS, "\"arcadia_dungeon:sanctum_soldier\"", "\"" + entity + "\""));
            List<String> problems = CustomEnemyValidator.problems(boss, content(true, true, enemies));
            assertTrue(problems.stream().anyMatch(p -> p.startsWith("custom_enemy_entity_boss")), entity);
        }
        CustomEnemyDefinition unknown = parse(edit(COLOSSUS, "\"arcadia_dungeon:sanctum_soldier\"", "\"mod:nobody\""));
        assertTrue(CustomEnemyValidator.problems(unknown, content(true, true, enemies)).stream()
                .anyMatch(p -> p.startsWith("custom_enemy_entity_missing")));
    }

    @Test
    void validatorRepeatsInternalRulesForBuiltDefinitions() {
        CustomEnemyDefinition d = parse(COLOSSUS);
        CustomEnemyDefinition.Phase low = new CustomEnemyDefinition.Phase(0.7, "", 0, 0, List.of(), 1);
        CustomEnemyDefinition wrong = new CustomEnemyDefinition(d.id(), d.name(), d.model(), new BodyShape(4, 2, 4),
                d.health(), d.damage(), d.armor(), d.speed(), d.knockback(), d.followRange(), d.xp(), d.lootChance(),
                d.movement(), d.attacks(), new CustomEnemyDefinition.Boss("red", "",
                List.of(d.boss().phases().get(0), low)));
        List<String> problems = CustomEnemyValidator.problems(wrong);
        assertTrue(problems.stream().anyMatch(p -> p.startsWith("custom_enemy_height")), problems.toString());
        assertTrue(problems.stream().anyMatch(p -> p.startsWith("custom_enemy_phase_order")), problems.toString());
    }

    private static CustomEnemyValidator.Content content(boolean model, boolean action,
                                                        Map<String, CustomEnemyValidator.EnemyKind> enemies) {
        return new CustomEnemyValidator.Content() {
            @Override
            public boolean modelPublished(String id) {
                return model;
            }

            @Override
            public boolean actionPublished(String id) {
                return action;
            }

            @Override
            public CustomEnemyValidator.EnemyKind enemy(String key) {
                return enemies.get(key);
            }
        };
    }
}
