package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.anim.ClipEvents;
import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.anim;
import static com.arcadia.dungeon.selftest.AtelierScenario.click;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.need;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.overflow;
import static com.arcadia.dungeon.selftest.AtelierScenario.press;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;
import static com.arcadia.dungeon.selftest.AtelierScenario.tr;

import static com.arcadia.dungeon.selftest.AtelierV3Scenario.*;

/** Étapes de la passe 3 de l'Atelier : UV par face, gestes de l'éditeur, états libres, couches et événements. */
final class AtelierV3ScenarioEdit {

    // ---------------------------------------------------------------- 3. UV par face

    static ModelDefinition.Cube firstCube() {
        for (ModelDefinition.Bone bone : doc().model().bones()) {
            if (!bone.cubes().isEmpty()) {
                return bone.cubes().get(0);
            }
        }
        throw new IllegalStateException("modèle sans cube");
    }

    static boolean allBox(boolean box) {
        for (ModelDefinition.Bone bone : doc().model().bones()) {
            for (ModelDefinition.Cube cube : bone.cubes()) {
                if (cube.boxUv() != box) {
                    return false;
                }
            }
        }
        return true;
    }

    static void faces(Scenario s) {
        s.act("Atelier ouvert sur l'écuyer, onglet Modèle, tout choisi", () -> {
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("Atelier ouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .waitTicks(5)
                .act("tout choisi, « Passer en UV par face »", () -> on(a -> {
                    a.tab(0);
                    a.selectAll();
                    undoBefore = a.doc().undoSize();
                    a.uvFaceMode(true);
                }))
                .expect("chaque cube a ses six faces, une seule étape d'annulation", () -> allBox(false)
                                && firstCube().faces().size() == 6 && doc().undoSize() == undoBefore + 1,
                        () -> "boîte : " + firstCube().boxUv() + ", pile : " + doc().undoSize())
                .act("face nord : 2 px à droite, élargie d'1 px, tournée d'un quart de tour ; face du dessous masquée",
                        () -> on(a -> {
                            a.uvFace(ModelDefinition.Face.NORTH.ordinal());
                            a.uvFaceAdjust(2, 0, 0, 0, 0);
                            a.uvFaceAdjust(0, 0, 1, 0, 1);
                            a.uvFace(ModelDefinition.Face.DOWN.ordinal());
                            a.uvFaceToggle();
                            a.uvFace(ModelDefinition.Face.NORTH.ordinal());
                        }))
                .waitTicks(5)
                .expect("face nord réglée, face du dessous masquée", () -> {
                            var cube = firstCube();
                            var north = cube.faces().get(ModelDefinition.Face.NORTH);
                            return north != null && north.rotation() == 90
                                    && !cube.faces().containsKey(ModelDefinition.Face.DOWN);
                        }, () -> "faces : " + firstCube().faces())
                .check("aucun bouton ne déborde (UV par face)", AtelierScenario::overflow)
                .shot("v3-05-uv-par-face")
                .act("« Exporter », puis le fichier remis dans le dossier d'import", () -> {
                    try {
                        Files.deleteIfExists(AtelierClient.dir("export").resolve(ID + ".bbmodel"));
                    } catch (java.io.IOException e) {
                        throw new IllegalStateException(e);
                    }
                    on(AtelierScreen::export);
                })
                .until("fichier .bbmodel écrit", 100, () -> Files.isRegularFile(AtelierClient.dir("export")
                        .resolve(ID + ".bbmodel")))
                .act("retour à l'UV boîte, puis import du fichier exporté", () -> {
                    try {
                        Path folder = AtelierClient.dir("import");
                        Files.createDirectories(folder);
                        Files.copy(AtelierClient.dir("export").resolve(ID + ".bbmodel"),
                                folder.resolve("v3_faces.bbmodel"), StandardCopyOption.REPLACE_EXISTING);
                    } catch (java.io.IOException e) {
                        throw new IllegalStateException(e);
                    }
                    on(a -> {
                        a.selectAll();
                        a.uvFaceMode(false);
                        if (!allBox(true)) {
                            throw new IllegalStateException("retour à l'UV boîte sans effet");
                        }
                        String problem = a.importFile("v3_faces.bbmodel");
                        if (problem != null && !problem.isEmpty()) {
                            throw new IllegalStateException("import refusé : " + problem);
                        }
                        if (a.confirmOpen()) {
                            a.confirm(true);
                        }
                    });
                })
                .waitTicks(5)
                .expect("l'import rend les UV par face du fichier", () -> {
                            var cube = firstCube();
                            var north = cube.faces().get(ModelDefinition.Face.NORTH);
                            return !cube.boxUv() && north != null && north.rotation() == 90
                                    && !cube.faces().containsKey(ModelDefinition.Face.DOWN);
                        }, () -> "boîte : " + firstCube().boxUv() + ", faces : " + firstCube().faces() + ", "
                                + screen().status())
                .shot("v3-06-import-bbmodel-uv-par-face")
                .act("brouillon abandonné : l'écuyer d'origine", () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("Atelier rouvert sur le modèle d'origine", 100, () -> screen() != null && allBox(true))
                .waitTicks(5);
    }

    // ---------------------------------------------------------------- 4. gestes de l'éditeur

    static void gestures(Scenario s) {
        s.act("clic sur l'os de la tête, dans l'arbre, puis « Dupliquer »", () -> on(a -> {
                    a.tab(0);
                    click(a, need(a.rowAt(new AtelierDoc.Sel("head", -1)), "ligne head"));
                    cubesBefore = a.doc().model().cubeCount();
                    undoBefore = a.doc().undoSize();
                    if (!a.run("duplicate")) {
                        throw new IllegalStateException("action « duplicate » inconnue");
                    }
                }))
                .waitTicks(5)
                .expect("la sélection est dupliquée en une étape", () -> doc().model().cubeCount() > cubesBefore
                                && doc().undoSize() == undoBefore + 1,
                        () -> "cubes : " + doc().model().cubeCount() + " (avant " + cubesBefore + ")")
                .shot("v3-07-dupliquer")
                .act("clic sur « Annuler », puis l'os du bras droit glissé sur la tête, bouton tenu", () -> {
                    press("undo");
                    on(a -> {
                        int[] from = need(a.rowAt(new AtelierDoc.Sel("arm_r", -1)), "ligne arm_r");
                        int[] to = need(a.rowAt(new AtelierDoc.Sel("head", -1)), "ligne head");
                        a.mouseClicked(from[0], from[1], 0);
                        for (int k = 1; k <= 6; k++) {
                            a.mouseDragged(from[0] + (to[0] - from[0]) * k / 6.0, from[1] + (to[1] - from[1]) * k / 6.0,
                                    0, (to[0] - from[0]) / 6.0, (to[1] - from[1]) / 6.0);
                        }
                        a.probe(to[0], to[1]);
                    });
                })
                .waitTicks(4)
                .shot("v3-08-arbre-trait-insertion")
                .act("bouton relâché sur la tête", () -> on(a -> {
                    int[] to = need(a.rowAt(new AtelierDoc.Sel("head", -1)), "ligne head");
                    a.mouseReleased(to[0], to[1], 0);
                    a.probe(-1, -1);
                }))
                .expect("le bras est devenu un enfant de la tête", () -> "head".equals(doc().model().bone("arm_r")
                        .parent()), () -> "parent : " + doc().model().bone("arm_r").parent() + ", " + screen().status())
                .act("clic sur « Annuler », puis bascule du repère (global / local)", () -> {
                    press("undo");
                    on(a -> {
                        click(a, need(a.rowAt(new AtelierDoc.Sel("arm_r", -1)), "ligne arm_r"));
                        spaceBefore = a.space();
                        click(a, need(a.hotAt(tr("space")), "bouton du repère"));
                    });
                })
                .waitTicks(5)
                .expect("repère basculé", () -> screen().space() != spaceBefore, () -> "repère : " + screen().space())
                .shot("v3-09-repere-local")
                .act("pointeur sur la poignée X de la sélection", () -> on(a -> {
                    float[] p = a.gizmoPoint(0, a.handleLength());
                    a.probe(Math.round(p[0]), Math.round(p[1]));
                }))
                .waitTicks(8)
                .shot("v3-10-survol-poignee")
                .act("pointeur arrêté sur le bouton du repère : info-bulle", () -> on(a -> {
                    int[] at = need(a.hotAt(tr("space")), "bouton du repère");
                    a.probe(at[0], at[1]);
                }))
                .waitTicks(16)
                .shot("v3-11-info-bulle")
                .act("pointeur rendu, repère d'avant", () -> on(a -> {
                    a.probe(-1, -1);
                    click(a, need(a.hotAt(tr("space")), "bouton du repère"));
                }))
                .expect("repère rendu", () -> screen().space() == spaceBefore, () -> "repère : " + screen().space());
    }

    // ---------------------------------------------------------------- 5. état libre, couche additive, événements

    static EnemyEntity playing(String state) {
        for (var e : Scenarios.mc().level.entitiesForRendering()) {
            if (e instanceof EnemyEntity enemy && enemy.clipState().equals(state)) {
                return enemy;
            }
        }
        return null;
    }

    static void clips(Scenario s) {
        s.act("clic sur « Animer », puis « Nouvel état… » du menu Clip", () -> {
                    press("tab.anim");
                    press("anim.state.new");
                })
                .waitTicks(3)
                .act("nom saisi au clavier, Entrée", () -> on(a -> {
                    for (char c : "salut".toCharArray()) {
                        a.charTyped(c, 0);
                    }
                    a.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
                }))
                .waitTicks(3)
                .expect("état libre créé et choisi", () -> anim().state().equals("salut") && anim().freeState("salut")
                        && anim().states().contains("salut"), () -> "état : " + anim().state() + ", "
                        + screen().status())
                .act("un nom déjà pris et un nom interdit sont refusés ; l'état est renommé", () -> {
                    if (anim().newState("salut").isEmpty() || anim().newState("Pas Bon").isEmpty()) {
                        throw new IllegalStateException("nom d'état refusable accepté");
                    }
                    if (anim().renameState("idle").isEmpty()) {
                        throw new IllegalStateException("état renommé du nom d'un état du type");
                    }
                    String problem = anim().renameState("coucou");
                    if (!problem.isEmpty()) {
                        throw new IllegalStateException("renommage refusé : " + problem);
                    }
                })
                .expect("état renommé", () -> anim().state().equals("coucou") && !anim().states().contains("salut"),
                        () -> "état : " + anim().state() + ", états : " + anim().states())
                .act("bras droit levé : deux clés sur la couche de base", () -> on(a -> {
                    click(a, need(a.rowAt(new AtelierDoc.Sel("arm_r", -1)), "ligne arm_r"));
                    a.anim().playhead(0);
                    a.anim().key("arm_r", 0, -150);
                    a.anim().playhead(20);
                    a.anim().key("arm_r", 0, -110);
                    a.anim().playhead(40);
                    a.anim().key("arm_r", 0, -150);
                }))
                .waitTicks(3)
                .shot("v3-12-etat-libre")
                .act("couche additive : poids 0,5, masque sur la tête, une clé de 30 degrés", () -> on(a -> {
                    if (!a.anim().addLayer()) {
                        throw new IllegalStateException("couche refusée");
                    }
                    click(a, need(a.rowAt(new AtelierDoc.Sel("head", -1)), "ligne head"));
                    a.anim().selectBone("head");
                    a.anim().layerWeight(0.5);
                    a.anim().layerMask();
                    a.anim().playhead(0);
                    a.anim().key("head", 1, 30);
                }))
                .waitTicks(3)
                .expect("la couche ajoute la moitié de sa clé à la tête, pas au bras", () -> {
                            AnimClip clip = anim().clip();
                            return anim().layerIndex() == 1 && clip.layers.size() == 2 && clip.layers.get(1).additive
                                    && Math.abs(clip.layers.get(1).weight - 0.5) < 1e-9
                                    && clip.layers.get(1).mask.contains("head")
                                    && Math.abs(clip.eval("head", 1, 0, 0) - 15) < 1e-6
                                    && Math.abs(clip.eval("arm_r", 0, 0, 0) + 150) < 1e-6;
                        }, () -> "couche " + anim().layerIndex() + ", tête " + anim().clip().eval("head", 1, 0, 0)
                                + ", bras " + anim().clip().eval("arm_r", 0, 0, 0))
                .check("aucun bouton ne déborde (couche additive)", AtelierScenario::overflow)
                .shot("v3-13-couche-additive")
                .act("événements au tick 5 : un son du mod, une secousse ; un son étranger est refusé", () -> on(a -> {
                    a.anim().pickLayer(0);
                    a.anim().playhead(5);
                    if (!a.anim().addEvent("sound", SOUND) || !a.anim().addEvent("shake", "light")) {
                        throw new IllegalStateException("événement permis refusé");
                    }
                    if (a.anim().addEvent("sound", "minecraft:entity.wither.spawn")
                            || a.anim().addEvent("fx", "explosion")) {
                        throw new IllegalStateException("événement hors liste accepté");
                    }
                    // Tête de lecture écartée : les repères posés au tick 5 restent visibles sur la règle.
                    a.anim().playhead(12);
                }))
                .waitTicks(3)
                .expect("deux événements posés dans le clip", () -> anim().clip().events.size() == 2,
                        () -> "événements : " + anim().clip().events)
                .shot("v3-15-evenements-ligne-de-temps")
                .act("« Publier le clip »", () -> press("anim.publish"))
                .until("clip de l'état libre reçu du serveur", 300, () -> ClipLibrary.published(ID, "coucou") != null)
                .waitTicks(10)
                .expect("couche et événements gardés par le serveur", () -> {
                            AnimClip clip = ClipLibrary.published(ID, "coucou");
                            return clip.layers.size() == 2 && clip.events.size() == 2;
                        }, () -> "publié : " + ClipLibrary.published(ID, "coucou").layers.size() + " couche(s), "
                                + ClipLibrary.published(ID, "coucou").events.size() + " événement(s)")
                .act("Échap, mannequin de l'écuyer, puis /arcadia_dungeon model play coucou", () -> {
                    on(a -> a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().player.setXRot(0);
                    firedBefore = ClipEvents.firedEvents();
                    Scenarios.cmd("arcadia_dungeon model spawn " + ID);
                })
                .waitTicks(20)
                .act("commande d'aperçu de l'état", () -> Scenarios.cmd("arcadia_dungeon model play coucou"))
                .until("le mannequin joue l'état libre", 100, () -> playing("coucou") != null)
                .until("les événements du clip sont joués en jeu", 200, () -> ClipEvents.firedEvents()
                        >= firedBefore + 2)
                .waitTicks(8)
                .shot("v3-16-etat-libre-joue-en-jeu")
                .act("mannequin retiré, Atelier rouvert, état libre supprimé", () -> {
                    Scenarios.cmd("arcadia_dungeon model despawn");
                    Scenarios.mc().gui.getChat().clearMessages(false);
                    AtelierClient.open(ID);
                })
                .until("Atelier rouvert", 100, () -> screen() != null)
                .waitTicks(5)
                .act("onglet Animer, état « coucou », « Supprimer l'état »", () -> {
                    if (screen().tab() != 2) {
                        press("tab.anim");
                    }
                    on(a -> a.anim().state("coucou"));
                    // Clip publié : la première demande est refusée (confirmation), la seconde retire le clip.
                    if (!anim().deleteState().equals("anim.state.confirm") || !anim().states().contains("coucou")
                            || ClipLibrary.published(ID, "coucou") == null) {
                        throw new IllegalStateException("état publié supprimé sans confirmation");
                    }
                    String problem = anim().deleteState(true);
                    if (!problem.isEmpty()) {
                        throw new IllegalStateException("suppression refusée : " + tr(problem));
                    }
                })
                .until("clip retiré du serveur", 300, () -> ClipLibrary.published(ID, "coucou") == null)
                .expect("l'état a quitté la liste, les états du type restent", () -> !anim().states().contains("coucou")
                        && anim().states().contains("idle") && !anim().deleteState().isEmpty(),
                        () -> "états : " + anim().states());
    }
}
