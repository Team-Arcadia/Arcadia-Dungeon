package com.arcadia.dungeon.core.admin;

import com.arcadia.dungeon.core.TestData;
import com.arcadia.dungeon.core.admin.ContentOverrides.Kind;
import com.arcadia.dungeon.core.dungeon.Difficulty;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonParser;
import com.arcadia.dungeon.core.dungeon.DungeonWriter;
import com.arcadia.dungeon.core.dungeon.RoomLimits;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.EnemyParser;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.core.generation.GenerationSettings;
import com.arcadia.dungeon.core.json.DataException;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Écriture et relecture des ennemis, des donjons et du fichier de réglages du monde. */
class ContentOverridesTest {

    private static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";
    private static final String SANCTUM = "arcadia_dungeon:sanctum";

    private static EnemyDefinition soldier() {
        return EnemyParser.parse(SOLDIER, TestData.read("dungeon_enemy/sanctum_soldier.json"));
    }

    private static DungeonDefinition sanctum() {
        return DungeonParser.parse(SANCTUM, TestData.read("dungeon/sanctum.json"));
    }

    @Test
    void writersReadBackIdentically() {
        for (String name : new String[] {"sanctum_soldier", "sanctum_marksman", "sanctum_arcanist",
                "sanctum_colossus", "sanctum_regent"}) {
            String id = "arcadia_dungeon:" + name;
            EnemyDefinition enemy = EnemyParser.parse(id, TestData.read("dungeon_enemy/" + name + ".json"));
            assertEquals(enemy, EnemyParser.parse(id, EnemyWriter.write(enemy)), name);
        }
        DungeonDefinition dungeon = sanctum();
        assertEquals(dungeon, DungeonParser.parse(SANCTUM, DungeonWriter.write(dungeon)));
        assertTrue(dungeon.enabled() && dungeon.difficulty().isNormal() && dungeon.rooms().isKit());
    }

    @Test
    void disabledAttackAndDeathRewardsAreRead() {
        JsonObject json = EnemyWriter.json(soldier());
        json.addProperty("xp", 12);
        json.addProperty("loot_chance", 0.25);
        json.getAsJsonArray("attacks").get(1).getAsJsonObject().addProperty("enabled", false);
        EnemyDefinition read = EnemyParser.parse(SOLDIER, json.toString());
        assertEquals(12, read.xp());
        assertEquals(0.25, read.lootChance());
        assertFalse(read.attacks().get(1).enabled());
        assertTrue(read.attacks().get(0).enabled());
    }

    @Test
    void safetyMinimumsAreKept() {
        // anticipation sous le minimum : refusée
        assertThrows(DataException.class, () -> EnemyParser.parse(SOLDIER, attackField("strike",
                "windup_ticks", EnemyAttack.MIN_WINDUP - 1)));
        EnemyParser.parse(SOLDIER, attackField("strike", "windup_ticks", EnemyAttack.MIN_WINDUP));
        // reprise du combo sous son minimum : refusée, même s'il est désactivé
        assertThrows(DataException.class, () -> EnemyParser.parse(SOLDIER, attackField("combo", "recover_ticks",
                EnemyAttack.COMBO_MIN_RECOVER - 1)));
        assertEquals(14, EnemyAttack.minRecover("grab"));
        assertEquals(0, EnemyAttack.minRecover("strike"));
        // valeurs hors bornes
        JsonObject json = EnemyWriter.json(soldier());
        json.addProperty("xp", EnemyDefinition.MAX_XP + 1);
        assertThrows(DataException.class, () -> EnemyParser.parse(SOLDIER, json.toString()));
        json.addProperty("xp", 0);
        json.addProperty("loot_chance", 1.5);
        assertThrows(DataException.class, () -> EnemyParser.parse(SOLDIER, json.toString()));
    }

    private static String attackField(String attack, String field, int value) {
        JsonObject json = EnemyWriter.json(soldier());
        json.getAsJsonArray("attacks").forEach(element -> {
            JsonObject o = element.getAsJsonObject();
            if (o.get("id").getAsString().equals(attack)) {
                o.addProperty(field, value);
            }
        });
        return json.toString();
    }

