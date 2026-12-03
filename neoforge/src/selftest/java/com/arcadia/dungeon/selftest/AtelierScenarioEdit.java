package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierListScreen;
import com.arcadia.dungeon.client.atelier.AtelierUv;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.integration.arcadiabuild.ArcadiaBuildIntegration;
import com.arcadia.dungeon.integration.arcadiabuild.AtelierPanel;
import fr.arcadia.build.api.Editor;
import fr.arcadia.build.api.ToolRegistry;
import fr.arcadia.build.api.Toolbars;
import org.lwjgl.glfw.GLFW;


import static com.arcadia.dungeon.selftest.AtelierScenario.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioCreate.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioAnim.*;
import static com.arcadia.dungeon.selftest.AtelierScenarioFiles.*;

/** Étapes du scénario {@code atelier} : ouverture, édition à la souris et au clavier, ergonomie. */
final class AtelierScenarioEdit {

    // ---------------------------------------------------------------- 1. ouverture depuis ArcadiaBuild

    static void opening(Scenario s) {
        s.check("outil « Atelier de modèles » enregistré dans ArcadiaBuild, avec son icône", () -> {
                    if (ToolRegistry.get(ArcadiaBuildIntegration.ATELIER).isEmpty()) {
                        return "outil absent de la palette";
                    }
                    return Toolbars.hasIcon(ArcadiaBuildIntegration.ATELIER) ? null : "icône absente";
                })
                .act("ouvrir l'éditeur d'ArcadiaBuild", Editor::open)
                .until("éditeur ouvert", 60, Editor::isOpen)
                .waitTicks(30)
                .act("outil « Atelier de modèles » choisi, modèle choisi dans ses options", () -> {
                    SelfTest.note("la palette et le panneau ImGui ne sont pas cliqués : l'auto-test appelle "
                            + "Editor.selectTool et AtelierPanel.choose / open, ce qu'appellent l'icône et les boutons");
                    // selectTool rend faux quand l'outil est déjà actif (gardé d'une session précédente).
                    if (!Editor.selectTool(ArcadiaBuildIntegration.ATELIER)
                            && !ArcadiaBuildIntegration.ATELIER.equals(Editor.activeTool())) {
                        throw new IllegalStateException("outil refusé, actif : " + Editor.activeTool());
                    }
                    if (!AtelierPanel.choose(ID)) {
                        throw new IllegalStateException("modèle absent du panneau : " + ID);
                    }
                })
                .expect("outil actif", () -> ArcadiaBuildIntegration.ATELIER.equals(Editor.activeTool()),
                        () -> "outil actif : " + Editor.activeTool())
                .waitTicks(10).shot("01-outil-arcadiabuild").shot("v3-14-panneau-arcadiabuild")
                .act("« Tous les modèles » du panneau : demande au serveur", () -> {
                    if (!AtelierPanel.open("")) {
                        throw new IllegalStateException("demande d'ouverture non envoyée");
                    }
                })
                .until("liste des modèles ouverte par la réponse du serveur", 100, () -> list() != null)
                .waitTicks(5)
                .act("molette jusqu'au modèle s'il est hors de vue", () -> {
                    AtelierListScreen l = list();
                    for (int i = 0; l.rowAt(ID) == null && i < l.shown().indexOf(ID) / 3 + 1; i++) {
                        l.mouseScrolled(40, 120, 0, -1);
                    }
                })
                .waitTicks(3)
                .act("clic sur le modèle dans la liste", () -> {
                    int[] p = need(list().rowAt(ID), "ligne " + ID);
                    list().mouseClicked(p[0], p[1], 0);
                })
                .expect("modèle choisi", () -> list() != null && ID.equals(list().selected()),
                        () -> "choisi : " + (list() == null ? "liste fermée" : list().selected()))
                .waitTicks(10).shot("02-liste").shot("v2-01-accueil")
                .act("second clic sur la ligne : ouverture", () -> {
                    int[] p = need(list().rowAt(ID), "ligne " + ID);
                    list().mouseClicked(p[0], p[1], 0);
                })
                .until("Atelier ouvert", 100, () -> screen() != null)
                .waitTicks(10).shot("03-ouverture")
                .check("aucun bouton ne déborde (onglet Modèle)", AtelierScenario::overflow);
    }

