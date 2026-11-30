package com.arcadia.dungeon.core.progression;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProgressionTest {

    private static final String MAGE = "arcadia_dungeon:mage";
    private static final String DUNGEON = "arcadia_dungeon:test";

    @Test
    void levelsGoFromOneToTwenty() {
        assertEquals(1, Levels.levelFor(0));
        assertEquals(1, Levels.levelFor(99));
        assertEquals(2, Levels.levelFor(100));
        assertEquals(20, Levels.levelFor(Levels.MAX_XP));
        assertEquals(20, Levels.levelFor(Integer.MAX_VALUE));
        assertEquals(10, Levels.levelFor(3200));
        for (int level = 2; level <= Levels.MAX_LEVEL; level++) {
            assertTrue(Levels.threshold(level) > Levels.threshold(level - 1));
            assertEquals(level, Levels.levelFor(Levels.threshold(level)));
            assertEquals(level - 1, Levels.levelFor(Levels.threshold(level) - 1));
        }
        assertThrows(IllegalArgumentException.class, () -> Levels.threshold(0));
        assertThrows(IllegalArgumentException.class, () -> Levels.threshold(21));
    }

    @Test
    void measuresProgressInsideALevel() {
        assertEquals(20, Levels.xpIntoLevel(120));
        assertEquals(150, Levels.xpForNextLevel(120));
        assertEquals(0, Levels.xpForNextLevel(Levels.MAX_XP));
        assertEquals(0, Levels.xpIntoLevel(Levels.MAX_XP + 50));
    }

    @Test
    void experienceIsPerClass() {
        PlayerProgress progress = PlayerProgress.EMPTY.addXp(MAGE, 260);
        assertEquals(260, progress.xp(MAGE));
        assertEquals(3, progress.level(MAGE));
        assertEquals(1, progress.level("arcadia_dungeon:guardian"));
        assertEquals(0, PlayerProgress.EMPTY.xp(MAGE));
    }

    @Test
    void experienceStopsAtTheTopLevel() {
        PlayerProgress progress = PlayerProgress.EMPTY.addXp(MAGE, Integer.MAX_VALUE).addXp(MAGE, 10);
        assertEquals(Levels.MAX_XP, progress.xp(MAGE));
        assertThrows(IllegalArgumentException.class, () -> progress.addXp(MAGE, -1));
        assertSame(progress, progress.addXp(MAGE, 0));
    }

    @Test
    void remembersTheSelectedClass() {
        assertTrue(PlayerProgress.EMPTY.selected().isEmpty());
        PlayerProgress progress = PlayerProgress.EMPTY.select(MAGE).addXp(MAGE, 5);
        assertEquals(MAGE, progress.selected().orElseThrow());
    }

    @Test
    void keepsTheBestVictoryTime() {
        RecordUpdate first = PlayerProgress.EMPTY.recordVictory(DUNGEON, 500);
        assertTrue(first.newRecord());
        assertEquals(OptionalLong.empty(), first.previousBest());
        assertEquals(OptionalLong.of(500), first.progress().record(DUNGEON));

        RecordUpdate slower = first.progress().recordVictory(DUNGEON, 600);
        assertFalse(slower.newRecord());
        assertEquals(OptionalLong.of(500), slower.progress().record(DUNGEON));

        RecordUpdate tie = first.progress().recordVictory(DUNGEON, 500);
        assertFalse(tie.newRecord());

        RecordUpdate faster = first.progress().recordVictory(DUNGEON, 400);
        assertTrue(faster.newRecord());
        assertEquals(OptionalLong.of(500), faster.previousBest());
        assertEquals(OptionalLong.of(400), faster.progress().record(DUNGEON));
        assertTrue(faster.progress().record("arcadia_dungeon:other").isEmpty());
    }

    @Test
    void isImmutableAndRejectsNegativeValues() {
        Map<String, Integer> xp = new HashMap<>(Map.of(MAGE, 5));
        PlayerProgress progress = new PlayerProgress(null, xp, Map.of());
        xp.put(MAGE, 50);
        assertEquals(5, progress.xp(MAGE));
        assertThrows(UnsupportedOperationException.class, () -> progress.classXp().put(MAGE, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerProgress(null, Map.of(MAGE, -1), Map.of()));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerProgress(null, Map.of(), Map.of(DUNGEON, -1L)));
    }
}
