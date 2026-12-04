package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierFxApi;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Lot FX2, émetteur libre et images animées : un effet publié joué en jeu (gerbe d'étincelles étirées en cône,
 * fumée en mélange normal, éclats d'une planche animée tirés d'une sphère, image animée face caméra, rayons au sol),
 * puis l'Atelier : particules libres réglées par les noms {@code e:}/{@code i:}, calque image dont la planche est
 * importée, sections repliables. Captures {@code fx2-*}.
 */
final class FxFreeScenario {

    static final String WORLD = "selftest_fx2";
    static final String DRAFT = "selftest_fx2_atelier";
    private static int layerParticles, layerImage;

    private FxFreeScenario() {}

    /** Partie en jeu, appelée avec la scène de nuit de {@link FxScenario}. */
    static void world(Scenario s) {
        s.act("publication de l'effet libre " + WORLD, () -> {
                    FxLibrary.applyPublished(WORLD, null);
                    FxPublish.publish(WORLD, worldJson().getBytes(StandardCharsets.UTF_8));
                })
                .until("effet libre publié revenu du serveur", 200, () -> FxLibrary.published(WORLD))
                .check("réponse acceptée", () -> FxPublish.lastResult() != null && FxPublish.lastResult().ok() ? null
                        : "réponse : " + FxPublish.lastResult());
        FxScenario.play(s, WORLD, "fx2-monde", 14, 36);
        s.act("effet libre retiré", () -> FxPublish.reset(WORLD)).always();
    }

    /** Partie Atelier : à la suite du scénario du mode Effets (Atelier ouvert en 1280 × 720). */
    static void atelier(Scenario s) {
        s.act("effet neuf vide " + DRAFT + ", particules libres et calque image ajoutés", () -> on(a -> {
                    AtelierFxApi.open(a, DRAFT, "");
                    AtelierFxApi.dropDraft(a);
                    need(AtelierFxApi.open(a, DRAFT, "empty"));
                    need(AtelierFxApi.layer(a, "add", "particles", -1));
                    layerParticles = layers() - 1;
                    need(AtelierFxApi.layer(a, "add", "image", -1));
                    layerImage = layers() - 1;
                }))
                .waitTicks(3)
                .expect("particules neuves libres, calque image présent", () -> layer(layerParticles).has("emitter")
                        && "image".equals(layer(layerImage).get("type").getAsString()), () -> state().toString())
                .act("émetteur en cône, étincelles étirées, couleur de fin, rafale", () -> on(a -> {
                    need(AtelierFxApi.layer(a, "select", "", layerParticles));
                    need(AtelierFxApi.choice(a, "shape", "cone"));
                    need(AtelierFxApi.choice(a, "facing", "velocity"));
                    need(AtelierFxApi.choice(a, "sprite", "flare"));
                    need(AtelierFxApi.choice(a, "color_end", "#ffff3010"));
                    need(AtelierFxApi.set(a, "e:spread", 30));
                    need(AtelierFxApi.set(a, "e:burst", 24));
                    need(AtelierFxApi.set(a, "e:stretch", 4));
                    need(AtelierFxApi.set(a, "e:size_end", 0.4f));
                    need(AtelierFxApi.set(a, "p:rate", 8));
                    need(AtelierFxApi.set(a, "p:life", 24));
                    need(AtelierFxApi.set(a, "p:speed", 0.3f));
                    need(AtelierFxApi.set(a, "p:gravity", 0.012f));
                    need(AtelierFxApi.set(a, "k:width", 0.3f));
                    need(AtelierFxApi.set(a, "k:size", 0.2f));
                    need(AtelierFxApi.key(a, "color", 0, 0, "#ffffe070", "", -1));
                    String refused = AtelierFxApi.set(a, "e:wind", 1);
                    if (refused.isEmpty()) {
                        throw new IllegalStateException("réglage inconnu accepté");
                    }
                    AtelierFxApi.fold("effect", true);
                    AtelierFxApi.fold("layer", true);
                    AtelierFxApi.fold("look", true);
                    AtelierFxApi.play(a, true, 0f, true, 2);
                }))
                .waitTicks(14)
                .check("particules libres vivantes dans l'aperçu", () -> FxEngine.emitterParticles() > 20 ? null
                        : FxEngine.emitterParticles() + " particules")
                .expect("sections Effet et Calque repliées", () -> !AtelierFxApi.unfolded("effect")
                        && !AtelierFxApi.unfolded("layer") && AtelierFxApi.unfolded("emitter"), () -> "plis")
                .expect("émetteur écrit au format", () -> {
                    JsonObject e = layer(layerParticles).getAsJsonObject("emitter");
                    return "cone".equals(e.get("shape").getAsString()) && e.get("burst").getAsInt() == 24
                            && "velocity".equals(e.get("facing").getAsString());
                }, () -> layer(layerParticles).toString())
                .shot("fx2-atelier-emetteur")
                .act("planche 4 × 4 importée sur le calque image, 12 images par seconde", () -> on(a -> {
                    need(AtelierFxApi.layer(a, "select", "", layerImage));
                    need(AtelierFxApi.importImage(a, sheet(), 4, 4));
                    need(AtelierFxApi.set(a, "i:fps", 12));
                    need(AtelierFxApi.set(a, "k:size", 0.7f));
                    need(AtelierFxApi.set(a, "k:y", 1.7f));
                    need(AtelierFxApi.set(a, "k:x", -1.4f));
                    need(AtelierFxApi.key(a, "color", 0, 0, "#ff80e0ff", "", -1));
                    AtelierFxApi.fold("animated", true);
                    AtelierFxApi.play(a, true, 0f, true, 2);
                }))
                .waitTicks(10)
                .expect("image du calque : motif, planche 4 × 4 à 12 i/s", () -> {
                    JsonObject i = layer(layerImage).getAsJsonObject("image");
                    return i != null && i.get("motif").getAsInt() >= 0 && i.get("cols").getAsInt() == 4
                            && i.get("rows").getAsInt() == 4 && Math.abs(i.get("fps").getAsFloat() - 12) < 1e-3;
                }, () -> layer(layerImage).toString())
                .shot("fx2-atelier-image")
                .act("plis rendus, effet oublié", () -> on(a -> {
                    for (String key : new String[] {"effect", "layer", "look", "animated"}) {
                        AtelierFxApi.fold(key, false);
                    }
                    AtelierFxApi.dropDraft(a);
                    AtelierFxApi.open(a, FxAtelierScenario.EFFECT, "");
                })).always();
    }

