package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierFx;
import com.arcadia.dungeon.client.atelier.AtelierFxApi;
import com.arcadia.dungeon.client.atelier.AtelierImage;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.google.gson.JsonObject;

import java.util.Arrays;

import static com.arcadia.dungeon.selftest.AtelierScenario.ID;
import static com.arcadia.dungeon.selftest.AtelierScenario.doc;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Mode Effets de l'Atelier, joué dans le scénario {@code fx} à 1280 × 720 : effet créé depuis le modèle de départ
 * « cercle », calques ajoutés, clés posées avec une courbe, aperçu figé, motif peint dans l'éditeur d'image avec la
 * symétrie radiale puis rendu à l'effet, annuler et rétablir, chaque panneau dans l'écran, publication par les mêmes
 * paquets que l'écran et le MCP. Captures {@code fx-atelier-*}.
 */
final class FxAtelierScenario {

    static final String EFFECT = "selftest_fx";
    private static final int INK = 0xFFE0B040;
    private static int undoBefore, motifsBefore;
    private static int[] before;

    private FxAtelierScenario() {}

    static void add(Scenario s) {
        s.act("Atelier sur " + ID + " en 1280 × 720", () -> {
                    Scenarios.mc().setScreen(null);
                    AtelierScenario.window(1280, 720);
                    AtelierClient.dropDraft(ID);
                    AtelierClient.open(ID);
                })
                .until("Atelier ouvert", 100, () -> screen() != null && doc().id.equals(ID))
                .act("mode Effets, effet neuf depuis le modèle « cercle »", () -> on(a -> {
                    AtelierFxApi.open(a, EFFECT, "");
                    AtelierFxApi.dropDraft(a);
                    a.fx().draft();
                    a.dock().reset();
                    need(AtelierFxApi.open(a, EFFECT, "circle"));
                }))
                .waitTicks(4)
                .expect("onglet Effets, effet " + EFFECT + " ouvert avec ses calques", () -> screen().tab()
                        == AtelierFx.TAB && EFFECT.equals(state().get("id").getAsString()) && layers() >= 2,
                        () -> state().toString())
                .act("calques motif, particules, lumière, éclair ajoutés", () -> on(a -> {
                    undoBefore = state().get("undo_steps").getAsInt();
                    for (String type : new String[] {"motif", "particles", "light", "flash"}) {
                        need(AtelierFxApi.layer(a, "add", type, -1));
                    }
                }))
                .expect("quatre calques de plus, quatre pas d'annulation", () -> state().get("undo_steps").getAsInt()
                        == undoBefore + 4, () -> state().toString())
                .act("clés de taille sur le premier calque, courbe adoucie, aperçu figé à 20 ticks", () -> on(a -> {
                    need(AtelierFxApi.layer(a, "select", "", 0));
                    need(AtelierFxApi.key(a, "size", 0, 0.4f, "", "smooth", -1));
                    need(AtelierFxApi.key(a, "size", 16, 1.6f, "", "back", -1));
                    need(AtelierFxApi.key(a, "color", 8, 0, "#FFE0B040", "linear", -1));
                    AtelierFxApi.play(a, false, 20f, true, 2);
                }))
                .waitTicks(3)
                .check("chaque panneau dans l'écran", FxAtelierScenario::panelsInside)
                .shot("fx-atelier-cercle")
                .act("aperçu en lecture", () -> on(a -> AtelierFxApi.play(a, true, 4f, true, 2)))
                .waitTicks(12)
                .shot("fx-atelier-lecture")
                .act("calque motif choisi, motif ouvert dans l'éditeur d'image", () -> on(a -> {
                    motifsBefore = state().get("motifs").getAsInt();
                    need(AtelierFxApi.layer(a, "select", "", motifLayer()));
                    need(AtelierFxApi.paintMotif(a));
                }))
                .until("éditeur du motif ouvert", 60, () -> screen() != null && doc().id.startsWith("fxmotif_"))
                .act("pinceau doré, symétrie radiale par 8, trois traits", () -> on(a -> {
                    a.tab(1);
                    if (!a.image().on) {
                        a.runAction("image.mode");
                    }
                    a.zoomCanvas(0, 0, 0);
                    a.image().tool = AtelierImage.BRUSH;
                    a.paint().color = INK;
                    a.paint().size = 2;
                    a.paint().opacity = 1f;
                    a.paint().radial = 8;
                    before = a.doc().pixels().clone();
                    stroke(a, 44, 32, 56, 32);
                    stroke(a, 48, 26, 52, 38);
                    stroke(a, 38, 30, 40, 34);
                }))
                .waitTicks(3)
                .check("les traits sont copiés par la symétrie", () -> {
                    int n = changed();
                    return n > 60 ? null : n + " pixels peints seulement";
                })
                .shot("fx-atelier-motif")
                .act("motif rendu à l'effet", () -> on(a -> need(AtelierFxApi.applyMotif(a))))
                .until("retour au mode Effets", 60, () -> screen() != null && screen().tab() == AtelierFx.TAB
                        && doc().id.equals(ID))
                .expect("l'effet porte le motif peint", () -> state().get("motifs").getAsInt() > motifsBefore
                        || motifsBefore > 0 && state().get("draft").getAsBoolean(), () -> state().toString())
                .act("annuler puis rétablir", () -> on(a -> {
                    undoBefore = state().get("undo_steps").getAsInt();
                    AtelierFxApi.undo(a, false);
                }))
                .expect("un pas annulé", () -> state().get("undo_steps").getAsInt() == undoBefore - 1,
                        () -> state().toString())
                .act("rétablir", () -> on(a -> AtelierFxApi.undo(a, true)))
                .expect("pas rétabli", () -> state().get("undo_steps").getAsInt() == undoBefore,
                        () -> state().toString())
                .act("aperçu figé, calque motif choisi", () -> on(a -> AtelierFxApi.play(a, false, 18f, true, 2)))
                .waitTicks(3)
                .shot("fx-atelier-motif-applique")
                .act("publication", () -> on(a -> need(AtelierFxApi.publish(a))))
                .until("effet publié revenu du serveur", 200, () -> FxLibrary.published(EFFECT))
                .check("réponse acceptée", () -> FxPublish.lastResult() != null && FxPublish.lastResult().ok() ? null
                        : "réponse : " + FxPublish.lastResult());
        FxFreeScenario.atelier(s);
        FxTrailScenario.atelier(s);
        FxShapeScenario.atelier(s);
        FxStarterScenario.atelier(s);
        FxComposeScenario.atelier(s);
        FxStageScenario.atelier(s);
        FxDistortScenario.atelier(s);
        FxActionScenario.atelier(s);
        FxReadyScenario.atelier(s);
        FxAnimScenario.add(s);
        AtelierTimelineScenario.add(s, false);
        s.act("retour : effet retiré, brouillons oubliés, fenêtre rendue", () -> {
            FxPublish.reset(EFFECT);
            AtelierScreen a = screen();
            if (a != null) {
                AtelierFxApi.open(a, EFFECT, "");
                AtelierFxApi.dropDraft(a);
                a.tab(0);
            }
            Scenarios.mc().setScreen(null);
            AtelierClient.dropDraft(ID);
            if (AtelierScenario.windowSize != null) {
                AtelierScenario.window(AtelierScenario.windowSize[0], AtelierScenario.windowSize[1]);
            }
        }).always();
    }

