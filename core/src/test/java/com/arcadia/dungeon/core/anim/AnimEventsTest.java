package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Liste blanche des événements de clip, couches additives avec poids et masque, champs inconnus. */
class AnimEventsTest {

    private static AnimClip clip() {
        AnimClip clip = new AnimClip();
        clip.model = "peaks_squire";
        clip.length = 20;
        clip.base().curve("body", 0, true).set(0, 10);
        return clip;
    }

    @Test
    void allowsOnlyListedEvents() {
        assertNull(AnimEvents.problem("sound", "arcadia_dungeon:enemy.sword_swing"));
        assertNull(AnimEvents.problem("fx", "sparks"));
        assertNull(AnimEvents.problem("shake", "strong"));
        assertNull(AnimEvents.problem("marker", "anything"));
        assertNotNull(AnimEvents.problem("sound", "minecraft:entity.wither.spawn"));
        assertNotNull(AnimEvents.problem("sound", "arcadia_dungeon:A B"));
        assertNotNull(AnimEvents.problem("sound", "arcadia_dungeon:"));
        assertNotNull(AnimEvents.problem("fx", "explosion"));
        assertNotNull(AnimEvents.problem("shake", "earthquake"));
        assertNotNull(AnimEvents.problem("command", "say hi"));
    }

    @Test
    void aClipWithAForeignSoundIsRefused() {
        AnimClip clip = clip();
        clip.events.add(new AnimClip.Event(5, "sound", "minecraft:entity.ender_dragon.death", ""));
        assertFalse(AnimJson.problems(clip).isEmpty());
        assertThrows(DataException.class, () -> AnimJson.parse(AnimJson.write(clip)));
    }

    @Test
    void aShortLoopWithAFlashOrAShakeIsRefused() {
        for (String[] harsh : new String[][] {{"fx", "flash"}, {"shake", "strong"}}) {
            AnimClip clip = clip();
            clip.end = AnimClip.LOOP;
            clip.length = 19;
            clip.events.add(new AnimClip.Event(2, harsh[0], harsh[1], ""));
            assertTrue(AnimJson.problems(clip).toString().contains("clip_flash_loop|"),
                    AnimJson.problems(clip).toString());
            assertThrows(DataException.class, () -> AnimJson.parse(AnimJson.write(clip)));
            // 20 ticks : accepté ; une reprise de boucle qui raccourcit la période : refusé de nouveau.
            clip.length = 20;
            assertTrue(AnimJson.problems(clip).isEmpty(), AnimJson.problems(clip).toString());
            assertEquals(1, AnimJson.parse(AnimJson.write(clip)).events.size());
            clip.loopFrom = 1;
            assertFalse(AnimJson.problems(clip).isEmpty());
            // Joué une seule fois, ou effet doux en boucle courte : permis.
            clip.loopFrom = 0;
            clip.length = 5;
            clip.end = AnimClip.ONCE;
            assertTrue(AnimJson.problems(clip).isEmpty(), AnimJson.problems(clip).toString());
        }
        AnimClip soft = clip();
        soft.end = AnimClip.LOOP;
        soft.length = 5;
        soft.events.add(new AnimClip.Event(2, "fx", "sparks", ""));
        assertTrue(AnimJson.problems(soft).isEmpty(), AnimJson.problems(soft).toString());
    }

    @Test
    void eventsOfOneSourceKeepAMinimalGap() {
        assertEquals(AnimEvents.SOUND_GAP, AnimEvents.gap("sound", "arcadia_dungeon:x"));
        assertTrue(AnimEvents.gap("fx", "sparks") >= 10);
        assertTrue(AnimEvents.gap("shake", "strong") >= 10);
        assertTrue(AnimEvents.gap("fx", "flash") >= 20);
        assertTrue(AnimEvents.FLASH_GLOBAL_GAP >= 20);
        assertEquals(0, AnimEvents.gap("marker", "x"));
        long never = -1_000_000L;
        assertTrue(AnimEvents.due(0, never, 20));
        assertFalse(AnimEvents.due(105, 100, 10));
        assertFalse(AnimEvents.due(109, 100, 10));
        assertTrue(AnimEvents.due(110, 100, 10));
        assertFalse(AnimEvents.due(119, 100, AnimEvents.FLASH_GAP));
        assertTrue(AnimEvents.due(120, 100, AnimEvents.FLASH_GAP));
        // Horloge repartie en arrière (autre monde) : on ne reste pas muet.
        assertTrue(AnimEvents.due(5, 100, 10));
        assertTrue(AnimEvents.harsh("fx", "flash") && AnimEvents.harsh("shake", "light"));
        assertFalse(AnimEvents.harsh("fx", "sparks") || AnimEvents.harsh("sound", "flash"));
    }

    @Test
    void listedEventsSurviveTheFile() {
        AnimClip clip = clip();
        clip.events.add(new AnimClip.Event(3, "sound", "arcadia_dungeon:enemy.sword_swing", ""));
        clip.events.add(new AnimClip.Event(8, "fx", "shockwave", "body"));
        clip.events.add(new AnimClip.Event(12, "shake", "medium", ""));
        assertTrue(AnimJson.problems(clip).isEmpty(), AnimJson.problems(clip).toString());
        AnimClip back = AnimJson.parse(AnimJson.write(clip));
        assertEquals(3, back.events.size());
        assertEquals("shake", back.events.get(2).type());
        assertEquals("medium", back.events.get(2).id());
        int[] fired = {0};
        CompiledClip compiled = CompiledClip.bind(back, new String[] {"root", "body"});
        compiled.events(2, 9, 20, index -> fired[0]++);
        assertEquals(2, fired[0]);
    }

    @Test
    void anAdditiveLayerAddsWithItsWeightAndMask() {
        AnimClip clip = clip();
        clip.base().curve("head", 0, true).set(0, 20);
        AnimClip.Layer extra = new AnimClip.Layer();
        extra.name = "layer1";
        extra.additive = true;
        extra.weight = 0.5;
        extra.mask.add("body");
        extra.curve("body", 0, true).set(0, 8);
        extra.curve("head", 0, true).set(0, 8);
        clip.layers.add(extra);
        assertEquals(14, clip.eval("body", 0, 0, 0), 1e-6);
        // Hors du masque : la couche ne touche pas cet os.
        assertEquals(20, clip.eval("head", 0, 0, 0), 1e-6);
        AnimClip back = AnimJson.parse(AnimJson.write(clip));
        assertEquals(2, back.layers.size());
        assertTrue(back.layers.get(1).additive);
        assertEquals(0.5, back.layers.get(1).weight, 1e-9);
        assertEquals(14, back.eval("body", 0, 0, 0), 1e-6);
        assertEquals(20, back.eval("head", 0, 0, 0), 1e-6);
    }

    @Test
    void heavyUnknownFieldsAreDropped() {
        String text = AnimJson.write(clip());
        String edited = text.substring(0, text.lastIndexOf('}')) + ",\"note\":\"ok\",\"deep\":{\"a\":\""
                + "x".repeat(300) + "\"}}";
        AnimClip back = AnimJson.parse(edited);
        assertTrue(back.extra.has("note"));
        assertFalse(back.extra.has("deep"));
    }
}
