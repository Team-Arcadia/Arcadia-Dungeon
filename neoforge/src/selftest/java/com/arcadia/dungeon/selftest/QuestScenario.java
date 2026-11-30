package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.dialogue.DialogueScreen;
import com.arcadia.dungeon.client.hub.HubScreen;
import com.arcadia.dungeon.core.economy.Wallet;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestEvent;
import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.core.quest.QuestObjective;
import com.arcadia.dungeon.dialogue.DialogueStore;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.net.QuestAction;
import com.arcadia.dungeon.net.QuestState;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.quest.QuestService;
import com.arcadia.dungeon.quest.QuestStore;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;
import java.util.function.Consumer;

/**
 * Quêtes en captures : contrats du jour offerts par le maître des donjons (dialogue), onglet Quêtes du hub (trois quêtes du jour acceptées, une finie à réclamer, une à moitié, une
 * à peine commencée ; deux quêtes permanentes dont une finie), notification « objectif atteint » sur le monde, puis
 * le journal après réclamation (titre gagné et porté). Journal, profil et bourse du joueur rendus à la fin.
 * Filtre : {@code -Pselftest=quests}.
 */
final class QuestScenario {

    private static final String CLASS = "arcadia_dungeon:mage";
    private static final String FIRST = "arcadia_dungeon:first_descent";
    private static final String REGENT = "arcadia_dungeon:regent_bane";

    private static PlayerProgress savedProfile;
    private static Wallet savedWallet;
    private static String claimed;

