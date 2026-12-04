package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierFxApi;
import com.arcadia.dungeon.client.fx.FxCompat;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxPost;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Lot FX3 T3 : calque de déformation d'écran (onde de choc, air qui tremble) et lueurs à deux échelles. En jeu :
 * effet publié joué et capturé, puis rejoué déformation coupée (option), pack de shaders simulé (passes coupées,
 * effet toujours joué), échec simulé de la passe (coupure propre, rendue au rechargement) ; refus du serveur pour une
 * déformation trop forte ou trop de calques. Dans l'Atelier : préréglages de déformation insérés, aperçu déformé dans
 * le cadre de la vue, état {@code post} du MCP. Captures {@code fx3-distorsion*}.
 */
final class FxDistortScenario {

    static final String EFFECT = "selftest_fx3_distort";
    static final String DRAFT = "selftest_fx3_distort_draft";
    private static int passes;

    private FxDistortScenario() {}

    /** Partie en jeu, avec la scène de nuit de {@link FxScenario}. */
    static void world(Scenario s) {
        FxComposeScenario.publish(s, EFFECT, JSON);
        FxComposeScenario.refused(s, "selftest_fx3_strong", STRONG, "fx_screen_strong");
        FxComposeScenario.refused(s, "selftest_fx3_many", many(), "fx_distorts");
        s.act("déformation pleine", () -> FxConfig.setDistortion(1));
        FxScenario.play(s, EFFECT, "fx3-distorsion", 9, 40, "", () -> FxPost.state().equals("on")
                && FxPost.lastSources() >= 2 ? null : "sources de déformation : " + FxPost.status());
        s.act("déformation coupée dans les options", () -> FxConfig.setDistortion(0));
        FxScenario.play(s, EFFECT, "fx3-distorsion-coupee", 9, 40, "", () -> FxPost.lastSources() == 0
                && FxEngine.activeCount() > 0 ? null : "option à 0 : " + FxPost.status());
        s.act("pack de shaders simulé", () -> {
            FxConfig.setDistortion(1);
            FxCompat.force(true);
            passes = FxPost.worldPasses();
            Scenarios.cmd("arcadia_dungeon fx play " + EFFECT);
        })
                .until("effet joué malgré le pack", 60, () -> FxEngine.activeCount() > 0)
                .waitTicks(8)
                .check("passes d'écran coupées, effet toujours là", () -> FxPost.state().equals("shader_pack")
                        && FxPost.worldPasses() == passes && FxEngine.activeCount() > 0 ? null
                        : "état " + FxPost.status() + ", effets " + FxEngine.activeCount())
                .until("effet fini (pack)", 200, () -> FxEngine.activeCount() == 0)
                .act("pack retiré, échec simulé de la passe", () -> {
                    FxCompat.force(null);
                    FxPost.failForTest();
                    passes = FxPost.worldPasses();
                    Scenarios.cmd("arcadia_dungeon fx play " + EFFECT);
                })
                .until("effet joué malgré l'échec", 60, () -> FxEngine.activeCount() > 0)
                .waitTicks(8)
                .check("coupure propre après échec", () -> FxPost.state().equals("failed")
                        && FxPost.worldPasses() == passes && FxEngine.activeCount() > 0 ? null
                        : "état " + FxPost.status())
                .until("effet fini (échec)", 200, () -> FxEngine.activeCount() == 0)
                .act("rechargement : passe rendue", () -> FxPost.reloadForTest())
                .check("passe de nouveau permise", () -> FxPost.state().equals("on") ? null : "état "
                        + FxPost.status())
                .act("effet de l'essai retiré, état rendu", () -> {
                    FxCompat.force(null);
                    FxConfig.setDistortion(1);
                    FxPublish.reset(EFFECT);
                }).always();
    }

