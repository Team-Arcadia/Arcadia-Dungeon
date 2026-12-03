package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.BbModel;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Clips : fichier, bornes, couches, forme compilée, mélange, événements, recalage, cuisson, passerelle bbmodel. */
class AnimClipTest {

    private static final String[] BONES = {"root", "body", "arm_r", "arm_l", "weapon"};

    private static AnimClip sample() {
        AnimClip clip = new AnimClip();
        clip.model = "peaks_squire";
        clip.length = 34;
        clip.markers.put("strike", 18);
        AnimClip.Layer base = clip.base();
        base.curve("arm_r", 0, true).set(0, 0);
        base.curve("arm_r", 0, true).set(12, -140);
        base.curve("arm_r", 0, true).set(18, 35).interp = AnimCurve.LINEAR;
        base.curve("arm_r", 0, true).set(34, 0);
        AnimCurve.Key free = base.curve("arm_r", 2, true).set(12, -20);
        free.handle = AnimCurve.FREE;
        free.lt = -4;
        free.rt = 2;
        free.rv = 6;
        base.curve("arm_r", 2, true).set(0, 0);
        base.curve("body", 4, true).set(0, 0);
        base.curve("body", 4, true).set(18, 1.5).interp = AnimCurve.STEP;
        base.curve("body", 4, true).set(34, 0);
        base.curve("weapon", 6, true).set(0, 1);
        base.curve("weapon", 6, true).set(34, 2);
        clip.events.add(new AnimClip.Event(17, "sound", "arcadia_dungeon:enemy.sword_swing", ""));
        clip.events.add(new AnimClip.Event(18, "fx", "shockwave", "weapon"));
        return clip;
    }

    @Test
    void jsonRoundTripKeepsEverythingAndUnknownFields() {
        AnimClip clip = sample();
        clip.shortest.add("weapon");
        clip.fadeIn = 3;
        clip.end = AnimClip.LOOP;
        clip.loopFrom = 4;
        String text = AnimJson.write(clip);
        AnimClip back = AnimJson.parse(text);
        assertEquals(text, AnimJson.write(back));
        assertEquals(-140, back.base().curve("arm_r", 0, false).eval(12), 0);
        assertEquals(AnimCurve.FREE, back.base().curve("arm_r", 2, false).at(12).handle);
        assertEquals(6, back.base().curve("arm_r", 2, false).at(12).rv, 0);
        assertEquals(2, back.events.size());
        assertTrue(back.shortest.contains("weapon"));
        // Un champ d'une version plus récente survit à la réécriture.
        String newer = text.substring(0, text.length() - 1) + ",\"future_field\":{\"a\":[1,2]}}";
        assertTrue(AnimJson.write(AnimJson.parse(newer)).contains("\"future_field\":{\"a\":[1,2]}"));
        // Entrée sale nettoyée : clés dans le désordre, doublon (la dernière gagne), poids hors bornes.
        AnimClip dirty = AnimJson.parse("{\"schema_version\":1,\"length\":10,\"layers\":[{\"weight\":7,\"bones\":"
                + "{\"body\":{\"rx\":[[8,4],[2,1],[8,9]]}}}]}");
        assertEquals(2, dirty.keyCount());
        assertEquals(9, dirty.base().curve("body", 0, false).eval(8), 0);
        assertEquals(1, dirty.base().weight, 0);
    }

