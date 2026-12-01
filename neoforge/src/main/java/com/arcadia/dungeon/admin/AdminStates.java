package com.arcadia.dungeon.admin;

import com.arcadia.dungeon.core.admin.WorldOverrides;
import com.arcadia.dungeon.core.dialogue.DialogueLine;
import com.arcadia.dungeon.core.dialogue.DialogueNode;
import com.arcadia.dungeon.core.dialogue.DialogueTree;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.core.quest.QuestWriter;
import com.arcadia.dungeon.net.AdminAction;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.Wire;
import com.arcadia.dungeon.quest.QuestConfig;
import com.arcadia.dungeon.quest.QuestService;
import com.arcadia.dungeon.quest.QuestStore;
import com.mojang.authlib.GameProfile;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Fabrique l'état du menu d'administration pour un opérateur : réglages, quêtes (datapack, monde, remplacées,
 * retirées), joueurs (en ligne puis journaux gardés), journal du joueur regardé, répliques du nœud regardé.
 */
final class AdminStates {

    private AdminStates() {}

    static AdminState build(AdminService admin, ServerPlayer player, int answer, String message) {
        MinecraftServer server = player.server;
        QuestService quests = admin.quests();
        WorldOverrides overrides = admin.store().current();
        AdminState.Settings settings = new AdminState.Settings(QuestConfig.resetHour(), overrides.resetHour() >= 0,
                QuestConfig.dailyCount(), overrides.dailyCount() > 0, overrides.generation(),
                Math.min(2 * 86_400L, quests.secondsToReset()));
        AdminService.View view = admin.view(player.getUUID());
        String detail = message.length() > AdminState.MAX_MESSAGE ? message.substring(0, AdminState.MAX_MESSAGE)
                : message;
        return new AdminState(answer, detail, settings, quests(quests, overrides), players(server),
                playerView(server, quests, view.player()), dialogue(admin, overrides, view),
                CheatService.view(player, view.cheat()));
    }

    /** Liste des quêtes gardée tant que ni les quêtes en vigueur ni la configuration du monde ne changent. */
    private record Cached(Object definitions, WorldOverrides overrides, List<AdminState.Quest> quests) {}

    private static volatile Cached cached;

    private static List<AdminState.Quest> quests(QuestService quests, WorldOverrides overrides) {
        Object definitions = quests.definitions().revision();
        Cached last = cached;
        if (last != null && last.definitions() == definitions && last.overrides() == overrides) {
            return last.quests();
        }
        List<AdminState.Quest> built = build(quests, overrides);
        cached = new Cached(definitions, overrides, built);
        return built;
    }

    private static List<AdminState.Quest> build(QuestService quests, WorldOverrides overrides) {
        List<AdminState.Quest> list = new ArrayList<>();
        for (ResourceLocation id : quests.definitions().ids()) {
            String name = id.toString();
            QuestDefinition quest = quests.definitions().get(id).orElse(null);
            if (quest == null || list.size() >= AdminState.MAX_QUESTS) {
                continue;
            }
            boolean pack = quests.definitions().base(name).isPresent();
            int source = !overrides.quests().containsKey(name) ? AdminState.DATAPACK
                    : pack ? AdminState.OVERRIDDEN : AdminState.WORLD;
            add(list, name, source, quest);
        }
        for (String id : overrides.removed()) {
            Optional<QuestDefinition> base = quests.definitions().base(id);
            if (base.isPresent() && list.size() < AdminState.MAX_QUESTS) {
                add(list, id, AdminState.REMOVED, base.get());
            }
        }
        return list;
    }

    private static void add(List<AdminState.Quest> list, String id, int source, QuestDefinition quest) {
        String json = QuestWriter.write(quest);
        if (id.length() <= Wire.MAX_TEXT && json.length() <= AdminAction.MAX_JSON) {
            list.add(new AdminState.Quest(id, source, json));
        }
    }