    private QuestScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("quests");
        s.act("journal oublié, maître des donjons", () -> onPlayer(QuestScenario::talk))
                .until("dialogue ouvert", 100, () -> Scenarios.mc().screen instanceof DialogueScreen d
                        && d.speaker().equals("dungeon_master"))
                .act("accueil passé", () -> screen(d -> {
                    d.skipToChoices();
                    d.click();
                }))
                .waitTicks(8)
                .act("« Avez-vous du travail ? »", () -> screen(d -> {
                    d.skipToChoices();
                    d.select(2);
                    d.click();
                }))
                .waitTicks(8)
                .act("« Les contrats du jour »", () -> screen(d -> {
                    d.skipToChoices();
                    d.select(0);
                    d.click();
                }))
                .waitTicks(8)
                .act("choix visibles", () -> screen(d -> {
                    d.skipToChoices();
                    d.select(0);
                }))
                .waitTicks(6)
                .check("offre des contrats", () -> Scenarios.mc().screen instanceof DialogueScreen d
                        && d.choiceCount() == 2 ? null : "choix du tableau absents")
                .shot("quetes-dialogue-contrats")
                .act("contrats acceptés", () -> screen(DialogueScreen::click))
                .until("contrats acceptés par le serveur", 100, () -> {
                    QuestState state = ClientState.INSTANCE.quests();
                    return state != null && state.toast() == QuestState.ACCEPTED
                            && state.quests().stream().anyMatch(e -> e.state() == QuestLog.Status.ACTIVE);
                })
                .act("dialogue fermé", () -> {
                    screen(DialogueScreen::onClose);
                    Scenarios.mc().setScreen(null);
                })
                .waitTicks(6)
                .act("quêtes du jour acceptées, avancées, quêtes permanentes données", () -> onPlayer(QuestScenario::prepare))
                .until("journal reçu par le client", 200, () -> {
                    QuestState state = ClientState.INSTANCE.quests();
                    return state != null && state.quests().size() >= 5 && state.readyCount() >= 2;
                })
                .act("hub ouvert sur les quêtes, notifications passées", () -> {
                    Scenarios.mc().getToasts().clear();
                    Scenarios.mc().setScreen(new HubScreen(HubScreen.QUESTS));
                })
                .until("onglet des quêtes ouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.QUESTS)
                .waitTicks(30)
                .check("journal complet", () -> {
                    QuestState state = ClientState.INSTANCE.quests();
                    long daily = state.quests().stream().filter(QuestState.Entry::daily).count();
                    return daily == 3 && state.quests().size() == 5 ? null : "quêtes : " + state.quests().size();
                })
                .shot("quetes")
                .act("hub fermé, une quête du jour atteint son but", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().getToasts().clear();
                    onPlayer(QuestScenario::finishNext);
                })
                .until("notification reçue", 100, () -> {
                    QuestState state = ClientState.INSTANCE.quests();
                    return state != null && state.toast() == QuestState.COMPLETE;
                })
                .waitTicks(16)
                .shot("quetes-notification")
                .act("réclamer la descente (titre) et la première quête du jour", () -> {
                    claimed = ClientState.INSTANCE.quests().quests().get(0).id();
                    PacketDistributor.sendToServer(new QuestAction(QuestAction.CLAIM, FIRST));
                })
                .waitTicks(QuestService.ACTION_INTERVAL + 2)
                .act("seconde réclamation", () -> PacketDistributor.sendToServer(new QuestAction(QuestAction.CLAIM,
                        claimed)))
                .until("réclamations reçues", 100, () -> {
                    QuestState state = ClientState.INSTANCE.quests();
                    return state != null && state.activeTitle().equals("arcadia_dungeon.title.sanctum_walker")
                            && state.quests().stream().filter(e -> e.state() == QuestLog.Status.CLAIMED).count() == 2;
                })
                .act("hub rouvert sur les quêtes, notifications passées", () -> {
                    Scenarios.mc().getToasts().clear();
                    Scenarios.mc().setScreen(new HubScreen(HubScreen.QUESTS));
                })
                .until("onglet des quêtes rouvert", 100, () -> Scenarios.mc().screen instanceof HubScreen hub
                        && hub.tab() == HubScreen.QUESTS)
                .waitTicks(30)
                .shot("quetes-reclamees")
                .act("retour : journal, profil et bourse rendus", () -> {
                    Scenarios.mc().setScreen(null);
                    onPlayer(QuestScenario::restore);
                }).always();
        return s;
    }

    /** Profil et bourse gardés, journal oublié, dialogue du maître des donjons ouvert (déjà rencontré). */
    private static void talk(ServerPlayer player) {
        savedProfile = ProfileStore.get(player.server).get(player.getUUID());
        savedWallet = WalletStore.get(player.server).wallet(player.getUUID());
        QuestStore.get(player.server).reset(player.getUUID());
        DialogueStore.get(player.server).visit(player.getUUID(), "arcadia_dungeon:dungeon_master");
        ArcadiaDungeon.dialogues().open(player, ArcadiaDungeon.id("dungeon_master"), null);
    }

    private static void prepare(ServerPlayer player) {
        ArcadiaDungeon.runs().selectClass(player, CLASS);
        QuestService quests = ArcadiaDungeon.quests();
        quests.give(player, QuestLog.DAILY);
        quests.give(player, FIRST);
        quests.give(player, REGENT);
        quests.record(player.server, player.getUUID(), new QuestEvent.DungeonEnd("arcadia_dungeon:sanctum", true,
                9000, false, 1));
        quests.record(player.server, player.getUUID(), new QuestEvent.Kill("arcadia_dungeon:sanctum_regent"));
        finish(player, 0);
        // Deuxième quête à moitié, troisième à peine commencée.
        advance(player, 1, 0.5);
        advance(player, 2, 0);
        quests.send(player, QuestState.NONE, -1);
    }

    /** Remplit la première quête du jour encore en cours (notification par le vrai chemin), sinon notifie la deuxième. */
    private static void finishNext(ServerPlayer player) {
        QuestService quests = ArcadiaDungeon.quests();
        QuestLog log = quests.log(player.server, player.getUUID());
        for (int i = 0; i < log.dailies().size(); i++) {
            QuestLog.Entry entry = log.dailies().get(i);
            QuestDefinition definition = quests.definition(entry.id()).orElseThrow();
            if (log.status(entry, definition) == QuestLog.Status.ACTIVE) {
                finish(player, i);
                return;
            }
        }
        quests.send(player, QuestState.COMPLETE, 1);
    }

    /** Remplit la quête du jour de rang {@code index}. */
    private static void finish(ServerPlayer player, int index) {
        advance(player, index, 1);
    }

    /** Fait avancer la quête du jour de rang {@code index} jusqu'à {@code part} de son but (0 : un seul pas). */
    private static void advance(ServerPlayer player, int index, double part) {
        QuestService quests = ArcadiaDungeon.quests();
        List<QuestLog.Entry> dailies = quests.log(player.server, player.getUUID()).dailies();
        QuestDefinition definition = quests.definition(dailies.get(index).id()).orElseThrow();
        QuestObjective objective = definition.objective();
        int goal = part >= 1 ? objective.count() : Math.max(1, (int) Math.floor(objective.count() * part));
        if (part > 0 && part < 1 && goal >= objective.count()) {
            goal = Math.max(0, objective.count() - 1);
        }
        int from = dailies.get(index).progress();
        for (int i = from; i < goal; i++) {
            quests.record(player.server, player.getUUID(), event(objective, index));
        }
    }

    /** Événement propre à une quête : les autres quêtes du jour n'avancent pas avec elle quand c'est possible. */
    private static QuestEvent event(QuestObjective objective, int index) {
        String target = QuestObjective.ANY.equals(objective.target()) ? null : objective.target();
        return switch (objective.type()) {
            case KILL -> new QuestEvent.Kill(target != null ? target : "arcadia_dungeon:sanctum_soldier");
            case DUNGEON -> new QuestEvent.DungeonEnd(target != null ? target : "arcadia_dungeon:sanctum", true, 1200,
                    false, QuestObjective.MAX_PLAYERS);
            case LOOT -> new QuestEvent.Loot(objective.rarity() == null ? Rarity.LEGENDARY : objective.rarity());
            case SKILL -> new QuestEvent.Skill(target != null ? target : "bolt");
        };
    }

    private static void restore(ServerPlayer player) {
        QuestStore.get(player.server).reset(player.getUUID());
        DialogueStore.get(player.server).reset(player.getUUID());
        if (savedProfile != null) {
            ProfileStore.get(player.server).update(player.getUUID(), progress -> savedProfile);
        }
        if (savedWallet != null) {
            WalletStore.get(player.server).put(player.getUUID(), savedWallet);
        }
        ArcadiaDungeon.quests().send(player, QuestState.NONE, -1);
    }

    private static void screen(Consumer<DialogueScreen> action) {
        if (Scenarios.mc().screen instanceof DialogueScreen screen) {
            action.accept(screen);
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
