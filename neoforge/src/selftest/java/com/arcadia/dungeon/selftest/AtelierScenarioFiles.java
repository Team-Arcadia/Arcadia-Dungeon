package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierPaint;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.model.BbModel;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.integration.arcadiabuild.AtelierPanel;
import fr.arcadia.build.api.Editor;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.arcadia.dungeon.selftest.AtelierScenario.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioCreate.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioAnim.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioEdit.*;

/** Étapes du scénario {@code atelier} : tailles d'écran, peinture, fichiers, publication et hub. */
final class AtelierScenarioFiles {

    // ---------------------------------------------------------------- 2 ter. tailles d'écran

    static void sizes(Scenario s) {
        pick(s).act("fenêtre en 640 × 360", () -> window(640, 360))
                .waitTicks(12)
                .expect("interface de 640 × 360", () -> screen().width == 640 && screen().height == 360,
                        () -> screen().width + " × " + screen().height)
                .check("aucun bouton ne déborde (640 × 360)", AtelierScenario::overflow)
                .shot("v2-18-640x360")
                .act("fenêtre en 1920 × 1080", () -> window(1920, 1080))
                .waitTicks(12)
                .check("aucun bouton ne déborde (1920 × 1080)", AtelierScenario::overflow)
                .shot("v2-19-1920x1080")
                .act("fenêtre rendue à sa taille", () -> window(windowSize[0], windowSize[1]))
                .waitTicks(12)
                .act("clic dans le vide : plus rien de choisi", () -> on(a -> {
                    int[] v = a.viewRect();
                    click(a, new int[] {v[0] + 3, v[1] + 3});
                }));
    }

    // ---------------------------------------------------------------- 3. peinture, vues, aperçu animé

    static void painting(Scenario s) {
        s.act("touche Tab : onglet Peinture ; pot sur la première face touchée, crayon sur la planche", () -> on(a -> {
                    a.keyPressed(GLFW.GLFW_KEY_TAB, 0, 0);
                    a.paint().color(0xFFD9452E);
                    a.paint().tool = AtelierPaint.FILL;
                    int[] v = a.viewRect();
                    int cx = v[0] + v[2] / 2;
                    boolean hit = false;
                    for (int y = v[1] + 8; y < v[1] + v[3] - 8 && !hit; y += 4) {
                        hit = a.paintAt(cx, y);
                    }
                    if (!hit) {
                        throw new IllegalStateException("aucune face sous le rayon");
                    }
                    a.paint().tool = AtelierPaint.PENCIL;
                    a.paint().size = 3;
                    a.paint().color(0xFF6FD6C0);
                    a.doc().pushPaint();
                    a.paint().line(a.doc(), 4, 4, 40, 20);
                }))
                .expect("la peinture a changé la texture", () -> doc().textureVersion > 0, () -> "texture intacte")
                .waitTicks(5).shot("09-peinture").shot("v2-14-peinture")
                .check("aucun bouton ne déborde (onglet Peinture)", AtelierScenario::overflow)
                .act("clic sur « Annuler » (le trait), onglet Modèle, fil de fer, vue de face", () -> {
                    press("undo");
                    on(a -> {
                        a.tab(0);
                        a.wire(true);
                        a.camera().preset(0);
                    });
                })
                .waitTicks(5).shot("10-fil-de-fer-face")
                .act("perspective", () -> on(a -> {
                    a.wire(false);
                    a.camera().preset(3);
                }));
        s.act("aperçu animé : marche", () -> on(a -> a.playPreview(true, 1)))
                .expect("aperçu actif", () -> screen().preview().active(), () -> screen().status())
                .waitTicks(14).shot("11-animation-marche")
                .act("aperçu animé : première attaque", () -> on(a -> a.playPreview(true, 2)))
                .waitTicks(16).shot("12-animation-attaque")
                .act("fin de l'aperçu", () -> on(a -> a.playPreview(false, 0)))
                .waitTicks(3);
    }

    // ---------------------------------------------------------------- 4. fenêtres de choix, fichiers, brouillon

