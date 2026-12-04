package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierAnimFx;
import com.arcadia.dungeon.client.atelier.AtelierFxApi;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Screenshot;

import java.nio.charset.StandardCharsets;

import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Lot FX2, trajectoires et traînées : un effet publié joué en jeu (comète qui file en arc devant le joueur avec sa
 * traînée, rubans en orbite et en hélice) ; dans l'Atelier, un calque traînée et une image sur une trajectoire réglés
 * par les noms {@code t:}/{@code r:} et les choix {@code path}, {@code path_points} ; dans le mode Animer, un bras
 * qui balaie laisse une traînée d'os. Captures {@code fx2-trajectoire-*}, {@code fx2-atelier-trajectoire},
 * {@code fx2-animer-trainee}.
 */
final class FxTrailScenario {

    static final String WORLD = "selftest_fx2_trail";
    static final String DRAFT = "selftest_fx2_path";
    static final String SWORD = "selftest_fx2_sword";
    static final String STATE = "selftest_fx2_swing";
    private static int[] hidden;
    private static String bone = "";

    private FxTrailScenario() {}

    /** Partie en jeu, appelée avec la scène de nuit de {@link FxScenario}. */
    static void world(Scenario s) {
        s.act("publication de l'effet à trajectoires " + WORLD, () -> {
                    FxLibrary.applyPublished(WORLD, null);
                    FxPublish.publish(WORLD, WORLD_JSON.getBytes(StandardCharsets.UTF_8));
                })
                .until("effet à trajectoires publié revenu du serveur", 200, () -> FxLibrary.published(WORLD))
                .check("réponse acceptée", () -> FxPublish.lastResult() != null && FxPublish.lastResult().ok() ? null
                        : "réponse : " + FxPublish.lastResult());
        FxScenario.play(s, WORLD, "fx2-trajectoire", 16, 30);
        s.act("effet à trajectoires retiré", () -> FxPublish.reset(WORLD)).always();
    }

    /** Partie Atelier (mode Effets ouvert), puis le mode Animer avec la traînée d'os. */
    static void atelier(Scenario s) {
        s.act("effet neuf " + DRAFT + " : traînée en orbite et comète sur un arc", () -> on(a -> {
                    AtelierFxApi.open(a, DRAFT, "");
                    AtelierFxApi.dropDraft(a);
                    need(AtelierFxApi.open(a, DRAFT, "empty"));
                    // Le modèle « vide » garde un anneau (dernier calque, jamais retiré) : il est éteint.
                    need(AtelierFxApi.layer(a, "select", "", 0));
                    need(AtelierFxApi.set(a, "k:opacity", 0));
                    need(AtelierFxApi.layer(a, "add", "image", -1));
                    need(AtelierFxApi.choice(a, "sprite", "flare"));
                    need(AtelierFxApi.choice(a, "path", "arc"));
                    need(AtelierFxApi.choice(a, "path_points", "0,0.8,0; 1.3,2.3,1.5; 0,0.8,3"));
                    need(AtelierFxApi.set(a, "k:size", 0.8f));
                    need(AtelierFxApi.set(a, "k:y", 0));
                    need(AtelierFxApi.key(a, "color", 0, 0, "#ffffd27a", "", -1));
                    need(AtelierFxApi.layer(a, "add", "trail", -1));
                    need(AtelierFxApi.choice(a, "path", "arc"));
                    need(AtelierFxApi.choice(a, "path_points", "0,0.8,0; 1.3,2.3,1.5; 0,0.8,3"));
                    need(AtelierFxApi.set(a, "r:length", 16));
                    need(AtelierFxApi.set(a, "k:width", 0.4f));
                    need(AtelierFxApi.choice(a, "trail_color_end", "#00ff3010"));
                    need(AtelierFxApi.key(a, "color", 0, 0, "#ffffe090", "", -1));
                    need(AtelierFxApi.layer(a, "add", "trail", -1));
                    need(AtelierFxApi.set(a, "t:loops", 2));
                    need(AtelierFxApi.set(a, "t:point", 2));
                    need(AtelierFxApi.set(a, "t:y", 2.2f));
                    need(AtelierFxApi.key(a, "color", 0, 0, "#ff60d0ff", "", -1));
                    if (AtelierFxApi.set(a, "t:w", 1).isEmpty() || AtelierFxApi.choice(a, "path", "zigzag").isEmpty()) {
                        throw new IllegalStateException("réglage de trajectoire inconnu accepté");
                    }
                    AtelierFxApi.fold("effect", true);
                    AtelierFxApi.fold("look", true);
                    AtelierFxApi.fold("animated", true);
                    AtelierFxApi.play(a, true, 14f, true, 2);
                }))
                .waitTicks(6)
                .expect("trajectoires et traînées écrites au format", () -> {
                    JsonObject comet = layer(1);
                    JsonObject orbit = layer(3);
                    return comet.has("path") && comet.getAsJsonObject("path").getAsJsonArray("points").size() == 3
                            && "trail".equals(layer(2).get("type").getAsString())
                            && layer(2).getAsJsonObject("trail").get("length").getAsInt() == 16
                            && orbit.getAsJsonObject("path").get("closed").getAsBoolean()
                            && Math.abs(orbit.getAsJsonObject("path").get("loops").getAsFloat() - 2) < 1e-3
                            && Math.abs(orbit.getAsJsonObject("path").getAsJsonArray("points").get(2)
                            .getAsJsonObject().get("y").getAsFloat() - 2.2f) < 1e-3;
                }, () -> state().toString())
                .shot("fx2-atelier-trajectoire")
                .act("comète choisie, lecture", () -> on(a -> {
                    need(AtelierFxApi.layer(a, "select", "", 1));
                    AtelierFxApi.play(a, true, 14f, true, 2);
                }))
                .waitTicks(8)
                .shot("fx2-atelier-comete")
                .act("plis rendus", () -> {
                    for (String key : new String[] {"effect", "look", "animated"}) {
                        AtelierFxApi.fold(key, false);
                    }
                });
        anim(s);
    }

