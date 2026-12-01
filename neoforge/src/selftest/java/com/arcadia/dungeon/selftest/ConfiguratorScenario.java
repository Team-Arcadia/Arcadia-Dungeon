package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.hub.AdminPage;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.core.admin.ContentOverrides.Kind;
import com.arcadia.dungeon.integration.arcadiabuild.DungeonEditorMode;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ContentState;
import fr.arcadia.build.api.EditorModes;
import net.minecraft.world.level.Level;

import java.util.function.Consumer;

/**
 * Configurateur en captures : section Ennemis (soldat choisi, aperçu qui tourne, attaques), réglage enregistré puis
 * ennemi d'essai posé et retiré ; section Donjons (sanctum), difficulté enregistrée, valeur hors bornes refusée avec
 * sa raison. Réglages rendus à l'origine à la fin. Filtre : {@code -Pselftest=configurator}.
 */
final class ConfiguratorScenario {

    private static final String SOLDIER = "arcadia_dungeon:sanctum_soldier";
    private static final String SANCTUM = "arcadia_dungeon:sanctum";

    private ConfiguratorScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("configurator");
        // état laissé par un scénario précédent (mode Éditeur de donjon, atelier, écran ouvert) : quitté d'abord, l'ennemi
        // d'essai se pose devant le joueur, dans le monde de départ
        s.act("mode Éditeur de donjon quitté s'il est actif", () -> {
                    Scenarios.mc().setScreen(null);
                    if (Scenarios.inMode() || Scenarios.sessionOpen()) {
                        EditorModes.get(DungeonEditorMode.ID).orElseThrow().onMenuExit();
                        DungeonEditorMode.resolve(DungeonEditorMode.Choice.DISCARD);
                    }
                })
                .until("mode quitté, joueur dans le monde de départ", 400, () -> !Scenarios.inMode()
                        && !Scenarios.sessionOpen() && Scenarios.mc().level != null
                        && Scenarios.mc().level.dimension() == Level.OVERWORLD)
                .waitTicks(20)
                .act("commande /arcadia_dungeon admin", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().player.connection.sendCommand("arcadia_dungeon admin");
                })
                .until("onglet Administration ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.ADMIN && ClientState.INSTANCE.admin() != null)
                .act("section Ennemis", () -> page(p -> p.section(AdminPage.ENEMIES)))
                .until("ennemis reçus", 100, () -> ClientState.INSTANCE.content() != null
                        && ClientState.INSTANCE.content().enemies().size() >= 5)
                .act("soldat choisi", () -> page(p -> p.enemiesView().select(SOLDIER)))
                .waitTicks(20)
                .shot("config-ennemis")
                .act("vie et enchaînement réglés", () -> page(p -> {
                    p.enemiesView().draft().set("health", "40");
                    p.enemiesView().draft().set("xp", "5");
                    p.enemiesView().draft().set("attacks.2.enabled", "false");
                    p.enemiesView().refresh();
                }))
                .waitTicks(6)
                .act("enregistré", () -> page(p -> p.enemiesView().save()))
                .until("réglage appliqué par le serveur", 100, () -> {
                    ContentState state = ClientState.INSTANCE.content();
                    return state.answer() == AdminState.SAVED && state.enemies().stream()
                            .anyMatch(e -> e.id().equals(SOLDIER) && e.source() == ContentState.OVERRIDDEN);
                })
                .check("réglage côté serveur", () -> Scenarios.server(srv -> ArcadiaDungeon.enemies().get(SOLDIER)
                        .map(d -> d.health() == 40 && !d.attacks().get(2).enabled()).orElse(false))
                        ? null : "réglage absent des définitions")
                .waitTicks(10)
                .shot("config-ennemis-enregistre")
                .act("difficulté normale (les monstres disparaissent en paisible)", () -> Scenarios.server(srv -> {
                    srv.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                    return null;
                }))
                .waitTicks(5)
                .act("ennemi d'essai posé", () -> page(p -> p.enemiesView().spawnTest()))
                .until("ennemi d'essai compté", 100, () -> ClientState.INSTANCE.content().tests() == 1)
                .waitTicks(30)
                .act("vue vers l'ennemi d'essai", () -> Scenarios.mc().setScreen(null))
                .waitTicks(10)
                .check("ennemi d'essai vivant", () -> Scenarios.server(srv -> {
                    var player = srv.getPlayerList().getPlayers().getFirst();
                    return player.serverLevel().getEntities((net.minecraft.world.entity.Entity) null,
                            player.getBoundingBox().inflate(12), e -> e.isAlive() && e.getPersistentData()
                                .getBoolean(com.arcadia.dungeon.entity.enemy.EnemyBook.TEST_TAG)).size();
                }) == 1
                        ? null : "ennemi d'essai absent")
                .shot("config-ennemi-essai")
                .act("ennemis d'essai retirés", () -> Scenarios.server(srv -> {
                    srv.getPlayerList().getPlayers().forEach(p -> ArcadiaDungeon.content().forget(srv, p.getUUID()));
                    srv.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
                    return null;
                }))
                .act("section Donjons", () -> {
                    Scenarios.mc().player.connection.sendCommand("arcadia_dungeon admin");
                })
                .until("onglet rouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.ADMIN)
                .act("donjons", () -> page(p -> {
                    p.section(AdminPage.DUNGEONS);
                    p.dungeonsView().select(SANCTUM);
                }))
                .until("donjons reçus", 100, () -> ClientState.INSTANCE.content() != null
                        && !ClientState.INSTANCE.content().dungeons().isEmpty())
                .act("sanctum choisi", () -> page(p -> p.dungeonsView().select(SANCTUM)))
                .waitTicks(10)
                .shot("config-donjons")
                .act("difficulté réglée", () -> page(p -> {
                    p.dungeonsView().draft().set("difficulty.health", "1.5");
                    p.dungeonsView().draft().set("difficulty.loot", "2");
                    p.dungeonsView().draft().set("#minutes", "30");
                    p.dungeonsView().refresh();
                }))
                .waitTicks(6)
                .act("enregistré", () -> page(p -> p.dungeonsView().save()))
                .until("donjon réglé", 100, () -> ClientState.INSTANCE.content().answer() == AdminState.SAVED
                        && ClientState.INSTANCE.content().dungeons().stream()
                        .anyMatch(e -> e.id().equals(SANCTUM) && e.source() == ContentState.OVERRIDDEN))
                .check("difficulté côté serveur", () -> Scenarios.server(srv -> ArcadiaDungeon.dungeons().get(SANCTUM)
                        .map(d -> d.difficulty().health() == 1.5 && d.maxDurationTicks() == 30 * 60 * 20)
                        .orElse(false)) ? null : "difficulté absente")
                .waitTicks(10)
                .shot("config-donjons-enregistre")
                .act("joueurs hors bornes", () -> page(p -> {
                    p.dungeonsView().draft().set("players.max", "9");
                    p.dungeonsView().refresh();
                }))
                .waitTicks(6)
                .act("enregistrement refusé", () -> page(p -> p.dungeonsView().save()))
                .until("refus reçu", 100, () -> ClientState.INSTANCE.content().answer() == AdminState.REFUSED)
                .check("raison donnée", () -> page().answerText().contains("players") ? null
                        : "raison absente : " + page().answerText())
                .waitTicks(10)
                .shot("config-refus")
                .act("retour à l'origine", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.server(srv -> {
                        var content = ArcadiaDungeon.content();
                        content.restore(srv, Kind.ENEMY, SOLDIER, "selftest");
                        content.restore(srv, Kind.DUNGEON, SANCTUM, "selftest");
                        for (var player : srv.getPlayerList().getPlayers()) {
                            content.forget(srv, player.getUUID());
                        }
                        srv.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
                        return null;
                    });
                }).always();
        return s;
    }

    private static AdminPage page() {
        return Scenarios.mc().screen instanceof HubScreen hub ? hub.admin() : null;
    }

    private static void page(Consumer<AdminPage> action) {
        AdminPage page = page();
        if (page != null) {
            action.accept(page);
        }
    }
}
