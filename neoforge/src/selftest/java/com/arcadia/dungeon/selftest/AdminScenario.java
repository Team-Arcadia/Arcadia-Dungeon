package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.dialogue.DialogueScreen;
import com.arcadia.dungeon.client.hub.AdminPage;
import com.arcadia.dungeon.client.hub.AdminQuestDraft;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.dialogue.DialogueStore;
import com.arcadia.dungeon.net.AdminState;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Consumer;

/**
 * Menu d'administration en captures : ouvert par la commande, liste des quêtes et fiche d'une quête du datapack, nouvelle
 * quête saisie puis enregistrée (appliquée côté serveur), saisie fausse refusée avec sa raison, journal d'un joueur,
 * réplique du marchand réécrite et vue dans son dialogue. Quête et réplique retirées à la fin.
 * Filtre : {@code -Pselftest=admin}.
 */
final class AdminScenario {

    private static final String QUEST = "arcadia_dungeon:selftest_admin";
    private static final String LEGEND = "arcadia_dungeon:legend_hunter";
    private static final String MERCHANT = "arcadia_dungeon:merchant";
    private static final String LINE = "Ah, vous revoilà ! Mes étals ont changé depuis votre dernière visite.";

    private AdminScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("admin");
        s.act("commande /arcadia_dungeon admin", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().player.connection.sendCommand("arcadia_dungeon admin");
                })
                .until("onglet Administration ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.ADMIN && ClientState.INSTANCE.admin() != null)
                .waitTicks(10)
                .check("quêtes du datapack listées", () -> {
                    AdminState state = ClientState.INSTANCE.admin();
                    return state.quests().size() >= 16 ? null : "quêtes : " + state.quests().size();
                })
                .act("fiche d'une quête du datapack", () -> page(p -> p.questsView().select(LEGEND)))
                .waitTicks(12)
                .shot("admin-quetes")
                .act("nouvelle quête saisie", () -> page(p -> {
                    p.questsView().create();
                    AdminQuestDraft d = p.questsView().draft();
                    d.id = "selftest_admin";
                    d.daily = false;
                    d.type = 0;
                    d.target = "arcadia_dungeon:sanctum_soldier";
                    d.count = "25";
                    d.coins = "120";
                    d.xp = "300";
                    d.items = "minecraft:golden_apple*2";
                    d.title = "Le ménage du gardien";
                    d.description = "Vaincre %s soldats du sanctuaire";
                    d.rewardTitle = "Balai de fer";
                    p.questsView().refresh();
                }))
                .waitTicks(8)
                .shot("admin-nouvelle")
                .act("enregistrée", () -> page(p -> p.questsView().save()))
                .until("quête appliquée par le serveur", 100, () -> {
                    AdminState state = ClientState.INSTANCE.admin();
                    return state.answer() == AdminState.SAVED
                            && state.quests().stream().anyMatch(q -> q.id().equals(QUEST));
                })
                .check("quête du monde côté serveur", () -> Scenarios.server(srv -> ArcadiaDungeon.quests()
                        .definition(QUEST).map(q -> q.objective().count() == 25).orElse(false))
                        ? null : "quête absente des définitions")
                .waitTicks(10)
                .shot("admin-enregistree")
                .act("nombre mal tapé", () -> page(p -> {
                    p.questsView().draft().count = "vingt";
                    p.questsView().refresh();
                }))
                .waitTicks(6)
                .act("enregistrement refusé", () -> page(p -> p.questsView().save()))
                .until("refus reçu", 100, () -> ClientState.INSTANCE.admin().answer() == AdminState.REFUSED)
                .check("raison donnée", () -> page().answerText().contains("count") ? null
                        : "raison absente : " + page().answerText())
                .waitTicks(10)
                .shot("admin-refus")
                .act("section Joueurs, journal du joueur", () -> page(p -> {
                    p.section(AdminPage.PLAYERS);
                    p.playersView().view(Scenarios.mc().player.getStringUUID());
                }))
                .until("journal montré", 100, () -> ClientState.INSTANCE.admin().player().id()
                        .equals(Scenarios.mc().player.getStringUUID()))
                .waitTicks(10)
                .shot("admin-joueurs")
                .act("section Triche : classe, rouages, pièce légendaire", () -> page(p -> {
                    p.section(AdminPage.CHEATS);
                    p.cheatView().cheat(com.arcadia.dungeon.net.CheatAction.CLASS, "", 0);
                }))
                .until("triche appliquée", 100, () -> ClientState.INSTANCE.admin().answer() == AdminState.APPLIED)
                .waitTicks(6)
                .act("rouages ajoutés", () -> page(p -> p.cheatView().cheat(
                        com.arcadia.dungeon.net.CheatAction.COINS_ADD, "", 250)))
                .until("rouages reçus", 100, () -> ClientState.INSTANCE.admin().cheat().coins() >= 250)
                .check("réponse montrée", () -> page().answerText().isEmpty() ? "aucune réponse" : null)
                .waitTicks(10)
                .shot("admin-triche")
                .act("section Dialogues, marchand", () -> page(p -> {
                    p.section(AdminPage.DIALOGUES);
                    p.dialoguesView().view(MERCHANT, "hello");
                }))
                .until("répliques du marchand", 100, () -> ClientState.INSTANCE.admin().dialogue().node()
                        .equals("hello"))
                .waitTicks(4)
                .act("réplique réécrite", () -> page(p -> {
                    p.dialoguesView().pick(0);
                    p.dialoguesView().text(LINE);
                    p.dialoguesView().save(false);
                }))
                .until("réplique gardée", 100, () -> {
                    AdminState.DialogueView d = ClientState.INSTANCE.admin().dialogue();
                    return !d.lines().isEmpty() && d.lines().get(0).override().equals(LINE);
                })
                .waitTicks(10)
                .shot("admin-dialogues")
                .act("dialogue du marchand ouvert", () -> {
                    Scenarios.mc().setScreen(null);
                    onPlayer(player -> {
                        DialogueStore.get(player.server).visit(player.getUUID(), MERCHANT);
                        ArcadiaDungeon.dialogues().open(player, ArcadiaDungeon.id("merchant"), null);
                    });
                })
                .until("dialogue ouvert", 100, () -> Scenarios.mc().screen instanceof DialogueScreen)
                .waitTicks(4)
                .act("texte écrit", () -> {
                    if (Scenarios.mc().screen instanceof DialogueScreen d) {
                        d.skipToChoices();
                    }
                })
                .waitTicks(10)
                .shot("admin-dialogue-en-jeu")
                .act("retour : quête et réplique retirées", () -> {
                    if (Scenarios.mc().screen instanceof DialogueScreen d) {
                        d.onClose();
                    }
                    Scenarios.mc().setScreen(null);
                    onPlayer(player -> {
                        var admin = ArcadiaDungeon.admin();
                        admin.deleteQuest(player.server, QUEST, "selftest");
                        admin.setLine(player.server, MERCHANT, "hello", 0, "", "selftest");
                        DialogueStore.get(player.server).reset(player.getUUID());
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

    private static void onPlayer(Consumer<ServerPlayer> action) {
        var id = Scenarios.mc().player.getUUID();
        Scenarios.server(srv -> {
            ServerPlayer p = srv.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
            return null;
        });
    }
}
