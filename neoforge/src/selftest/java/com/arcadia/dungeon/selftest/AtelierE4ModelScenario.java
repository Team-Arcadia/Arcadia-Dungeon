package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.client.atelier.AtelierUv;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.arcadia.dungeon.core.model.ModelLimits;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Correctifs de l'audit E4, lot du modèle, joués dans le scénario {@code atelier}. Sondes directes sur un document
 * à part (plafonds d'os et de cubes, collage sans étape vide, verrous d'île qui suivent leur cube, rangement des UV
 * autour des faces, étape vide retirée), puis vrais gestes dans l'écran : flèches sans effet hors du mode Édition,
 * rectangle d'UV qu'on ne peut pas attraper hors de la planche, glisser revenu au départ sans étape d'annulation.
 */
final class AtelierE4ModelScenario {

    private static String seen = "";
    private static Sel picked;
    private static Cube cubeBefore;
    private static int undoBefore;

    private AtelierE4ModelScenario() {}

    private static Cube box(String name, int size, int u, int v) {
        return Cube.box(name, Vec3.ZERO, new Vec3(size, size, size), 0, u, v);
    }

    private static Bone bone(String name, List<Cube> cubes) {
        return new Bone(name, "", Vec3.ZERO, Vec3.ZERO, false, true, cubes);
    }

    private static AtelierDoc docOf(int texture, Bone... bones) {
        return new AtelierDoc("e4_sonde", new ModelDefinition(texture, texture, List.of(bones)),
                new int[texture * texture]);
    }

    /** I6 : au plafond, ajouter ou dupliquer est refusé sans rien changer ni garder d'étape d'annulation. */
    private static boolean limits() {
        List<Cube> full = new ArrayList<>();
        for (int i = 0; i < ModelLimits.MAX_CUBES; i++) {
            full.add(box("c", 1, 0, 0));
        }
        AtelierDoc cubes = docOf(16, bone("root", full));
        boolean add = cubes.addCube("root") == null;
        cubes.select(new Sel("root", 0), false);
        int dup = cubes.duplicate();
        boolean cubesHeld = add && dup == -1 && cubes.undoSize() == 0
                && cubes.model().cubeCount() == ModelLimits.MAX_CUBES;

        Bone[] many = new Bone[ModelLimits.MAX_BONES];
        for (int i = 0; i < many.length; i++) {
            many[i] = bone("b" + i, List.of());
        }
        AtelierDoc bones = docOf(16, many);
        boolean addBone = bones.addBone("") == null;
        bones.select(new Sel("b0", -1), false);
        int dupBone = bones.duplicate();
        boolean bonesHeld = addBone && dupBone == -1 && bones.undoSize() == 0
                && bones.model().bones().size() == ModelLimits.MAX_BONES;

        // Sous le plafond, rien n'est refusé ; une sélection sans rien de valable ne garde pas d'étape.
        AtelierDoc small = docOf(16, bone("root", List.of(box("c", 1, 0, 0))));
        small.select(new Sel("root", 0), false);
        boolean free = small.duplicate() == 1 && small.undoSize() == 1 && small.addBone("root") != null
                && small.addCube("root") != null;
        AtelierDoc stale = docOf(16, bone("root", List.of(box("c", 1, 0, 0))));
        stale.selection.add(new Sel("ghost", 3));
        boolean nothing = stale.duplicate() == 0 && stale.undoSize() == 0;
        seen = "cubes " + add + "/" + dup + "/" + cubes.undoSize() + ", os " + addBone + "/" + dupBone + "/"
                + bones.undoSize() + ", libre " + free + ", vide " + nothing;
        return cubesHeld && bonesHeld && free && nothing;
    }