    private static JsonObject state() {
        return AtelierFxApi.state(screen());
    }

    private static int layers() {
        return state().getAsJsonObject("effect").getAsJsonArray("layers").size();
    }

    private static int motifLayer() {
        var all = state().getAsJsonObject("effect").getAsJsonArray("layers");
        for (int i = 0; i < all.size(); i++) {
            if ("motif".equals(all.get(i).getAsJsonObject().get("type").getAsString())) {
                return i;
            }
        }
        throw new IllegalStateException("aucun calque motif : " + all);
    }

    private static void need(String problem) {
        if (problem != null && !problem.isEmpty()) {
            throw new IllegalStateException(problem);
        }
    }

    private static void stroke(AtelierScreen a, int x0, int y0, int x1, int y1) {
        float[] b = a.canvasBox();
        double px0 = b[0] + (x0 + 0.5) * b[2], py0 = b[1] + (y0 + 0.5) * b[2];
        double px1 = b[0] + (x1 + 0.5) * b[2], py1 = b[1] + (y1 + 0.5) * b[2];
        AtelierScenario.drag(a, px0, py0, px1, py1);
    }

    private static int changed() {
        int[] now = doc().pixels();
        int n = 0;
        for (int i = 0; i < Math.min(now.length, before.length); i++) {
            n += now[i] != before[i] ? 1 : 0;
        }
        return n;
    }

    private static String panelsInside() {
        AtelierScreen a = screen();
        for (String id : a.dock().current().open()) {
            int[] r = a.panelRect(id);
            if (r != null && (r[0] < 0 || r[1] < 0 || r[0] + r[2] > a.width || r[1] + r[3] > a.height)) {
                return id + " hors de l'écran : " + Arrays.toString(r) + " pour " + a.width + " × " + a.height;
            }
            if (r != null && !a.dock().current().isFolded(id) && (r[2] < 60 || r[3] < 30)) {
                return id + " trop petit : " + Arrays.toString(r);
            }
        }
        int[] v = a.viewRect();
        return v[2] >= 60 && v[3] >= 40 ? null : "vue trop petite : " + Arrays.toString(v);
    }
}
