package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierScreen;

import java.util.List;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.drag;
import static com.arcadia.dungeon.selftest.AtelierScenario.need;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Passe 4 de l'Atelier, disposition (comme les fenêtres ancrables de l'éditeur de salles), jouée dans le scénario
 * {@code atelier} avec de vrais gestes de souris : panneau tiré par son en-tête de la gauche vers la droite, empilé en
 * onglet, détaché en flottant, vue scindée en 4, changement de mode puis retour (disposition retrouvée), disposition
 * enregistrée puis rechargée après une réinitialisation, préréglages, et fenêtre rétrécie à 1280 × 720 sans panneau
 * perdu hors de l'écran.
 */
final class AtelierV7Scenario {

    private static String saved;

    private AtelierV7Scenario() {}

    static void add(Scenario s) {
        s.act("Atelier sur " + ID + " sans brouillon, disposition d'origine de chaque mode", () -> {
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
                    for (String name : a.dock().named()) {
                        a.dock().deleteNamed(name);
                    }
                }))
                .waitTicks(4)
                .expect("Textures en haut à gauche, Élément à droite, une seule vue", () -> {
                    int[] t = screen().panelRect("textures"), e = screen().panelRect("element");
                    return t != null && t[0] == 0 && e != null && e[0] > screen().width / 2
                            && screen().viewRects().size() == 1;
                }, () -> "textures " + str(screen().panelRect("textures")))
                .shot("v4-disposition-01-origine");
        s.act("en-tête de Textures tiré jusqu'au carré du bord droit, sans lâcher : cibles et aperçu", () -> on(a -> {
                    int[] h = header(a, "textures");
                    int[] to = need(a.dropPoint("textures", "root", "right"), "carré du bord droit");
                    a.mouseClicked(h[0], h[1], 0);
                    for (int k = 1; k <= 6; k++) {
                        a.mouseDragged(h[0] + (to[0] - h[0]) * k / 6.0, h[1] + (to[1] - h[1]) * k / 6.0, 0, 1, 1);
                    }
                    a.probe(to[0], to[1]);
                }))
                .waitTicks(3)
                .shot("v4-disposition-02-cibles-d-ancrage")
                .act("lâché sur le carré du bord droit", () -> on(a -> {
                    int[] to = need(a.dropPoint("textures", "root", "right"), "carré du bord droit");
                    a.mouseReleased(to[0], to[1], 0);
                    a.probe(-1, -1);
                }))
                .waitTicks(3)
                .expect("Textures ancré à droite, UV seul à gauche", () -> {
                    int[] t = screen().panelRect("textures"), u = screen().panelRect("plank");
                    return t != null && t[0] > screen().width / 2 && u != null && u[0] == 0;
                }, () -> "textures " + str(screen().panelRect("textures")))
                .act("Textures tiré sur le milieu de Structure : onglet", () -> on(a -> {
                    int[] h = header(a, "textures");
                    int[] to = need(a.dropPoint("textures", "structure", "tab"), "carré d'onglet de Structure");
                    drag(a, h[0], h[1], to[0], to[1]);
                }))
                .waitTicks(3)
                .expect("Structure et Textures dans la même pile, Textures montré", () -> screen().dock().current()
                        .stackmates("textures").equals(List.of("structure", "textures"))
                        && screen().dock().current().isShown("textures"), () -> screen().dock().current().save())
                .shot("v4-disposition-03-onglets")
                .act("onglet Textures tiré au milieu de la vue, hors des carrés : flottant", () -> on(a -> {
                    int[] h = header(a, "textures");
                    int[] v = a.viewRect();
                    drag(a, h[0], h[1], v[0] + 40, v[1] + 50);
                }))
                .waitTicks(3)
                .expect("Textures flottant, dans l'écran", () -> {
                    int[] t = screen().panelRect("textures");
                    return screen().dock().current().isFloating("textures") && inside(t);
                }, () -> screen().dock().current().save())
                .act("flottant tiré par son en-tête de 30 px", () -> on(a -> {
                    int[] h = header(a, "textures");
                    drag(a, h[0], h[1], h[0] + 30, h[1] + 10);
                }))
                .waitTicks(3)
                .act("flottant agrandi par son coin bas droit", () -> on(a -> {
                    int[] g = need(a.hotAt("resize:0"), "coin du flottant");
                    drag(a, g[0], g[1], g[0] + 30, g[1] + 40);
                }))
                .waitTicks(3)
                .expect("flottant déplacé et agrandi", () -> {
                    int[] r = screen().dock().current().floatRect("textures");
                    return r != null && r[2] >= 160 && screen().dock().current().isFloating("textures");
                }, () -> str(screen().dock().current().floatRect("textures")))
                .shot("v4-disposition-04-flottant")
                .act("vue scindée en 4 (menu Disposition)", () -> on(a -> a.runAction("views.4")))
                .waitTicks(3)
                .act("clic du milieu dans la vue de droite", () -> on(a -> {
                    List<int[]> v = a.viewRects();
                    int[] r = v.get(1);
                    a.mouseClicked(r[0] + r[2] / 2.0, r[1] + r[3] / 2.0, 2);
                    a.mouseReleased(r[0] + r[2] / 2.0, r[1] + r[3] / 2.0, 2);
                }))
                .waitTicks(4)
                .expect("4 vues, perspective + face, côté, dessus ; la vue 1 a la main", () -> screen().viewRects()
                        .size() == 4 && screen().activeView() == 1 && screen().viewModeOf(3).equals("top")
                        && screen().camera().ortho, () -> screen().viewRects().size() + " vues, active "
                        + screen().activeView())
                .shot("v4-disposition-05-quatre-vues");
        modes(s);
        small(s);
    }

    private static void modes(Scenario s) {
        s.act("mode Peinture puis retour au mode Modèle", () -> on(a -> {
                    saved = a.dock().current().save();
                    a.tab(1);
                }))
                .waitTicks(3)
                .expect("Peinture garde sa propre disposition (une vue)", () -> screen().viewRects().size() == 1,
                        () -> screen().dock().current().save())
                .act("retour au mode Modèle", () -> on(a -> a.tab(0)))
                .waitTicks(3)
                .expect("disposition du mode Modèle retrouvée telle quelle", () -> screen().dock().current().save()
                        .equals(saved) && screen().viewRects().size() == 4, () -> screen().dock().current().save())
                .shot("v4-disposition-06-mode-retrouve")
                .act("disposition enregistrée sous « essai », puis réinitialisée", () -> on(a -> {
                    if (!a.dock().saveNamed("essai")) {
                        throw new IllegalStateException("enregistrement refusé");
                    }
                    a.runAction("layout.reset");
                }))
                .waitTicks(3)
                .expect("réinitialisée : une vue, Textures à gauche", () -> screen().viewRects().size() == 1
                        && screen().panelRect("textures") != null && screen().panelRect("textures")[0] == 0,
                        () -> screen().dock().current().save())
                .until("dispositions gardées dans les réglages", 60, () -> AtelierScenario.prefsFile().contains("essai"))
                .act("disposition « essai » rechargée", () -> on(a -> a.dock().loadNamed("essai")))
                .waitTicks(3)
                .expect("même disposition qu'à l'enregistrement", () -> screen().dock().current().save().equals(saved),
                        () -> screen().dock().current().save() + " / " + saved)
                .act("mode Peinture, préréglage « Peinture large »", () -> on(a -> {
                    a.tab(1);
                    a.runAction("layout.paint_wide");
                }))
                .waitTicks(6)
                .expect("deux vues : 3D et image", () -> screen().viewRects().size() == 2
                        && screen().viewModeOf(1).equals("image") && screen().image().on, () -> screen().dock()
                        .current().save())
                .shot("v4-disposition-07-peinture-large")
                .act("mode Animer, préréglage « Animation »", () -> on(a -> {
                    a.image().on = false;
                    a.tab(1);
                    a.dock().reset();
                    a.tab(2);
                    a.runAction("layout.animation");
                }))
                .waitTicks(6)
                .expect("ligne de temps sur toute la largeur", () -> {
                    int[] t = screen().panelRect("timeline");
                    return t != null && t[0] == 0 && t[2] == screen().width;
                }, () -> str(screen().panelRect("timeline")))
                .shot("v4-disposition-08-animation");
    }

    private static void small(Scenario s) {
        s.act("mode Modèle, Historique flottant poussé au coin bas droit, fenêtre en 1280 × 720", () -> {
                    on(a -> {
                        a.tab(2);
                        a.dock().reset();
                        a.tab(0);
                        a.dock().floatPanel("history", 5000, 5000, 200, 160);
                    });
                    AtelierScenario.window(1280, 720);
                })
                .waitTicks(14)
                .check("aucun panneau perdu : tous dans l'écran, à leur taille minimale au moins", AtelierV7Scenario::lost)
                .shot("v4-disposition-09-1280x720-flottant-ramene")
                .act("échelle automatique : interface de 640 × 360 en 1280 × 720", () -> on(a -> a.runAction("scale.auto")))
                .waitTicks(10)
                .check("interface rétrécie : rien de perdu non plus", () -> screen().width <= 700 ? lost()
                        : "interface de " + screen().width + " px de large")
                .shot("v4-disposition-11-1280x720-echelle-auto")
                .act("échelle 1 rendue pour la suite", () -> on(a -> {
                    AtelierScreen.scalePref(1);
                    a.resize(Scenarios.mc(), 0, 0);
                }))
                .waitTicks(6)
                .act("vue en 4 en 1280 × 720", () -> on(a -> a.runAction("views.4")))
                .waitTicks(4)
                .check("4 vues lisibles en 1280 × 720", () -> {
                    for (int[] r : screen().viewRects()) {
                        if (r[2] < 50 || r[3] < 40) {
                            return "vue trop petite : " + str(r);
                        }
                    }
                    return null;
                })
                .shot("v4-disposition-10-1280x720-quatre-vues")
                .act("fin : disposition d'origine partout, « essai » supprimée, fenêtre rendue", () -> {
                    on(a -> {
                        for (int t = 2; t >= 0; t--) {
                            a.tab(t);
                            a.dock().reset();
                        }
                        a.dock().deleteNamed("essai");
                    });
                    if (AtelierScenario.windowSize != null) {
                        AtelierScenario.window(AtelierScenario.windowSize[0], AtelierScenario.windowSize[1]);
                    }
                    Scenarios.mc().setScreen(null);
                    AtelierClient.dropDraft(ID);
                })
                .waitTicks(12);
    }

    /** Panneau ouvert hors de l'écran ou plus petit que sa taille minimale, ou {@code null}. */
    private static String lost() {
        AtelierScreen a = screen();
        for (String id : a.dock().current().open()) {
            int[] r = a.panelRect(id);
            if (r != null && !inside(r)) {
                return id + " hors de l'écran : " + str(r) + " pour " + a.width + " × " + a.height;
            }
            if (r != null && !a.dock().current().isFolded(id) && (r[2] < 60 || r[3] < 30)) {
                return id + " trop petit : " + str(r);
            }
        }
        int[] v = a.viewRect();
        return v[2] >= 60 && v[3] >= 40 ? null : "vue trop petite : " + str(v);
    }

    /** Milieu de l'en-tête (ou de l'onglet) d'un panneau montré. */
    private static int[] header(AtelierScreen a, String id) {
        int slot = List.of("textures", "plank", "element", "structure", "timeline", "history").indexOf(id);
        int[] p = a.hotAt("panel:" + slot);
        if (p == null) {
            throw new IllegalStateException("en-tête de " + id + " introuvable");
        }
        return p;
    }

    private static boolean inside(int[] r) {
        AtelierScreen a = screen();
        return r != null && r[0] >= 0 && r[1] >= 0 && r[0] + r[2] <= a.width && r[1] + r[3] <= a.height;
    }

    private static String str(int[] r) {
        return r == null ? "aucun" : java.util.Arrays.toString(r);
    }
}