    /** Mode Animer : un bras qui balaie, un effet {@code fx:<épée>} dont la traînée suit l'os du bras. */
    private static void anim(Scenario s) {
        s.act("effet " + SWORD + " : traînée d'os", () -> on(a -> {
                    bone = AtelierFxApi.armBone(a);
                    AtelierFxApi.open(a, SWORD, "");
                    AtelierFxApi.dropDraft(a);
                    need(AtelierFxApi.open(a, SWORD, "empty"));
                    // Le modèle « vide » garde un anneau (dernier calque, jamais retiré) : il est éteint.
                    need(AtelierFxApi.layer(a, "select", "", 0));
                    need(AtelierFxApi.set(a, "k:opacity", 0));
                    need(AtelierFxApi.layer(a, "add", "trail", -1));
                    need(AtelierFxApi.choice(a, "path", "none"));
                    need(AtelierFxApi.choice(a, "bone", bone));
                    need(AtelierFxApi.set(a, "r:length", 12));
                    need(AtelierFxApi.set(a, "r:width_end", 0.3f));
                    need(AtelierFxApi.set(a, "k:width", 0.7f));
                    need(AtelierFxApi.choice(a, "trail_color_end", "#00a040ff"));
                    need(AtelierFxApi.key(a, "color", 0, 0, "#fffff0c0", "", -1));
                }))
                .waitTicks(2)
                .expect("traînée d'os écrite", () -> "bone".equals(layer(1).getAsJsonObject("trail").get("source")
                        .getAsString()), () -> state().toString())
                .act("mode Animer : balayage du bras " + "et événement fx:" + SWORD, () -> on(a -> {
                    a.tab(2);
                    String refused = a.anim().newState(STATE);
                    if (!refused.isEmpty() && !a.anim().states().contains(STATE)) {
                        throw new IllegalStateException("état refusé : " + refused);
                    }
                    a.anim().state(STATE);
                    a.anim().play(false);
                    a.anim().clip().events.clear();
                    // Le bras (parent de l'os suivi) balaie : l'os suivi décrit un arc.
                    String arm = AtelierFxApi.parentBone(a, bone);
                    if (arm.equals("weapon")) {
                        arm = AtelierFxApi.parentBone(a, arm);
                    }
                    // Coup de taille : bras tendu devant, balayé de gauche à droite puis ramené.
                    float[] sweep = {-75, 75, -75};
                    for (int i = 0; i < sweep.length; i++) {
                        a.anim().playhead(i * 10);
                        a.anim().key(arm, 0, -95);
                        a.anim().key(arm, 1, sweep[i]);
                    }
                    a.anim().changed();
                    a.anim().playhead(0);
                    if (!a.anim().addEvent("fx", "fx:" + SWORD + "@feet")) {
                        throw new IllegalStateException("événement refusé");
                    }
                    AtelierAnimFx.show(false);
                    a.anim().playhead(9);
                }))
                .waitTicks(20)
                .check("vue sans les événements relevée", () -> {
                    hidden = pixels();
                    return null;
                })
                .act("événements montrés", () -> AtelierAnimFx.show(true))
                .waitTicks(3)
                .check("traînée d'os dessinée dans la vue", () -> {
                    int[] shown = pixels();
                    int changed = 0;
                    for (int i = 0; i < shown.length && i < hidden.length; i++) {
                        int p = shown[i], q = hidden[i];
                        int d = Math.abs((p & 0xFF) - (q & 0xFF)) + Math.abs((p >> 8 & 0xFF) - (q >> 8 & 0xFF))
                                + Math.abs((p >> 16 & 0xFF) - (q >> 16 & 0xFF));
                        if (d > 60) {
                            changed++;
                        }
                    }
                    return AtelierAnimFx.drawnEffects() == 1 && changed > 1500 ? null
                            : "os " + bone + ", effets dessinés " + AtelierAnimFx.drawnEffects() + ", pixels changés "
                            + changed;
                })
                .shot("fx2-animer-trainee");
        s.act("retour : clip vidé, brouillons oubliés", () -> {
            AtelierAnimFx.show(true);
            on(a -> {
                a.anim().clip().events.clear();
                a.tab(3);
                AtelierFxApi.open(a, SWORD, "");
                AtelierFxApi.dropDraft(a);
                AtelierFxApi.open(a, DRAFT, "");
                AtelierFxApi.dropDraft(a);
                AtelierFxApi.open(a, FxAtelierScenario.EFFECT, "");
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

    private static int[] pixels() {
        try (NativeImage img = Screenshot.takeScreenshot(Scenarios.mc().getMainRenderTarget())) {
            int w = img.getWidth(), h = img.getHeight();
            int[] out = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    out[y * w + x] = img.getPixelRGBA(x, y);
                }
            }
            return out;
        }
    }

    /** Comète en arc devant le joueur (image orientée et sa traînée), ruban en orbite, ruban en hélice. */
    private static final String WORLD_JSON = """
            {"schema_version": 1, "label": "Comète d'essai", "length": 50, "layers": [
              {"type": "trail", "start": 2, "end": 50,
                "path": {"points": [{"y": 1}, {"x": -1.5, "y": 4, "z": 3}, {"y": 1.2, "z": 7}], "smooth": true,
                  "target": true},
                "trail": {"length": 18, "width_end": 0.05, "color_end": "#00ff4010"},
                "keys": {"width": [{"t": 0, "v": 0.95}], "color": [{"t": 0, "v": "#ffffe8a0"}]}},
              {"type": "image", "plane": "camera", "start": 2, "end": 50, "image": {"sprite": "flare"},
                "path": {"points": [{"y": 1}, {"x": -1.5, "y": 4, "z": 3}, {"y": 1.2, "z": 7}], "smooth": true,
                  "orient": true, "target": true},
                "keys": {"size": [{"t": 0, "v": 1.1}], "color": [{"t": 0, "v": "#fffff0c0"}]}},
              {"type": "trail",
                "path": {"points": [{"x": 2.6, "y": 0.6}, {"z": 2.6, "y": 1}, {"x": -2.6, "y": 1.4}, {"z": -2.6, "y": 1}],
                  "smooth": true, "closed": true, "loops": 2},
                "trail": {"length": 16, "width_end": 0.2, "color_end": "#004060ff"},
                "keys": {"width": [{"t": 0, "v": 0.6}], "color": [{"t": 0, "v": "#ff60e0ff"}]}},
              {"type": "trail",
                "path": {"points": [{"x": 1, "y": 0.2}, {"z": 1, "y": 0.8}, {"x": -1, "y": 1.4}, {"z": -1, "y": 2},
                  {"x": 1, "y": 2.6}, {"z": 1, "y": 3.2}, {"x": -1, "y": 3.8}], "smooth": true},
                "trail": {"length": 14, "width_end": 0.1, "color_end": "#00ff40c0"},
                "keys": {"width": [{"t": 0, "v": 0.5}], "color": [{"t": 0, "v": "#ffff80e0"}]}}
            ]}
            """;
}
