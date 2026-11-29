package com.arcadia.dungeon.core.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillTimelinesTest {

    private static final String[] EFFECTS = {"charge", "ward", "bolt", "healing_circle", "turret", "slow_bomb"};

    @Test
    void everySkillHasBoundedDurations() {
        for (String effect : EFFECTS) {
            for (int phase = 0; phase <= 1; phase++) {
                int d = SkillTimelines.duration(effect, phase);
                assertTrue(d > 0 && d <= 600, effect + " phase " + phase + " : " + d);
            }
        }
        assertEquals(0, SkillTimelines.duration("unknown", 0));
    }

    @Test
    void colorsFollowTheClasses() {
        assertEquals(0xF2B544, SkillTimelines.classColor("charge"));
        assertEquals(0x6FA8FF, SkillTimelines.classColor("bolt"));
        assertEquals(0x5CF2B0, SkillTimelines.classColor("slow_bomb"));
    }

    @Test
    void everySkillHasThreeOrderedBeats() {
        for (String effect : EFFECTS) {
            for (int phase = 0; phase <= 1; phase++) {
                int impact = SkillTimelines.impactStart(effect, phase);
                int remanence = SkillTimelines.remanenceStart(effect, phase);
                int end = SkillTimelines.duration(effect, phase);
                assertTrue(0 < impact && impact < remanence && remanence < end, effect + " phase " + phase);
                assertEquals(SkillTimelines.ANTICIPATION, SkillTimelines.beat(effect, phase, 0));
                assertEquals(SkillTimelines.IMPACT, SkillTimelines.beat(effect, phase, impact));
                assertEquals(SkillTimelines.REMANENCE, SkillTimelines.beat(effect, phase, end - 1));
            }
        }
    }
}
