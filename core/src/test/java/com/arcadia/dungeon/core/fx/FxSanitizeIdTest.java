package com.arcadia.dungeon.core.fx;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Nom d'effet tiré d'un nom de fichier importé : jamais de chemin, toujours un identifiant valide ou vide. */
class FxSanitizeIdTest {

    @Test
    void keepsValidNames() {
        assertEquals("fire_ring", FxEffectLimits.sanitizeId("fire_ring"));
        assertEquals("fire_ring_2", FxEffectLimits.sanitizeId("Fire Ring (2)"));
    }

    @Test
    void stripsPathsAndOddCharacters() {
        assertEquals("etc_passwd", FxEffectLimits.sanitizeId("../../etc/passwd"));
        assertEquals("c_windows_x", FxEffectLimits.sanitizeId("C:\\Windows\\x"));
        assertEquals("a_b", FxEffectLimits.sanitizeId("__a..b__"));
        assertEquals("", FxEffectLimits.sanitizeId("..//\\"));
        assertEquals("", FxEffectLimits.sanitizeId(null));
        assertEquals("", FxEffectLimits.sanitizeId("éé"));
    }

    @Test
    void boundedAndNeverReserved() {
        String id = FxEffectLimits.sanitizeId("x".repeat(500));
        assertEquals(FxEffectLimits.MAX_ID, id.length());
        assertTrue(FxEffectLimits.validId(id));
        assertEquals("", FxEffectLimits.sanitizeId("history"));
        assertEquals("", FxEffectLimits.sanitizeId(FxEffectLimits.BINDINGS));
    }
}
