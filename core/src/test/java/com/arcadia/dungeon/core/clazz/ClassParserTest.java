package com.arcadia.dungeon.core.clazz;

import com.arcadia.dungeon.core.TestData;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static com.arcadia.dungeon.core.TestData.assertRejected;
import static com.arcadia.dungeon.core.TestData.edit;
import static org.junit.jupiter.api.Assertions.assertEquals;

class ClassParserTest {

    private static void rejects(String name, String from, String to, String expected) {
        String json = edit(TestData.classJson(name), from, to);
        assertRejected(expected, () -> ClassParser.parse("arcadia_dungeon:" + name, json));
    }

    @Test
    void shipsExactlyTheFourClasses() throws IOException {
        try (Stream<Path> files = Files.list(TestData.directory("dungeon_class"))) {
            assertEquals(List.of("engineer.json", "guardian.json", "hunter.json", "mage.json"),
                    files.map(f -> f.getFileName().toString()).sorted().toList());
        }
    }

    @ParameterizedTest
    @CsvSource({
            "guardian, STURDY, CHARGE, WARD",
            "mage, FOCUS, BOLT, HEALING_CIRCLE",
            "engineer, TINKER, TURRET, SLOW_BOMB",
            "hunter, FAMILIAR, VOLLEY, POUNCE"
    })
    void readsTheBundledClasses(String name, PassiveEffect passive, SkillEffect first, SkillEffect second) {
        ClassDefinition definition = TestData.bundledClass(name);
        assertEquals("arcadia_dungeon:" + name, definition.id());
        assertEquals("arcadia_dungeon.class." + name + ".name", definition.nameKey());
        assertEquals("arcadia_dungeon.class." + name + ".description", definition.descriptionKey());
        assertEquals(passive, definition.passive().effect());
        assertEquals(first, definition.skill(0).effect());
        assertEquals(second, definition.skill(1).effect());
        assertEquals("arcadia_dungeon.skill." + first.id() + ".name", definition.skill(0).nameKey());
        assertEquals("arcadia_dungeon.skill." + passive.id() + ".description",
                definition.passive().descriptionKey());
    }

    @Test
    void readsValuesAndConvertsSecondsToTicks() {
        ClassDefinition guardian = TestData.bundledClass("guardian");
        assertEquals(26, guardian.stats().health());
        assertEquals(160, guardian.skill(0).cooldownTicks());
        assertEquals(10, guardian.skill(0).ticks("duration_seconds"));
        assertEquals(30, guardian.skill(0).cost());
        assertEquals(6, guardian.skill(0).param("damage"));
        assertEquals(new KitEntry("arcadia_dungeon:guardian_hammer", 1, ItemSlot.parse("hotbar.0")), guardian.kit().get(0));
    }

    @Test
    void statsGrowWithLevels() {
        ClassStats stats = TestData.bundledClass("guardian").stats();
        assertEquals(26, stats.healthAt(1));
        assertEquals(44, stats.healthAt(10));
        assertEquals(100, stats.energyAt(1));
        assertEquals(118, stats.energyAt(10));
    }

    @Test
    void focusRegeneratesFaster() {
        assertEquals(9, TestData.bundledClass("mage").energyRegenPerSecond(), 1e-9);
        assertEquals(5, TestData.bundledClass("guardian").energyRegenPerSecond(), 1e-9);
    }

    @Test
    void tinkerShortensCooldowns() {
        ClassDefinition engineer = TestData.bundledClass("engineer");
        assertEquals(400, engineer.cooldownTicks(0));
        assertEquals(192, engineer.cooldownTicks(1));
        assertEquals(30, TestData.bundledClass("mage").cooldownTicks(0));
    }

    @Test
    void mapsSlotsToThePlayerInventory() {
        assertEquals(0, ItemSlot.parse("hotbar.0").containerIndex());
        assertEquals(8, ItemSlot.parse("hotbar.8").containerIndex());
        assertEquals(9, ItemSlot.parse("inventory.0").containerIndex());
        assertEquals(35, ItemSlot.parse("inventory.26").containerIndex());
        assertEquals(36, ItemSlot.parse("feet").containerIndex());
        assertEquals(37, ItemSlot.parse("legs").containerIndex());
        assertEquals(38, ItemSlot.parse("chest").containerIndex());
        assertEquals(39, ItemSlot.parse("head").containerIndex());
        assertEquals(40, ItemSlot.parse("offhand").containerIndex());
    }

    @ParameterizedTest
    @CsvSource({"hotbar", "hotbar.9", "hotbar.-1", "hotbar.x", "inventory.27", "head.0", "belt", "HEAD"})
    void rejectsBadSlots(String slot) {
        assertRejected("class_slot_", () -> ItemSlot.parse(slot));
    }

