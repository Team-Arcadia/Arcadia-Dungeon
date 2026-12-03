package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.BbModel;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Animations {@code .bbmodel} : fichiers d'essai écrits à la main d'après la documentation publique du format
 * (page « The .bbmodel format » du wiki de Blockbench, changements cassants de la 5.0 : « Values were inverted on
 * the X axis for position keyframes and on the X and Y axis for rotation » avant la 5.0, et groupes écrits à part
 * de l'arbre depuis). {@code hand_v4.bbmodel} et {@code hand_v5.bbmodel} décrivent le même geste dans chacune des
 * deux conventions : ils doivent donner le même clip. Puis aller-retour export → import sur des clips tirés au
 * hasard. Ces fichiers n'ont pas été ouverts dans le vrai logiciel.
 */
class BbAnimHandFilesTest {

    static String resource(String name) {
        try (InputStream in = BbAnimHandFilesTest.class.getResourceAsStream("/exchange/" + name)) {
            assertNotNull(in, "ressource de test absente : " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Écart maximal entre deux clips, échantillonnés tous les demi-ticks sur tous les os et canaux. */
    static double distance(AnimClip a, AnimClip b) {
        double worst = a.length == b.length && a.end == b.end && a.bones().equals(b.bones()) ? 0 : 1e9;
        for (String bone : a.bones()) {
            for (int ch = 0; ch < AnimClip.CHANNEL_COUNT; ch++) {
                double neutral = AnimClip.scale(ch) ? 1 : 0;
                for (double t = 0; t <= a.length; t += 0.5) {
                    worst = Math.max(worst, Math.abs(a.eval(bone, ch, t, neutral) - b.eval(bone, ch, t, neutral)));
                }
            }
        }
        return worst;
    }

    @Test
    void handWrittenV4FileGivesGameSpaceValues() {
        AnimClip clip = BbAnim.read(resource("hand_v4.bbmodel")).get("swing");
        assertNotNull(clip);
        assertEquals(20, clip.length);
        assertEquals(AnimClip.LOOP, clip.end);
        // Format 4 : rotation déjà dans le sens des os du jeu ; position : y seul inversé.
        assertEquals(30, clip.eval("arm_r", 0, 10, 0), 1e-9);
        assertEquals(-45, clip.eval("arm_r", 1, 10, 0), 1e-9);
        assertEquals(90, clip.eval("arm_r", 2, 10, 0), 1e-9);
        assertEquals(15, clip.eval("arm_r", 0, 5, 0), 1e-9, "linéaire à mi-chemin");
        assertEquals(0, clip.eval("arm_r", 0, 20, 0), 1e-9, "nombre écrit en texte accepté");
        assertEquals(2, clip.eval("arm_r", 3, 10, 0), 1e-9);
        assertEquals(-3, clip.eval("arm_r", 4, 10, 0), 1e-9);
        assertEquals(-4, clip.eval("arm_r", 5, 10, 0), 1e-9);
        assertEquals(0, clip.eval("arm_r", 4, 9, 0), 1e-9, "palier jusqu'à la clé suivante");
        // Bézier : poignées en secondes et en écart à la clé, gardées telles quelles (ticks).
        AnimCurve.Key first = clip.base().curve("arm_r", 7, false).at(0);
        assertEquals(AnimCurve.BEZIER, first.interp);
        assertEquals(AnimCurve.FREE, first.handle);
        assertEquals(5, first.rt, 1e-9);
        assertEquals(0.5, first.rv, 1e-9);
        AnimCurve.Key last = clip.base().curve("arm_r", 7, false).at(20);
        assertEquals(-5, last.lt, 1e-9);
        assertEquals(1, clip.eval("arm_r", 7, 0, 1), 1e-9);
        assertEquals(2, clip.eval("arm_r", 7, 20, 1), 1e-9);
        // Points de contrôle (0 ; 1), (5 ; 1,5), (15 ; 2), (20 ; 2) : au milieu, t = 1/2 et y = 1,6875.
        assertEquals(1.6875, clip.eval("arm_r", 7, 10, 1), 1e-6);
        assertTrue(AnimJson.problems(clip).isEmpty(), AnimJson.problems(clip).toString());
    }

    @Test
    void v5FileWithFlippedSignsGivesTheSameClip() {
        AnimClip v4 = BbAnim.read(resource("hand_v4.bbmodel")).get("swing");
        AnimClip v5 = BbAnim.read(resource("hand_v5.bbmodel")).get("swing");
        assertNotNull(v5);
        assertEquals(0, distance(v4, v5), 1e-9, "les deux conventions de signes décrivent le même geste");
        assertEquals(30, v5.eval("arm_r", 0, 10, 0), 1e-9);
        assertEquals(2, v5.eval("arm_r", 3, 10, 0), 1e-9);
    }

    @Test
    void v5GroupsStoredApartAreReadLikeTheV4Outliner() {
        ModelDefinition v4 = BbModel.read(resource("hand_v4.bbmodel")).model();
        ModelDefinition v5 = BbModel.read(resource("hand_v5.bbmodel")).model();
        assertEquals(v4, v5, "format 5.0 : groupes à part de l'arbre");
        Bone arm = v5.bone("arm_r");
        assertNotNull(arm);
        assertEquals("root", arm.parent());
        assertEquals(new Vec3(5, 22, 0), arm.pivot());
        assertEquals(new Vec3(-10, -20, 30), arm.rotation());
        assertEquals(1, arm.cubes().size());
    }

    private static final ModelDefinition MODEL = new ModelDefinition(16, 16, List.of(
            new Bone("root", "", Vec3.ZERO, Vec3.ZERO, false, true, List.of()),
            new Bone("body", "root", new Vec3(0, 12, 0), Vec3.ZERO, false, true, List.of()),
            new Bone("arm_r", "body", new Vec3(-5, 22, 0), new Vec3(0, 0, 10), false, true, List.of())));

    /** Clip au hasard, dans la forme que le format sait porter : les trois axes d'un groupe ont les mêmes ticks. */
    static AnimClip random(long seed, boolean freeHandles) {
        Random random = new Random(seed);
        AnimClip clip = new AnimClip();
        clip.length = 40;
        clip.end = random.nextInt(3);
        for (String bone : List.of("root", "body", "arm_r")) {
            for (int group = 0; group < 3; group++) {
                if (random.nextInt(4) == 0) {
                    continue;
                }
                int style = random.nextInt(3);
                int tick = 0;
                while (tick <= clip.length) {
                    // Une clé du fichier porte une seule interpolation pour ses trois axes.
                    int interp = style == 0 ? AnimCurve.LINEAR : style == 1 ? (random.nextBoolean()
                            ? AnimCurve.STEP : AnimCurve.LINEAR) : AnimCurve.BEZIER;
                    for (int axis = 0; axis < 3; axis++) {
                        double value = group == 2 ? 0.5 + random.nextInt(300) / 100.0 : random.nextInt(36001) / 100.0 - 180;
                        AnimCurve.Key key = clip.base().curve(bone, group * 3 + axis, true).set(tick, value);
                        key.interp = interp;
                        key.handle = AnimCurve.AUTO;
                        if (freeHandles && key.interp == AnimCurve.BEZIER && random.nextBoolean()) {
                            key.handle = AnimCurve.FREE;
                            key.lt = -1 - random.nextInt(3);
                            key.rt = 1 + random.nextInt(3);
                            key.lv = random.nextInt(2001) / 100.0 - 10;
                            key.rv = random.nextInt(2001) / 100.0 - 10;
                        }
                    }
                    tick += 4 + random.nextInt(9);
                }
                for (int axis = 0; axis < 3; axis++) {
                    clip.base().curve(bone, group * 3 + axis, true).recalc();
                }
            }
        }
        return clip;
    }

    @Test
    void exportThenImportIsTheSameClipInBothConventions() {
        for (long seed = 1; seed <= 40; seed++) {
            Map<String, AnimClip> clips = new LinkedHashMap<>();
            clips.put("idle", random(seed, true));
            clips.put("attack1", random(seed * 31, true));
            String model = BbModel.write("test_model", MODEL, null);
            for (String version : new String[] {"4.10", "5.0"}) {
                String file = BbAnim.attach(model.replace("\"format_version\":\"4.10\"",
                        "\"format_version\":\"" + version + "\""), "test_model", clips);
                assertTrue(file.contains("\"format_version\":\"" + version + "\""));
                assertEquals(3, BbModel.read(file).model().bones().size(), "le fichier reste un modèle lisible");
                Map<String, AnimClip> back = BbAnim.read(file);
                assertEquals(clips.keySet(), back.keySet());
                for (String name : clips.keySet()) {
                    double d = distance(clips.get(name), back.get(name));
                    assertTrue(d < 2e-3, "graine " + seed + ", format " + version + ", clip " + name + " : écart " + d);
                    assertTrue(AnimJson.problems(back.get(name)).isEmpty());
                }
            }
        }
    }

    @Test
    void theTwoConventionsWriteOppositeSignsForTheSameClip() {
        AnimClip clip = new AnimClip();
        clip.length = 10;
        for (int ch = 0; ch < 6; ch++) {
            clip.base().curve("arm_r", ch, true).set(10, 10 + ch).interp = AnimCurve.LINEAR;
        }
        String model = BbModel.write("test_model", MODEL, null);
        String v4 = BbAnim.attach(model, "test_model", Map.of("idle", clip));
        String v5 = BbAnim.attach(model.replace("\"4.10\"", "\"5.0\""), "test_model", Map.of("idle", clip));
        // Rotation (10, 11, 12) du jeu : telle quelle en 4.x, x et y inversés en 5.0.
        assertTrue(v4.contains("{\"x\":10.0,\"y\":11.0,\"z\":12.0}"), v4);
        assertTrue(v5.contains("{\"x\":-10.0,\"y\":-11.0,\"z\":12.0}"), v5);
        // Position (13, 14, 15) du jeu : y inversé en 4.x, x et y inversés en 5.0.
        assertTrue(v4.contains("{\"x\":13.0,\"y\":-14.0,\"z\":15.0}"), v4);
        assertTrue(v5.contains("{\"x\":-13.0,\"y\":-14.0,\"z\":15.0}"), v5);
    }
}
