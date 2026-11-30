package com.arcadia.dungeon.core.clazz;

import com.arcadia.dungeon.core.TestData;
import org.junit.jupiter.api.Test;

import static com.arcadia.dungeon.core.TestData.assertRejected;
import static com.arcadia.dungeon.core.TestData.edit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BasicAttackTest {

    private static void rejects(String name, String from, String to, String expected) {
        String json = edit(TestData.classJson(name), from, to);
        assertRejected(expected, () -> ClassParser.parse("arcadia_dungeon:" + name, json));
    }

    @Test
    void readsTheMageMissile() {
        BasicAttack missile = TestData.bundledClass("mage").basicAttack().orElseThrow();
        assertEquals(AttackStyle.MISSILE, missile.style());
        assertEquals(4, missile.damageAt(1), 1e-9);
        assertEquals(6.25, missile.damageAt(10), 1e-9);
        assertEquals(5, missile.param("cost"));
        assertEquals(12, missile.ticks("cooldown_seconds"));
        assertEquals(24, missile.param("range"));
        assertEquals(2.5, missile.param("charge_multiplier"));
        assertEquals(20, missile.param("charge_cost"));
        assertEquals(2.5, missile.param("charge_radius"));
    }

    @Test
    void readsTheMeleeCombos() {
        BasicAttack hammer = TestData.bundledClass("guardian").basicAttack().orElseThrow();
        assertEquals(AttackStyle.MELEE_COMBO, hammer.style());
        assertEquals(3, hammer.hits());
        assertEquals(36, hammer.ticks("window_seconds"));
        assertEquals(3, hammer.param("finisher_bonus"));
        assertEquals(AttackStyle.MELEE_COMBO, TestData.bundledClass("engineer").basicAttack().orElseThrow().style());
    }

    @Test
    void theBlockIsOptional() {
        String json = TestData.classJson("mage").replaceAll("(?s),\\s*\"basic_attack\": \\{.*\\}\\s*\\}\\s*\\}\\s*$", "\n}");
        ClassDefinition mage = ClassParser.parse("arcadia_dungeon:mage", json);
        assertTrue(mage.basicAttack().isEmpty());
    }

    @Test
    void rejectsBadBlocks() {
        rejects("mage", "\"style\": \"missile\"", "\"style\": \"laser\"", "laser");
        rejects("mage", "\"damage\": 4, ", "", "paramètre manquant : damage");
        rejects("mage", "\"cost\": 5", "\"cost\": -1", "cost");
        rejects("mage", "\"range\": 24", "\"range\": 24, \"speed\": 2", "paramètre inconnu : speed");
        rejects("mage", "\"cooldown_seconds\": 0.6", "\"cooldown_seconds\": 0", "cooldown_seconds");
        rejects("mage", "\"charge_multiplier\": 2.5", "\"charge_multiplier\": 1", "charge_multiplier");
        rejects("mage", "\"charge_radius\": 2.5", "\"charge_radius\": -1", "charge_radius");
        rejects("guardian", "\"hits\": 3", "\"hits\": 5", "hits");
        rejects("guardian", "\"hits\": 3", "\"hits\": 2.5", "hits");
        rejects("guardian", "\"finisher_bonus\": 3", "\"finisher_bonus\": -1", "finisher_bonus");
        rejects("guardian", "\"style\": \"melee_combo\", ", "", "basic_attack.style");
    }
}