    static void files(Scenario s) {
        s.act("fichier .bbmodel déposé dans le dossier d'import", () -> {
                    try {
                        ModelDefinition soldier = ModelLibrary.defaultDefinition("sanctum_soldier");
                        soldierBones = soldier.bones().size();
                        byte[] png;
                        try (var in = Scenarios.mc().getResourceManager().getResourceOrThrow(
                                ModelLibrary.defaultTexture("sanctum_soldier")).open()) {
                            png = in.readAllBytes();
                        }
                        Path folder = AtelierClient.dir("import");
                        Files.createDirectories(folder);
                        Files.writeString(folder.resolve("selftest.bbmodel"), BbModel.write("selftest", soldier, png));
                        Files.deleteIfExists(AtelierClient.dir("export").resolve(ID + ".bbmodel"));
                    } catch (java.io.IOException e) {
                        throw new IllegalStateException(e);
                    }
                })
                .act("clic sur « Importer »", () -> press("import"))
                .expect("fenêtre de choix ouverte avec le fichier", () -> screen().popupOpen()
                        && screen().popupItems().contains("selftest.bbmodel"), () -> "choix : " + screen().popupItems())
                .waitTicks(5).shot("13-fenetre-import")
                .act("clic sur le fichier dans la fenêtre", () -> on(a ->
                        click(a, need(a.popupItemAt("selftest.bbmodel"), "ligne selftest.bbmodel"))))
                .expect("confirmation demandée : le modèle en cours a du travail non publié",
                        () -> screen().confirmOpen(), () -> screen().status())
                .act("clic sur le bouton de confirmation", () -> hot("confirm:yes"))
                .expect("modèle importé (os du soldat), fenêtre refermée", () -> !screen().popupOpen()
                        && doc().model().bones().size() == soldierBones, () -> "os : " + doc().model().bones().size()
                        + ", " + screen().status())
                .waitTicks(5).shot("14-import-bbmodel")
                .act("clic sur « Annuler » (l'import)", () -> press("undo"))
                .expect("modèle d'avant l'import", () -> doc().model().cubeCount() == cubesBefore + 1,
                        () -> "cubes : " + doc().model().cubeCount())
                .waitTicks(2)
                .act("clic sur « Nouveau à partir de », molette jusqu'au dernier modèle", () -> {
                    far = ModelLibrary.ids().get(ModelLibrary.ids().size() - 1);
                    press("new_from");
                    on(a -> {
                        for (int i = 0; i < a.popupItems().size() / 3 + 1; i++) {
                            a.mouseScrolled(a.width / 2.0, a.height / 2.0, 0, -1);
                        }
                    });
                })
                .expect("fenêtre de choix ouverte avec tous les modèles", () -> screen().popupOpen()
                        && screen().popupItems().size() == ModelLibrary.ids().size(), () -> "choix : " + screen().popupItems().size())
                .waitTicks(5).shot("15-fenetre-nouveau")
                .act("clic sur le dernier modèle dans la fenêtre", () -> on(a ->
                        click(a, need(a.popupItemAt(far), "ligne " + far))))
                .expect("confirmation demandée avant de remplacer le modèle", () -> screen().confirmOpen(),
                        () -> screen().status())
                .act("clic sur le bouton de confirmation", () -> hot("confirm:yes"))
                .expect("modèle remplacé par celui choisi", () -> doc().model().bones().size()
                        == ModelLibrary.definition(far).bones().size()
                        && doc().model().cubeCount() == ModelLibrary.definition(far).cubeCount(),
                        () -> far + ", os : " + doc().model().bones().size())
                .waitTicks(2)
                .act("clic sur « Annuler », puis sur « Exporter »", () -> {
                    press("undo");
                    cubesEdited = doc().model().cubeCount();
                    press("export");
                })
                .expect("modèle d'avant, à exporter", () -> cubesEdited == cubesBefore + 1, () -> "cubes : " + cubesEdited)
                .until("fichiers exportés", 100, () -> Files.isRegularFile(AtelierClient.dir("export").resolve(ID + ".bbmodel"))
                        && Files.isRegularFile(AtelierClient.dir("export").resolve(ID + ".png")))
                .check("le .bbmodel exporté se relit à l'identique", () -> {
                    try {
                        BbModel.Imported back = BbModel.read(Files.readString(
                                AtelierClient.dir("export").resolve(ID + ".bbmodel"), StandardCharsets.UTF_8));
                        return back.model().cubeCount() == cubesEdited && back.texture() != null ? null
                                : "cubes relus : " + back.model().cubeCount() + " au lieu de " + cubesEdited;
                    } catch (java.io.IOException | RuntimeException e) {
                        return e.toString();
                    }
                })
                .act("touche F1 : aide des raccourcis", () -> on(a -> a.keyPressed(GLFW.GLFW_KEY_F1, 0, 0)))
                .waitTicks(5).shot("16-aide")
                .act("un clic referme l'aide, Échap ferme l'Atelier (brouillon gardé)", () -> on(a -> {
                    a.mouseClicked(a.width / 2.0, a.height / 2.0, 0);
                    a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
                }))
                .until("Atelier fermé, brouillon écrit", 100, () -> screen() == null && AtelierClient.hasDraft(ID))
                .waitTicks(5)
                .act("réouverture par le panneau d'ArcadiaBuild", () -> {
                    if (!AtelierPanel.choose(ID) || !AtelierPanel.openChosen()) {
                        throw new IllegalStateException("demande d'ouverture non envoyée");
                    }
                })
                .until("Atelier rouvert", 100, () -> screen() != null)
                .expect("brouillon récupéré", () -> doc().model().cubeCount() == cubesEdited,
                        () -> "cubes : " + doc().model().cubeCount())
                .waitTicks(5).shot("17-brouillon-recupere");
    }

