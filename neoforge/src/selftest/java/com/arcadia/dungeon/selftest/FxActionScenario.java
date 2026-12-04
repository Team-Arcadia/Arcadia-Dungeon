package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierActApi;
import com.arcadia.dungeon.client.atelier.AtelierFxProbe;
import com.arcadia.dungeon.client.fx.FxActions;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.client.fx.FxPublish;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.google.gson.JsonObject;

import static com.arcadia.dungeon.selftest.AtelierScenario.click;
import static com.arcadia.dungeon.selftest.AtelierScenario.drag;
import static com.arcadia.dungeon.selftest.AtelierScenario.need;
import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;
import static com.arcadia.dungeon.selftest.AtelierScenario.tr;

/**
 * Lot FX3, compositeur d'actions (T5) : volet Actions du mode Effets ouvert depuis le modèle « frappe en cercle »,
 * gestes à la souris (ajouter un coup par le « + » de la piste Dégâts, choisir un coup, changer sa forme, tirer les
 * poignées de portée et d'ouverture dans la vue 3D), cible d'aperçu touchée, captures en 1280 × 720 et 1920 × 1080
 * sans débordement, publication sous {@code action.<nom>} revenue du serveur, puis essai en jeu : le brouillon part
 * au serveur, qui le joue depuis le joueur, et l'Atelier revient seul.
 */
final class FxActionScenario {

    static final String NAME = "selftest_t5";
    private static int undoBefore;
    private static float distBefore = -1;

    private FxActionScenario() {}

    private static JsonObject state() {
        return AtelierActApi.state(screen());
    }

    private static JsonObject hit(int i) {
        return state().getAsJsonObject("action").getAsJsonArray("hits").get(i).getAsJsonObject();
    }

    private static void ok(String problem) {
        if (!problem.isEmpty()) {
            throw new IllegalStateException(problem);
        }
    }