    /** m10 : coller dans un os absent ou verrouillé ne garde pas d'étape d'annulation. */
    private static boolean pasteGuards() {
        AtelierDoc d = docOf(16, bone("a", List.of(box("c", 1, 0, 0))), bone("b", List.of()));
        d.select(new Sel("a", 0), false);
        int copied = d.copy();
        d.selection.clear();
        d.selection.add(new Sel("ghost", -1));
        int ghost = d.paste();
        int afterGhost = d.undoSize();
        d.select(new Sel("b", -1), false);
        d.toggle("b", 2);
        int lockedPaste = d.paste();
        int afterLocked = d.undoSize();
        d.toggle("b", 2);
        int ok = d.paste();
        seen = "copiés " + copied + ", os absent " + ghost + "/" + afterGhost + ", verrouillé " + lockedPaste + "/"
                + afterLocked + ", libre " + ok + "/" + d.undoSize();
        return copied == 1 && ghost == 0 && afterGhost == 0 && lockedPaste == 0 && afterLocked == 0 && ok == 1
                && d.undoSize() == 1 && d.model().bone("b").cubes().size() == 1;
    }

    /** I7 : le verrou d'île et la face choisie du cube 2 le suivent (suppression, annulation, renommage, autre os). */
    private static boolean marksFollow() {
        AtelierDoc d = docOf(32, bone("root", List.of(box("c0", 1, 0, 0), box("c1", 2, 8, 0), box("c2", 3, 16, 0))));
        d.uvLocked.add("root|2");
        d.uvFaces.add("root|2|NORTH");
        d.select(new Sel("root", 0), false);
        d.delete();
        boolean afterDelete = d.uvLocked.equals(Set.of("root|1")) && d.uvFaces.equals(Set.of("root|1|NORTH"));
        d.undo();
        boolean afterUndo = d.uvLocked.equals(Set.of("root|2")) && d.uvFaces.equals(Set.of("root|2|NORTH"));
        boolean renamed = d.rename(new Sel("root", -1), "trunk");
        boolean afterRename = renamed && d.uvLocked.equals(Set.of("trunk|2"));
        Sel other = d.addBone("");
        boolean moved = other != null && d.reparent(new Sel("trunk", 2), other.bone());
        boolean afterMove = moved && d.uvLocked.equals(Set.of(other.bone() + "|0"))
                && d.uvFaces.equals(Set.of(other.bone() + "|0|NORTH"));
        // Un déplacement refait le cube sur place : la marque reste ; le cube supprimé : elle tombe.
        d.select(new Sel(other.bone(), 0), false);
        d.push();
        d.transform(0, 1, 0, 0);
        boolean afterEdit = d.uvLocked.equals(Set.of(other.bone() + "|0"));
        d.delete();
        boolean afterGone = d.uvLocked.isEmpty() && d.uvFaces.isEmpty();
        seen = "suppression " + afterDelete + ", annulation " + afterUndo + ", renommage " + afterRename
                + ", autre os " + afterMove + ", déplacement " + afterEdit + ", cube supprimé " + afterGone
                + " ; verrous " + d.uvLocked;
        return afterDelete && afterUndo && afterRename && afterMove && afterEdit && afterGone;
    }