    private static JsonObject state() {
        return AtelierFxApi.state(screen());
    }

    private static int layers() {
        return state().getAsJsonObject("effect").getAsJsonArray("layers").size();
    }

    private static JsonObject layer(int i) {
        return state().getAsJsonObject("effect").getAsJsonArray("layers").get(i).getAsJsonObject();
    }

    private static void need(String problem) {
        if (problem != null && !problem.isEmpty()) {
            throw new IllegalStateException(problem);
        }
    }

    /**
     * Planche 4 × 4 (128 px) : une étoile à quatre branches qui tourne d'un quart de tour et palpite sur ses seize
     * images, blanche avec un halo (la couleur vient du calque).
     */
    static byte[] sheet() {
        int side = 128;
        int cell = 32;
        try (NativeImage image = new NativeImage(side, side, true)) {
            for (int f = 0; f < 16; f++) {
                double turn = f * Math.PI / 2 / 16;
                double pulse = 0.72 + 0.22 * Math.sin(f * Math.PI * 2 / 16);
                for (int y = 0; y < cell; y++) {
                    for (int x = 0; x < cell; x++) {
                        double dx = x - cell / 2.0 + 0.5;
                        double dy = y - cell / 2.0 + 0.5;
                        double r = Math.hypot(dx, dy) / (cell / 2.0);
                        double a = Math.atan2(dy, dx) - turn;
                        double arms = Math.pow(Math.abs(Math.cos(2 * a)), 24);
                        double fall = Math.max(0, 1 - r / pulse);
                        double v = fall * fall * (0.2 + 0.8 * arms) + Math.max(0, 0.6 - r * 2.2);
                        int alpha = (int) Math.round(Math.min(1, v) * 255);
                        // ABGR de NativeImage : blanc, alpha calculé.
                        image.setPixelRGBA(f % 4 * cell + x, f / 4 * cell + y, alpha << 24 | 0xFFFFFF);
                    }
                }
            }
            return image.asByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Effet joué en jeu : gerbe, fumée, éclats animés, image animée face caméra, rayons au sol. */
    private static String worldJson() {
        String png = Base64.getEncoder().encodeToString(sheet());
        return """
                {"schema_version": 1, "label": "Gerbe d'essai", "length": 60, "motifs": ["%s"], "layers": [
                  {"type": "particles", "rate": 6, "life": 30, "speed": 0.42, "gravity": 0.02,
                    "emitter": {"shape": "cone", "spread": 24, "speed_var": 0.3, "drag": 0.02, "size_end": 0.4,
                      "fade_out": 0.4, "color_end": "#ffff3010", "facing": "velocity", "stretch": 3},
                    "image": {"sprite": "flare"},
                    "keys": {"size": [{"t": 0, "v": 0.25}], "width": [{"t": 0, "v": 0.32}],
                      "color": [{"t": 0, "v": "#ffffe070"}]}},
                  {"type": "particles", "rate": 2, "life": 40, "speed": 0.04, "gravity": -0.008,
                    "emitter": {"shape": "disc", "spread": 40, "spin": 4, "spin_var": 1, "size_end": 2.5,
                      "fade_in": 0.2, "fade_out": 0.6, "burst": 10},
                    "image": {"sprite": "smoke", "blend": "normal"},
                    "keys": {"size": [{"t": 0, "v": 1.4}], "width": [{"t": 0, "v": 1.3}],
                      "color": [{"t": 0, "v": "#b0a0a8c0"}]}},
                  {"type": "particles", "rate": 3, "life": 30, "speed": 0.05,
                    "emitter": {"shape": "sphere", "spread": 180, "outward": 1, "spin": 6, "spin_var": 0.5},
                    "image": {"motif": 0, "cols": 4, "rows": 4, "fps": 16, "random": true},
                    "keys": {"size": [{"t": 0, "v": 2}], "y": [{"t": 0, "v": 1.8}], "width": [{"t": 0, "v": 0.7}],
                      "color": [{"t": 0, "v": "#ff80e0ff"}]}},
                  {"type": "image", "plane": "camera", "image": {"motif": 0, "cols": 4, "rows": 4, "fps": 10},
                    "keys": {"size": [{"t": 0, "v": 1.3}], "y": [{"t": 0, "v": 3.6}], "x": [{"t": 0, "v": -2.6}],
                      "color": [{"t": 0, "v": "#ff80e0ff"}]}},
                  {"type": "image", "plane": "ground", "image": {"sprite": "rays"},
                    "keys": {"size": [{"t": 0, "v": 3.2}], "rotation": [{"t": 0, "v": 0}, {"t": 60, "v": 90}],
                      "color": [{"t": 0, "v": "#ffffb347"}],
                      "opacity": [{"t": 0, "v": 0}, {"t": 6, "v": 1}, {"t": 40, "v": 0.8}, {"t": 60, "v": 0}]}}
                ]}
                """.formatted(png);
    }
}