    // ---------------------------------------------------------------- 2. édition à la souris et au clavier

    static void editing(Scenario s) {
        s.act("clic sur l'os de la tête dans l'arbre", () -> on(a -> {
                    cubesBefore = a.doc().model().cubeCount();
                    click(a, need(a.rowAt(new AtelierDoc.Sel("head", -1)), "ligne head"));
                }))
                .expect("tête choisie", () -> new AtelierDoc.Sel("head", -1).equals(doc().primary()),
                        () -> "sélection : " + doc().primary())
                .waitTicks(2)
                .act("clic sur « + Cube »", () -> press("add_cube"))
                .expect("un cube de plus", () -> doc().model().cubeCount() == cubesBefore + 1,
                        () -> "cubes : " + doc().model().cubeCount())
                .expect("UV du nouveau cube sans chevauchement", () -> !AtelierUv.overlaps(doc().model())
                        || AtelierUv.overlaps(ModelLibrary.defaultDefinition(ID)), () -> "dépliages superposés")
                .act("cube agrandi et monté au-dessus de la tête (pas à pas)", () -> on(a -> {
                    a.nudge(1, 2, 4, 2);
                    a.nudge(0, 0, 9, 0);
                }))
                .waitTicks(5).shot("04-cube-ajoute");
        s.act("touche G : outil Déplacer", () -> on(a -> {
                    a.tool(3);
                    a.keyPressed(GLFW.GLFW_KEY_G, 0, 0);
                }))
                .expect("outil Déplacer actif", () -> screen().tool() == 0, () -> "outil : " + screen().tool())
                .waitTicks(2)
                .act("glisser de la poignée X de trois pas", () -> on(a -> {
                    xBefore = a.doc().cube(added()).from().x();
                    undoBefore = a.doc().undoSize();
                    float[] tip = a.gizmoPoint(0, a.handleLength() * 0.8);
                    float[] p0 = a.gizmoPoint(0, 0);
                    float[] p1 = a.gizmoPoint(0, 1);
                    if (tip == null || p0 == null || p1 == null) {
                        throw new IllegalStateException("poignée hors de vue");
                    }
                    drag(a, tip[0], tip[1], tip[0] + (p1[0] - p0[0]) * 3, tip[1] + (p1[1] - p0[1]) * 3);
                }))
                .expect("cube déplacé de 3 sur X, en une étape d'annulation",
                        () -> doc().cube(added()).from().x() == xBefore + 3 && doc().undoSize() == undoBefore + 1,
                        () -> "x : " + xBefore + " -> " + doc().cube(added()).from().x() + ", pile : " + undoBefore
                                + " -> " + doc().undoSize())
                .waitTicks(5).shot("05-poignee-deplace").shot("v2-02-edition");
        s.act("clic sur le champ Position Y, saisie de 33", () -> on(a -> {
                    click(a, need(a.hotAt("field:0:1"), "champ position Y"));
                    a.charTyped('3', 0);
                    a.charTyped('7', 0);
                    a.keyPressed(GLFW.GLFW_KEY_BACKSPACE, 0, 0);
                    a.charTyped('3', 0);
                }))
                .waitTicks(5).shot("06-saisie-numerique")
                .act("Entrée", () -> on(a -> a.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0)))
                .expect("position Y à 33", () -> doc().value(0, 1) == 33, () -> "position Y : " + doc().value(0, 1))
                .act("touche R, clic sur le champ Rotation Z, saisie de 30, Entrée", () -> on(a ->
                        a.keyPressed(GLFW.GLFW_KEY_R, 0, 0)))
                .expect("outil Tourner actif", () -> screen().tool() == 2, () -> "outil : " + screen().tool())
                .waitTicks(2)
                .act("rotation Z saisie", () -> on(a -> {
                    click(a, need(a.hotAt("field:2:2"), "champ rotation Z"));
                    a.charTyped('3', 0);
                    a.charTyped('0', 0);
                    a.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
                }))
                .expect("cube tourné de 30 degrés", () -> doc().cube(added()).rotation().z() == 30,
                        () -> "rotation : " + doc().cube(added()).rotation())
                .waitTicks(3)
                .act("F2, nouveau nom au clavier, Entrée", () -> on(a -> {
                    a.keyPressed(GLFW.GLFW_KEY_F2, 0, 0);
                    for (char c : "plume".toCharArray()) {
                        a.charTyped(c, 0);
                    }
                    a.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
                }))
                .expect("cube renommé", () -> doc().cube(added()).name().equals("plume"),
                        () -> "nom : " + doc().cube(added()).name());
        s.waitTicks(3)
                .act("glisser du cube, dans l'arbre, sur l'os du corps", () -> on(a -> {
                    undoBefore = a.doc().undoSize();
                    int[] from = need(a.rowAt(added()), "ligne du cube");
                    int[] to = need(a.rowAt(new AtelierDoc.Sel("body", -1)), "ligne body");
                    drag(a, from[0], from[1], to[0], to[1]);
                }))
                .expect("cube dans le corps", () -> doc().model().cubeCount() == cubesBefore + 1
                                && doc().model().bone("head").cubes().size() == ModelLibrary.defaultDefinition(ID)
                                .bone("head").cubes().size() && doc().undoSize() == undoBefore + 1,
                        () -> "sélection : " + doc().primary() + ", pile : " + doc().undoSize() + ", " + screen().status())
                .waitTicks(5).shot("07-arbre-glisser")
                .act("clic sur « Annuler »", () -> press("undo"))
                .expect("le cube est revenu dans la tête", () -> doc().undoSize() == undoBefore
                                && doc().cube(added()).rotation().z() == 30,
                        () -> "pile : " + doc().undoSize())
                .waitTicks(2)
                .act("clic sur « Rétablir »", () -> press("redo"))
                .expect("le cube est de nouveau dans le corps", () -> doc().undoSize() == undoBefore + 1
                                && doc().model().bone("head").cubes().size() == ModelLibrary.defaultDefinition(ID)
                                .bone("head").cubes().size(),
                        () -> "pile : " + doc().undoSize())
                .waitTicks(2)
                .act("clic sur « Annuler » pour la suite (cube sur la tête)", () -> press("undo"))
                .waitTicks(2)
                .act("cadre de sélection sur toute la vue", () -> on(a -> {
                    int[] v = a.viewRect();
                    drag(a, v[0] + 3, v[1] + 3, v[0] + v[2] - 3, v[1] + v[3] - 3);
                }))
                .expect("le cadre a pris la plupart des cubes", () -> doc().selection.size() > doc().model().cubeCount() / 2,
                        () -> "choisis : " + doc().selection.size() + " sur " + doc().model().cubeCount())
                .waitTicks(5).shot("08-cadre-selection")
                .act("clic dans le vide : plus rien de choisi", () -> on(a -> {
                    int[] v = a.viewRect();
                    click(a, new int[] {v[0] + 3, v[1] + 3});
                }))
                .expect("sélection vide", () -> doc().selection.isEmpty(), () -> "choisis : " + doc().selection.size());
    }

    static double handles() {
        double sum = 0;
        for (int ch = 0; ch < 3; ch++) {
            var k = anim().clip().base().curve("arm_r", ch, false).at(9);
            sum += k == null ? 0 : k.rt * 31 + k.rv;
        }
        return sum;
    }

    static boolean freeHandle() {
        for (int ch = 0; ch < 3; ch++) {
            var k = anim().clip().base().curve("arm_r", ch, false).at(9);
            if (k != null && k.handle == com.arcadia.dungeon.core.anim.AnimCurve.FREE) {
                return true;
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- 2 bis. ergonomie (passe 2)

    /** Clic sur l'os de la tête (ses cubes se déplient dans l'arbre), puis sur le cube ajouté. */
    static Scenario pick(Scenario s) {
        return s.act("clic sur l'os de la tête, dans l'arbre", () -> on(a ->
                        click(a, need(a.rowAt(new AtelierDoc.Sel("head", -1)), "ligne head"))))
                .waitTicks(10)
                .act("clic sur le cube ajouté, dans l'arbre", () -> on(a -> click(a, need(a.rowAt(added()), "ligne du cube"))))
                .expect("cube choisi", () -> added().equals(doc().primary()), () -> "sélection : " + doc().primary())
                .waitTicks(10);
    }

    static void ergonomics(Scenario s) {
        pick(s).act("glisser horizontal sur le champ Position X, de 24 px", () -> on(a -> {
                    xBefore = a.doc().value(0, 0);
                    undoBefore = a.doc().undoSize();
                    int[] p = need(a.hotAt("field:0:0"), "champ position X");
                    drag(a, p[0], p[1], p[0] + 24, p[1]);
                }))
                .expect("position X augmentée de six pas, en une étape d'annulation",
                        () -> doc().value(0, 0) == xBefore + 6 && doc().undoSize() == undoBefore + 1,
                        () -> "x : " + xBefore + " -> " + doc().value(0, 0) + ", pile : " + undoBefore + " -> "
                                + doc().undoSize())
                .waitTicks(3).shot("v2-03-champ-glisse")
                .act("séparateur du panneau gauche tiré de 40 px", () -> on(a -> {
                    widthBefore = a.treeWidth();
                    int[] p = need(a.hotAt("split:left"), "séparateur gauche");
                    drag(a, p[0], p[1], p[0] + 40, p[1]);
                }))
                .waitTicks(3)
                .expect("panneau gauche élargi", () -> screen().treeWidth() >= widthBefore + 36,
                        () -> "largeur : " + widthBefore + " -> " + screen().treeWidth())
                .act("clic sur l'en-tête du panneau Textures : replié", () -> hot("panel:0"))
                .waitTicks(6)
                .expect("panneau replié", () -> screen().panelFolded(0), () -> "toujours déplié")
                .until("largeur et repli mémorisés dans les réglages", 60,
                        () -> prefsFile().contains("\"left\": " + screen().treeWidth()))
                .check("aucun bouton ne déborde (panneau élargi)", AtelierScenario::overflow)
                .shot("v2-04-panneaux-redimensionnes")
                .act("panneau déplié, séparateur ramené de 40 px", () -> {
                    hot("panel:0");
                    on(a -> {
                        int[] p = need(a.hotAt("split:left"), "séparateur gauche");
                        drag(a, p[0], p[1], p[0] - 40, p[1]);
                    });
                })
                .waitTicks(6)
                .expect("largeur d'origine", () -> Math.abs(screen().treeWidth() - widthBefore) <= 2,
                        () -> "largeur : " + screen().treeWidth());
        pick(s).act("clic droit sur le cube, dans l'arbre", () -> on(a -> {
                    int[] p = need(a.rowAt(added()), "ligne du cube");
                    rightClick(a, p[0], p[1]);
                }))
                .waitTicks(3)
                .expect("menu contextuel : Renommer, Dupliquer", () -> screen().menuItemAt(tr("rename")) != null
                        && screen().menuItemAt(tr("duplicate")) != null, () -> "menu absent")
                .shot("v2-05-menu-contextuel-arbre")
                .act("clic sur « Dupliquer »", () -> on(a -> {
                    cubesEdited = a.doc().model().cubeCount();
                    click(a, need(a.menuItemAt(tr("duplicate")), "entrée Dupliquer"));
                }))
                .expect("un cube de plus", () -> doc().model().cubeCount() == cubesEdited + 1,
                        () -> "cubes : " + doc().model().cubeCount())
                .act("clic sur « Annuler »", () -> press("undo"))
                .waitTicks(2)
                .act("clic droit sur la planche de texture", () -> on(a -> {
                    int[] p = need(a.hotAt("panel:1"), "panneau UV");
                    rightClick(a, p[0], p[1] + 40);
                }))
                .waitTicks(2)
                .expect("menu contextuel de la texture", () -> screen().menuItemAt(tr("uv_pack")) != null,
                        () -> "menu absent")
                .act("Échap referme le menu", () -> on(a -> a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)))
                .act("clic droit dans la vue 3D", () -> on(a -> {
                    int[] v = a.viewRect();
                    rightClick(a, v[0] + v[2] / 4, v[1] + v[3] / 3);
                }))
                .waitTicks(3)
                .expect("menu contextuel de la vue : Cadrer la sélection", () -> screen().menuItemAt(tr("frame")) != null,
                        () -> "menu absent")
                .shot("v2-06-menu-contextuel-vue")
                .act("clic sur « Cadrer la sélection », puis molette vers le curseur", () -> on(a -> {
                    click(a, need(a.menuItemAt(tr("frame")), "entrée Cadrer"));
                    int[] v = a.viewRect();
                    a.mouseScrolled(v[0] + v[2] / 3.0, v[1] + v[3] / 3.0, 0, 1);
                }))
                .waitTicks(8)
                .act("clic sur le menu « Fichier »", () -> on(a -> click(a, need(a.menuFor(tr("export")), "menu Fichier"))))
                .waitTicks(3)
                .expect("menu ouvert", () -> screen().menuItemAt(tr("export")) != null, () -> "menu fermé")
                .shot("v2-07-menu-fichier")
                .act("Échap referme le menu", () -> on(a -> a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)))
                .act("F4 : palette de commandes, « fil » tapé", () -> on(a -> {
                    a.keyPressed(GLFW.GLFW_KEY_F4, 0, 0);
                    for (char c : "fil".toCharArray()) {
                        a.charTyped(c, 0);
                    }
                }))
                .waitTicks(3)
                .expect("la palette propose « Fil de fer »", () -> screen().paletteOpen()
                        && screen().paletteResults().contains("wire"), () -> "résultats : " + screen().paletteResults())
                .shot("v2-08-palette-de-commandes")
                .act("flèche jusqu'à « Fil de fer », Entrée", () -> on(a -> {
                    for (int i = a.paletteResults().indexOf("wire"); i > 0; i--) {
                        a.keyPressed(GLFW.GLFW_KEY_DOWN, 0, 0);
                    }
                    a.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
                }))
                .expect("fil de fer allumé, palette refermée", () -> screen().wire() && !screen().paletteOpen(),
                        () -> "fil de fer : " + screen().wire())
                .act("Ctrl+K : écran des raccourcis, clic sur « Fil de fer »", () -> on(a -> {
                    a.wire(false);
                    a.keyPressed(GLFW.GLFW_KEY_K, 0, GLFW.GLFW_MOD_CONTROL);
                    click(a, need(a.keysRowAt("wire"), "rangée Fil de fer"));
                }))
                .waitTicks(3).shot("v2-09-raccourcis")
                .act("touche J : nouvelle touche de « Fil de fer »", () -> on(a -> a.keyPressed(GLFW.GLFW_KEY_J, 0, 0)))
                .expect("raccourci réassigné", () -> screen().keyLabel("wire").equals("J"),
                        () -> "touche : " + screen().keyLabel("wire"))
                .until("raccourci mémorisé dans les réglages", 60, () -> prefsFile().contains("\"wire\""))
                .act("Échap, puis J", () -> on(a -> {
                    a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0);
                    a.keyPressed(GLFW.GLFW_KEY_J, 0, 0);
                }))
                .expect("J allume le fil de fer, l'Atelier est resté ouvert", () -> screen() != null && screen().wire(),
                        () -> screen() == null ? "Atelier fermé" : "fil de fer éteint")
                .act("touche d'origine rendue", () -> on(a -> {
                    a.wire(false);
                    a.rebind("wire", GLFW.GLFW_KEY_Z, 0);
                }))
                .act("Ctrl+H : liste d'historique", () -> on(a -> {
                    undoBefore = a.doc().undoSize();
                    a.keyPressed(GLFW.GLFW_KEY_H, 0, GLFW.GLFW_MOD_CONTROL);
                }))
                .waitTicks(3)
                .expect("liste ouverte", () -> screen().undoListOpen(), () -> "liste fermée")
                .shot("v2-10-historique-annulation")
                .act("clic sur la deuxième étape : deux annulations", () -> on(a ->
                        click(a, need(a.undoRowAt(1), "deuxième étape"))))
                .expect("deux étapes annulées", () -> doc().undoSize() == undoBefore - 2,
                        () -> "pile : " + undoBefore + " -> " + doc().undoSize())
                .act("rétablir deux fois", () -> on(a -> {
                    a.redo();
                    a.redo();
                }))
                .expect("pile revenue", () -> doc().undoSize() == undoBefore, () -> "pile : " + doc().undoSize())
                .act("recherche dans l'arbre : « arm »", () -> {
                    hot("search");
                    on(a -> {
                        for (char c : "arm".toCharArray()) {
                            a.charTyped(c, 0);
                        }
                    });
                })
                .waitTicks(3)
                .expect("l'arbre ne montre que ce qui correspond", () -> screen().rowAt(new AtelierDoc.Sel("arm_r", -1)) != null
                        && screen().rowAt(new AtelierDoc.Sel("leg_r", -1)) == null, () -> "filtre sans effet")
                .shot("v2-11-recherche-arbre")
                .act("Échap : recherche vidée", () -> on(a -> a.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)))
                .waitTicks(10)
                .expect("Atelier resté ouvert, arbre complet", () -> screen() != null
                        && screen().rowAt(new AtelierDoc.Sel("leg_r", -1)) != null, () -> "arbre filtré ou Atelier fermé");
        pick(s).act("double-clic sur le cube dans l'arbre, nom au clavier, Entrée", () -> on(a -> {
                    int[] p = need(a.rowAt(added()), "ligne du cube");
                    click(a, p);
                    click(a, p);
                    for (char c : "aigrette".toCharArray()) {
                        a.charTyped(c, 0);
                    }
                    a.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0);
                }))
                .expect("cube renommé par double-clic", () -> doc().cube(added()).name().equals("aigrette"),
                        () -> "nom : " + doc().cube(added()).name());
        s.act("clic sur « + » de la barre d'onglets : liste des modèles", () -> press("menu.models"))
                .until("liste ouverte", 100, () -> list() != null)
                .waitTicks(5)
                .act("double-clic sur un second modèle", () -> {
                    AtelierListScreen l = list();
                    for (int i = 0; l.rowAt(OTHER) == null && i < 20; i++) {
                        l.mouseScrolled(40, 120, 0, 1);
                    }
                    int[] p = need(l.rowAt(OTHER), "ligne " + OTHER);
                    l.mouseClicked(p[0], p[1], 0);
                    l.mouseClicked(p[0], p[1], 0);
                })
                .until("second modèle ouvert dans un nouvel onglet", 100, () -> screen() != null
                        && OTHER.equals(doc().id) && screen().openTabs().equals(java.util.List.of(ID, OTHER)))
                .waitTicks(8).shot("v2-12-deux-onglets")
                .act("un cube ajouté au second modèle, puis clic sur la croix de son onglet", () -> on(a -> {
                    a.addCube();
                    click(a, need(a.hotAt("tab.close:" + OTHER), "croix de l'onglet"));
                }))
                .waitTicks(3)
                .expect("confirmation avant de perdre le travail", () -> screen().confirmOpen(), () -> "aucune fenêtre")
                .shot("v2-13-confirmation")
                .act("clic sur « Annuler » : l'onglet reste", () -> hot("confirm:no"))
                .expect("deux onglets", () -> screen().openTabs().size() == 2, () -> "onglets : " + screen().openTabs())
                .act("clic sur l'onglet du premier modèle", () -> hot("tab:" + ID))
                .until("premier modèle revenu, travail intact", 60, () -> screen() != null && ID.equals(doc().id)
                        && doc().cube(added()).name().equals("aigrette"))
                .waitTicks(5)
                .act("croix du second onglet, confirmation acceptée", () -> hot("tab.close:" + OTHER))
                .waitTicks(2)
                .act("clic sur le bouton de confirmation", () -> hot("confirm:yes"))
                .expect("un seul onglet", () -> screen() != null && screen().openTabs().equals(java.util.List.of(ID)),
                        () -> "onglets : " + (screen() == null ? "Atelier fermé" : screen().openTabs()));
    }
}
