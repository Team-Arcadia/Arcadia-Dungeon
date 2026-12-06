package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.hub.AdminPage;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyForm;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ContentState;

import java.util.function.Consumer;

/**
 * Formulaire « Nouvel ennemi » du hub en captures : section Génériques, fiche neuve sur un modèle publié, boss à une
 * phase avec renforts et une attaque réservée à la phase 2, enregistrement accepté par le serveur, retouche (vie),
 * essai posé près du joueur, puis suppression. Filtre : {@code -Pselftest=admincustom}.
 */
final class AdminCustomEnemyScenario {

    private static final String ID = "arcadia_dungeon:selftest_gardien";
    private static final String MODEL = "astral_colossus";

    private AdminCustomEnemyScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("admincustom");
        s.act("commande /arcadia_dungeon admin", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().player.connection.sendCommand("arcadia_dungeon admin");
                })
                .until("onglet Administration ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.ADMIN && ClientState.INSTANCE.admin() != null)
                .act("section Génériques", () -> page(p -> p.section(AdminPage.CUSTOMS)))
                .until("état du contenu reçu", 100, () -> ClientState.INSTANCE.content() != null)
                .act("nouvel ennemi sur le modèle", () -> page(p -> {
                    p.customsView().create(MODEL);
                    CustomEnemyForm f = p.customsView().form();
                    f.id = ID;
                    f.name = "Gardien d'essai";
                    f.health = "300";
                    f.width = "2";
                    f.height = "4";
                    f.style = "mixed";
                    f.boss = true;
                    CustomEnemyForm.Phase phase = f.addPhase();
                    phase.invulnerable = "20";
                    phase.reinforcements = "arcadia_dungeon:sanctum_soldier*2";
                    CustomEnemyForm.Attack attack = f.addAttack();
                    attack.phases = "2";
                    attack.range = "6";
                    p.customsView().refresh();
                }))
                .waitTicks(10)
                .shot("admin-generique-fiche")
                .act("enregistré", () -> page(p -> p.customsView().save()))
                .until("ennemi créé par le serveur", 100, () -> {
                    ContentState state = ClientState.INSTANCE.content();
                    return state.answer() == AdminState.SAVED && state.customs().stream()
                            .anyMatch(e -> e.id().equals(ID));
                })
                .check("fiche relue du serveur", () -> {
                    AdminPage p = page();
                    CustomEnemyForm f = p == null ? null : p.customsView().form();
                    return f != null && f.boss && f.phases.size() == 1 && f.attacks.size() == 2
                            ? null : "fiche absente ou incomplète après enregistrement";
                })
                .act("vie retouchée", () -> page(p -> {
                    p.customsView().form().health = "500";
                    p.customsView().save();
                }))
                .until("retouche appliquée", 100, () -> ClientState.INSTANCE.content().customs().stream()
                        .anyMatch(e -> e.id().equals(ID) && e.json().contains("\"health\":500")))
                .act("difficulté normale", () -> Scenarios.server(srv -> {
                    srv.setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                    return null;
                }))
                .act("essai posé", () -> page(p -> p.customsView().test()))
                .until("ennemi d'essai compté", 100, () -> ClientState.INSTANCE.content().tests() >= 1)
                .waitTicks(20)
                .shot("admin-generique-essai")
                .act("supprimé", () -> page(p -> p.customsView().delete()))
                .until("ennemi retiré", 100, () -> ClientState.INSTANCE.content().customs().stream()
                        .noneMatch(e -> e.id().equals(ID)))
                .act("nettoyage", () -> Scenarios.server(srv -> {
                    for (var player : srv.getPlayerList().getPlayers()) {
                        com.arcadia.dungeon.ArcadiaDungeon.content().forget(srv, player.getUUID());
                    }
                    srv.setDifficulty(net.minecraft.world.Difficulty.PEACEFUL, true);
                    return null;
                })).always();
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
