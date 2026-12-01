package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.hub.AdminExportView;
import com.arcadia.dungeon.client.hub.AdminHistoryView;
import com.arcadia.dungeon.client.hub.AdminPage;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.net.AdminAction;
import com.arcadia.dungeon.net.ArchiveState;

import java.util.function.Consumer;

/**
 * Sections Export et Historique du menu d'administration en captures : un réglage changé (nombre de quêtes du jour),
 * export de tout le monde en datapack, pack listé à droite ; historique avec la modification choisie (avant / après),
 * puis son annulation (second clic) et la ligne « undo » qui la suit. Filtre : {@code -Pselftest=export}.
 */
final class ExportScenario {

    private static final String PACK = "selftest_export";

    private ExportScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("export");
        s.act("commande /arcadia_dungeon admin", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().player.connection.sendCommand("arcadia_dungeon admin");
                })
                .until("onglet Administration ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.ADMIN && ClientState.INSTANCE.admin() != null)
                .waitTicks(10)
                .act("nombre de quêtes du jour changé", () -> HubScreen.send(AdminAction.number(AdminAction.DAILY_COUNT,
                        5 + (int) (System.currentTimeMillis() / 1000 % 2))))
                .waitTicks(10)
                .act("heure de renouvellement changée", () -> HubScreen.send(AdminAction.number(AdminAction.RESET_HOUR,
                        7 + (int) (System.currentTimeMillis() / 1000 % 2))))
                .waitTicks(10)
                .act("section Export", () -> page(p -> p.section(AdminPage.EXPORT)))
                .until("état reçu", 100, () -> ClientState.INSTANCE.archive() != null)
                // Une demande tous les 4 ticks : l'état demandé à l'ouverture de la section vient de partir.
                .waitTicks(10)
                .act("export de tout le monde", () -> export(v -> {
                    v.name(PACK);
                    v.category(0);
                    v.export();
                }))
                .until("export terminé", 400, () -> {
                    ArchiveState state = ClientState.INSTANCE.archive();
                    return state != null && state.answer() == ArchiveState.DONE && state.packs().contains(PACK);
                })
                .act("pack choisi", () -> export(v -> v.select(PACK)))
                .check("réponse montrée", () -> {
                    AdminExportView v = exportView();
                    return v != null && v.answerText().contains(PACK) ? null : "réponse : "
                            + (v == null ? "" : v.answerText());
                })
                .waitTicks(10)
                .shot("export-datapack")
                .act("section Historique", () -> page(p -> p.section(AdminPage.HISTORY)))
                .waitTicks(10)
                .until("modification listée", 100, () -> row("setting") != null)
                .act("modification choisie", () -> history(v -> v.select(row("setting").id())))
                .waitTicks(10)
                .shot("historique")
                .act("annulation (premier clic)", () -> history(AdminHistoryView::undoSelected))
                .waitTicks(5)
                .shot("historique-confirmer")
                .waitTicks(5)
                .act("annulation (second clic)", () -> history(AdminHistoryView::undoSelected))
                .until("annulation gardée", 100, () -> {
                    ArchiveState state = ClientState.INSTANCE.archive();
                    return state != null && state.answer() == ArchiveState.DONE
                            && state.rows().stream().anyMatch(r -> r.action().equals("undo"));
                })
                .waitTicks(10)
                .shot("historique-annule")
                .act("fermeture", () -> Scenarios.mc().setScreen(null)).always()
                .act("pack exporté retiré du monde de l'auto-test", ExportScenario::cleanup).always();
        return s;
    }

    /** Le pack ne doit pas passer devant les kits de l'éditeur au prochain démarrage du monde de l'auto-test. */
    private static void cleanup() {
        var server = Scenarios.mc().getSingleplayerServer();
        if (server == null) {
            return;
        }
        java.nio.file.Path folder = com.arcadia.dungeon.archive.DatapackExport.datapacks(server).resolve(PACK);
        try (java.util.stream.Stream<java.nio.file.Path> walk = java.nio.file.Files.walk(folder)) {
            for (java.nio.file.Path path : walk.sorted(java.util.Comparator.reverseOrder()).toList()) {
                java.nio.file.Files.delete(path);
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException("pack exporté non retiré : " + e.getMessage(), e);
        }
    }

    private static ArchiveState.Row row(String kind) {
        ArchiveState state = ClientState.INSTANCE.archive();
        if (state == null) {
            return null;
        }
        return state.rows().stream().filter(r -> r.kind().equals(kind) && r.undoable()).findFirst().orElse(null);
    }

    private static AdminExportView exportView() {
        return Scenarios.mc().screen instanceof HubScreen hub ? hub.admin().exportView() : null;
    }

    private static void page(Consumer<AdminPage> action) {
        if (Scenarios.mc().screen instanceof HubScreen hub) {
            action.accept(hub.admin());
        }
    }

    private static void export(Consumer<AdminExportView> action) {
        AdminExportView v = exportView();
        if (v != null) {
            action.accept(v);
        }
    }

    private static void history(Consumer<AdminHistoryView> action) {
        if (Scenarios.mc().screen instanceof HubScreen hub) {
            action.accept(hub.admin().historyView());
        }
    }
}
