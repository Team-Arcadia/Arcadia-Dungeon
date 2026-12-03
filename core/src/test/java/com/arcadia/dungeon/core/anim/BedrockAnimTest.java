package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Animations Bedrock ({@code .animation.json}) : un fichier écrit à la main d'après la documentation publique du
 * format (schéma {@code actor_animation} 1.8.0 : {@code loop}, {@code animation_length}, {@code bones}, clés
 * {@code pre}/{@code post}/{@code lerp_mode}, {@code sound_effects}, {@code particle_effects}), puis l'aller-retour
 * export → import. Le fichier décrit le même geste que {@code hand_v4.bbmodel}.
 */
class BedrockAnimTest {

    @Test
    void handWrittenFileIsRead() {
        Map<String, AnimClip> clips = BedrockAnim.read(BbAnimHandFilesTest.resource("hand.animation.json"));
        assertEquals(java.util.List.of("swing", "hold"), java.util.List.copyOf(clips.keySet()));
        AnimClip swing = clips.get("swing");
        assertEquals(20, swing.length);
        assertEquals(AnimClip.LOOP, swing.end);
        assertEquals(30, swing.eval("arm_r", 0, 10, 0), 1e-9);
        assertEquals(-45, swing.eval("arm_r", 1, 10, 0), 1e-9);
        assertEquals(90, swing.eval("arm_r", 2, 10, 0), 1e-9);
        assertEquals(15, swing.eval("arm_r", 0, 5, 0), 1e-9);
        // pre/post : la valeur d'avant tient jusqu'à la clé, puis saute.
        assertEquals(AnimCurve.STEP, swing.base().curve("arm_r", 3, false).at(0).interp);
        assertEquals(0, swing.eval("arm_r", 3, 9.5, 0), 1e-9);
        assertEquals(2, swing.eval("arm_r", 3, 10, 0), 1e-9);
        assertEquals(-3, swing.eval("arm_r", 4, 10, 0), 1e-9, "position y inversée (y vers le bas en jeu)");
        assertEquals(-4, swing.eval("arm_r", 5, 10, 0), 1e-9);
        // catmullrom : courbe à tangentes automatiques ; trois points alignés restent une droite.
        assertEquals(AnimCurve.BEZIER, swing.base().curve("arm_r", 7, false).at(10).interp);
        assertEquals(AnimCurve.AUTO, swing.base().curve("arm_r", 7, false).at(10).handle);
        assertEquals(1.25, swing.eval("arm_r", 7, 5, 1), 1e-6);
        // Constantes : un nombre seul vaut pour les trois axes, un triplet seul est une clé au temps 0.
        assertEquals(1.25, swing.eval("root", 6, 7, 1), 1e-9);
        assertEquals(1.25, swing.eval("root", 8, 7, 1), 1e-9);
        assertEquals(90, swing.eval("root", 1, 7, 0), 1e-9);
        // Événements : liste blanche seulement.
        assertEquals(2, swing.events.size(), swing.events.toString());
        assertEquals(new AnimClip.Event(5, AnimEvents.SOUND, "arcadia_dungeon:peaks.sword_swing", ""),
                swing.events.get(0));
        assertEquals(new AnimClip.Event(10, AnimEvents.FX, "sparks", "arm_r"), swing.events.get(1));
        assertTrue(AnimJson.problems(swing).isEmpty(), AnimJson.problems(swing).toString());

        AnimClip hold = clips.get("hold");
        assertEquals(AnimClip.HOLD, hold.end);
        assertTrue(hold.replace);
        assertEquals(15, hold.length, "sans animation_length : le temps de la dernière clé");
    }

    @Test
    void sameGestureAsTheBbmodelFile() {
        AnimClip bedrock = BedrockAnim.read(BbAnimHandFilesTest.resource("hand.animation.json")).get("swing");
        AnimClip bb = BbAnim.read(BbAnimHandFilesTest.resource("hand_v4.bbmodel")).get("swing");
        // Rotation et position de arm_r : les deux formats 4.x et Bedrock ont la même convention de signes.
        for (int ch = 0; ch < 6; ch++) {
            for (double t = 0; t <= 20; t += 0.5) {
                assertEquals(bb.eval("arm_r", ch, t, 0), bedrock.eval("arm_r", ch, t, 0), 1e-9, "canal " + ch);
            }
        }
    }

    @Test
    void exportThenImportIsTheSameClip() {
        for (long seed = 1; seed <= 40; seed++) {
            Map<String, AnimClip> clips = new LinkedHashMap<>();
            clips.put("idle", BbAnimHandFilesTest.random(seed, false));
            clips.put("attack1", BbAnimHandFilesTest.random(seed * 17, false));
            clips.get("idle").replace = true;
            clips.get("idle").events.add(new AnimClip.Event(4, AnimEvents.SOUND, "arcadia_dungeon:peaks.step", ""));
            clips.get("idle").events.add(new AnimClip.Event(8, AnimEvents.FX, "flash", "arm_r"));
            String file = BedrockAnim.write("test_model", clips);
            assertTrue(file.contains("\"animation.test_model.idle\""));
            Map<String, AnimClip> back = BedrockAnim.read(file);
            assertEquals(clips.keySet(), back.keySet());
            for (String name : clips.keySet()) {
                double d = BbAnimHandFilesTest.distance(clips.get(name), back.get(name));
                assertTrue(d < 2e-3, "graine " + seed + ", clip " + name + " : écart " + d);
                assertEquals(clips.get(name).replace, back.get(name).replace);
                assertEquals(clips.get(name).events, back.get(name).events);
                assertTrue(AnimJson.problems(back.get(name)).isEmpty());
            }
            // Deuxième tour : le fichier réécrit est identique au premier.
            assertEquals(file, BedrockAnim.write("test_model", back), "graine " + seed);
        }
    }

    @Test
    void timesAreWrittenLikeTheFormat() {
        assertEquals("0.0", BedrockAnim.time(0));
        assertEquals("0.05", BedrockAnim.time(1));
        assertEquals("0.25", BedrockAnim.time(5));
        assertEquals("1.0", BedrockAnim.time(20));
        assertEquals("2.5", BedrockAnim.time(50));
    }

    @Test
    void expressionsAndBrokenFilesAreRefused() {
        String file = BbAnimHandFilesTest.resource("hand.animation.json");
        String molang = file.replace("[30, -45, 90]", "[\"math.sin(variable.swing * 90)\", -45, 90]");
        assertTrue(!molang.equals(file));
        DataException refused = assertThrows(DataException.class, () -> BedrockAnim.read(molang));
        assertTrue(refused.getMessage().contains("molang_"), refused.getMessage());
        assertTrue(refused.getMessage().contains("math.sin(variable.swing * 90)"), refused.getMessage());
        assertThrows(DataException.class, () -> BedrockAnim.read("{\"format_version\": \"1.8.0\"}"));
        assertThrows(DataException.class, () -> BedrockAnim.read("[]"));
        assertThrows(DataException.class, () -> BedrockAnim.read(file.replace("\"0.5\": [30", "\"demain\": [30")));
        assertThrows(DataException.class, () -> BedrockAnim.read(file.replace("\"0.5\": [30", "\"9999\": [30")));
        assertNotNull(BedrockAnim.read("{\"animations\": {}}"));
    }
}
