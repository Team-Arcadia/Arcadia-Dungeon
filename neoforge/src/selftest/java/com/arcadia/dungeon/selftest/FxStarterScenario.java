package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierFxApi;
import com.arcadia.dungeon.core.fx.FxSpin;
import com.arcadia.dungeon.core.fx.FxStarters;
import com.google.gson.JsonObject;

import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Lot FX2, confort : les huit modèles de départ sans cercle ouverts un à un dans l'Atelier (captures
 * {@code fx2-depart-<nom>}), le panneau Cercle plié tant que l'effet n'a pas de calque circulaire, « Faire tourner »
 * qui pose les clés et allonge un calque trop court, l'avertissement de durée figée, le menu « Ajouter un calque »
 * rangé par familles ; rien ne déborde en 1280 × 720 ni en 1920 × 1080.
 */
final class FxStarterScenario {

    static final String DRAFT = "selftest_fx2_start";
    /** Temps de l'aperçu figé pour chaque modèle (ticks), dans l'ordre de {@link FxStarters#NAMES}. */
    private static final float[] TIMES = {24, 12, 6, 26, 4, 11, 5, 34};

    private FxStarterScenario() {}

    static void atelier(Scenario s) {
        for (int i = 0; i < FxStarters.NAMES.size(); i++) {
            String name = FxStarters.NAMES.get(i);
            float t = TIMES[i];
            s.act("modèle de départ " + name, () -> on(a -> {
                        AtelierFxApi.open(a, DRAFT, "");
                        AtelierFxApi.dropDraft(a);
                        need(AtelierFxApi.open(a, DRAFT, name));
                        a.cameraDistance(name.equals("projectile") ? 7 : 6);
                        AtelierFxApi.play(a, true, 0f, true, 2);
                    }))
                    .waitTicks(Math.round(t) + 2)
                    .act("aperçu figé " + name, () -> on(a -> AtelierFxApi.play(a, false, t, true, 2)))
                    .waitTicks(3)
                    .expect("aucun calque de cercle (" + name + ")", () -> !state().toString()
                            .matches(".*\"type\":\"(ring|runes|polygon|glyphs|motif)\".*"), () -> state().toString())
                    .expect("panneau Cercle plié (" + name + ")", () -> screen().dock().current()
                            .isFolded("fx_circle"), () -> "non plié")
                    .shot("fx2-depart-" + name);
        }
        s.act("aperçu relancé : les fumées retombent", () -> on(a -> AtelierFxApi.play(a, true, 0f, false, 2)))
                .waitTicks(70)
                .act("faire tourner un calque trop court", () -> on(a -> {
                    AtelierFxApi.dropDraft(a);
                    need(AtelierFxApi.open(a, DRAFT, "ice"));
                    need(AtelierFxApi.set(a, "length", 8));
                    need(AtelierFxApi.layer(a, "select", "", 1));
                    if (AtelierFxApi.set(a, "spin", 1).isEmpty()) {
                        throw new IllegalStateException("rotation acceptée sur une onde");
                    }
                    need(AtelierFxApi.layer(a, "select", "", 2));
                    need(AtelierFxApi.set(a, "spin", -2));
                }))
                .expect("clés posées, durée allongée", () -> {
                    JsonObject e = state().getAsJsonObject("effect");
                    return e.get("length").getAsInt() == FxSpin.MIN_SPAN && e.getAsJsonArray("layers").get(2)
                            .getAsJsonObject().toString().contains("-720");
                }, () -> state().toString())
                .act("durée d'un tick : avertissement", () -> on(a -> {
                    need(AtelierFxApi.set(a, "length", 1));
                    AtelierFxApi.fold("effect", true);
                    AtelierFxApi.play(a, false, 0f, true, 2);
                }))
                .waitTicks(3)
                .check("rien ne déborde (1280 × 720)", AtelierScenario::overflow)
                .shot("fx2-atelier-fige")
                .act("modèle cercle : le panneau Cercle revient", () -> on(a -> {
                    AtelierFxApi.dropDraft(a);
                    need(AtelierFxApi.open(a, DRAFT, "circle"));
                }))
                .waitTicks(3)
                .expect("panneau Cercle déplié", () -> !screen().dock().current().isFolded("fx_circle"),
                        () -> "plié")
                .act("menu Ajouter : familles", () -> on(a -> {
                    a.probe(a.width / 2, a.height / 3);
                    a.runAction("fx.layer.add");
                }))
                .waitTicks(3)
                .shot("fx2-atelier-ajouter")
                .act("fenêtre 1920 × 1080, glace qui tourne", () -> {
                    AtelierScenario.window(1920, 1080);
                    on(a -> {
                        a.probe(-1, -1);
                        AtelierFxApi.fold("effect", false);
                        AtelierFxApi.dropDraft(a);
                        need(AtelierFxApi.open(a, DRAFT, "ice"));
                        need(AtelierFxApi.layer(a, "select", "", 3));
                        need(AtelierFxApi.set(a, "spin", 1));
                        AtelierFxApi.fold("layer", true);
                        AtelierFxApi.fold("look", true);
                        AtelierFxApi.play(a, false, 14f, true, 2);
                    });
                })
                .waitTicks(10)
                .check("rien ne déborde (1920 × 1080)", AtelierScenario::overflow)
                .shot("fx2-atelier-1080")
                .act("fenêtre 1280 × 720, brouillon oublié", () -> {
                    AtelierScenario.window(1280, 720);
                    on(a -> {
                        for (String key : new String[] {"effect", "layer", "look"}) {
                            AtelierFxApi.fold(key, false);
                        }
                        AtelierFxApi.dropDraft(a);
                    });
                }).always()
                .waitTicks(5);
    }

    private static JsonObject state() {
        return AtelierFxApi.state(screen());
    }

    private static void need(String problem) {
        if (problem != null && !problem.isEmpty()) {
            throw new IllegalStateException(problem);
        }
    }
}
