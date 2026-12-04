package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierFxApi;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxModelPass;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.google.gson.JsonObject;

import java.nio.charset.StandardCharsets;

import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Lot FX2, formes 3D : un effet publié joué en jeu (tornade texturée qui défile ceinte d'un anneau 3D incliné, six
 * cristaux qui jaillissent en cercle, piques en ligne, cube qui tourne sur trois axes, trois coffres de l'Atelier en
 * orbite, un modèle inconnu qui ne dessine rien) ; dans l'Atelier, les sept formes côte à côte puis réglées par les
 * noms {@code s:} et les choix {@code form}, {@code texture}, {@code model}, {@code array}. Captures
 * {@code fx2-formes-*}, {@code fx2-atelier-formes}.
 */
final class FxShapeScenario {

    static final String WORLD = "selftest_fx2_shapes";
    static final String DRAFT = "selftest_fx2_forms";
    private static int models;

    private FxShapeScenario() {}

    /** Partie en jeu, appelée avec la scène de nuit de {@link FxScenario}. */
    static void world(Scenario s) {
        s.act("publication de l'effet à formes " + WORLD, () -> {
                    FxLibrary.applyPublished(WORLD, null);
                    FxPublish.publish(WORLD, WORLD_JSON.getBytes(StandardCharsets.UTF_8));
                })
                .until("effet à formes publié revenu du serveur", 200, () -> FxLibrary.published(WORLD))
                .check("réponse acceptée", () -> FxPublish.lastResult() != null && FxPublish.lastResult().ok() ? null
                        : "réponse : " + FxPublish.lastResult())
                .act("refus d'un modèle mal nommé", () -> FxPublish.publish(WORLD + "_bad",
                        BAD_JSON.getBytes(StandardCharsets.UTF_8)))
                .until("refus revenu du serveur", 200, () -> FxPublish.lastResult() != null
                        && FxPublish.lastResult().id().equals(WORLD + "_bad"))
                .check("refus traduit du modèle", () -> !FxPublish.lastResult().ok()
                        && FxPublish.lastResult().problem().toLowerCase().matches(".*mod[eè]l.*") ? null
                        : "réponse : " + FxPublish.lastResult());
        FxScenario.play(s, WORLD, "fx2-formes", 22, 44);
        s.check("trois coffres dessinés, le modèle inconnu ignoré", () -> {
            models = FxModelPass.drawn();
            return models == 3 ? null : "copies de modèle dessinées : " + models;
        });
        s.act("effet à formes retiré", () -> FxPublish.reset(WORLD)).always();
    }

    /** Partie Atelier (mode Effets ouvert). */
    static void atelier(Scenario s) {
        s.act("effet neuf " + DRAFT + " : les sept formes côte à côte", () -> on(a -> {
                    AtelierFxApi.open(a, DRAFT, "");
                    AtelierFxApi.dropDraft(a);
                    need(AtelierFxApi.open(a, DRAFT, "empty"));
                    need(AtelierFxApi.replace(a, FORMS_JSON));
                    need(AtelierFxApi.layer(a, "select", "", 7));
                    // Une forme ajoutée par l'éditeur, réglée par ses noms.
                    need(AtelierFxApi.layer(a, "add", "shape", -1));
                    need(AtelierFxApi.choice(a, "form", "torus"));
                    need(AtelierFxApi.choice(a, "texture", "on"));
                    need(AtelierFxApi.choice(a, "sprite", "runes"));
                    need(AtelierFxApi.set(a, "s:sides", 20));
                    need(AtelierFxApi.set(a, "s:tile_u", 4));
                    need(AtelierFxApi.set(a, "s:scroll_u", 0.5f));
                    need(AtelierFxApi.set(a, "s:tilt_x", 60));
                    need(AtelierFxApi.set(a, "s:spin_z", 3));
                    need(AtelierFxApi.set(a, "s:grow", 0));
                    need(AtelierFxApi.set(a, "k:size", 1.9f));
                    need(AtelierFxApi.set(a, "k:width", 0.3f));
                    need(AtelierFxApi.set(a, "k:y", 1.1f));
                    need(AtelierFxApi.key(a, "color", 0, 0, "#ffffc860", "", -1));
                    need(AtelierFxApi.layer(a, "add", "model", -1));
                    need(AtelierFxApi.choice(a, "model", "chest_epic"));
                    need(AtelierFxApi.set(a, "s:count", 2));
                    need(AtelierFxApi.choice(a, "array", "line"));
                    need(AtelierFxApi.set(a, "s:spacing", 3));
                    need(AtelierFxApi.set(a, "k:z", -2.5f));
                    need(AtelierFxApi.set(a, "k:x", -1.5f));
                    if (AtelierFxApi.choice(a, "form", "cube").isEmpty() || AtelierFxApi.choice(a, "model", "Bad Id")
                            .isEmpty() || AtelierFxApi.set(a, "s:nope", 1).isEmpty()
                            || AtelierFxApi.choice(a, "array", "grid").isEmpty()) {
                        throw new IllegalStateException("réglage de forme inconnu accepté");
                    }
                    need(AtelierFxApi.layer(a, "select", "", 8));
                    a.cameraDistance(7);
                    AtelierFxApi.fold("effect", true);
                    AtelierFxApi.fold("layer", true);
                    AtelierFxApi.fold("animated", true);
                    AtelierFxApi.play(a, false, 30f, true, 2);
                }))
                .waitTicks(6)
                .expect("formes et modèle écrits au format", () -> {
                    JsonObject torus = layer(8);
                    JsonObject model = layer(9);
                    return "torus".equals(torus.getAsJsonObject("shape").get("form").getAsString())
                            && torus.getAsJsonObject("shape").get("tile_u").getAsInt() == 4
                            && "runes".equals(torus.getAsJsonObject("image").get("sprite").getAsString())
                            && "chest_epic".equals(model.getAsJsonObject("shape").get("model").getAsString())
                            && "line".equals(model.getAsJsonObject("shape").get("array").getAsString())
                            && "cross".equals(layer(7).getAsJsonObject("shape").get("form").getAsString());
                }, () -> state().toString())
                .shot("fx2-atelier-formes")
                .act("plis rendus, brouillon oublié", () -> {
                    for (String key : new String[] {"effect", "layer", "animated"}) {
                        AtelierFxApi.fold(key, false);
                    }
                    on(a -> {
                        a.cameraDistance(5);
                        AtelierFxApi.dropDraft(a);
                    });
                }).always();
    }

