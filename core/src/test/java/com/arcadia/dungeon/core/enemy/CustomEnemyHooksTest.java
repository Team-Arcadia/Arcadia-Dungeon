package com.arcadia.dungeon.core.enemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxBindings;
import org.junit.jupiter.api.Test;

/** Clé d'ennemi générique ({@code custom:<id>}) dans les crochets d'actions et les liaisons {@code entity:} et {@code boss:}. */
class CustomEnemyHooksTest {

    @Test
    void enemyHookAcceptsCustomKey() {
        String hook = FxAction.enemyHook("custom:arcadia_dungeon:astral_colossus", "slam");
        assertEquals("enemy:custom:arcadia_dungeon:astral_colossus@slam", hook);
        assertTrue(FxAction.validHook(hook));
        assertTrue(FxAction.validHook("enemy:arcadia_dungeon:sanctum_regent@slam"));
        assertFalse(FxAction.validHook("enemy:custom:astral_colossus@slam"));
        assertFalse(FxAction.validHook("enemy:custom:arcadia_dungeon:x:y@slam"));
    }

    @Test
    void bindingsAcceptCustomSubjects() {
        assertEquals("", FxBindings.hookProblem("boss:custom:arcadia_dungeon:astral_colossus@phase3"));
        assertEquals("", FxBindings.hookProblem("entity:custom:arcadia_dungeon:astral_colossus"));
        assertEquals("", FxBindings.hookProblem("boss:arcadia_dungeon:sanctum_regent@phase2"));
        assertFalse(FxBindings.hookProblem("boss:custom:astral_colossus@phase2").isEmpty());
    }
}
