package com.arcadia.dungeon.core.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BossTimelinesTest {

    @Test
    void eventsHaveBoundedDurations() {
        for (String event : new String[] {BossTimelines.SPAWN, BossTimelines.TELEGRAPH, BossTimelines.PHASE_TWO,
                BossTimelines.DEATH}) {
            int d = BossTimelines.duration(event);
            assertTrue(d > 0 && d <= 600, event + " : " + d);
        }
        assertEquals(0, BossTimelines.duration("unknown"));
        assertTrue(BossTimelines.INTRO_TICKS <= 60, "intro de plus de 3 s");
        assertTrue(BossTimelines.TELEGRAPH_WARN + BossTimelines.TELEGRAPH_ERUPT < BossTimelines.TELEGRAPH_TICKS);
        assertTrue(BossTimelines.SPAWN_STRIKE < BossTimelines.SPAWN_TICKS);
    }

    @Test
    void slowMotionIsMonotonicAndEndsOnTime() {
        float previous = -1;
        for (int i = 0; i <= BossTimelines.DEATH_TICKS * 4; i++) {
            float age = BossTimelines.slowAge(i / 4f);
            assertTrue(age >= previous, "recul à " + i);
            previous = age;
        }
        assertEquals(BossTimelines.DEATH_TICKS, BossTimelines.slowAge(BossTimelines.DEATH_TICKS), 1e-4);
        assertEquals(BossTimelines.SLOW_TICKS * BossTimelines.SLOW_RATE, BossTimelines.slowAge(BossTimelines.SLOW_TICKS), 1e-4);
    }
}