    private static JsonObject state() {
        return AtelierFxApi.state(screen());
    }

    private static JsonObject layer(int i) {
        return state().getAsJsonObject("effect").getAsJsonArray("layers").get(i).getAsJsonObject();
    }

    private static void need(String problem) {
        if (problem != null && !problem.isEmpty()) {
            throw new IllegalStateException(problem);
        }
    }

    /** Un modèle de nom impossible : refusé par le serveur. */
    private static final String BAD_JSON = """
            {"schema_version": 1, "length": 20, "layers": [{"type": "model", "shape": {"model": "Not An Id"}}]}
            """;

    /** Les sept formes en rang : cube, cristal, anneau 3D, cylindre, cône, tornade, plan croisé. */
    private static final String FORMS_JSON = """
            {"schema_version": 1, "label": "Formes d'essai", "length": 60, "loop": true, "life": 600, "layers": [
              {"type": "light", "keys": {"size": [{"t": 0, "v": 3}], "opacity": [{"t": 0, "v": 0.25}],
                "color": [{"t": 0, "v": "#ff8060ff"}]}},
              {"type": "shape", "shape": {"spin_x": 2, "spin_z": 3},
                "keys": {"x": [{"t": 0, "v": -3.6}], "y": [{"t": 0, "v": 2.4}], "size": [{"t": 0, "v": 0.4}],
                  "color": [{"t": 0, "v": "#ffff9040"}]}},
              {"type": "shape", "shape": {"form": "crystal", "sides": 6},
                "keys": {"x": [{"t": 0, "v": -2.4}], "y": [{"t": 0, "v": 2.4}], "size": [{"t": 0, "v": 0.4}],
                  "height": [{"t": 0, "v": 1.6}], "rotation": [{"t": 0, "v": 0}, {"t": 60, "v": 120}],
                  "color": [{"t": 0, "v": "#ffc070ff"}]}},
              {"type": "shape", "shape": {"form": "torus", "sides": 24, "tilt_x": 70},
                "keys": {"x": [{"t": 0, "v": -1.1}], "y": [{"t": 0, "v": 2.4}], "size": [{"t": 0, "v": 0.5}],
                  "width": [{"t": 0, "v": 0.25}], "color": [{"t": 0, "v": "#ff60ffd0"}]}},
              {"type": "shape", "shape": {"form": "cylinder", "sides": 16, "tile_u": 2, "scroll_v": -1},
                "image": {"sprite": "streak"},
                "keys": {"x": [{"t": 0, "v": 0.2}], "y": [{"t": 0, "v": 2.4}], "size": [{"t": 0, "v": 0.4}],
                  "height": [{"t": 0, "v": 1.6}], "color": [{"t": 0, "v": "#ff70ff90"}]}},
              {"type": "shape", "shape": {"form": "cone", "sides": 12},
                "keys": {"x": [{"t": 0, "v": 1.4}], "y": [{"t": 0, "v": 2.4}], "size": [{"t": 0, "v": 0.45}],
                  "height": [{"t": 0, "v": 1.5}], "color": [{"t": 0, "v": "#ffff6050"}]}},
              {"type": "shape", "shape": {"form": "tornado", "sides": 14, "tile_u": 2, "scroll_u": 1.2},
                "image": {"sprite": "smoke"},
                "keys": {"x": [{"t": 0, "v": 2.6}], "y": [{"t": 0, "v": 2.4}], "size": [{"t": 0, "v": 0.55}],
                  "height": [{"t": 0, "v": 1.8}], "rotation": [{"t": 0, "v": 0}, {"t": 60, "v": 360}],
                  "color": [{"t": 0, "v": "#ffa0e0ff"}]}},
              {"type": "shape", "shape": {"form": "cross"}, "image": {"sprite": "flare"},
                "keys": {"x": [{"t": 0, "v": 3.8}], "y": [{"t": 0, "v": 2.4}], "size": [{"t": 0, "v": 0.6}],
                  "color": [{"t": 0, "v": "#ffffe0a0"}]}}
            ]}
            """;