    // ---------------------------------------------------------------- 5. publication, historique, retour au défaut

    static void publishing(Scenario s) {
        s.act("clic sur « Publier »", () -> press("publish"))
                .until("modèle appliqué à chaud", 300, () -> ModelLibrary.overridden(ID))
                .waitTicks(10)
                .expect("le modèle publié est celui de l'éditeur",
                        () -> ModelLibrary.definition(ID).cubeCount() == cubesEdited,
                        () -> "cubes publiés : " + ModelLibrary.definition(ID).cubeCount())
                .shot("18-publie")
                .act("second cube sur la tête, seconde publication", () -> {
                    on(a -> click(a, need(a.rowAt(new AtelierDoc.Sel("head", -1)), "ligne head")));
                    press("add_cube");
                    press("publish");
                })
                .until("seconde version appliquée", 300, () -> ModelLibrary.definition(ID).cubeCount() == cubesEdited + 1)
                .waitTicks(20)
                .act("clic sur « Historique »", () -> press("history"))
                .until("fenêtre des versions précédentes", 200, () -> screen() != null && screen().popupOpen())
                .expect("au moins une version précédente", () -> !screen().popupItems().isEmpty(),
                        () -> "aucune version, " + screen().status())
                .waitTicks(5).shot("19-fenetre-historique")
                // Le serveur espace les demandes d'historique (10 ticks) : un clic plus rapide serait ignoré.
                .waitTicks(15)
                .act("clic sur la version la plus récente de l'historique", () -> on(a ->
                        click(a, need(a.popupItemAt(a.popupItems().get(0)), "première version"))))
                .until("version précédente restaurée chez tous", 300,
                        () -> ModelLibrary.definition(ID).cubeCount() == cubesEdited)
                .waitTicks(10)
                .act("une entité vivante devant le joueur", () -> {
                    Scenarios.mc().setScreen(null);
                    // Monde de l'auto-test en paisible : un ennemi y disparaît aussitôt.
                    Scenarios.server(server -> {
                        server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                        return null;
                    });
                    Scenarios.cmd("summon arcadia_dungeon:" + ID + " ^ ^ ^4 {NoAI:1b,PersistenceRequired:1b}");
                })
                .waitTicks(40).shot("20-entite-vivante-modele-publie")
                .act("brouillon retiré, réouverture par le panneau d'ArcadiaBuild", () -> {
                    AtelierClient.dropDraft(ID);
                })
                .waitTicks(10)
                .act("demande d'ouverture", () -> {
                    if (!AtelierPanel.openChosen()) {
                        throw new IllegalStateException("demande d'ouverture non envoyée");
                    }
                })
                .until("Atelier rouvert", 100, () -> screen() != null)
                .waitTicks(5)
                .act("clic sur « Revenir au défaut », puis confirmation", () -> press("reset"))
                .waitTicks(2)
                .expect("confirmation demandée", () -> screen().confirmOpen(), () -> screen().status())
                .act("clic sur le bouton de confirmation", () -> hot("confirm:yes"))
                .until("modèle par défaut revenu", 300, () -> !ModelLibrary.overridden(ID))
                .waitTicks(10)
                .expect("document revenu au défaut", () -> doc().model().cubeCount() == cubesBefore,
                        () -> "cubes : " + doc().model().cubeCount())
                .shot("21-retour-defaut")
                .act("Échap", () -> on(a -> a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)))
                .waitTicks(20).shot("22-entite-vivante-defaut");
    }

    // ---------------------------------------------------------------- 6. le hub n'a pas de section Modèles

    static void hub(Scenario s) {
        s.act("hub, onglet Administration", () -> {
                    if (Editor.isOpen()) {
                        Editor.close();
                    }
                    Scenarios.mc().setScreen(new HubScreen(HubScreen.ADMIN));
                })
                .until("hub ouvert", 60, () -> Scenarios.mc().screen instanceof HubScreen hub && hub.tab() == HubScreen.ADMIN)
                .waitTicks(20)
                .check("aucune section « Modèles » dans l'administration du hub", () -> {
                    if (I18n.exists("arcadia_dungeon.admin.section.models")) {
                        return "la clé de la section existe encore";
                    }
                    try {
                        Class.forName("com.arcadia.dungeon.client.hub.AdminModelsView");
                        return "la vue AdminModelsView existe encore";
                    } catch (ClassNotFoundException e) {
                        return null;
                    }
                })
                .shot("23-hub-sans-modeles")
                .act("fermeture du hub", () -> Scenarios.mc().setScreen(null));
    }
}