    /** Partie Atelier (mode Effets ouvert). */
    static void atelier(Scenario s) {
        s.act("préréglages de déformation dans un feu", () -> on(a -> {
                    FxConfig.setDistortion(1);
                    AtelierFxApi.open(a, DRAFT, "");
                    AtelierFxApi.dropDraft(a);
                    need(AtelierFxApi.open(a, DRAFT, "fire"));
                    need(AtelierFxApi.preset(a, "insert", "heat_haze"));
                    need(AtelierFxApi.preset(a, "insert", "screen_shock"));
                    a.cameraDistance(4.5f);
                    AtelierFxApi.play(a, false, 4f, true, 2);
                    passes = FxPost.previewPasses();
                }))
                .waitTicks(6)
                .expect("deux calques distort écrits, budget tenu", () -> {
                    int n = 0;
                    for (var l : layers()) {
                        n += "distort".equals(l.getAsJsonObject().get("type").getAsString()) ? 1 : 0;
                    }
                    return n == 2 && state().get("budget_problem").getAsString().isEmpty();
                }, () -> state().toString())
                .check("aperçu déformé dans la vue", () -> {
                    JsonObject post = state().getAsJsonObject("post");
                    return FxPost.previewPasses() > passes && post.get("state").getAsString().equals("on")
                            && post.get("last_sources").getAsInt() >= 2 ? null : "post " + post;
                })
                .check("rien ne déborde (déformation)", AtelierScenario::overflow)
                .shot("fx3-atelier-distorsion")
                .act("déformation coupée : l'aperçu le dit", () -> {
                    FxConfig.setDistortion(0);
                    passes = FxPost.previewPasses();
                })
                .waitTicks(4)
                .check("plus de passe sur la vue", () -> FxPost.previewPasses() == passes ? null
                        : "passes " + FxPost.previewPasses())
                .shot("fx3-atelier-distorsion-coupee")
                .act("option rendue, brouillon oublié", () -> {
                    FxConfig.setDistortion(1);
                    on(a -> {
                        a.cameraDistance(5);
                        AtelierFxApi.dropDraft(a);
                    });
                }).always();
    }

    private static JsonObject state() {
        return AtelierFxApi.state(screen());
    }

    private static JsonArray layers() {
        return state().getAsJsonObject("effect").getAsJsonArray("layers");
    }

    private static void need(String problem) {
        if (problem != null && !problem.isEmpty()) {
            throw new IllegalStateException(problem);
        }
    }

    private static String many() {
        StringBuilder out = new StringBuilder("{\"schema_version\": 1, \"length\": 20, \"layers\": [");
        for (int i = 0; i < 5; i++) {
            out.append(i == 0 ? "" : ",").append("{\"type\": \"distort\", \"mode\": \"heat\"}");
        }
        return out.append("]}").toString();
    }

    /** Déformation trop forte (intensité 1,5) : refusée. */
    private static final String STRONG = """
            {"schema_version": 1, "length": 20, "layers": [{"type": "distort",
              "keys": {"intensity": [{"t": 0, "v": 1.5}]}}]}
            """;

    /**
     * Colonne de flamme et lueur au centre, air qui tremble au-dessus, onde de choc qui balaie le dallage avec un
     * anneau lumineux, à 4 ticks.
     */
    private static final String JSON = """
            {"schema_version": 1, "label": "Déformation d'essai", "length": 60, "layers": [
              {"type": "column", "mode": "flame", "keys": {"height": [{"t": 0, "v": 2.2}], "width": [{"t": 0, "v": 0.7}],
                "color": [{"t": 0, "v": "#ffff8a2a"}], "opacity": [{"t": 0, "v": 0}, {"t": 4, "v": 1}, {"t": 50, "v": 1}, {"t": 60, "v": 0}]}},
              {"type": "light", "keys": {"size": [{"t": 0, "v": 2.6}], "y": [{"t": 0, "v": 0.8}],
                "color": [{"t": 0, "v": "#ffffa040"}], "opacity": [{"t": 0, "v": 0.7}, {"t": 60, "v": 0}]}},
              {"type": "distort", "mode": "heat", "keys": {"size": [{"t": 0, "v": 2.2}], "y": [{"t": 0, "v": 2.2}],
                "intensity": [{"t": 0, "v": 1}], "opacity": [{"t": 0, "v": 0}, {"t": 6, "v": 1}, {"t": 50, "v": 1}, {"t": 60, "v": 0}]}},
              {"type": "wave", "start": 4, "end": 22, "keys": {"size": [{"t": 0, "v": 0.3}, {"t": 18, "v": 6.5, "e": "out"}],
                "color": [{"t": 0, "v": "#ffffe0b0"}], "opacity": [{"t": 0, "v": 0.9}, {"t": 18, "v": 0}]}},
              {"type": "distort", "start": 4, "end": 22, "keys": {"size": [{"t": 0, "v": 6.5}], "width": [{"t": 0, "v": 1.6}],
                "y": [{"t": 0, "v": 0.2}], "progress": [{"t": 0, "v": 0.05}, {"t": 18, "v": 1, "e": "out"}],
                "intensity": [{"t": 0, "v": 1}], "opacity": [{"t": 0, "v": 1}, {"t": 18, "v": 0.2}]}}
            ]}
            """;
}