    @Test
    void rejectsUnreadableFiles() {
        assertRejected("json_unreadable", () -> ClassParser.parse("a:b", "{ pas du json"));
        assertRejected("json_unreadable", () -> ClassParser.parse("a:b", "[]"));
        assertRejected("json_unreadable", () -> ClassParser.parse("a:b", ""));
    }

    @Test
    void rejectsBadStructure() {
        rejects("guardian", "\"schema_version\": 1", "\"schema_version\": 2", "json_schema_unsupported|2");
        rejects("guardian", "\"schema_version\": 1,", "", "schema_version");
        rejects("guardian", "\"health\": 26, ", "", "stats.health");
        rejects("guardian", "\"health\": 26", "\"health\": \"26\"", "stats.health");
        rejects("guardian", "\"count\": 16", "\"count\": 1.5", "kit[1].count");
        rejects("guardian", "\"count\": 16", "\"count\": 16, \"nbt\": 1", "json_field_unknown|kit[1].nbt");
        rejects("guardian", "\"schema_version\": 1,", "\"schema_version\": 1, \"icon\": \"x\",", "icon");
        rejects("guardian", "\"effect\": \"charge\"", "\"effect\": 4", "skills[0].effect");
        rejects("guardian", "\"stats\": {", "\"stats\": [], \"x\": {", "stats");
    }

    @Test
    void rejectsBadStats() {
        rejects("guardian", "\"health\": 26", "\"health\": 0", "health");
        rejects("guardian", "\"health_per_level\": 2", "\"health_per_level\": 200", "health_per_level");
        rejects("guardian", "\"energy_regen\": 5", "\"energy_regen\": 0", "energy_regen");
        rejects("guardian", "\"energy_per_level\": 2", "\"energy_per_level\": -1", "energy_per_level");
        rejects("guardian", "\"energy\": 100", "\"energy\": 1e400", "stats.energy");
    }

    @Test
    void rejectsBadKits() {
        rejects("guardian", "arcadia_dungeon:guardian_hammer", "guardian_hammer", "guardian_hammer");
        rejects("guardian", "\"count\": 16", "\"count\": 0", "count");
        rejects("guardian", "\"slot\": \"hotbar.8\"", "\"slot\": \"hotbar.0\"", "class_item_slot_taken");
        String empty = TestData.classJson("guardian").replaceAll("(?s)\"kit\": \\[.*?\\],", "\"kit\": [],");
        assertRejected("class_kit_empty", () -> ClassParser.parse("arcadia_dungeon:guardian", empty));
    }

    @Test
    void rejectsBadSkills() {
        rejects("guardian", "\"effect\": \"charge\"", "\"effect\": \"dash\"", "dash");
        rejects("guardian", "\"effect\": \"sturdy\"", "\"effect\": \"stone\"", "stone");
        rejects("guardian", "\"damage\": 6, ", "", "class_param_missing|damage");
        rejects("guardian", "\"damage\": 6", "\"damage\": 6, \"fire\": 1", "class_param_unknown|fire");
        rejects("guardian", "\"damage\": 6", "\"damage\": -6", "damage");
        rejects("guardian", "\"damage\": 6", "\"damage\": true", "damage");
        rejects("guardian", "\"amplifier\": 0", "\"amplifier\": 0.5", "amplifier");
        rejects("guardian", "\"knockback_resistance\": 0.4", "\"knockback_resistance\": 2", "knockback_resistance");
        rejects("mage", "\"regen_multiplier\": 1.5", "\"regen_multiplier\": 0.5", "regen_multiplier");
        rejects("engineer", "\"cooldown_reduction\": 0.2", "\"cooldown_reduction\": 1", "cooldown_reduction");
        rejects("guardian", "\"cost\": 30", "\"cost\": 101", "cost");
        rejects("guardian", "\"cooldown_seconds\": 8", "\"cooldown_seconds\": -1", "cooldown_seconds");
        rejects("guardian", "\"effect\": \"ward\",", "\"effect\": \"charge\",", "class_skill_duplicate");
    }

    @Test
    void requiresTwoSkills() {
        String json = TestData.classJson("mage").replaceAll(
                "(?s),\\s*\\{\\s*\"effect\": \"healing_circle\".*?\\}\\s*\\}", "");
        assertRejected("class_skill_count|2", () -> ClassParser.parse("arcadia_dungeon:mage", json));
    }

    @Test
    void rejectsABadIdentifier() {
        assertRejected("class_id_invalid", () -> ClassParser.parse("Mage", TestData.classJson("mage")));
    }
}
