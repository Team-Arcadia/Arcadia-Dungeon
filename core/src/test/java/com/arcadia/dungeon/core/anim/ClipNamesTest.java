package com.arcadia.dungeon.core.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ClipNamesTest {

    private static final List<String> REGENT = List.of("slam", "charge", "volley");

    @Test
    void namedStateIsValidAndPrefixed() {
        assertEquals("attack_slam", ClipNames.attackState("slam"));
        assertTrue(AnimJson.validState(ClipNames.attackState("slam")));
        assertEquals("attack_my_move", ClipNames.attackState("My-Move"));
        assertEquals("", ClipNames.attackState(""));
        assertEquals("", ClipNames.attackState("x".repeat(40)));
    }

    @Test
    void namedStateWinsOverNumbered() {
        assertEquals("attack_slam", ClipNames.resolve(Set.of("attack_slam", "attack1")::contains, "slam", 1));
        assertEquals("attack1", ClipNames.resolve(Set.of("attack1")::contains, "slam", 1));
        assertNull(ClipNames.resolve(s -> false, "slam", 1));
        assertEquals(List.of("attack_slam", "attack1"), ClipNames.candidates("slam", 1));
    }

    @Test
    void tableFollowsAttackOrder() {
        List<ClipNames.Row> rows = ClipNames.table(REGENT);
        assertEquals(3, rows.size());
        assertEquals(new ClipNames.Row(2, "charge", "attack_charge", "attack2"), rows.get(1));
    }

    @Test
    void namedStateGivesItsSlot() {
        assertEquals(3, ClipNames.slotOfNamed("attack_volley", REGENT));
        assertEquals(0, ClipNames.slotOfNamed("attack_nothing", REGENT));
        assertEquals(0, ClipNames.slotOfNamed("attack1", REGENT));
        assertFalse(ClipNames.isNamedAttack("attack_"));
    }
}
