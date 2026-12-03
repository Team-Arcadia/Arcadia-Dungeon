package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.json.DataException;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Échanges d'animations, cas limites : événements simultanés, segments de natures mêlées, plafonds tenus pendant la
 * lecture (os, clés, temps), noms d'animation en double, courbes vides, limites de rig non finies.
 */
class AnimImportLimitsTest {

    private static final String SOUND = "arcadia_dungeon:peaks.sword_swing";

    /** Le fichier sans la section du mod, ou avec une durée retouchée : c'est la partie Bedrock qui est relue. */
    private static String bedrockOnly(String file, boolean dropExtra) {
        JsonObject root = JsonParser.parseString(file).getAsJsonObject();
        for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("animations").entrySet()) {
            JsonObject a = e.getValue().getAsJsonObject();
            if (dropExtra) {
                a.remove(BedrockExtra.KEY);
            } else {
                a.addProperty("animation_length", a.get("animation_length").getAsDouble() + 0.05);
            }
        }
        return root.toString();
    }

    private static AnimClip twoEvents() {
        AnimClip c = new AnimClip();
        c.length = 20;
        c.base().curve("body", 0, true).set(0, 0);
        c.base().curve("body", 0, true).set(10, 5);
        c.events.add(new AnimClip.Event(10, AnimEvents.FX, "sparks", ""));
        c.events.add(new AnimClip.Event(10, AnimEvents.FX, "smoke", "body"));
        c.events.add(new AnimClip.Event(4, AnimEvents.SOUND, SOUND, ""));
        c.events.add(new AnimClip.Event(4, AnimEvents.SOUND, SOUND, ""));
        c.events.add(new AnimClip.Event(6, AnimEvents.SOUND, SOUND, ""));
        return c;
    }

    @Test
    void eventsOfTheSameTypeAtTheSameTickAreAllWritten() {
        String file = BedrockAnim.write("m", Map.of("walk", twoEvents()));
        JsonObject a = JsonParser.parseString(file).getAsJsonObject().getAsJsonObject("animations")
                .getAsJsonObject("animation.m.walk");
        JsonElement both = a.getAsJsonObject("particle_effects").get("0.5");
        assertTrue(both.isJsonArray(), "deux effets au même tick : une liste, " + both);
        assertEquals(2, both.getAsJsonArray().size());
        assertEquals("sparks", both.getAsJsonArray().get(0).getAsJsonObject().get("effect").getAsString());
        assertEquals("body", both.getAsJsonArray().get(1).getAsJsonObject().get("locator").getAsString());
        assertEquals(2, a.getAsJsonObject("sound_effects").get("0.2").getAsJsonArray().size());
        // Un seul événement à un tick : l'objet simple, comme avant.
        assertTrue(a.getAsJsonObject("sound_effects").get("0.3").isJsonObject());
    }

    @Test
    void eventsOfTheSameTickSurviveARetouchedFile() {
        String file = BedrockAnim.write("m", Map.of("walk", twoEvents()));
        for (boolean dropExtra : new boolean[] {true, false}) {
            AnimClip read = BedrockAnim.read(bedrockOnly(file, dropExtra)).get("walk");
            assertEquals(5, read.events.size(), read.events.toString());
            assertEquals(2, read.events.stream().filter(e -> e.type().equals(AnimEvents.FX) && e.at() == 10).count());
            assertEquals(2, read.events.stream().filter(e -> e.type().equals(AnimEvents.SOUND) && e.at() == 4)
                    .count());
        }
    }

    @Test
    void aStepAxisBesideALinearAxisKeepsItsHold() {
        AnimClip c = new AnimClip();
        c.length = 10;
        AnimCurve rx = c.base().curve("arm", 0, true);
        rx.set(0, 0).interp = AnimCurve.LINEAR;
        rx.set(10, 20).interp = AnimCurve.LINEAR;
        AnimCurve ry = c.base().curve("arm", 1, true);
        ry.set(0, 5).interp = AnimCurve.STEP;
        ry.set(10, 30).interp = AnimCurve.STEP;
        rx.recalc();
        ry.recalc();
        AnimClip read = BedrockAnim.read(bedrockOnly(BedrockAnim.write("m", Map.of("walk", c)), true)).get("walk");
        for (int tick = 0; tick <= 10; tick++) {
            assertEquals(c.eval("arm", 0, tick, 0), read.eval("arm", 0, tick, 0), 0.06, "rx au tick " + tick);
            assertEquals(c.eval("arm", 1, tick, 0), read.eval("arm", 1, tick, 0), 0.06, "ry au tick " + tick);
        }
    }

    @Test
    void aLinearAxisBesideAnAutoCurveAxisIsBaked() {
        AnimClip c = new AnimClip();
        c.length = 20;
        AnimCurve rx = c.base().curve("arm", 0, true);
        AnimCurve ry = c.base().curve("arm", 1, true);
        int[] ticks = {0, 6, 20};
        double[] values = {0, 40, -10};
        for (int i = 0; i < 3; i++) {
            rx.set(ticks[i], values[i]).interp = AnimCurve.LINEAR;
            AnimCurve.Key k = ry.set(ticks[i], values[i]);
            k.interp = AnimCurve.BEZIER;
            k.handle = AnimCurve.AUTO;
        }
        rx.recalc();
        ry.recalc();
        AnimClip read = BedrockAnim.read(bedrockOnly(BedrockAnim.write("m", Map.of("walk", c)), true)).get("walk");
        for (int tick = 0; tick <= 20; tick++) {
            assertEquals(c.eval("arm", 0, tick, 0), read.eval("arm", 0, tick, 0), 0.06, "rx au tick " + tick);
            assertEquals(c.eval("arm", 1, tick, 0), read.eval("arm", 1, tick, 0), 0.06, "ry au tick " + tick);
        }
    }

    @Test
    void tooManyBonesAreRefusedWhileReading() {
        StringBuilder bones = new StringBuilder();
        for (int i = 0; i <= AnimJson.MAX_BONES; i++) {
            bones.append(i == 0 ? "" : ",").append("\"b").append(i).append("\":{\"rotation\":[1,2,3]}");
        }
        String file = "{\"format_version\":\"1.8.0\",\"animations\":{\"animation.m.walk\":{\"animation_length\":1,"
                + "\"bones\":{" + bones + "}}}}";
        DataException refused = assertThrows(DataException.class, () -> BedrockAnim.read(file));
        assertTrue(refused.getMessage().contains("_bones|"), refused.getMessage());
    }

    @Test
    void sampledExpressionsStopAtTheKeyCeiling() {
        StringBuilder bones = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            bones.append(i == 0 ? "" : ",").append("\"b").append(i)
                    .append("\":{\"rotation\":[\"math.sin(q.anim_time*9999)*90\",0,\"math.cos(q.anim_time*7777)*90\"]}");
        }
        String file = "{\"format_version\":\"1.8.0\",\"animations\":{\"animation.m.walk\":{\"animation_length\":60,"
                + "\"bones\":{" + bones + "}}}}";
        DataException refused = assertThrows(DataException.class, () -> BedrockAnim.read(file));
        assertTrue(refused.getMessage().contains("_keys|"), refused.getMessage());
    }

    @Test
    void aSampledExpressionUnderTheCeilingIsStillRead() {
        String file = "{\"format_version\":\"1.8.0\",\"animations\":{\"animation.m.walk\":{\"animation_length\":2,"
                + "\"bones\":{\"arm\":{\"rotation\":[\"math.sin(q.anim_time*180)*30\",0,0]}}}}}";
        AnimClip clip = BedrockAnim.read(file).get("walk");
        assertEquals(30, clip.eval("arm", 0, 10, 0), 0.1);
        assertTrue(AnimJson.problems(clip).isEmpty(), AnimJson.problems(clip).toString());
    }

    @Test
    void animationsWithTheSameCleanedNameAreAllKept() {
        String file = "{\"format_version\":\"1.8.0\",\"animations\":{"
                + "\"animation.m.Walk\":{\"animation_length\":1,\"bones\":{\"a\":{\"rotation\":[1,0,0]}}},"
                + "\"animation.m.walk\":{\"animation_length\":1,\"bones\":{\"a\":{\"rotation\":[2,0,0]}}},"
                + "\"animation.n.WALK\":{\"animation_length\":1,\"bones\":{\"a\":{\"rotation\":[3,0,0]}}}}}";
        Map<String, AnimClip> clips = BedrockAnim.read(file);
        assertEquals(List.of("walk", "walk_2", "walk_3"), List.copyOf(clips.keySet()));
        assertEquals(1, clips.get("walk").eval("a", 0, 0, 0), 1e-9);
        assertEquals(3, clips.get("walk_3").eval("a", 0, 0, 0), 1e-9);
        assertEquals("walk_2", BedrockAnim.freeName("walk", clips.keySet().stream().limit(1).collect(
                java.util.stream.Collectors.toSet())));
        String longName = "a".repeat(AnimJson.MAX_STATE_NAME);
        String second = BedrockAnim.freeName(longName, java.util.Set.of(longName));
        assertEquals(AnimJson.MAX_STATE_NAME, second.length());
        assertTrue(second.endsWith("_2"), second);
    }

    // ---------------------------------------------------------------- bbmodel

    private static String bbmodel(String animations) {
        return "{\"meta\":{\"format_version\":\"4.10\"},\"animations\":[" + animations + "]}";
    }

    private static String keyframe(double time, String interpolation, double x) {
        return "{\"channel\":\"rotation\",\"time\":" + time + ",\"interpolation\":\"" + interpolation
                + "\",\"data_points\":[{\"x\":" + x + ",\"y\":0,\"z\":0}]}";
    }

    private static String animation(String name, String animators) {
        return "{\"name\":\"" + name + "\",\"length\":1,\"loop\":\"once\",\"animators\":{" + animators + "}}";
    }

    private static String animator(String id, String keyframes) {
        return "\"" + id + "\":{\"name\":\"" + id + "\",\"type\":\"bone\",\"keyframes\":[" + keyframes + "]}";
    }

    @Test
    void bbmodelAnimationsAreCappedWhileReading() {
        // Trop d'animateurs.
        StringBuilder animators = new StringBuilder();
        for (int i = 0; i <= AnimJson.MAX_BONES; i++) {
            animators.append(i == 0 ? "" : ",").append(animator("b" + i, keyframe(0, "linear", 1)));
        }
        String many = bbmodel(animation("walk", animators.toString()));
        assertTrue(assertThrows(DataException.class, () -> BbAnim.read(many)).getMessage().contains("_bones|"));
        // Trop de clés sur un animateur.
        StringBuilder keys = new StringBuilder();
        for (int i = 0; i <= AnimJson.MAX_KEYS / 3; i++) {
            keys.append(i == 0 ? "" : ",").append(keyframe((i % 1200) / 20.0, "linear", i));
        }
        String heavy = bbmodel(animation("walk", animator("arm", keys.toString())));
        assertTrue(assertThrows(DataException.class, () -> BbAnim.read(heavy)).getMessage().contains("_keys|"));
        // Temps hors de la durée admise, négatif ou non fini.
        for (String time : new String[] {"1.0E8", "-1", "61"}) {
            String late = bbmodel(animation("walk", animator("arm", keyframe(0, "linear", 1).replace(
                    "\"time\":0.0", "\"time\":" + time))));
            assertThrows(DataException.class, () -> BbAnim.read(late), time);
        }
        // Trop d'animations.
        StringBuilder animations = new StringBuilder();
        for (int i = 0; i <= 4 * AnimJson.MAX_STATES; i++) {
            animations.append(i == 0 ? "" : ",").append(animation("a" + i, animator("arm", keyframe(0, "linear", 1))));
        }
        assertThrows(DataException.class, () -> BbAnim.read(bbmodel(animations.toString())));
        // La durée écrite reste bornée, un fichier ordinaire passe.
        Map<String, AnimClip> ok = BbAnim.read(bbmodel(animation("walk", animator("arm", keyframe(0, "linear", 1)
                + "," + keyframe(60, "linear", 2))).replace("\"length\":1", "\"length\":1.0E12")));
        assertEquals(AnimJson.MAX_LENGTH, ok.get("walk").length);
    }

    @Test
    void bbmodelAnimationsWithTheSameCleanedNameAreAllKept() {
        Map<String, AnimClip> clips = BbAnim.read(bbmodel(animation("Walk", animator("arm", keyframe(0, "linear", 1)))
                + "," + animation("walk", animator("arm", keyframe(0, "linear", 2)))));
        assertEquals(List.of("walk", "walk_2"), List.copyOf(clips.keySet()));
    }

    @Test
    void smoothBbmodelKeysDoNotMoveAtTheFirstRecalc() {
        Map<String, AnimClip> clips = BbAnim.read(bbmodel(animation("walk", animator("arm",
                keyframe(0, "catmullrom", 0) + "," + keyframe(0.5, "catmullrom", 40) + ","
                        + keyframe(1, "catmullrom", 90)))));
        AnimCurve curve = clips.get("walk").base().curve("arm", 0, false);
        double before = curve.eval(15);
        AnimCurve.Key last = curve.at(20);
        double lv = last.lv;
        curve.recalc();
        assertEquals(lv, last.lv, 1e-12, "poignée de la dernière clé");
        assertEquals(before, curve.eval(15), 1e-12);
    }

    // ---------------------------------------------------------------- clip compilé, rig

    @Test
    void anEmptyCurveOnAShortestPathBoneCompiles() {
        AnimClip c = new AnimClip();
        c.length = 10;
        c.shortest.add("arm");
        c.base().curve("arm", 0, true).set(0, 10);
        c.base().curve("arm", 0, true).set(10, 50);
        c.base().curve("arm", 1, true);
        CompiledClip compiled = CompiledClip.bind(c, new String[] {"arm"});
        float[] pose = new float[AnimClip.CHANNEL_COUNT];
        compiled.apply(10, 1, pose);
        assertEquals(50, pose[0], 1e-3);
    }

    @Test
    void constantTracksPlayTheSameValueEverywhere() {
        AnimClip c = new AnimClip();
        c.length = AnimJson.MAX_LENGTH;
        c.base().curve("arm", 0, true).set(0, 12);
        c.base().curve("arm", 7, true).set(300, 1.5);
        AnimCurve moving = c.base().curve("arm", 1, true);
        moving.set(0, 0).interp = AnimCurve.LINEAR;
        moving.set(1200, 120).interp = AnimCurve.LINEAR;
        moving.recalc();
        CompiledClip compiled = CompiledClip.bind(c, new String[] {"arm"});
        assertEquals(3, compiled.tracks());
        assertTrue(compiled.sampleCount() < 2 * (AnimJson.MAX_LENGTH + 1), "pistes constantes : un seul nombre");
        for (float time : new float[] {0, 0.5F, 299.5F, 600, 1200}) {
            float[] pose = new float[AnimClip.CHANNEL_COUNT];
            pose[7] = 1;
            compiled.apply(time, 1, pose);
            assertEquals(12, pose[0], 1e-6);
            assertEquals(time / 10, pose[1], 1e-3);
            assertEquals(1.5, pose[7], 1e-6);
        }
    }

    @Test
    void rigLimitsMustBeFinite() {
        String head = "{\"ik\":[{\"name\":\"arm\",\"bones\":[\"upper\",\"lower\"],";
        assertFalse(IkRig.parse(head + "\"min\":[[-10,0,0],[0,0,0]],\"max\":[[10,0,0],[0,0,0]]}]}").chains.isEmpty());
        assertThrows(DataException.class, () -> IkRig.parse(head + "\"min\":[[NaN,0,0],[0,0,0]]}]}"));
        assertThrows(DataException.class, () -> IkRig.parse(head + "\"max\":[[0,0,0],[0,Infinity,0]]}]}"));
    }

    // ---------------------------------------------------------------- cuisson

    @Test
    void anExhaustedBakeBudgetIsReported() {
        AnimClip c = new AnimClip();
        c.length = AnimJson.MAX_LENGTH;
        AnimCurve rx = c.base().curve("arm", 0, true);
        // Dents de scie à poignées libres : chaque segment demande toutes ses clés.
        for (int tick = 0; tick <= AnimJson.MAX_LENGTH; tick += 40) {
            AnimCurve.Key k = rx.set(tick, tick % 80 == 0 ? 0 : 90);
            k.interp = AnimCurve.BEZIER;
            k.handle = AnimCurve.FREE;
            k.lt = -13;
            k.rt = 13;
            k.lv = 400;
            k.rv = -400;
        }
        rx.recalc();
        Map<String, AnimClip> clips = new LinkedHashMap<>();
        clips.put("walk", c);
        List<String> notes = new java.util.ArrayList<>();
        BedrockAnim.write("m", clips, 1.0e-4, notes);
        assertEquals(1, notes.size(), notes.toString());
        assertTrue(notes.get(0).contains("walk") && notes.get(0).contains("arm"), notes.get(0));
        // Un clip simple ne signale rien.
        notes.clear();
        BedrockAnim.write("m", Map.of("walk", twoEvents()), BezierBake.DEFAULT_TOLERANCE, notes);
        assertTrue(notes.isEmpty(), notes.toString());
    }
}
