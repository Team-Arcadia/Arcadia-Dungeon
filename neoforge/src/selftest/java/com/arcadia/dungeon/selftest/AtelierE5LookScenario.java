package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.mojang.logging.LogUtils;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Passe 5 de l'Atelier : allure de l'éditeur d'image et du dépliage UV. Ouverture planche ajustée et centrée, barre
 * d'outils en icônes, panneau « Réglages » en sections, loupe seulement sur la planche ; images par seconde mesurées
 * dans les deux vues (avec et sans îles d'UV pour l'éditeur d'image) ; captures en 1280 × 720 et 1920 × 1080.
 * Jouée dans {@code atelier} et seule sous le nom {@code atelier5}.
 */
final class AtelierE5LookScenario {

    private static final Logger LOG = LogUtils.getLogger();
    private static int[] windowBefore;

    private AtelierE5LookScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("atelier5");
        s.act("préférences par défaut, échelle 1", () -> {
            Scenarios.mc().setScreen(null);
            AtelierScreen.resetPrefs();
            AtelierScreen.scalePref(1);
        }).waitTicks(4);
        add(s);
        return s;
    }

    private static void window(int w, int h) {
        var win = Scenarios.mc().getWindow();
        if (windowBefore == null) {
            windowBefore = new int[] {win.getWidth(), win.getHeight()};
        }
        GLFW.glfwSetWindowSize(win.getWindow(), w, h);
    }

    private static int limitBefore = -1;
    private static boolean vsyncBefore;

    /** Sans plafond d'images ni synchro verticale (sinon toutes les vues plafonnent à 60), le temps d'une mesure. */
    private static void uncap(boolean on) {
        var o = Scenarios.mc().options;
        if (on) {
            limitBefore = o.framerateLimit().get();
            vsyncBefore = o.enableVsync().get();
            o.framerateLimit().set(260);
            o.enableVsync().set(false);
            Scenarios.mc().getWindow().updateVsync(false);
        } else if (limitBefore > 0) {
            o.framerateLimit().set(limitBefore);
            o.enableVsync().set(vsyncBefore);
            Scenarios.mc().getWindow().updateVsync(vsyncBefore);
            limitBefore = -1;
        }
    }

    /** Images par seconde après trois secondes dans la vue en cours, sans plafond, notées au journal. */
    private static Scenario fps(Scenario s, String what) {
        return s.act("plafond d'images levé", () -> uncap(true)).waitTicks(70).check("images par seconde : " + what, () -> {
            LOG.info("[atelier5] FPS {} : {}", what, Scenarios.mc().getFps());
            uncap(false);
            return null;
        });
    }

    /** Planche « tout voir » centrée dans son rectangle (à un pixel près). */
    private static String centered() {
        AtelierScreen a = screen();
        float[] b = a.canvasBox();
        int[] v = a.viewRect();
        float w = a.doc().width() * b[2], h = a.doc().height() * b[2];
        float left = b[0] - v[0], right = v[0] + v[2] - (b[0] + w), top = b[1] - v[1], bottom = v[1] + v[3] - (b[1] + h);
        return Math.abs(left - right) <= 1.5f && Math.abs(top - bottom) <= 1.5f ? null
                : "marges " + left + " / " + right + " / " + top + " / " + bottom;
    }

    /** Toutes les îles d'UV visibles dans la vue, et la planche plus grande que « toute la texture ». */
    private static String framed() {
        AtelierScreen a = screen();
        float[] b = a.canvasBox();
        int[] v = a.viewRect();
        for (var i : a.uvTools().islands()) {
            if (b[0] + i.u0() * b[2] < v[0] - 1 || b[1] + i.v0() * b[2] < v[1] - 1
                    || b[0] + i.u1() * b[2] > v[0] + v[2] + 1 || b[1] + i.v1() * b[2] > v[1] + v[3] + 1) {
                return "île hors de la vue, zoom " + b[2];
            }
        }
        float whole = Math.min((float) v[2] / a.doc().width(), (float) v[3] / a.doc().height());
        return b[2] > whole ? null : "pas cadré sur le contenu : zoom " + b[2];
    }

    static void add(Scenario s) {
        s.act("E5 : Atelier sur " + ID + " sans brouillon, fenêtre 1280 × 720", () -> {
                    window(1280, 720);
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("Atelier ouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .act("texture en 512, onglet Peinture", () -> on(a -> {
                    if (!a.image().ops.resize(512, 512, true)) {
                        throw new IllegalStateException("passage en 512 refusé");
                    }
                    a.tab(1);
                }));
        fps(s, "vue 3D peinture 1280x720");
        s.act("éditeur d'image ouvert", () -> on(a -> {
                    if (a.image().on) {
                        a.runAction("image.mode");
                    }
                    a.runAction("image.mode");
                }))
                .waitTicks(4)
                .check("planche ajustée et centrée à l'ouverture (image)", AtelierE5LookScenario::centered)
                .check("aucun bouton ne déborde (image, 1280 × 720)", AtelierScenario::overflow)
                .act("souris hors de la planche", () -> on(a -> a.probe(-1, -1)));
        fps(s, "image 1280x720");
        s.act("îles d'UV masquées", () -> on(a -> a.image().showIslands = false));
        fps(s, "image sans iles 1280x720");
        s.act("îles d'UV remises, souris sur la planche (loupe)", () -> on(a -> {
                    a.image().showIslands = true;
                    float[] b = a.canvasBox();
                    a.probe((int) (b[0] + 40 * b[2]), (int) (b[1] + 300 * b[2]));
                }))
                .waitTicks(3)
                .shot("v6-01-image-1280x720")
                .act("zoom 8 vers les îles d'UV", () -> on(a -> a.zoomCanvas(8, 60, 26)))
                .waitTicks(3)
                .shot("v6-02-image-zoom-8-1280x720")
                .act("pointeur arrêté sur « Nouveau calque » : info-bulle", () -> on(a -> {
                    int[] at = a.hotAt("img.layer_add");
                    if (at == null) {
                        throw new IllegalStateException("bouton « Nouveau calque » absent");
                    }
                    a.probe(at[0], at[1]);
                }))
                .waitTicks(16)
                .shot("v9-01-calques-info-bulle-1280x720")
                .act("pointeur sur un bouton de la seconde rangée", () -> on(a -> {
                    int[] at = a.hotAt("img.alpha_lock");
                    if (at == null) {
                        throw new IllegalStateException("bouton « verrou alpha » absent");
                    }
                    a.probe(at[0], at[1]);
                }))
                .waitTicks(16)
                .shot("v9-02-calques-info-bulle-rangee-2-1280x720")
                .act("Ajuster (Ctrl+0)", () -> on(a -> {
                    a.probe(-1, -1);
                    a.runAction("img.zoom_fit");
                }))
                .waitTicks(2)
                .check("planche ajustée après « Ajuster »", AtelierE5LookScenario::centered)
                .act("dépliage UV ouvert", () -> on(a -> {
                    a.runAction("image.mode");
                    a.tab(0);
                    if (a.uvTools().on) {
                        a.runAction("uv.mode");
                    }
                    a.runAction("uv.mode");
                }))
                .waitTicks(4)
                .check("planche cadrée sur les îles à l'ouverture (UV)", AtelierE5LookScenario::framed)
                .check("aucun bouton ne déborde (UV, 1280 × 720)", AtelierScenario::overflow);
        fps(s, "uv 1280x720");
        s.shot("v9-03-uv-ouverture-1280x720")
                .act("zoom perdu puis Ajuster (Ctrl+0)", () -> on(a -> {
                    a.zoomCanvas(0, 0, 0);
                    a.runAction("img.zoom_fit");
                }))
                .waitTicks(3)
                .check("« Ajuster » recadre sur les îles (UV)", AtelierE5LookScenario::framed)
                .act("tête (ou premier cube) choisie, face Nord, pointeur hors des panneaux", () -> on(a -> {
                    AtelierDoc.Sel picked = null;
                    for (ModelDefinition.Bone bone : a.doc().model().bones()) {
                        if (!bone.cubes().isEmpty() && (picked == null || bone.name().equals("head"))) {
                            picked = new AtelierDoc.Sel(bone.name(), 0);
                        }
                    }
                    if (picked == null) {
                        throw new IllegalStateException("aucun cube dans " + ID);
                    }
                    a.doc().select(picked, false);
                    a.uvFace(0);
                    a.probe(-1, -1);
                }))
                .waitTicks(4)
                .shot("v9-04-uv-cube-choisi-1280x720")
                .act("fenêtre en 1920 × 1080", () -> window(1920, 1080))
                .waitTicks(14)
                .check("planche recadrée (UV, 1920 × 1080)", AtelierE5LookScenario::framed)
                .shot("v6-04-uv-1920x1080")
                .act("éditeur d'image en 1920 × 1080", () -> on(a -> {
                    a.runAction("uv.mode");
                    a.tab(1);
                    a.runAction("image.mode");
                }))
                .waitTicks(4)
                .check("aucun bouton ne déborde (image, 1920 × 1080)", AtelierScenario::overflow);
        fps(s, "image 1920x1080");
        s.shot("v6-05-image-1920x1080")
                .act("fin de la passe 5 : vue 3D, fenêtre rendue, brouillon retiré", () -> {
                    on(a -> a.runAction("image.mode"));
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                    Scenarios.cmd("arcadia_dungeon model reset " + ID);
                    if (windowBefore != null) {
                        GLFW.glfwSetWindowSize(Scenarios.mc().getWindow().getWindow(), windowBefore[0], windowBefore[1]);
                        windowBefore = null;
                    }
                })
                .waitTicks(10);
    }
}