    /** I8 : « Ranger » ne pose aucun dépliage en boîte sur le rectangle d'un cube en UV par face. */
    private static boolean repackAroundFaces() {
        int red = 0xFFFF0000, blue = 0xFF0000FF, w = 32;
        Cube faced = new Cube("face", Vec3.ZERO, new Vec3(8, 8, 1), 0, Vec3.ZERO, Vec3.ZERO, false, -1, -1,
                Map.of(Face.NORTH, new FaceUv(0, 0, 8, 8, 0)));
        AtelierDoc d = docOf(w, bone("root", List.of(faced, box("boite", 2, 20, 20))));
        int[] pixels = d.pixels();
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                pixels[y * w + x] = red;
            }
        }
        for (int y = 20; y < 24; y++) {
            for (int x = 20; x < 28; x++) {
                pixels[y * w + x] = blue;
            }
        }
        boolean done = AtelierUv.repack(d);
        Cube boxed = d.model().bone("root").cubes().get(1);
        int u = boxed.boxU(), v = boxed.boxV();
        // Emprise de la boîte de 2 px : 8 × 4.
        boolean apart = u >= 8 || v >= 8 || u + 8 <= 0 || v + 4 <= 0;
        boolean redKept = true;
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                redKept &= d.pixels()[y * d.width() + x] == red;
            }
        }
        boolean blueMoved = d.pixels()[(v + 2) * d.width() + u] == blue;
        seen = "rangé " + done + ", boîte en " + u + "," + v + ", face intacte " + redKept + ", pixels suivis "
                + blueMoved;
        return done && apart && redKept && blueMoved && d.model().bone("root").cubes().get(0).equals(faced);
    }

    /** m27 : une étape gardée puis rien de changé est retirée ; un vrai changement la garde. */
    private static boolean emptyStep() {
        AtelierDoc d = docOf(16, bone("root", List.of(box("c", 1, 0, 0))));
        d.select(new Sel("root", 0), false);
        d.push();
        d.transform(0, 1, 0, 0);
        d.transform(0, -1, 0, 0);
        boolean dropped = d.dropEmptyStep() && d.undoSize() == 0;
        d.push();
        d.transform(0, 1, 0, 0);
        boolean kept = !d.dropEmptyStep() && d.undoSize() == 1;
        seen = "aller-retour retiré " + dropped + ", changement gardé " + kept;
        return dropped && kept;
    }

    /** Enlève l'os {@code gone} et sa descendance ; {@code lift} : ses enfants directs passent au sommet à la place. */
    private static ModelDefinition without(ModelDefinition model, String gone, boolean lift) {
        List<Bone> out = new ArrayList<>();
        Set<String> dropped = new java.util.HashSet<>(Set.of(gone));
        for (Bone bone : model.bones()) {
            if (bone.name().equals(gone)) {
                continue;
            }
            if (dropped.contains(bone.parent())) {
                if (!lift) {
                    dropped.add(bone.name());
                    continue;
                }
                out.add(new Bone(bone.name(), "", bone.pivot(), bone.rotation(), bone.glow(), bone.visible(),
                        bone.cubes()));
                continue;
            }
            out.add(bone);
        }
        return new ModelDefinition(model.textureWidth(), model.textureHeight(), out);
    }

    /**
     * B3 : un coffre publié sans {@code coin}, sans {@code fly_gear}, sans {@code root}, ou avec {@code coin} rangé
     * sous {@code lid}, se cuit, se pose (fermé puis ouvert) et se dessine sans exception.
     */
    private static boolean chestWithoutBones() {
        String id = "chest_legendary";
        ModelDefinition full = com.arcadia.dungeon.client.model.ModelLibrary.defaultDefinition(id);
        if (full == null || full.bone("coin") == null || full.bone("fly_gear") == null || full.bone("root") == null
                || full.bone("lid") == null) {
            seen = "modèle livré " + id + " illisible ou sans ses os : " + (full == null ? null : full.boneNames());
            return false;
        }
        List<Bone> moved = new ArrayList<>();
        for (Bone bone : full.bones()) {
            if (!bone.name().equals("coin")) {
                moved.add(bone);
            }
        }
        Bone coin = full.bone("coin");
        moved.add(new Bone("coin", "lid", coin.pivot(), coin.rotation(), coin.glow(), coin.visible(), coin.cubes()));
        Map<String, ModelDefinition> cases = new java.util.LinkedHashMap<>();
        cases.put("complet", full);
        cases.put("sans coin", without(full, "coin", false));
        cases.put("sans fly_gear", without(full, "fly_gear", false));
        cases.put("sans root", without(full, "root", true));
        cases.put("coin sous lid", new ModelDefinition(full.textureWidth(), full.textureHeight(), moved));
        StringBuilder told = new StringBuilder();
        boolean ok = true;
        for (Map.Entry<String, ModelDefinition> entry : cases.entrySet()) {
            try {
                int drawn = com.arcadia.dungeon.client.chest.ChestModel.probe(id,
                        com.arcadia.dungeon.client.model.ModelLibrary.bakeData(id, entry.getValue()));
                told.append(entry.getKey()).append(" : ").append(drawn).append(" sommets ; ");
                ok &= drawn > 0;
            } catch (RuntimeException e) {
                told.append(entry.getKey()).append(" : ").append(e).append(" ; ");
                ok = false;
            }
        }
        seen = told.toString();
        return ok;
    }

    private static Cube pickedCube() {
        return doc() == null || picked == null ? null : doc().cube(picked);
    }

    /**
     * Un point du rectangle de la face active (à l'écran) qui tombe dans la vue 3D, à droite de la planche, ou
     * {@code null} : le rectangle zoomé peut déborder de tous côtés, son centre n'est donc pas forcément dehors.
     */
    private static double[] outside(int[] plank) {
        int[] r = screen().uv().screenRect();
        if (r == null || plank == null) {
            return null;
        }
        for (int y = r[1] + 2; y < r[3] - 1; y += 2) {
            for (int x = Math.max(r[0], plank[0] + plank[2] + 4) + 2; x < r[2] - 1; x += 2) {
                if (inside(screen().viewRect(), x, y)) {
                    return new double[] {x, y};
                }
            }
        }
        return null;
    }

    private static double[] target;

    private static boolean inside(int[] rect, double x, double y) {
        return rect != null && x >= rect[0] && y >= rect[1] && x < rect[0] + rect[2] && y < rect[1] + rect[3];
    }

    /** Pixels d'écran par pixel de texture sur la planche, d'après le rectangle de la face active. */
    private static double scale() {
        int[] at = screen().uv().screenRect();
        double[] face = screen().uv().faceRect();
        return (at[2] - at[0]) / Math.max(1e-6, face[2] - face[0]);
    }

    static void add(Scenario s) {
        s.expect("E4 modèle B3 : coffre sans coin, fly_gear ou root, ou coin sous lid, dessiné sans planter",
                AtelierE4ModelScenario::chestWithoutBones, () -> seen);
        s.expect("E4 modèle I6 : plafonds d'os et de cubes tenus par ajouter et dupliquer, sans étape vide",
                        AtelierE4ModelScenario::limits, () -> seen)
                .expect("E4 modèle m10 : coller dans un os absent ou verrouillé ne garde aucune étape",
                        AtelierE4ModelScenario::pasteGuards, () -> seen)
                .expect("E4 modèle I7 : verrou d'île et face choisie suivent leur cube",
                        AtelierE4ModelScenario::marksFollow, () -> seen)
                .expect("E4 modèle I8 : « Ranger » contourne les rectangles des cubes en UV par face",
                        AtelierE4ModelScenario::repackAroundFaces, () -> seen)
                .expect("E4 modèle m27 : étape d'annulation vide retirée en fin de geste",
                        AtelierE4ModelScenario::emptyStep, () -> seen);

        s.act("E4 modèle : Atelier sur " + ID + " sans brouillon, disposition d'origine, mode Édition", () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("Atelier ouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .act("premier cube du modèle choisi", () -> on(a -> {
                    a.tab(0);
                    a.dock().reset();
                    picked = null;
                    for (Bone bone : a.doc().model().bones()) {
                        if (picked == null && bone.visible() && !bone.cubes().isEmpty()) {
                            picked = new Sel(bone.name(), 0);
                        }
                    }
                    if (picked == null) {
                        throw new IllegalStateException("aucun cube dans " + ID);
                    }
                    a.doc().select(picked, false);
                }))
                .waitTicks(3)
                .act("I11 : mode Peinture, flèche droite puis déplacement demandé", () -> on(a -> {
                    a.tab(1);
                    cubeBefore = pickedCube();
                    undoBefore = a.doc().undoSize();
                    a.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0);
                    a.keyPressed(GLFW.GLFW_KEY_UP, 0, 0);
                    a.nudge(0, 1, 0, 0);
                }))
                .waitTicks(2)
                .expect("I11 : en Peinture le cube n'a pas bougé et aucune étape n'est gardée",
                        () -> cubeBefore != null && cubeBefore.equals(pickedCube())
                                && doc().undoSize() == undoBefore,
                        () -> "étapes " + undoBefore + " -> " + doc().undoSize() + ", cube " + pickedCube())
                .act("retour en Édition : le même déplacement agit", () -> on(a -> {
                    a.tab(0);
                    a.doc().select(picked, false);
                    a.nudge(0, 1, 0, 0);
                }))
                .waitTicks(2)
                .expect("I11 : en Édition le cube s'est déplacé d'un pixel (une étape)",
                        () -> pickedCube() != null && pickedCube().from().x() == cubeBefore.from().x() + 1
                                && doc().undoSize() == undoBefore + 1, () -> "cube " + pickedCube())
                .act("déplacement annulé, cube passé en UV par face", () -> on(a -> {
                    a.undo();
                    a.doc().select(picked, false);
                    a.uvFaceMode(true);
                    a.uvFace(0);
                }))
                .waitTicks(3)
                .expect("rectangle de la face active montré sur la planche", () -> screen().uv().screenRect() != null
                        && inside(screen().panelRect("plank"), center()[0], center()[1]), () -> "rectangle "
                        + java.util.Arrays.toString(screen().uv().screenRect()) + ", planche "
                        + java.util.Arrays.toString(screen().panelRect("plank")))
                .act("m27 : face tirée de deux pixels puis ramenée au départ, sans lâcher", () -> on(a -> {
                    undoBefore = a.doc().undoSize();
                    cubeBefore = pickedCube();
                    double[] c = center();
                    double[] face = a.uv().faceRect();
                    // Du côté où la face a de la place dans la texture.
                    double by = (face[0] >= 2 ? -2 : 2) * scale();
                    a.mouseClicked(c[0], c[1], 0);
                    a.mouseDragged(c[0] + by / 2, c[1], 0, by / 2, 0);
                    a.mouseDragged(c[0] + by, c[1], 0, by / 2, 0);
                    seen = "au milieu du geste : " + (a.doc().undoSize() - undoBefore) + " étape, face "
                            + (cubeBefore.equals(pickedCube()) ? "immobile" : "déplacée");
                    a.mouseDragged(c[0], c[1], 0, -by, 0);
                    a.mouseReleased(c[0], c[1], 0);
                }))
                .waitTicks(2)
                .expect("m27 : la face a bougé pendant le geste, et revenue au départ il ne reste aucune étape",
                        () -> seen.endsWith("1 étape, face déplacée") && cubeBefore.equals(pickedCube())
                                && doc().undoSize() == undoBefore,
                        () -> seen + " ; étapes " + undoBefore + " -> " + doc().undoSize())
                .act("I10 : planche zoomée jusqu'à ce que le rectangle de la face sorte dans la vue 3D", () -> on(a -> {
                    int[] plank = a.panelRect("plank");
                    target = outside(plank);
                    for (int k = 0; k < 16 && target == null; k++) {
                        // Zoom vers un point à gauche du rectangle, à sa hauteur : il file vers la droite.
                        double[] c = center();
                        a.mouseScrolled(Math.max(plank[0] + 8, Math.min(c[0] - 6, plank[0] + plank[2] - 8)), c[1], 0, 1);
                        target = outside(plank);
                    }
                    if (target == null) {
                        throw new IllegalStateException("le rectangle de la face n'est pas sorti de la planche : "
                                + java.util.Arrays.toString(a.uv().screenRect()));
                    }
                }))
                .waitTicks(2)
                .act("clic glissé de deux pixels de texture là où tombe le rectangle, hors de la planche", () -> on(a -> {
                    undoBefore = a.doc().undoSize();
                    cubeBefore = pickedCube();
                    double[] c = target;
                    double[] face = a.uv().faceRect();
                    double by = (face[0] >= 2 ? -2 : 2) * scale();
                    a.mouseClicked(c[0], c[1], 0);
                    a.mouseDragged(c[0] + by / 2, c[1], 0, by / 2, 0);
                    a.mouseDragged(c[0] + by, c[1], 0, by / 2, 0);
                    a.mouseReleased(c[0] + by, c[1], 0);
                }))
                .waitTicks(2)
                .expect("I10 : le clic hors de la planche n'a pas attrapé la face (UV inchangés, aucune étape)",
                        () -> cubeBefore != null && cubeBefore.equals(pickedCube())
                                && doc().undoSize() == undoBefore,
                        () -> "étapes " + undoBefore + " -> " + doc().undoSize() + ", faces "
                                + (pickedCube() == null ? null : pickedCube().faces()))
                .act("E4 modèle : Atelier refermé, brouillon retiré", () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                });
    }

    /** Milieu, à l'écran, du rectangle de la face active. */
    private static double[] center() {
        int[] r = screen().uv().screenRect();
        return r == null ? new double[] {-1, -1} : new double[] {(r[0] + r[2]) / 2.0, (r[1] + r[3]) / 2.0};
    }
}
