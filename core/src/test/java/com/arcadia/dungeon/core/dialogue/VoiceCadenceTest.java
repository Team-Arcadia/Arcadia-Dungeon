package com.arcadia.dungeon.core.dialogue;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VoiceCadenceTest {

    @Test
    void tonesFollowTheEndOfEachSentence() {
        String text = "Oui. Vite ! Hmm... Et toi ? Enfin… fin";
        byte[] tones = VoiceCadence.tones(text, null);
        assertEquals(VoiceCadence.PLAIN, tones[text.indexOf("Oui")]);
        assertEquals(VoiceCadence.EXCLAIM, tones[text.indexOf("Vite")]);
        assertEquals(VoiceCadence.TRAIL, tones[text.indexOf("Hmm")]);
        assertEquals(VoiceCadence.TRAIL, tones[text.indexOf("...")]);
        assertEquals(VoiceCadence.QUESTION, tones[text.indexOf("toi")]);
        assertEquals(VoiceCadence.TRAIL, tones[text.indexOf("Enfin")]);
        assertEquals(VoiceCadence.PLAIN, tones[text.length() - 1]);
        byte[] reuse = new byte[64];
        assertTrue(reuse == VoiceCadence.tones(text, reuse));
    }

    @Test
    void syllablesSkipSpacesAndPunctuation() {
        assertTrue(VoiceCadence.voiced('a'));
        assertTrue(VoiceCadence.voiced('é'));
        assertFalse(VoiceCadence.voiced(' '));
        assertFalse(VoiceCadence.voiced('!'));
        assertFalse(VoiceCadence.voiced('…'));
        assertEquals(2, VoiceCadence.gap(VoiceCadence.PLAIN, 0));
        assertEquals(3, VoiceCadence.gap(VoiceCadence.EXCLAIM, 1));
        assertEquals(3, VoiceCadence.gap(VoiceCadence.TRAIL, 0));
    }

    @Test
    void pitchRisesOnExclamationAndFallsWhenTrailing() {
        float base = 1f;
        float plain = VoiceCadence.pitch(base, VoiceCadence.PLAIN, 0);
        assertEquals(1f, plain, 1e-6);
        assertTrue(VoiceCadence.pitch(base, VoiceCadence.EXCLAIM, -1) > VoiceCadence.pitch(base, VoiceCadence.PLAIN, 1));
        assertTrue(VoiceCadence.pitch(base, VoiceCadence.TRAIL, 1) < VoiceCadence.pitch(base, VoiceCadence.PLAIN, -1));
        assertTrue(VoiceCadence.speed(VoiceCadence.TRAIL) < VoiceCadence.speed(VoiceCadence.PLAIN));
        assertEquals(2f, VoiceCadence.pitch(1.9f, VoiceCadence.EXCLAIM, 1), 1e-6);
        assertEquals(0.5f, VoiceCadence.pitch(0.5f, VoiceCadence.TRAIL, -1), 1e-6);
    }
}
