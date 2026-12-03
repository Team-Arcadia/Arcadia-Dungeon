package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.model.ModelDefinition;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.drag;
import static com.arcadia.dungeon.selftest.AtelierScenario.need;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.rightClick;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Correctifs de l'audit E4, lot des panneaux, joués dans le scénario {@code atelier} avec de vrais gestes de souris :
 * Structure ancrée à gauche ne prend plus le clic droit ni la molette de la vue 3D (I13), l'arbre caché derrière
 * « Réglages » ne reçoit plus de clic (I14), un fichier de réglages abîmé n'empêche plus d'ouvrir Peinture et
 * Animer (I15).
 */
final class AtelierE4PanelScenario {

    private static float yawBefore;
    private static float distBefore;
    private static int[] row;
    private static String prefsBefore;

    private AtelierE4PanelScenario() {}

    static void add(Scenario s) {
        s.act("E4 panneaux : Atelier sur " + ID + " sans brouillon, disposition d'origine", () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("Atelier ouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .act("trois modes remis à la disposition d'origine, onglet Modèle", () -> on(a -> {
                    for (int t = 2; t >= 0; t--) {
                        a.tab(t);
                        a.dock().reset();
                    }
                    a.closeMenus();
                }))
                .waitTicks(4);
        leftTree(s);
        hiddenTree(s);
        damagedPrefs(s);
    }

    /** I13 : Structure à gauche, la bande de la vue 3D à sa hauteur reste à la vue. */
    private static void leftTree(Scenario s) {
        s.act("en-tête de Structure tiré sur le carré du bord gauche", () -> on(a -> {
                    int[] h = need(a.hotAt("panel:3"), "en-tête de Structure");
                    int[] to = need(a.dropPoint("structure", "root", "left"), "carré du bord gauche");
                    drag(a, h[0], h[1], to[0], to[1]);
                }))
                .waitTicks(3)
                .expect("Structure ancrée à gauche de la vue", () -> {
                    int[] t = screen().panelRect("structure");
                    return t != null && t[0] == 0 && t[0] + t[2] <= screen().viewRect()[0];
                }, () -> str(screen().panelRect("structure")) + " vue " + str(screen().viewRect()))
                .act("clic droit glissé dans la vue 3D, à la hauteur de Structure", () -> on(a -> {
                    int[] p = inViewBesideTree(a);
                    yawBefore = a.camera().yaw;
                    a.mouseClicked(p[0], p[1], 1);
                    for (int k = 1; k <= 6; k++) {
                        a.mouseDragged(p[0] + 5 * k, p[1], 1, 5, 0);
                    }
                    a.mouseReleased(p[0] + 30, p[1], 1);
                }))
                .waitTicks(2)
                .expect("la vue a tourné, aucun menu de Structure", () -> screen().camera().yaw != yawBefore
                        && !screen().menuOpen(), () -> "lacet " + screen().camera().yaw + " (avant " + yawBefore
                        + "), menu ouvert : " + screen().menuOpen())
                .act("molette dans la vue 3D, à la hauteur de Structure", () -> on(a -> {
                    a.closeMenus();
                    int[] p = inViewBesideTree(a);
                    distBefore = a.cameraDistance(-1);
                    a.mouseScrolled(p[0], p[1], 0, 1);
                }))
                .waitTicks(2)
                .expect("la vue a zoomé", () -> screen().cameraDistance(-1) != distBefore,
                        () -> "distance " + screen().cameraDistance(-1));
    }

    /** I14 : en Peinture, l'éditeur d'image met « Réglages » à la place de l'arbre ; ses rangées ne répondent plus. */
    private static void hiddenTree(Scenario s) {
        s.act("disposition d'origine, onglet Peinture, rien de choisi", () -> on(a -> {
                    a.dock().reset();
                    a.tab(1);
                    a.dock().reset();
                    a.doc().selection.clear();
                }))
                .waitTicks(3)
                .act("rangée du premier os repérée, puis éditeur d'image ouvert", () -> on(a -> {
                    row = need(a.rowAt(new Sel(rootBone(), -1)), "rangée de l'os " + rootBone());
                    if (!a.image().on) {
                        a.runAction("image.mode");
                    }
                }))
                .waitTicks(3)
                .expect("l'emplacement de Structure montre « Réglages », plus l'arbre", () -> screen().image().on
                        && !screen().treeLive() && screen().rowAt(new Sel(rootBone(), -1)) == null,
                        () -> "éditeur d'image : " + screen().image().on + ", arbre : " + screen().treeLive())
                .act("clic droit là où était la rangée", () -> on(a -> rightClick(a, row[0], row[1])))
                .waitTicks(2)
                .expect("aucun os choisi par la rangée cachée", () -> doc().selection.isEmpty(),
                        () -> "choisis : " + doc().selection)
                .act("éditeur d'image refermé, onglet Modèle", () -> on(a -> {
                    a.closeMenus();
                    if (a.image().on) {
                        a.runAction("image.mode");
                    }
                    a.tab(0);
                }))
                .waitTicks(3)
                .expect("l'arbre répond de nouveau", () -> screen().treeLive()
                        && screen().rowAt(new Sel(rootBone(), -1)) != null, () -> "arbre : " + screen().treeLive());
    }

    /** I15 : hauteurs de panneaux abîmées dans prefs.json (une seule rangée sur trois). */
    private static void damagedPrefs(Scenario s) {
        s.act("Atelier fermé, prefs.json abîmé (« top » : une rangée, deux absentes), puis rouvert", () -> {
                    int scale = AtelierScreen.scalePref();
                    Scenarios.mc().setScreen(null);
                    AtelierScreen.reloadPrefs();
                    prefsBefore = AtelierScenario.prefsFile();
                    writePrefs("{\"scale\":" + scale + ",\"top\":[[0,0],null,null]}");
                    AtelierClient.open(ID);
                })
                .until("Atelier ouvert sur les réglages abîmés", 100, () -> screen() != null && doc().id.equals(ID))
                .act("onglets Peinture puis Animer, préréglage d'origine dans chacun", () -> on(a -> {
                    a.tab(1);
                    a.dock().applyPreset("blockbench");
                    a.tab(2);
                    a.dock().applyPreset("blockbench");
                }))
                .waitTicks(3)
                .expect("Animer affiché avec ses panneaux", () -> screen() != null && screen().tab() == 2
                        && screen().panelRect("structure") != null && screen().panelRect("timeline") != null,
                        () -> screen() == null ? "Atelier fermé" : screen().dock().current().save())
                .act("réglages d'avant remis, Atelier rouvert sur l'onglet Modèle", () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierScreen.reloadPrefs();
                    writePrefs(prefsBefore);
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("Atelier rouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .act("onglet Modèle", () -> on(a -> a.tab(0)))
                .waitTicks(3);
    }

    /** Point de la vue 3D juste à droite de Structure, à mi-hauteur du panneau (sous sa recherche). */
    private static int[] inViewBesideTree(AtelierScreen a) {
        int[] t = need(a.panelRect("structure"), "panneau Structure");
        int[] v = a.viewRect();
        int y = Math.max(v[1] + 10, Math.min(v[1] + v[3] - 10, t[1] + t[3] / 2));
        return new int[] {v[0] + v[2] / 2, y};
    }

    private static String rootBone() {
        for (ModelDefinition.Bone bone : doc().model().bones()) {
            if (bone.parent().isEmpty()) {
                return bone.name();
            }
        }
        throw new IllegalStateException("modèle sans os racine");
    }

    private static void writePrefs(String text) {
        Path file = AtelierClient.dir("").resolve("prefs.json");
        try {
            if (text == null || text.isEmpty()) {
                Files.deleteIfExists(file);
            } else {
                Files.createDirectories(file.getParent());
                Files.writeString(file, text, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new IllegalStateException("prefs.json : " + e);
        }
    }

    private static String str(int[] r) {
        return r == null ? "aucun" : Arrays.toString(r);
    }
}
