package com.arcadia.dungeon.core.anim;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Export Bedrock sans perte évitable : courbes de Bézier cuites sous la tolérance, événements dans les pistes du
 * format, et section d'extension du mod (secousses, marqueurs, poignées, couches) relue à l'import.
 */
class BedrockAnimExtraTest {

    /** Le même fichier sans la section du mod : ce qu'un autre outil lit, ou réécrit sans la garder. */
    private static String bare(String file) {
        JsonObject root = JsonParser.parseString(file).getAsJsonObject();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("animations").entrySet()) {
            assertNotNull(e.getValue().getAsJsonObject().remove(BedrockExtra.KEY), "section absente : " + e.getKey());
        }
        return root.toString();
    }

    /** Écart maximal aux ticks entiers (là où tombent les clés d'un clip), rotation et position puis échelle. */
    private static double[] gap(AnimClip a, AnimClip b) {
        double[] worst = new double[2];
        assertEquals(a.bones(), b.bones());
        for (String bone : a.bones()) {
            for (int ch = 0; ch < AnimClip.CHANNEL_COUNT; ch++) {
                double neutral = AnimClip.scale(ch) ? 1 : 0;
                for (int t = 0; t <= a.length; t++) {
                    int slot = AnimClip.scale(ch) ? 1 : 0;
                    // Une échelle que la courbe d'origine fait passer sous zéro est écrite à zéro (borne d'une clé).
                    double expected = slot == 1 ? Math.max(0, a.eval(bone, ch, t, neutral)) : a.eval(bone, ch, t, neutral);
                    worst[slot] = Math.max(worst[slot], Math.abs(expected - b.eval(bone, ch, t, neutral)));
                }
            }
        }
        return worst;
    }

    private static int keys(String file) {
        return BedrockAnim.read(bare(file)).values().stream().mapToInt(AnimClip::keyCount).sum();
    }

    @Test
    void bezierIsBakedUnderTheTolerance() {
        for (long seed = 1; seed <= 40; seed++) {
            Map<String, AnimClip> clips = new LinkedHashMap<>();
            clips.put("idle", BbAnimHandFilesTest.random(seed, true));
            String file = BedrockAnim.write("test_model", clips);
            // Avec la section : le clip d'origine, poignées comprises, et un second export identique.
            AnimClip same = BedrockAnim.read(file).get("idle");
            assertEquals(AnimJson.write(clips.get("idle")), AnimJson.write(same), "graine " + seed);
            // (Le clip relu a ses nombres arrondis comme un fichier de clip : on compare à partir de lui.)
            String again = BedrockAnim.write("test_model", BedrockAnim.read(file));
            assertEquals(again, BedrockAnim.write("test_model", BedrockAnim.read(again)), "graine " + seed);
            // Sans la section : les clés cuites redonnent la courbe sous la tolérance (plus l'arrondi d'écriture).
            AnimClip baked = BedrockAnim.read(bare(file)).get("idle");
            double[] gap = gap(clips.get("idle"), baked);
            assertTrue(gap[0] <= BezierBake.DEFAULT_TOLERANCE + 2e-4, "graine " + seed + " : écart " + gap[0]);
            assertTrue(gap[1] <= BezierBake.DEFAULT_TOLERANCE / BezierBake.SCALE_DIVIDER + 2e-4,
                    "graine " + seed + " : écart d'échelle " + gap[1]);
            assertTrue(AnimJson.problems(baked).isEmpty(), AnimJson.problems(baked).toString());
        }
    }

    @Test
    void toleranceDecidesHowManyKeysAreAdded() {
        AnimClip clip = new AnimClip();
        clip.length = 40;
        AnimCurve curve = clip.base().curve("arm_r", 0, true);
        AnimCurve.Key a = curve.set(0, 0);
        AnimCurve.Key b = curve.set(40, 90);
        a.handle = AnimCurve.FREE;
        a.rt = 20;
        a.rv = 0;
        b.handle = AnimCurve.FREE;
        b.lt = -20;
        b.lv = 0;
        curve.recalc();
        Map<String, AnimClip> clips = Map.of("ease", clip);
        int fine = keys(BedrockAnim.write("m", clips, 0.01));
        int normal = keys(BedrockAnim.write("m", clips));
        int coarse = keys(BedrockAnim.write("m", clips, 5));
        assertTrue(coarse < normal && normal <= fine, coarse + " < " + normal + " <= " + fine);
        assertTrue(coarse >= 3 * 3 && fine <= 3 * 41, "trois axes écrits ensemble : " + coarse + ", " + fine);
        double[] gap = gap(clip, BedrockAnim.read(bare(BedrockAnim.write("m", clips, 5))).get("ease"));
        assertTrue(gap[0] <= 5 + 2e-4, "écart " + gap[0]);

        // Ce que Bedrock porte reste tel quel : linéaire, palier et courbe automatique n'ajoutent aucune clé.
        AnimClip plain = new AnimClip();
        plain.length = 40;
        for (int tick = 0; tick <= 40; tick += 10) {
            AnimCurve.Key lin = plain.base().curve("arm_r", 0, true).set(tick, tick * 2);
            lin.interp = tick == 20 ? AnimCurve.STEP : AnimCurve.LINEAR;
            AnimCurve.Key smooth = plain.base().curve("body", 3, true).set(tick, tick % 20);
            smooth.interp = AnimCurve.BEZIER;
            smooth.handle = AnimCurve.AUTO;
        }
        plain.base().curve("body", 3, true).recalc();
        String file = BedrockAnim.write("m", Map.of("plain", plain));
        assertEquals(2 * 5 * 3, keys(file));
        assertTrue(file.contains("catmullrom") && file.contains("\"pre\""));
        assertTrue(BbAnimHandFilesTest.distance(plain, BedrockAnim.read(bare(file)).get("plain")) < 2e-3);
    }

    private static AnimClip rich() {
        AnimClip clip = BbAnimHandFilesTest.random(7, true);
        clip.end = AnimClip.LOOP;
        clip.loopFrom = 6;
        clip.fadeIn = 3;
        clip.fadeOut = 5;
        clip.markers.put("strike", 12);
        clip.shortest.add("arm_r");
        clip.events.add(new AnimClip.Event(4, AnimEvents.SOUND, "arcadia_dungeon:peaks.step", ""));
        clip.events.add(new AnimClip.Event(8, AnimEvents.FX, "sparks", "arm_r"));
        clip.events.add(new AnimClip.Event(12, AnimEvents.SHAKE, "strong", ""));
        clip.events.add(new AnimClip.Event(20, AnimEvents.MARKER, "pas", ""));
        AnimClip.Layer over = new AnimClip.Layer();
        over.name = "souffle";
        over.additive = true;
        over.weight = 0.5;
        over.curve("body", 0, true).set(0, 0);
        over.curve("body", 0, true).set(20, 8);
        over.curve("body", 0, true).set(40, 0);
        clip.layers.add(over);
        assertTrue(AnimJson.problems(clip).isEmpty(), AnimJson.problems(clip).toString());
        return clip;
    }

    @Test
    void eventsGoToTheFormatTracksAndTheRestToTheExtension() {
        AnimClip clip = rich();
        String file = BedrockAnim.write("test_model", Map.of("attack1", clip));
        JsonObject a = JsonParser.parseString(file).getAsJsonObject().getAsJsonObject("animations")
                .getAsJsonObject("animation.test_model.attack1");
        assertEquals("arcadia_dungeon:peaks.step",
                a.getAsJsonObject("sound_effects").getAsJsonObject("0.2").get("effect").getAsString());
        JsonObject sparks = a.getAsJsonObject("particle_effects").getAsJsonObject("0.4");
        assertEquals("sparks", sparks.get("effect").getAsString());
        assertEquals("arm_r", sparks.get("locator").getAsString());
        assertFalse(a.has("timeline"), "ni secousse ni marqueur n'a de sens dans la piste timeline de Bedrock");
        assertTrue(a.has(BedrockExtra.KEY));

        // Fichier intact : tout revient, couches, poignées, secousse, marqueurs et repères compris.
        AnimClip back = BedrockAnim.read(file).get("attack1");
        assertEquals(AnimJson.write(clip), AnimJson.write(back));
        assertEquals(2, back.layers.size());
        assertEquals(clip.events, back.events);
        assertEquals(Map.of("strike", 12), back.markers);

        // Sans la section : sons et effets relus des pistes du format, couches aplaties, le reste perdu.
        AnimClip bare = BedrockAnim.read(bare(file)).get("attack1");
        assertEquals(clip.events.subList(0, 2), bare.events);
        assertTrue(bare.markers.isEmpty());
        assertEquals(1, bare.layers.size());
        assertTrue(gap(clip, bare)[0] <= BezierBake.DEFAULT_TOLERANCE + 2e-4, "couches aplaties : " + gap(clip, bare)[0]);
    }

    @Test
    void editedBedrockPartWinsButKeepsWhatOnlyTheExtensionCarries() {
        AnimClip clip = rich();
        String file = BedrockAnim.write("test_model", Map.of("attack1", clip));
        // Un autre outil a gardé la section mais changé la piste de sons : l'empreinte ne correspond plus.
        JsonObject root = JsonParser.parseString(file).getAsJsonObject();
        root.getAsJsonObject("animations").getAsJsonObject("animation.test_model.attack1")
                .getAsJsonObject("sound_effects").getAsJsonObject("0.2")
                .addProperty("effect", "arcadia_dungeon:peaks.sword_swing");
        String edited = root.toString();
        AnimClip back = BedrockAnim.read(edited).get("attack1");
        assertEquals(1, back.layers.size(), "les clés Bedrock (aplaties) comptent");
        assertTrue(back.events.contains(new AnimClip.Event(4, AnimEvents.SOUND, "arcadia_dungeon:peaks.sword_swing", "")));
        assertFalse(back.events.contains(clip.events.get(0)));
        assertTrue(back.events.contains(new AnimClip.Event(12, AnimEvents.SHAKE, "strong", "")));
        assertTrue(back.events.contains(new AnimClip.Event(20, AnimEvents.MARKER, "pas", "")));
        assertEquals(Map.of("strike", 12), back.markers);
        assertEquals(6, back.loopFrom);
        assertEquals(3, back.fadeIn);
        assertTrue(back.shortest.contains("arm_r") || !back.bones().contains("arm_r"));
        assertTrue(AnimJson.problems(back).isEmpty(), AnimJson.problems(back).toString());

        // Section abîmée (clip embarqué hors liste blanche) : ignorée, le fichier se lit comme sans elle.
        String broken = file.replace("\"strong\"", "\"apocalypse\"");
        assertTrue(!broken.equals(file));
        AnimClip plain = BedrockAnim.read(broken).get("attack1");
        assertEquals(clip.events.subList(0, 2), plain.events);
    }
}