    @Test
    void difficultyScalesEnemiesBossAndRewards() {
        JsonObject json = DungeonWriter.json(sanctum());
        JsonObject difficulty = new JsonObject();
        difficulty.addProperty("health", 2);
        difficulty.addProperty("damage", 1.5);
        difficulty.addProperty("loot", 2);
        json.add("difficulty", difficulty);
        DungeonDefinition base = sanctum();
        DungeonDefinition hard = DungeonParser.parse(SANCTUM, json.toString());
        assertEquals(new Difficulty(2, 1.5, 2), hard.difficulty());
        assertEquals(base.healthMultiplier(2, 3) * 2, hard.healthMultiplier(2, 3), 1e-9);
        assertEquals(base.damageMultiplier(1, 0) * 1.5, hard.damageMultiplier(1, 0), 1e-9);
        assertEquals(Math.min(1024, base.boss().health() * 2), hard.bossHealth(1), 1e-9);
        assertEquals(base.rewards().xpBoss() * 2, hard.scaledRewards().xpBoss());
        assertEquals(base.rewards().items().get(0).count() * 2, hard.scaledRewards().items().get(0).count());
        assertSame(base.rewards(), base.scaledRewards());
        difficulty.addProperty("health", 0.05);
        assertThrows(DataException.class, () -> DungeonParser.parse(SANCTUM, json.toString()));
    }

    @Test
    void roomLimitsReplaceTheKitsAndAreBounded() {
        JsonObject json = DungeonWriter.json(sanctum());
        JsonObject rooms = new JsonObject();
        rooms.addProperty("min", 6);
        rooms.addProperty("max", 10);
        rooms.addProperty("boss_depth", 3);
        json.add("rooms", rooms);
        json.addProperty("enabled", false);
        DungeonDefinition read = DungeonParser.parse(SANCTUM, json.toString());
        assertFalse(read.enabled());
        GenerationSettings settings = read.rooms().apply(GenerationSettings.DEFAULTS);
        assertEquals(6, settings.minPieces());
        assertEquals(10, settings.maxPieces());
        assertEquals(3, settings.minBossDepth());
        assertEquals(GenerationSettings.DEFAULTS.maxRadius(), settings.maxRadius());
        assertSame(GenerationSettings.DEFAULTS, RoomLimits.KIT.apply(GenerationSettings.DEFAULTS));
        assertEquals(read, DungeonParser.parse(SANCTUM, DungeonWriter.write(read)));
        rooms.addProperty("max", RoomLimits.MAX_PIECES + 1);
        assertThrows(DataException.class, () -> DungeonParser.parse(SANCTUM, json.toString()));
        rooms.addProperty("max", 10);
        rooms.addProperty("boss_depth", 10);
        assertThrows(DataException.class, () -> DungeonParser.parse(SANCTUM, json.toString()));
    }

    @Test
    void fileRoundTripKeepsSetAsideEntries() {
        ContentOverrides overrides = new ContentOverrides();
        assertTrue(overrides.put(soldier()));
        assertTrue(overrides.put(sanctum()));
        String text = overrides.write();
        ContentOverrides.Loaded loaded = ContentOverrides.parse(text);
        assertTrue(loaded.problems().isEmpty(), loaded.problems().toString());
        assertEquals(soldier(), loaded.overrides().enemies().get(SOLDIER));
        assertEquals(sanctum(), loaded.overrides().dungeons().get(SANCTUM));
        // un élément faux est écarté mais réécrit tel quel
        JsonObject root = JsonParser.parseString(text).getAsJsonObject();
        root.getAsJsonObject("enemies").getAsJsonObject(SOLDIER).addProperty("health", -4);
        ContentOverrides.Loaded broken = ContentOverrides.parse(root.toString());
        assertEquals(1, broken.problems().size());
        assertFalse(broken.overrides().enemies().containsKey(SOLDIER));
        assertTrue(broken.overrides().has(Kind.ENEMY, SOLDIER));
        assertTrue(broken.overrides().write().contains("-4"));
        assertTrue(broken.overrides().restore(Kind.ENEMY, SOLDIER));
        assertFalse(broken.overrides().has(Kind.ENEMY, SOLDIER));
        assertThrows(DataException.class, () -> ContentOverrides.parse("{\"schema_version\":1,\"autre\":{}}"));
        assertThrows(DataException.class, () -> ContentOverrides.parse("[]"));
    }

    @Test
    void entriesAreLimited() {
        ContentOverrides overrides = new ContentOverrides();
        EnemyDefinition base = soldier();
        List<EnemyDefinition> many = new ArrayList<>();
        for (int i = 0; i <= ContentOverrides.MAX_ENTRIES; i++) {
            many.add(new EnemyDefinition("arcadia_dungeon:e" + i, base.health(), base.damage(), base.armor(),
                    base.speed(), base.knockback(), base.followRange(), base.attacks()));
        }
        for (int i = 0; i < ContentOverrides.MAX_ENTRIES; i++) {
            assertTrue(overrides.put(many.get(i)));
        }
        assertFalse(overrides.put(many.get(ContentOverrides.MAX_ENTRIES)));
        // remplacer un élément déjà réglé reste permis
        assertTrue(overrides.put(many.get(0)));
    }
}