    @Test
    void readerAndValidatorRefuseWhatIsOutOfBounds() {
        String head = "{\"schema_version\":1,\"length\":10,\"layers\":[{\"bones\":{\"body\":{";
        for (String bad : new String[] {
                "[]", "nul", "{\"schema_version\":2,\"length\":10}", "{\"schema_version\":1,\"length\":0}",
                "{\"schema_version\":1,\"length\":99999}", "{\"schema_version\":1,\"length\":10,\"end\":\"twice\"}",
                head + "\"rx\":[[2,NaN]]}}}]}", head + "\"rx\":[[2,1e999]]}}}]}", head + "\"rw\":[[2,1]]}}}]}",
                head + "\"rx\":[[20,1]]}}}]}", head + "\"sx\":[[2,-1]]}}}]}", head + "\"rx\":[[2,1,\"wobble\"]]}}}]}",
                "{\"schema_version\":1,\"length\":10,\"layers\":[{\"bones\":{\"Bad Name\":{\"rx\":[[1,1]]}}}]}",
                "{\"schema_version\":1,\"length\":10,\"events\":[{\"at\":3,\"type\":\"command\",\"id\":\"x\"}]}",
                "{\"schema_version\":1,\"length\":10,\"markers\":{\"strike\":40}}",
                "{\"schema_version\":1,\"length\":10,\"loop_from\":10}"}) {
            assertThrows(DataException.class, () -> AnimJson.parse(bad), bad);
        }
        // Plafond de clés.
        StringBuilder many = new StringBuilder(head).append("\"rx\":[");
        for (int i = 0; i <= AnimJson.MAX_KEYS; i++) {
            many.append(i == 0 ? "" : ",").append("[1,").append(i).append("]");
        }
        assertThrows(DataException.class, () -> AnimJson.parse(many.append("]}}}]}").toString()));
        assertThrows(DataException.class, () -> AnimJson.parse(new byte[AnimJson.MAX_JSON_BYTES + 1]));
        assertTrue(AnimJson.validState("attack2"));
        assertFalse(AnimJson.validState("../etc"));
        assertFalse(AnimJson.validState(""));
    }

    @Test
    void layersOverrideAddWeightMuteSolo() {
        AnimClip clip = new AnimClip();
        clip.base().curve("body", 0, true).set(0, 40);
        // Os sans clé : ce qu'il y a dessous passe tel quel.
        assertEquals(7.5, clip.eval("arm_l", 0, 3, 7.5), 0);
        assertFalse(clip.keyed("arm_l", 0));
        assertEquals(40, clip.eval("body", 0, 3, 7.5), 0);
        clip.base().weight = 0.25;
        assertEquals(7.5 + (40 - 7.5) * 0.25, clip.eval("body", 0, 3, 7.5), 1e-9);
        clip.base().weight = 1;
        AnimClip.Layer add = new AnimClip.Layer();
        add.additive = true;
        add.weight = 0.5;
        add.curve("body", 0, true).set(0, 10);
        add.curve("body", 6, true).set(0, 3);
        clip.layers.add(add);
        assertEquals(45, clip.eval("body", 0, 0, 0), 1e-9);
        // Échelles multiplicatives : 2 × (1 + (3 − 1) × 0,5).
        assertEquals(4, clip.eval("body", 6, 0, 2), 1e-9);
        add.mute = true;
        assertEquals(40, clip.eval("body", 0, 0, 0), 0);
        add.mute = false;
        add.solo = true;
        assertEquals(5, clip.eval("body", 0, 0, 0), 1e-9);
        add.solo = false;
        add.mask.add("arm_r");
        assertEquals(40, clip.eval("body", 0, 0, 0), 0);
    }

    @Test
    void compiledClipMatchesEditableAtEveryTick() {
        AnimClip clip = sample();
        AnimClip.Layer add = new AnimClip.Layer();
        add.additive = true;
        add.weight = 0.5;
        add.curve("arm_r", 0, true).set(0, 0);
        add.curve("arm_r", 0, true).set(34, 20);
        add.curve("ghost_bone", 1, true).set(0, 5);
        clip.layers.add(add);
        CompiledClip compiled = CompiledClip.bind(clip, BONES);
        assertEquals(List.of("ghost_bone"), compiled.missing());
        assertEquals(18, compiled.strike);
        float[] pose = new float[BONES.length * 9];
        for (int t = 0; t <= clip.length; t++) {
            Skeleton.reset(pose);
            pose[3 * 9] = 11;
            compiled.apply(t, 1, pose);
            for (int b = 0; b < BONES.length; b++) {
                for (int ch = 0; ch < 9; ch++) {
                    double under = b == 3 && ch == 0 ? 11 : ch >= 6 ? 1 : 0;
                    assertEquals(clip.eval(BONES[b], ch, t, under), pose[b * 9 + ch], 1e-3, BONES[b] + "." + ch + "@" + t);
                }
            }
        }
        // Entre deux ticks : interpolation linéaire des échantillons ; poids global = fondu avec le dessous.
        Skeleton.reset(pose);
        compiled.apply(15, 0.5F, pose);
        assertEquals(clip.eval("arm_r", 0, 15, 0) * 0.5, pose[2 * 9], 0.05);
        // Mesure grossière « zéro allocation » : beaucoup d'images sans que le tas ne bouge de façon notable.
        Runtime rt = Runtime.getRuntime();
        long before = rt.totalMemory() - rt.freeMemory();
        for (int i = 0; i < 200_000; i++) {
            compiled.apply(i % 34 + 0.3F, 1, pose);
        }
        assertTrue(rt.totalMemory() - rt.freeMemory() - before < 4 * 1024 * 1024, "le chemin chaud alloue");
    }