    /**
     * Tornade texturée qui défile, ceinte d'un anneau 3D incliné aux runes qui tournent ; six cristaux qui jaillissent
     * en cercle ; piques en ligne vers l'avant ; cube uni qui tourne sur trois axes ; trois coffres en orbite ; un
     * modèle inconnu (rien).
     */
    private static final String WORLD_JSON = """
            {"schema_version": 1, "label": "Formes d'essai", "length": 60, "layers": [
              {"type": "shape", "name": "tornade", "start": 2,
                "shape": {"form": "tornado", "sides": 14, "tile_u": 2, "tile_v": 3, "scroll_u": 1, "scroll_v": -1.2,
                  "grow": 0.25},
                "image": {"sprite": "streak"},
                "keys": {"y": [{"t": 0, "v": 2.1}], "size": [{"t": 0, "v": 1.25}], "height": [{"t": 0, "v": 4.2}],
                  "rotation": [{"t": 0, "v": 0}, {"t": 58, "v": 540}], "color": [{"t": 0, "v": "#ff7fd8ff"}],
                  "opacity": [{"t": 0, "v": 1}, {"t": 48, "v": 1}, {"t": 58, "v": 0}]}},
              {"type": "shape", "name": "anneau", "start": 6,
                "shape": {"form": "torus", "sides": 24, "tile_u": 3, "scroll_u": 0.6, "tilt_x": 18, "spin_z": 1.5,
                  "grow": 0.2},
                "image": {"sprite": "runes"},
                "keys": {"y": [{"t": 0, "v": 2.3}], "size": [{"t": 0, "v": 2.0}], "width": [{"t": 0, "v": 0.34}],
                  "rotation": [{"t": 0, "v": 0}, {"t": 54, "v": -200}], "color": [{"t": 0, "v": "#ffffcf5a"}],
                  "opacity": [{"t": 0, "v": 1}, {"t": 44, "v": 1}, {"t": 54, "v": 0}]}},
              {"type": "shape", "name": "cristaux", "start": 4,
                "shape": {"form": "crystal", "sides": 6, "count": 6, "spacing": 3.1, "grow": 0.3, "stagger": 0.6,
                  "spin_y": 3},
                "keys": {"y": [{"t": 0, "v": 0.95}], "size": [{"t": 0, "v": 0.38}], "height": [{"t": 0, "v": 1.8}],
                  "rotation": [{"t": 0, "v": 0}, {"t": 56, "v": 60}], "color": [{"t": 0, "v": "#ffc66bff"}],
                  "opacity": [{"t": 0, "v": 1}, {"t": 46, "v": 1}, {"t": 56, "v": 0}]}},
              {"type": "shape", "name": "piques", "start": 10,
                "shape": {"form": "cone", "sides": 8, "count": 5, "array": "line", "spacing": 1.15, "grow": 0.12,
                  "stagger": 1},
                "keys": {"z": [{"t": 0, "v": 3.6}], "y": [{"t": 0, "v": 0.7}], "size": [{"t": 0, "v": 0.32}],
                  "height": [{"t": 0, "v": 1.4}], "color": [{"t": 0, "v": "#ffff7a3c"}],
                  "opacity": [{"t": 0, "v": 1}, {"t": 38, "v": 1}, {"t": 50, "v": 0}]}},
              {"type": "shape", "name": "cube", "shape": {"spin_x": 4, "spin_y": 3, "spin_z": 5, "grow": 0.15},
                "keys": {"y": [{"t": 0, "v": 5.3}], "size": [{"t": 0, "v": 0.42}], "color": [{"t": 0, "v": "#ffd8a040"}],
                  "opacity": [{"t": 0, "v": 1}, {"t": 50, "v": 1}, {"t": 60, "v": 0}]}},
              {"type": "model", "name": "coffres", "start": 8,
                "shape": {"model": "chest_legendary", "count": 3, "spacing": 4.6, "grow": 0.2, "spin_x": 0},
                "keys": {"y": [{"t": 0, "v": 0.55}], "size": [{"t": 0, "v": 0.85}],
                  "rotation": [{"t": 0, "v": 0}, {"t": 52, "v": 120}]}},
              {"type": "model", "name": "inconnu", "shape": {"model": "selftest_missing_relic", "count": 2}},
              {"type": "light", "keys": {"y": [{"t": 0, "v": 2}], "size": [{"t": 0, "v": 5}],
                "color": [{"t": 0, "v": "#ff60b0ff"}], "opacity": [{"t": 0, "v": 0.35}, {"t": 60, "v": 0}]}}
            ]}
            """;
}
