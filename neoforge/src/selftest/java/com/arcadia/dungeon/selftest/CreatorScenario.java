package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.creator.CreatorClient;
import com.arcadia.dungeon.client.creator.CreatorScreen;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.creator.CreatorAction;
import com.arcadia.dungeon.creator.CreatorPlan;
import net.minecraft.world.Difficulty;
import net.minecraft.world.phys.Vec3;

/**
 * Créateur en captures : écran ouvert par la commande, plan du kit sanctum pour une seed puis pour une autre (redessiné
 * aussitôt), assemblage manuel (porte choisie, pièces candidates), partie test lancée en un clic, puis retour à la
 * position d'édition. Filtre : {@code -Pselftest=creator}.
 */
final class CreatorScenario {

    private static final String KIT = "arcadia_dungeon:sanctum";
    private static Vec3 editing;

    private CreatorScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("creator");
        s.act("difficulté normale, commande /arcadia_dungeon creator", () -> {
                    Scenarios.server(server -> {
                        server.setDifficulty(Difficulty.NORMAL, true);
                        return null;
                    });
                    Scenarios.mc().setScreen(null);
                    Scenarios.cmd("arcadia_dungeon creator");
                })
                .until("écran du Créateur ouvert", 100, () -> Scenarios.mc().screen instanceof CreatorScreen
                        && CreatorClient.plan() != null)
                .act("kit sanctum, seed 42", () -> {
                    CreatorClient.kit = KIT;
                    CreatorClient.mode = CreatorSpec.Mode.SEED;
                    screen().seed("42");
                    CreatorClient.changed();
                })
                .until("plan de la seed 42", 100, () -> plan(42))
                .expect("plan complet", () -> CreatorClient.plan().valid() && CreatorClient.plan().rooms().size() > 10,
                        () -> "plan : " + CreatorClient.plan().rooms().size() + " " + CreatorClient.plan().message())
                .waitTicks(10)
                .shot("creator-plan")
                .act("autre seed", () -> screen().seed("20261201"))
                .until("plan redessiné", 40, () -> plan(20261201))
                .waitTicks(8)
                .shot("creator-plan-seed")
                .act("assemblage manuel", () -> {
                    CreatorClient.mode = CreatorSpec.Mode.MANUAL;
                    CreatorClient.STEPS.clear();
                    CreatorClient.door = -1;
                    CreatorClient.changed();
                })
                .until("portes ouvertes", 60, () -> CreatorClient.plan().spec().mode() == CreatorSpec.Mode.MANUAL
                        && !CreatorClient.plan().doors().isEmpty())
                .act("première porte choisie", () -> screen().pickDoor(0))
                .until("candidats reçus", 60, () -> CreatorClient.plan().door() == 0
                        && !CreatorClient.plan().choices().isEmpty())
                .act("premier candidat posé", () -> screen().pickChoice(0))
                .until("pièce posée", 60, () -> CreatorClient.plan().rooms().size() == 2)
                .act("porte suivante", () -> screen().pickDoor(0))
                .until("candidats", 60, () -> CreatorClient.plan().door() == 0)
                .waitTicks(10)
                .shot("creator-manuel")
                .act("retour au mode seed 42", () -> {
                    CreatorClient.mode = CreatorSpec.Mode.SEED;
                    CreatorClient.STEPS.clear();
                    screen().seed("42");
                    CreatorClient.changed();
                })
                .until("plan de la seed 42", 60, () -> plan(42))
                // posé au sol avant de noter la position (un scénario précédent peut laisser le joueur en vol)
                .act("vol arrêté", () -> Scenarios.server(server -> {
                    net.minecraft.server.level.ServerPlayer p = server.getPlayerList().getPlayers().getFirst();
                    p.getAbilities().flying = false;
                    p.onUpdateAbilities();
                    return null;
                }))
                .until("au sol", 200, () -> Scenarios.mc().player.onGround())
                .act("partie test", () -> {
                    editing = Scenarios.mc().player.position();
                    CreatorClient.send(CreatorAction.TEST);
                })
                .until("dans l'instance", 900, () -> Scenarios.server(server -> ArcadiaDungeon.runs()
                        .isInside(server.getPlayerList().getPlayers().getFirst())))
                .waitTicks(60)
                .shot("creator-partie-test")
                .act("retour à l'éditeur (commande)", () -> Scenarios.cmd("arcadia_dungeon creator back"))
                .until("revenu", 200, () -> Scenarios.server(server -> !ArcadiaDungeon.runs()
                        .isInside(server.getPlayerList().getPlayers().getFirst())))
                .waitTicks(30)
                .expect("position d'édition", () -> Scenarios.mc().player.position().distanceTo(editing) < 0.5,
                        () -> "position " + Scenarios.mc().player.position() + " au lieu de " + editing)
                .shot("creator-retour")
                .act("difficulté paisible", () -> Scenarios.server(server -> {
                    server.setDifficulty(Difficulty.PEACEFUL, true);
                    return null;
                })).always();
        return s;
    }

    private static boolean plan(long seed) {
        CreatorPlan plan = CreatorClient.plan();
        return plan != null && plan.seed() == seed && plan.spec().kit().equals(KIT)
                && plan.spec().mode() == CreatorSpec.Mode.SEED && !plan.rooms().isEmpty();
    }

    private static CreatorScreen screen() {
        if (!(Scenarios.mc().screen instanceof CreatorScreen screen)) {
            CreatorScreen screen = new CreatorScreen();
            Scenarios.mc().setScreen(screen);
            return screen;
        }
        return screen;
    }
}