    @Test
    void shortestPathBoneGoesThroughHalfTurn() {
        AnimClip clip = new AnimClip();
        clip.length = 10;
        clip.base().curve("weapon", 2, true).set(0, 170).interp = AnimCurve.LINEAR;
        clip.base().curve("weapon", 2, true).set(10, -170);
        CompiledClip plain = CompiledClip.bind(clip, BONES);
        assertEquals(0, plain.value(0, 5), 1e-3);
        clip.shortest.add("weapon");
        CompiledClip shortest = CompiledClip.bind(clip, BONES);
        int z = -1;
        for (int i = 0; i < shortest.tracks(); i++) {
            z = shortest.channel(i) == 2 ? i : z;
        }
        assertEquals(180, Math.abs(shortest.value(z, 5)), 1e-3);
        // Pas de saut d'un tick à l'autre : les angles sont déroulés.
        for (int t = 0; t < 10; t++) {
            assertTrue(Math.abs(shortest.value(z, t + 1) - shortest.value(z, t)) < 5);
        }
    }

    @Test
    void blendCrossfadeMaskAndAdditive() {
        float[] a = {10, 0, 0, 0, 0, 0, 1, 1, 1, 20, 0, 0, 0, 0, 0, 2, 1, 1};
        float[] b = {30, Float.NaN, 0, 0, 0, 0, 1, 1, 1, 60, 0, 0, 0, 0, 0, 3, 1, 1};
        float[] out = new float[18];
        AnimBlend.crossfade(a, b, 0.25F, out);
        assertEquals(15, out[0], 1e-6);
        assertEquals(0, out[1], 0);
        assertEquals(30, out[9], 1e-6);
        AnimBlend.layer(a, b, new boolean[] {false, true}, 1, out);
        assertEquals(10, out[0], 0);
        assertEquals(60, out[9], 0);
        AnimBlend.additive(a, b, null, 0.5F, out);
        assertEquals(25, out[0], 1e-6);
        assertEquals(2 * (1 + (3 - 1) * 0.5F), out[15], 1e-6);
        ModelDefinition model = new ModelDefinition(16, 16, List.of(
                new Bone("root", "", Vec3.ZERO, Vec3.ZERO, false, true, List.of()),
                new Bone("legs", "root", Vec3.ZERO, Vec3.ZERO, false, true, List.of()),
                new Bone("body", "root", Vec3.ZERO, Vec3.ZERO, false, true, List.of()),
                new Bone("arm_r", "body", Vec3.ZERO, Vec3.ZERO, false, true, List.of())));
        boolean[] upper = AnimBlend.subtree(new Skeleton(model), "body");
        assertFalse(upper[0] || upper[1]);
        assertTrue(upper[2] && upper[3]);
    }