    private static List<AdminState.PlayerRef> players(MinecraftServer server) {
        Map<UUID, String> names = new LinkedHashMap<>();
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            names.put(online.getUUID(), online.getGameProfile().getName());
        }
        for (UUID id : QuestStore.get(server).logs().keySet()) {
            if (names.size() >= Wire.MAX_LIST) {
                break;
            }
            names.computeIfAbsent(id, key -> name(server, key));
        }
        List<AdminState.PlayerRef> list = new ArrayList<>();
        names.forEach((id, name) -> {
            if (list.size() < Wire.MAX_LIST) {
                list.add(new AdminState.PlayerRef(id.toString(), clip(name)));
            }
        });
        return list;
    }

    private static String name(MinecraftServer server, UUID id) {
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null) {
            return online.getGameProfile().getName();
        }
        var cache = server.getProfileCache();
        return cache == null ? id.toString().substring(0, 8)
                : cache.get(id).map(GameProfile::getName).orElse(id.toString().substring(0, 8));
    }

    private static AdminState.PlayerView playerView(MinecraftServer server, QuestService quests, UUID player) {
        if (player == null) {
            return AdminState.PlayerView.EMPTY;
        }
        boolean known = QuestStore.get(server).find(player).isPresent();
        QuestLog log = known ? quests.log(server, player) : new QuestLog();
        List<AdminState.Progress> progress = new ArrayList<>();
        for (QuestLog.Entry entry : log.dailies()) {
            progress(quests, log, entry, true, progress);
        }
        for (QuestLog.Entry entry : log.permanents()) {
            progress(quests, log, entry, false, progress);
        }
        return new AdminState.PlayerView(player.toString(), clip(name(server, player)), log.accepted(), progress);
    }

    private static void progress(QuestService quests, QuestLog log, QuestLog.Entry entry, boolean daily,
                                 List<AdminState.Progress> into) {
        QuestDefinition quest = quests.definition(entry.id()).orElse(null);
        if (quest == null || into.size() >= Wire.MAX_LIST || entry.id().length() > Wire.MAX_TEXT) {
            return;
        }
        int goal = quest.objective().count();
        into.add(new AdminState.Progress(entry.id(), daily, log.status(entry, quest).ordinal(),
                Math.min(goal, Math.max(0, entry.progress())), goal));
    }

    private static AdminState.DialogueView dialogue(AdminService admin, WorldOverrides overrides,
                                                    AdminService.View view) {
        List<String> trees = new ArrayList<>();
        for (ResourceLocation id : admin.trees().baseIds()) {
            if (trees.size() < Wire.MAX_LIST) {
                trees.add(id.toString());
            }
        }
        String treeId = view.tree().isEmpty() && !trees.isEmpty() ? trees.get(0) : view.tree();
        DialogueTree tree = admin.trees().base(treeId).orElse(null);
        if (tree == null) {
            return new AdminState.DialogueView(trees, "", List.of(), "", List.of());
        }
        List<String> nodes = new ArrayList<>(new TreeSet<>(tree.nodes().keySet()));
        if (nodes.size() > Wire.MAX_LIST) {
            nodes = nodes.subList(0, Wire.MAX_LIST);
        }
        String nodeId = tree.node(view.node()) != null ? view.node() : firstNode(tree);
        DialogueNode node = tree.node(nodeId);
        List<AdminState.Line> lines = new ArrayList<>();
        if (node != null) {
            for (int i = 0; i < node.lines().size() && i < DialogueTree.MAX_LINES; i++) {
                DialogueLine line = node.lines().get(i);
                String edited = overrides.lines().getOrDefault(new WorldOverrides.LineRef(treeId, nodeId, i), "");
                lines.add(new AdminState.Line(line.text(), line.fallback(), edited));
            }
        }
        return new AdminState.DialogueView(trees, treeId, nodes, nodeId, lines);
    }

    /** Premier nœud à répliques, dans l'ordre des identifiants. */
    static String firstNode(DialogueTree tree) {
        for (String id : new TreeSet<>(tree.nodes().keySet())) {
            if (!tree.nodes().get(id).lines().isEmpty()) {
                return id;
            }
        }
        return "";
    }

    private static String clip(String text) {
        return text.length() > Wire.MAX_TEXT ? text.substring(0, Wire.MAX_TEXT) : text;
    }
}
