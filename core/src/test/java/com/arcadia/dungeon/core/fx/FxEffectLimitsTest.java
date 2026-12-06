package com.arcadia.dungeon.core.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Halos de lumière : taille bornée et signalée, atténuation quand la caméra est dans le halo. */
class FxEffectLimitsTest {

    @Test
    void bigLightIsBroughtDownAndReported() {
        FxEffect e = FxEffectJson.parse("{\"schema_version\": 1, \"length\": 20, \"layers\": [{\"type\": \"light\","
                + " \"keys\": {\"size\": [{\"t\": 0, \"v\": 40}]}}]}");
        assertEquals(12, FxEffectLimits.lightSize(40), 1e-6);
        assertEquals(3, FxEffectLimits.lightSize(3), 1e-6);
        assertFalse(FxEffectLimits.lightWarning(e).isEmpty());
        assertTrue(FxEffectLimits.lightWarning(FxEffectJson.parse("{\"schema_version\": 1, \"length\": 20,"
                + " \"layers\": [{\"type\": \"light\"}]}")).isEmpty());
    }

    @Test
    void lightFadesInsideTheHalo() {
        assertEquals(0, FxEffectLimits.lightFade(0, 8), 1e-6);
        assertEquals(0, FxEffectLimits.lightFade(4, 8), 1e-6);
        assertEquals(0.5f, FxEffectLimits.lightFade(6, 8), 1e-6);
        assertEquals(1, FxEffectLimits.lightFade(8, 8), 1e-6);
        assertEquals(1, FxEffectLimits.lightFade(30, 8), 1e-6);
    }
}
