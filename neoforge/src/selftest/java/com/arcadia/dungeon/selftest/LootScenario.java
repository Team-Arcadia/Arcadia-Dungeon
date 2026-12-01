package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.hub.AdminLootView;
import com.arcadia.dungeon.client.hub.AdminPage;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.net.LootAdminState;

import java.util.function.Consumer;

/**
 * Écran Butin du menu d'administration en captures : table « treasure » (réglages), ses entrées avec la recherche
 * d'objet, puis le simulateur (« ouvrir 100 fois » un coffre épique du sanctuaire). Rien n'est enregistré.
 * Filtre : {@code -Pselftest=loot}.
 */
final class LootScenario {

    private static final String TABLE = "arcadia_dungeon:treasure";

    private LootScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("loot");
        s.act("commande /arcadia_dungeon admin", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().player.connection.sendCommand("arcadia_dungeon admin");
                })
                .until("onglet Administration ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.ADMIN && ClientState.INSTANCE.admin() != null)
                .act("section Butin", () -> page(p -> p.section(AdminPage.LOOT)))
                .until("tables reçues", 100, () -> ClientState.INSTANCE.lootAdmin() != null)
                .check("tables du datapack listées", () -> {
                    LootAdminState state = ClientState.INSTANCE.lootAdmin();
                    boolean both = state.tables().stream().anyMatch(t -> t.id().equals(TABLE))
                            && state.tables().stream().anyMatch(t -> t.id().equals("arcadia_dungeon:default"));
                    return both ? null : "tables : " + state.tables().size();
                })
                .act("table treasure choisie", () -> view(v -> v.select(TABLE)))
                .waitTicks(10)
                .shot("butin-table")
                .act("onglet Entrées, recherche d'objet", () -> view(v -> {
                    v.tab(AdminLootView.TAB_ENTRIES);
                    v.entries().search("gold");
                }))
                .waitTicks(10)
                .shot("butin-entrees")
                .act("onglet Simulateur, ouvrir 100 fois", () -> view(v -> {
                    v.tab(AdminLootView.TAB_SIM);
                    v.simulator().dungeon("arcadia_dungeon:sanctum");
                    v.simulator().run();
                }))
                .until("distribution reçue", 100, () -> {
                    LootAdminState state = ClientState.INSTANCE.lootAdmin();
                    return state.simulation() != null && state.simulation().opened() == 100;
                })
                .check("réponse montrée", () -> {
                    AdminLootView v = view();
                    return v != null && !v.answerText().isEmpty() ? null : "aucune réponse";
                })
                .waitTicks(12)
                .shot("butin-simulateur")
                .act("fermeture", () -> Scenarios.mc().setScreen(null)).always();
        return s;
    }

    private static AdminLootView view() {
        return Scenarios.mc().screen instanceof HubScreen hub ? hub.admin().lootView() : null;
    }

    private static void page(Consumer<AdminPage> action) {
        if (Scenarios.mc().screen instanceof HubScreen hub) {
            action.accept(hub.admin());
        }
    }

    private static void view(Consumer<AdminLootView> action) {
        AdminLootView v = view();
        if (v != null) {
            action.accept(v);
        }
    }
}
