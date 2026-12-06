package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierActApi;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.google.gson.JsonObject;

import static com.arcadia.dungeon.selftest.AtelierScenario.on;
import static com.arcadia.dungeon.selftest.AtelierScenario.screen;

/**
 * Lot FX4, compositeur fini : les cinq attaques prêtes ouvertes une à une en grande vue, cadrées sur le lanceur et
 * ses coups, le lanceur (modèle ouvert) qui joue son geste, l'annonce étirée jusqu'au coup ; captures {@code fx4-*}
 * en 1280 × 720. Puis la disposition normale avec l'annonce au sol du coup choisi (sans débordement), et l'essai en
 * jeu depuis un mannequin de l'Atelier regardé, qui joue l'animation de l'action.
 */
final class FxReadyScenario {

    static final String NAME = "selftest_fx4";

    private FxReadyScenario() {}

    private static JsonObject state() {
        return AtelierActApi.state(screen());
    }

    private static void ok(String problem) {
        if (!problem.isEmpty()) {
            throw new IllegalStateException(problem);
        }
    }

    /** Ouvre l'attaque prête {@code template} (brouillon neuf), en grande vue cadrée, figée à {@code time}. */
    private static void ready(AtelierScreen a, String template, float time) {
        ok(AtelierActApi.open(a, NAME, ""));
        AtelierActApi.dropDraft(a);
        ok(AtelierActApi.open(a, NAME, template));
        AtelierActApi.view(a, true, true);
        AtelierActApi.play(a, false, time, true);
    }

    private static void shoot(Scenario s, String template, float time, String shot) {
        s.act("attaque prête « " + template + " » à " + time + " ticks", () -> on(a -> ready(a, template, time)))
                .waitTicks(6)
                .expect(template + " : valide, annonce d'accord", () -> state().get("problem").getAsString().isEmpty()
                        && state().getAsJsonArray("hit_announces").get(0).getAsJsonObject().get("state")
                        .getAsString().equals("synced") && state().get("large_view").getAsBoolean(),
                        () -> state().toString())
                .shot(shot);
    }

    static void atelier(Scenario s) {
        net.minecraft.world.Difficulty[] before = {null};
        s.act("fenêtre 1280 × 720", () -> AtelierScenario.window(1280, 720)).waitTicks(4);
        shoot(s, "ground_slam", 11, "fx4-frappe-annonce");
        shoot(s, "ground_slam", 19.5f, "fx4-frappe-impact");
        shoot(s, "cone_breath", 19, "fx4-souffle");
        shoot(s, "bolt_volley", 20, "fx4-salve");
        shoot(s, "line_thrust", 17.5f, "fx4-estoc");
        shoot(s, "bolt_rain", 27, "fx4-pluie");
        s.act("disposition normale, coup choisi : annonce au sol", () -> on(a -> {
                    ready(a, "cone_breath", 10);
                    AtelierActApi.view(a, false, true);
                    ok(AtelierActApi.edit(a, "select", "hits", 0, "", "", -1));
                }))
                .waitTicks(6)
                .check("rien ne déborde (1280 × 720)", AtelierScenario::overflow)
                .shot("fx4-composeur")
                .act("mannequin de l'Atelier posé devant le joueur (difficulté normale)", () -> {
                    before[0] = Scenarios.server(server -> {
                        net.minecraft.world.Difficulty was = server.getWorldData().getDifficulty();
                        server.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                        return was;
                    });
                    Scenarios.cmd("arcadia_dungeon model despawn");
                    Scenarios.cmd("arcadia_dungeon model spawn " + screen().doc().id);
                })
                .waitTicks(20)
                .act("essai en jeu de la frappe au sol, le joueur regarde le mannequin", () -> on(a -> {
                    ready(a, "ground_slam", 0);
                    AtelierActApi.view(a, false, true);
                    Scenarios.mc().player.setXRot(8);
                    ok(AtelierActApi.tryInGame(a));
                }))
                .until("action jouée par le serveur", 60, () -> com.arcadia.dungeon.skill.ActionRunner.live() > 0)
                .waitTicks(17)
                .shot("fx4-essai-mannequin")
                .until("Atelier revenu sur le volet Actions", 200, () -> screen() != null
                        && !AtelierActApi.trying() && state().get("actions_on").getAsBoolean())
                .act("retour : mannequin retiré, difficulté rendue, brouillon oublié, volet Effets", () -> {
                    Scenarios.cmd("arcadia_dungeon model despawn");
                    if (before[0] != null) {
                        net.minecraft.world.Difficulty back = before[0];
                        Scenarios.server(server -> {
                            server.setDifficulty(back, true);
                            return back;
                        });
                    }
                    if (screen() != null) {
                        on(a -> {
                            AtelierActApi.view(a, false, true);
                            AtelierActApi.dropDraft(a);
                            AtelierActApi.mode(a, false);
                        });
                    }
                }).always();
    }
}