    @Test
    void eventsFireOncePerCrossing() {
        AnimClip clip = sample();
        clip.end = AnimClip.LOOP;
        CompiledClip compiled = CompiledClip.bind(clip, BONES);
        List<Integer> fired = new ArrayList<>();
        compiled.events(16.2F, 17.4F, 5, fired::add);
        assertEquals(List.of(0), fired);
        compiled.events(17.4F, 17.9F, 5, fired::add);
        assertEquals(1, fired.size());
        compiled.events(17.9F, 18F, 5, fired::add);
        assertEquals(List.of(0, 1), fired);
        fired.clear();
        // Entrée en vue en cours de clip, saut de temps, image identique : rien.
        compiled.events(-1, 20, 5, fired::add);
        compiled.events(2, 30, 5, fired::add);
        compiled.events(17, 17, 5, fired::add);
        assertTrue(fired.isEmpty());
        // Passage du bouclage : la fin du tour puis le début du suivant.
        clip.events.add(new AnimClip.Event(0, "marker", "start", ""));
        clip.events.add(new AnimClip.Event(34, "marker", "end", ""));
        clip.events.sort((x, y) -> Integer.compare(x.at(), y.at()));
        compiled = CompiledClip.bind(clip, BONES);
        compiled.events(33.5F, 0.4F, 5, fired::add);
        assertEquals(List.of(3, 0), fired);
        // Hors boucle, un retour en arrière ne rejoue rien.
        clip.end = AnimClip.ONCE;
        fired.clear();
        CompiledClip.bind(clip, BONES).events(33.5F, 0.4F, 5, fired::add);
        assertTrue(fired.isEmpty());
    }

    @Test
    void timeLoopHoldFadeAndServerWindupRetiming() {
        assertEquals(34, AnimClip.time(50, 34, AnimClip.ONCE, 0), 0);
        assertEquals(34, AnimClip.time(50, 34, AnimClip.HOLD, 0), 0);
        assertEquals(16, AnimClip.time(50, 34, AnimClip.LOOP, 0), 1e-4);
        assertEquals(4 + (50 - 4) % 30, AnimClip.time(50, 34, AnimClip.LOOP, 4), 1e-4);
        // Le repère d'impact (tick 18 du clip) tombe sur l'anticipation du serveur, quelle que soit sa durée.
        for (int windup : new int[] {6, 18, 25, 60}) {
            assertEquals(18, AnimClip.retime(windup, windup, 18), 1e-4);
            assertEquals(9, AnimClip.retime(windup / 2F, windup, 18), 1e-4);
            assertEquals(18 + 5, AnimClip.retime(windup + 5, windup, 18), 1e-4);
        }
        assertEquals(7, AnimClip.retime(7, 20, 0), 0);
        AnimClip clip = sample();
        clip.fadeIn = 4;
        clip.fadeOut = 10;
        CompiledClip c = CompiledClip.bind(clip, BONES);
        assertEquals(0.5F, c.fade(2), 1e-6);
        assertEquals(1, c.fade(10), 0);
        assertEquals(0.5F, c.fade(29), 1e-6);
        assertTrue(c.playing(34));
        assertFalse(c.playing(34.5F));
        // Étirer : les clés, le repère et les événements suivent.
        clip.stretch(68);
        assertEquals(36, clip.markers.get("strike"));
        assertEquals(-140, clip.base().curve("arm_r", 0, false).eval(24), 0);
        assertEquals(34, clip.events.get(0).at());
    }

    @Test
    void bakingACodedPoseReplaysItAtEveryTick() {
        // Une « animation codée » : balancement, à-coup, canal immobile, échelle.
        AnimBaker.Source coded = (tick, out) -> {
            out[2 * 9] = (float) (Math.sin(tick * 0.31) * 80);
            out[2 * 9 + 2] = tick < 12 ? tick * 2.5F : 30 - (tick - 12) * 0.5F;
            out[9 + 4] = tick == 18 ? 3 : 0;
            out[4 * 9 + 6] = 1 + tick * 0.01F;
        };
        float[] expected = new float[BONES.length * 9], got = new float[BONES.length * 9];
        for (double tolerance : new double[] {0, 0.05}) {
            AnimClip clip = AnimBaker.bake("peaks_squire", BONES, 40, tolerance, coded);
            assertTrue(AnimJson.problems(clip).isEmpty());
            assertFalse(clip.keyed("arm_l", 0), "un canal immobile ne reçoit pas de clé");
            CompiledClip compiled = CompiledClip.bind(AnimJson.parse(AnimJson.write(clip)), BONES);
            for (int t = 0; t <= 40; t++) {
                Skeleton.reset(expected);
                coded.pose(t, expected);
                Skeleton.reset(got);
                compiled.apply(t, 1, got);
                for (int i = 0; i < got.length; i++) {
                    assertEquals(expected[i], got[i], tolerance + 2e-3, "canal " + i + " au tick " + t);
                }
            }
            if (tolerance > 0) {
                // La réduction retire des clés : la rampe linéaire n'en garde que ses coins.
                assertTrue(clip.base().curve("arm_r", 2, false).keys().size() <= 4);
                assertTrue(clip.keyCount() < 41 * 4);
            } else {
                assertEquals(41, clip.base().curve("arm_r", 0, false).keys().size());
            }
        }
    }

