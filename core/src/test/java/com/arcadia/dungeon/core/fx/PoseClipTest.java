package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.combat.ComboTracker;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PoseClipTest {

    private final float[] out = new float[PoseClip.CHANNELS];

    @Test
    void samplesKeysAndInterpolatesWithCurves() {
        PoseClip clip = PoseClip.builder()
                .key(0, PoseClip.LINEAR)
                .key(10, PoseClip.LINEAR).main(-2, 0, 0)
                .key(20, PoseClip.IN_CUBIC).strike().main(0, 1, 0)
                .build();
        clip.sample(5, out);
        assertEquals(-1, out[PoseClip.MAIN_X], 1e-6);
        clip.sample(15, out);
        assertEquals(-2 + 2 * 0.125f, out[PoseClip.MAIN_X], 1e-5);
        assertEquals(0.125f, out[PoseClip.MAIN_Y], 1e-5);
        clip.sample(25, out);
        assertEquals(1, out[PoseClip.MAIN_Y], 1e-6);
        assertEquals(20, clip.duration());
        assertEquals(20, clip.strike());
    }

    @Test
    void weightBlendsInAndOut() {
        PoseClip clip = PoseClips.HAMMER_SWING;
        assertEquals(0, clip.weight(-1));
        assertEquals(0, clip.weight(0));
        assertEquals(1, clip.weight(6), 1e-6);
        assertTrue(clip.weight(clip.duration() - 1) < 0.5f);
        assertEquals(0, clip.weight(clip.duration()));
    }

    @Test
    void everyClipStartsAndEndsAtRest() {
        PoseClip[] clips = {PoseClips.HAMMER_SWING, PoseClips.HAMMER_BACKHAND, PoseClips.HAMMER_SLAM,
                PoseClips.WRENCH_TWIST, PoseClips.WRENCH_RETURN, PoseClips.WRENCH_THRUST, PoseClips.STAFF_MISSILE,
                PoseClips.BOLT, PoseClips.HEALING_CIRCLE, PoseClips.CHARGE, PoseClips.WARD, PoseClips.TURRET,
                PoseClips.SLOW_BOMB};
        for (PoseClip clip : clips) {
            assertTrue(clip.strike() > 0 && clip.strike() < clip.duration());
            clip.sample(clip.duration(), out);
            for (float value : out) {
                assertEquals(0, value, 1e-6);
            }
            for (float age = 0; age < clip.duration(); age += 0.25f) {
                clip.sample(age, out);
                for (float value : out) {
                    assertTrue(Float.isFinite(value) && Math.abs(value) < 200);
                }
            }
        }
    }

    @Test
    void combosEndOnTheFinisher() {
        assertSame(PoseClips.HAMMER_SWING, PoseClips.combo("hammer", 0, 3));
        assertSame(PoseClips.HAMMER_BACKHAND, PoseClips.combo("hammer", 1, 3));
        assertSame(PoseClips.HAMMER_SLAM, PoseClips.combo("hammer", 2, 3));
        assertSame(PoseClips.WRENCH_THRUST, PoseClips.combo("wrench", 1, 2));
        assertTrue(PoseClips.HAMMER_SLAM.twoHanded());
        assertFalse(PoseClips.HAMMER_SWING.twoHanded());
        assertNull(PoseClips.combo("staff", 0, 3));
        assertNotNull(PoseClips.skill("healing_circle"));
        assertNull(PoseClips.skill("nothing"));
    }

    @Test
    void keysMustBeOrdered() {
        assertThrows(IllegalArgumentException.class,
                () -> PoseClip.builder().key(4, PoseClip.LINEAR).key(2, PoseClip.LINEAR));
        assertThrows(IllegalStateException.class, () -> PoseClip.builder().key(0, PoseClip.LINEAR).build());
    }

    @Test
    void comboChainsWithinTheWindowOnly() {
        ComboTracker combo = new ComboTracker();
        assertEquals(0, combo.hit(100, 3, 20, true));
        assertEquals(1, combo.hit(115, 3, 20, true));
        assertEquals(2, combo.hit(130, 3, 20, true));
        assertTrue(ComboTracker.isFinisher(2, 3));
        // Après le coup final, la série recommence.
        assertEquals(0, combo.hit(140, 3, 20, true));
        // Trop tard : recommence.
        assertEquals(0, combo.hit(200, 3, 20, true));
        assertEquals(1, combo.hit(210, 3, 20, true));
        // Coup pas plein : recommence.
        assertEquals(0, combo.hit(215, 3, 20, false));
        assertFalse(ComboTracker.isFinisher(0, 1));
        combo.reset();
        assertEquals(-1, combo.step());
    }
}