    static void atelier(Scenario s) {
        s.act("compositeur : action « frappe en cercle »", () -> {
                    AtelierScenario.window(1280, 720);
                    on(a -> {
                        ok(AtelierActApi.open(a, NAME, ""));
                        AtelierActApi.dropDraft(a);
                        ok(AtelierActApi.open(a, NAME, "slam"));
                        // Distance rendue au nettoyage : elle est gardée par modèle dans les préférences.
                        distBefore = a.cameraDistance(-1);
                        a.cameraDistance(11);
                        FxPreview.target(true, 0, 3.5);
                        AtelierActApi.play(a, false, 16f, true);
                    });
                })
                .waitTicks(4)
                .expect("volet Actions, action valide", () -> state().get("actions_on").getAsBoolean()
                        && state().get("problem").getAsString().isEmpty() && hit(0).get("form").getAsString()
                        .equals("circle"), () -> state().toString())
                .act("« + » de la piste Dégâts cliqué", () -> on(a -> click(a, need(a.hotAt("actadd:hits"),
                        "bouton + des dégâts"))))
                .waitTicks(2)
                .expect("deux coups", () -> state().getAsJsonObject("action").getAsJsonArray("hits").size() == 2,
                        () -> state().toString())
                .act("premier coup choisi dans la liste des entrées", () -> on(a -> click(a,
                        need(a.hotAt("actrow:hits:0"), "rangée du premier coup"))))
                .waitTicks(2)
                .act("forme Cône cliquée", () -> on(a -> click(a, need(a.hotAt("fxseg:" + tr("act.field.form")
                        + ":1"), "segment Cône"))))
                .waitTicks(3)
                .expect("premier coup en cône", () -> state().get("index").getAsInt() == 0
                        && hit(0).get("form").getAsString().equals("cone"), () -> state().toString())
                .act("poignée de portée tirée à 5 blocs", () -> on(a -> {
                    undoBefore = state().get("undo_steps").getAsInt();
                    int[] from = need(AtelierActApi.handle(a, "range"), "poignée de portée");
                    int[] to = need(AtelierFxProbe.ground(a, 0, 5), "sol visé");
                    drag(a, from[0], from[1], to[0], to[1]);
                }))
                .waitTicks(3)
                .expect("portée près de 5, un seul pas d'annulation", () -> Math.abs(hit(0).get("range")
                        .getAsFloat() - 5) <= 0.5f && state().get("undo_steps").getAsInt() == undoBefore + 1,
                        () -> state().toString())
                .act("poignée d'ouverture tirée vers (3, 3)", () -> on(a -> {
                    int[] from = need(AtelierActApi.handle(a, "angle"), "poignée d'ouverture");
                    int[] to = need(AtelierFxProbe.ground(a, 3, 3), "sol visé");
                    drag(a, from[0], from[1], to[0], to[1]);
                }))
                .waitTicks(3)
                .expect("ouverture près de 90°", () -> Math.abs(hit(0).get("angle").getAsFloat() - 90) <= 12,
                        () -> state().toString())
                .expect("cible d'aperçu touchée par le cône", () -> state().getAsJsonObject("target")
                        .get("touched_by_selected_hit").getAsBoolean(), () -> state().toString())
                .act("second coup en projectile, effet lié, liaison préparée (non publiée)", () -> on(a -> {
                    ok(AtelierActApi.edit(a, "set", "hits", 1, "form", "projectile", -1));
                    ok(AtelierActApi.edit(a, "set", "hits", 1, "t", "20", -1));
                    ok(AtelierActApi.edit(a, "select", "hits", 0, "", "", -1));
                    AtelierActApi.play(a, false, 21f, true);
                }))
                .waitTicks(4)
                .check("rien ne déborde (1280 × 720)", AtelierScenario::overflow)
                .shot("fx3-composeur")
                .act("liaisons montrées, fenêtre 1920 × 1080", () -> {
                    AtelierScenario.window(1920, 1080);
                    on(a -> {
                        ok(AtelierActApi.edit(a, "bind", "", -1, "replace", "skill:bolt", -1));
                        AtelierActApi.play(a, false, 16f, true);
                    });
                })
                .waitTicks(10)
                .check("rien ne déborde (1920 × 1080)", AtelierScenario::overflow)
                .shot("fx3-composeur-1080")
                .act("liaison retirée, publication", () -> {
                    AtelierScenario.window(1280, 720);
                    on(a -> {
                        ok(AtelierActApi.edit(a, "unbind", "", 0, "", "", -1));
                        ok(AtelierActApi.publish(a));
                    });
                })
                .until("action publiée revenue du serveur", 200, () -> FxActions.get(NAME) != null)
                .check("réponse acceptée", () -> FxPublish.lastResult() != null && FxPublish.lastResult().ok() ? null
                        : "réponse : " + FxPublish.lastResult())
                .expect("brouillon publié", () -> !state().get("drafted").getAsBoolean(), () -> state().toString())
                .act("essai en jeu", () -> on(a -> {
                    AtelierActApi.play(a, false, 0f, true);
                    ok(AtelierActApi.tryInGame(a));
                }))
                .until("action jouée par le serveur", 60, () -> com.arcadia.dungeon.skill.ActionRunner.live() > 0)
                .waitTicks(14)
                .shot("fx3-essai-monde")
                .until("Atelier revenu sur le volet Actions", 200, () -> screen() != null
                        && !AtelierActApi.trying() && state().get("actions_on").getAsBoolean())
                .act("retour : action retirée, brouillon oublié, volet Effets", () -> {
                    FxPublish.reset(FxEffectLimits.action(NAME));
                    FxPreview.target(false, 0, 0);
                    AtelierScenario.window(1280, 720);
                    if (screen() != null) {
                        on(a -> {
                            AtelierActApi.dropDraft(a);
                            AtelierActApi.mode(a, false);
                            if (distBefore > 0) {
                                a.cameraDistance(distBefore);
                            }
                        });
                    }
                }).always()
                .until("action retirée du client", 200, () -> FxActions.get(NAME) == null);
    }
}