    @Test
    void bbmodelAnimationsRoundTrip() {
        ModelDefinition model = new ModelDefinition(16, 16, List.of(
                new Bone("root", "", Vec3.ZERO, Vec3.ZERO, false, true, List.of()),
                new Bone("body", "root", new Vec3(0, 12, 0), Vec3.ZERO, false, true, List.of()),
                new Bone("arm_r", "body", new Vec3(-5, 22, 0), Vec3.ZERO, false, true, List.of())));
        AnimClip clip = new AnimClip();
        clip.length = 30;
        clip.end = AnimClip.LOOP;
        clip.base().curve("arm_r", 0, true).set(0, 0).interp = AnimCurve.LINEAR;
        clip.base().curve("arm_r", 0, true).set(10, -90).interp = AnimCurve.LINEAR;
        clip.base().curve("arm_r", 1, true).set(10, 15).interp = AnimCurve.LINEAR;
        clip.base().curve("arm_r", 0, true).set(30, 0);
        clip.base().curve("body", 3, true).set(0, 2).interp = AnimCurve.STEP;
        clip.base().curve("body", 4, true).set(0, -1).interp = AnimCurve.STEP;
        clip.base().curve("body", 6, true).set(5, 1.5).interp = AnimCurve.LINEAR;
        String file = BbAnim.attach(BbModel.write("test_model", model, null), "test_model", Map.of("attack1", clip));
        // Le fichier reste un modèle lisible, et ses animations reviennent à l'identique (valeurs aux clés).
        assertEquals(3, BbModel.read(file).model().bones().size());
        Map<String, AnimClip> back = BbAnim.read(file);
        assertEquals(1, back.size());
        AnimClip got = back.get("attack1");
        assertEquals(30, got.length);
        assertEquals(AnimClip.LOOP, got.end);
        for (int t : new int[] {0, 5, 10, 30}) {
            assertEquals(clip.eval("arm_r", 0, t, 0), got.eval("arm_r", 0, t, 0), 1e-3);
        }
        assertEquals(15, got.eval("arm_r", 1, 10, 0), 1e-6);
        assertEquals(2, got.eval("body", 3, 0, 0), 1e-6);
        assertEquals(-1, got.eval("body", 4, 0, 0), 1e-6);
        assertEquals(1.5, got.eval("body", 6, 5, 1), 1e-6);
        assertEquals(AnimCurve.STEP, got.base().curve("body", 3, false).at(0).interp);
        assertTrue(AnimJson.problems(got).isEmpty());
        // Signes : format 4.x = position y inversée seulement ; format 5 = x et y inversés, rotation comprise.
        assertEquals(1, BbAnim.sign(0, false));
        assertEquals(-1, BbAnim.sign(4, false));
        assertEquals(-1, BbAnim.sign(0, true));
        assertEquals(-1, BbAnim.sign(3, true));
        assertEquals(1, BbAnim.sign(2, true));
        String v5 = file.replace("\"format_version\":\"4.10\"", "\"format_version\":\"5.0\"");
        assertEquals(90, BbAnim.read(v5).get("attack1").eval("arm_r", 0, 10, 0), 1e-6);
        // Expression calculée refusée proprement.
        String molang = file.replace("\"x\":-90.0", "\"x\":\"math.sin(q.anim_time)\"");
        assertTrue(!molang.equals(file));
        assertThrows(DataException.class, () -> BbAnim.read(molang));
    }
}
