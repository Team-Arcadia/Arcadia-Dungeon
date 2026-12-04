package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierFxApi;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.arcadia.dungeon.core.fx.FxLayerPresets;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;

import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Lot FX3 : annonces d'attaque (cercle, cône, ligne qui se remplissent), échelle liée au contexte (commande
 * {@code fx play} avec rayon, portée, durée), effets composés (un effet lancé à l'arrivée d'une trajectoire et au
 * départ, refus d'un cycle et d'un effet inconnu par le serveur), préréglages par calque (livrés, enregistrés,
 * réinsérés). Captures {@code fx3-*}.
 */
final class FxComposeScenario {

    static final String ZONES = "selftest_fx3_zones";
    static final String CHILD = "selftest_fx3_burst";
    static final String PARENT = "selftest_fx3_volley";
    static final String DRAFT = "selftest_fx3_draft";
    static final String MINE = "selftest_fx3_mine";
    private static int layersBefore;

    private FxComposeScenario() {}

    static void publish(Scenario s, String id, String json) {
        s.act("publication de " + id, () -> {
                    FxLibrary.applyPublished(id, null);
                    FxPublish.publish(id, json.getBytes(StandardCharsets.UTF_8));
                })
                .until(id + " revenu du serveur", 200, () -> FxLibrary.published(id))
                .check("réponse acceptée " + id, () -> FxPublish.lastResult() != null && FxPublish.lastResult().ok()
                        ? null : "réponse : " + FxPublish.lastResult());
    }

    static void refused(Scenario s, String id, String json, String code) {
        s.act("refus attendu : " + id, () -> FxPublish.publish(id, json.getBytes(StandardCharsets.UTF_8)))
                .until("refus revenu du serveur " + id, 200, () -> FxPublish.lastResult() != null
                        && FxPublish.lastResult().id().equals(id))
                .check("refus traduit (" + code + ")", () -> !FxPublish.lastResult().ok()
                        && !FxPublish.lastResult().problem().isBlank() && !FxLibrary.published(id) ? null
                        : "réponse : " + FxPublish.lastResult());
    }

    /** Partie en jeu, appelée avec la scène de nuit de {@link FxScenario}. */
    static void world(Scenario s) {
        publish(s, ZONES, ZONES_JSON);
        // Rayon 2,5, portée 5, durée 60 : le cercle passe de 4 à 2,5 blocs, cône et ligne à 5 blocs, remplissage en 60.
        FxScenario.play(s, ZONES, "fx3-zones", 22, 50, "2.5 5 60");
        s.act("rejeu avec contexte", () -> Scenarios.cmd("arcadia_dungeon fx play " + ZONES + " 2.5 5 60"))
                .until("annonce rejouée", 60, () -> FxEngine.activeCount() > 0)
                .check("contexte reçu par l'instance (2,5 / 5 / 60)", FxComposeScenario::contextReceived)
                .until("annonce finie", 200, () -> FxEngine.activeCount() == 0);
        publish(s, CHILD, CHILD_JSON);
        publish(s, PARENT, PARENT_JSON);
        refused(s, "selftest_fx3_cycle", CYCLE_JSON, "fx_spawn_cycle");
        refused(s, "selftest_fx3_ghost", GHOST_JSON, "fx_spawn_unknown");
        FxScenario.play(s, PARENT, "fx3-compose", 14, 21);
        s.act("effets de l'essai retirés", () -> {
            FxPublish.reset(PARENT);
            FxPublish.reset(CHILD);
            FxPublish.reset(ZONES);
        }).always();
    }

    /** Vérifie que l'instance jouée a reçu le contexte de la commande (appelé pendant le jeu de la zone). */
    static String contextReceived() {
        FxInstance fx = FxEngine.active(com.arcadia.dungeon.core.fx.FxEffectLimits.effectId(ZONES));
        return fx == null ? "aucune instance" : fx.ctxRadius == 2.5f && fx.ctxRange == 5 && fx.ctxDuration == 60
                ? null : "contexte reçu : " + fx.ctxRadius + " " + fx.ctxRange + " " + fx.ctxDuration;
    }

