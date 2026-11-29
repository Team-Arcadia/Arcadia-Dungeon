package com.arcadia.dungeon.core.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FxCurvesTest {

    @Test
    void progressIsBounded() {
        assertEquals(0, FxCurves.progress(-5, 10));
        assertEquals(0.5f, FxCurves.progress(5, 10), 1e-6);
        assertEquals(1, FxCurves.progress(50, 10));
        assertEquals(1, FxCurves.progress(3, 0));
    }

    @Test
    void envelopeIsZeroOutsideAndRisesThenFalls() {
        assertEquals(0, FxCurves.envelope(-1, 20, 4, 4));
        assertEquals(0, FxCurves.envelope(20, 20, 4, 4));
        assertEquals(1, FxCurves.envelope(10, 20, 4, 4), 1e-6);
        assertTrue(FxCurves.envelope(1, 20, 4, 4) < 1);
        assertTrue(FxCurves.envelope(19, 20, 4, 4) < 1);
    }

    @Test
    void shakeIsSquaredAndFadesWithDistance() {
        assertEquals(0.25f, FxCurves.shake(0.5f, 0, 16), 1e-6);
        assertEquals(0, FxCurves.shake(1, 16, 16));
        assertEquals(1, FxCurves.shake(3, 0, 16));
    }

    @Test
    void easingStaysInRange() {
        for (float t = -1; t <= 2; t += 0.25f) {
            float out = FxCurves.easeOutCubic(t);
            float pulse = FxCurves.pulse(t * 10, 8, 0.4f);
            assertTrue(out >= 0 && out <= 1);
            assertTrue(pulse >= 0.4f - 1e-6 && pulse <= 1 + 1e-6);
        }
    }

    @Test
    void beatHelpersAreBoundedAndOrdered() {
        assertEquals(0, FxCurves.window(-1, 2, 6), 1e-6);
        assertEquals(0.5f, FxCurves.window(4, 2, 6), 1e-6);
        assertEquals(1, FxCurves.window(9, 2, 6), 1e-6);
        assertEquals(0, FxCurves.during(0, 5, 10, 1), 1e-6);
        assertEquals(1, FxCurves.during(7, 5, 10, 1), 1e-6);
        assertEquals(0, FxCurves.during(12, 5, 10, 1), 1e-6);
        assertEquals(0, FxCurves.smoothstep(0, 1, -2), 1e-6);
        assertEquals(1, FxCurves.smoothstep(0, 1, 3), 1e-6);
        assertEquals(1, FxCurves.easeOutBack(1), 1e-5);
        assertEquals(0, FxCurves.easeOutBack(0), 1e-5);
        assertTrue(FxCurves.easeOutBack(0.7f) > 1, "pas de dépassement");
        assertEquals(1, FxCurves.easeOutExpo(1), 1e-6);
        float previous = 0;
        for (int i = 0; i <= 20; i++) {
            float v = FxCurves.easeOutExpo(i / 20f);
            assertTrue(v >= previous);
            previous = v;
        }
    }
}