    /** Partie Atelier (mode Effets ouvert). */
    static void atelier(Scenario s) {
        s.act("annonce en cône depuis le modèle prêt", () -> on(a -> {
                    AtelierFxApi.open(a, DRAFT, "");
                    AtelierFxApi.dropDraft(a);
                    need(AtelierFxApi.open(a, DRAFT, "zone_cone"));
                    need(AtelierFxApi.layer(a, "select", "", 0));
                    need(AtelierFxApi.set(a, "z:angle", 90));
                    need(AtelierFxApi.set(a, "z:inner", 0.15f));
                    need(AtelierFxApi.choice(a, "fit", "radius"));
                    AtelierFxApi.context(5f, 0f);
                    if (AtelierFxApi.set(a, "z:nope", 1).isEmpty() || AtelierFxApi.choice(a, "zone_form", "square")
                            .isEmpty() || AtelierFxApi.choice(a, "fit", "huge").isEmpty()) {
                        throw new IllegalStateException("réglage de zone inconnu accepté");
                    }
                    a.cameraDistance(12);
                    for (String key : new String[] {"effect", "layer", "look", "path"}) {
                        AtelierFxApi.fold(key, true);
                    }
                    AtelierFxApi.play(a, false, 20f, true, 2);
                }))
                .waitTicks(6)
                .expect("zone écrite au format, liée au rayon", () -> {
                    JsonObject l = layer(0);
                    return "cone".equals(l.getAsJsonObject("zone").get("form").getAsString())
                            && l.getAsJsonObject("zone").get("angle").getAsFloat() == 90
                            && "radius".equals(l.get("fit").getAsString())
                            && state().getAsJsonObject("effect").get("fit_time").getAsBoolean();
                }, () -> state().toString())
                .check("rien ne déborde (zone)", AtelierScenario::overflow)
                .shot("fx3-atelier-zone")
                .act("préréglages : braises, étincelles, enregistrement, réinsertion", () -> on(a -> {
                    AtelierFxApi.context(0f, 0f);
                    layersBefore = layers().size();
                    need(AtelierFxApi.preset(a, "insert", "embers"));
                    need(AtelierFxApi.preset(a, "insert", "impact_sparks"));
                    need(AtelierFxApi.preset(a, "save", MINE));
                    need(AtelierFxApi.preset(a, "insert", "my:" + MINE));
                    if (AtelierFxApi.preset(a, "insert", "nope").isEmpty()
                            || AtelierFxApi.preset(a, "save", "Bad Name").isEmpty()) {
                        throw new IllegalStateException("préréglage inconnu ou nom invalide accepté");
                    }
                }))
                .expect("trois calques ajoutés, le perso est une copie", () -> {
                    JsonArray l = layers();
                    return l.size() == layersBefore + 3 && AtelierFxApi.presets().getAsJsonArray("personal")
                            .toString().contains(MINE) && AtelierFxApi.presets().getAsJsonArray("shipped").size()
                            == FxLayerPresets.NAMES.size();
                }, () -> state().toString())
                .act("menu des préréglages", () -> on(a -> {
                    a.probe(a.width / 2, a.height / 3);
                    a.runAction("fx.preset.menu");
                }))
                .waitTicks(3)
                .shot("fx3-atelier-prereglages")
                .act("calque effet lancé à l'arrivée d'une trajectoire", () -> on(a -> {
                    a.probe(-1, -1);
                    a.closeMenus();
                    need(AtelierFxApi.preset(a, "delete", "my:" + MINE));
                    AtelierFxApi.dropDraft(a);
                    need(AtelierFxApi.open(a, DRAFT, "projectile"));
                    need(AtelierFxApi.layer(a, "add", "effect", -1));
                    need(AtelierFxApi.choice(a, "spawn_fx", "rune_burst"));
                    need(AtelierFxApi.choice(a, "spawn_at", "end"));
                    need(AtelierFxApi.choice(a, "path", "line"));
                    need(AtelierFxApi.set(a, "end", 16));
                    AtelierFxApi.fold("path", false);
                    AtelierFxApi.play(a, false, 24f, true, 2);
                }))
                .waitTicks(6)
                .expect("effet lancé écrit, aucun refus", () -> {
                    JsonObject spawn = layer(spawnLayer()).getAsJsonObject()
                            .getAsJsonObject("spawn");
                    return spawn != null && "rune_burst".equals(spawn.get("fx").getAsString())
                            && "end".equals(spawn.get("at").getAsString())
                            && state().get("budget_problem").getAsString().isEmpty();
                }, () -> state().toString())
                .check("rien ne déborde (effet lancé)", AtelierScenario::overflow)
                .shot("fx3-atelier-compose")
                .act("fenêtre 1920 × 1080, annonce en ligne", () -> {
                    AtelierScenario.window(1920, 1080);
                    on(a -> {
                        need(AtelierFxApi.layer(a, "add", "zone", -1));
                        need(AtelierFxApi.choice(a, "zone_form", "line"));
                        need(AtelierFxApi.choice(a, "fit", "range"));
                    });
                })
                .waitTicks(10)
                .check("rien ne déborde (1920 × 1080)", AtelierScenario::overflow)
                .shot("fx3-atelier-1080")
                .act("fenêtre 1280 × 720", () -> AtelierScenario.window(1280, 720))
                .waitTicks(10)
                .act("effet qui se lance lui-même", () -> on(a -> {
                    need(AtelierFxApi.layer(a, "select", "", spawnLayer()));
                    need(AtelierFxApi.choice(a, "spawn_fx", DRAFT));
                }))
                .expect("cycle signalé par l'éditeur", () -> state().get("budget_problem").getAsString()
                        .startsWith("fx_spawn"), () -> state().toString())
                .act("plis rendus, brouillon oublié", () -> {
                    for (String key : new String[] {"effect", "layer", "look", "path"}) {
                        AtelierFxApi.fold(key, false);
                    }
                    FxPreview.context(0, 0);
                    AtelierScenario.window(1280, 720);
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

    private static JsonObject layer(int i) {
        return layers().get(i).getAsJsonObject();
    }

    /** Premier calque {@code effect} du brouillon, -1 s'il n'y en a pas. */
    private static int spawnLayer() {
        JsonArray l = layers();
        for (int i = 0; i < l.size(); i++) {
            if ("effect".equals(l.get(i).getAsJsonObject().get("type").getAsString())) {
                return i;
            }
        }
        return -1;
    }

    private static void need(String problem) {
        if (problem != null && !problem.isEmpty()) {
            throw new IllegalStateException(problem);
        }
    }

    /**
     * Trois annonces côte à côte : cercle lié au rayon (4 blocs sans contexte), cône de 90° lié à la portée, ligne
     * de 2 blocs de large liée à la portée ; remplissage sur la durée de l'action.
     */
    private static final String ZONES_JSON = """
            {"schema_version": 1, "label": "Annonces d'essai", "length": 40, "fit_time": true, "layers": [
              {"type": "zone", "fit": "radius",
                "keys": {"x": [{"t": 0, "v": 3.5}], "z": [{"t": 0, "v": 3}], "size": [{"t": 0, "v": 4}],
                  "progress": [{"t": 0, "v": 0}, {"t": 40, "v": 1}], "color": [{"t": 0, "v": "#ffff3a24"}]}},
              {"type": "zone", "fit": "range", "zone": {"form": "cone", "angle": 90, "inner": 0.1},
                "keys": {"x": [{"t": 0, "v": -2.5}], "z": [{"t": 0, "v": -1}], "size": [{"t": 0, "v": 6}],
                  "progress": [{"t": 0, "v": 0}, {"t": 40, "v": 1}], "color": [{"t": 0, "v": "#ffffa020"}]}},
              {"type": "zone", "fit": "range", "zone": {"form": "line"},
                "keys": {"x": [{"t": 0, "v": 3}], "z": [{"t": 0, "v": -3}], "size": [{"t": 0, "v": 8}],
                  "width": [{"t": 0, "v": 2}], "progress": [{"t": 0, "v": 0}, {"t": 40, "v": 1}],
                  "color": [{"t": 0, "v": "#ff40a0ff"}]}}
            ]}
            """;

    /** Effet lancé : éclat, onde et étincelles. */
    private static final String CHILD_JSON = """
            {"schema_version": 1, "label": "Éclat d'essai", "length": 30, "layers": [
              {"type": "wave", "end": 20, "keys": {"y": [{"t": 0, "v": -1.4}], "size": [{"t": 0, "v": 0.3}, {"t": 20, "v": 3}],
                "opacity": [{"t": 0, "v": 1}, {"t": 20, "v": 0}], "color": [{"t": 0, "v": "#ffffd080"}]}},
              {"type": "image", "end": 8, "plane": "camera", "image": {"sprite": "shock"},
                "keys": {"y": [{"t": 0, "v": 0.6}], "size": [{"t": 0, "v": 0.4}, {"t": 8, "v": 2.6}],
                  "opacity": [{"t": 0, "v": 1}, {"t": 8, "v": 0}], "color": [{"t": 0, "v": "#fffff0d0"}]}},
              {"type": "particles", "end": 3, "rate": 0, "life": 22, "speed": 0.3, "gravity": 0.03,
                "emitter": {"shape": "sphere", "outward": 1, "burst": 30, "facing": "velocity", "stretch": 3},
                "image": {"sprite": "streak"},
                "keys": {"size": [{"t": 0, "v": 0.2}], "width": [{"t": 0, "v": 0.07}],
                  "color": [{"t": 0, "v": "#ffffc060"}]}}
            ]}
            """;

    /** Trois boules qui partent en éventail et lancent l'éclat à l'arrivée, un éclat au départ. */
    private static final String PARENT_JSON = """
            {"schema_version": 1, "label": "Salve d'essai", "length": 30, "layers": [
              {"type": "effect", "end": 2, "spawn": {"fx": "selftest_fx3_burst"}},
              {"type": "light", "end": 16, "path": {"points": [{"y": 1}, {"x": -3, "y": 1.5, "z": 6}]},
                "keys": {"size": [{"t": 0, "v": 0.9}], "color": [{"t": 0, "v": "#ffffb060"}]}},
              {"type": "light", "end": 16, "path": {"points": [{"y": 1}, {"x": 3, "y": 1.5, "z": 6}]},
                "keys": {"size": [{"t": 0, "v": 0.9}], "color": [{"t": 0, "v": "#ffffb060"}]}},
              {"type": "effect", "end": 16, "spawn": {"fx": "selftest_fx3_burst", "at": "end"},
                "path": {"points": [{"y": 1}, {"x": -3, "y": 1.5, "z": 6}]}},
              {"type": "effect", "end": 16, "spawn": {"fx": "selftest_fx3_burst", "at": "end"},
                "path": {"points": [{"y": 1}, {"x": 3, "y": 1.5, "z": 6}]}}
            ]}
            """;

    /** Un effet qui se lance lui-même : refusé. */
    private static final String CYCLE_JSON = """
            {"schema_version": 1, "length": 20, "layers": [{"type": "effect", "spawn": {"fx": "selftest_fx3_cycle"}}]}
            """;

    /** Un effet qui lance un effet inconnu du serveur : refusé. */
    private static final String GHOST_JSON = """
            {"schema_version": 1, "length": 20, "layers": [{"type": "effect", "spawn": {"fx": "selftest_fx3_none"}}]}
            """;
}
