package com.arcadia.dungeon.admin;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.admin.WorldOverrides;
import com.arcadia.dungeon.core.clazz.SkillEffect;
import com.arcadia.dungeon.core.dialogue.DialogueNode;
import com.arcadia.dungeon.core.dialogue.DialogueTree;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestObjective;
import com.arcadia.dungeon.core.quest.QuestParser;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.data.GameContent;
import com.arcadia.dungeon.net.AdminAction;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.CheatAction;
import com.arcadia.dungeon.net.AdminReply;
import com.arcadia.dungeon.net.PacketGuard;
import com.arcadia.dungeon.net.StatePart;
import com.arcadia.dungeon.quest.QuestConfig;
import com.arcadia.dungeon.quest.QuestService;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Menu d'administration des quêtes et dialogues (opérateurs, permission 2 vérifiée à chaque demande) : quêtes écrites,
 * remplacées ou retirées, heure de renouvellement et nombre de quêtes du jour, renouvellement forcé, journal d'un
 * joueur vu ou oublié, répliques réécrites. Chaque changement est validé (lecture stricte de la quête, registres du
 * jeu), écrit dans la configuration du monde ({@link AdminStore}) puis appliqué tout de suite, sans recharger les
 * datapacks. Demandes limitées à une tous les {@value #ACTION_INTERVAL} ticks par joueur.
 */
public final class AdminService {

    public static final int ACTION_INTERVAL = 4;
    public static final int PERMISSION = 2;

    public enum Answer { OK, LIMITED, DENIED, INVALID, FULL, FAILED }

    /** Réponse à une demande ; {@code message} : raison d'un refus. */
    public record Result(Answer answer, String message) {
        static final Result OK = new Result(Answer.OK, "");

        static Result invalid(String message) {
            return new Result(Answer.INVALID, message);
        }

        public boolean ok() {
            return answer == Answer.OK;
        }
    }

    /** Ce qu'un opérateur regarde : joueur, arbre et nœud de dialogue. */
    record View(UUID player, String tree, String node, UUID cheat) {
        static final View EMPTY = new View(null, "", "", null);
    }

    private final QuestService quests;
    private final DataRegistry<DialogueTree> trees;
    private final DataRegistry<DungeonDefinition> dungeons;
    private final AdminStore store = new AdminStore();
    private final PacketGuard guard = new PacketGuard("admin", ACTION_INTERVAL);
    private final Map<UUID, View> views = new ConcurrentHashMap<>();
    private final CheatService cheats;
    private BiConsumer<ServerPlayer, CustomPacketPayload> send = (player, payload) -> {};
    private Consumer<ServerPlayer> openHub = player -> {};
    private java.util.function.Predicate<ServerPlayer> mayAdmin = player -> player.hasPermissions(PERMISSION);

    public AdminService(QuestService quests, DataRegistry<DialogueTree> trees, DataRegistry<DungeonDefinition> dungeons) {
        this.quests = quests;
        this.trees = trees;
        this.dungeons = dungeons;
        this.cheats = new CheatService(quests);
        quests.definitions().useOverlay(store::quests);
        trees.useOverlay(store::dialogues);
        quests.useGeneration(() -> store.current().generation());
    }

    /** @param hub ouvre le hub du joueur sur l'onglet Administration */
    public void use(BiConsumer<ServerPlayer, CustomPacketPayload> sender, Consumer<ServerPlayer> hub) {
        this.send = sender;
        this.openHub = hub;
    }

    public AdminStore store() {
        return store;
    }

    /** Opérateur (permission {@value #PERMISSION}) ; les tests ajoutent leurs faux joueurs. */
    public boolean mayAdmin(ServerPlayer player) {
        return mayAdmin.test(player);
    }

    /** Remplace le contrôle de permission (GameTests) ; {@code null} rétablit la permission opérateur. */
    public void mayAdmin(java.util.function.Predicate<ServerPlayer> value) {
        mayAdmin = value == null ? player -> player.hasPermissions(PERMISSION) : value;
    }

    // ---------------------------------------------------------------- cycle

    /** Démarrage du serveur : relit la configuration du monde et l'applique. */
    public List<String> start(MinecraftServer server) {
        List<String> problems = new ArrayList<>(store.load(server));
        WorldOverrides loaded = store.current();
        for (QuestDefinition quest : List.copyOf(loaded.quests().values())) {
            List<String> found = check(quest);
            if (!found.isEmpty()) {
                // Écartée mais gardée dans le fichier : la sauvegarde suivante ne l'efface pas.
                loaded.setAside(quest.id());
                problems.add(quest.id() + " : " + String.join(" ; ", found));
            }
        }
        AdminStore.log(problems);
        apply(server);
        if (!loaded.setAside().isEmpty()) {
            ArcadiaDungeon.LOGGER.warn("admin event=set_aside file={} quests={} (non appliquées, gardées dans le "
                    + "fichier)", AdminStore.path(server), loaded.setAside());
        }
        ArcadiaDungeon.LOGGER.info("admin event=loaded quests={} removed={} lines={}", loaded.quests().size(),
                loaded.removed().size(), loaded.lines().size());
        return problems;
    }

    public void stop() {
        store.clear();
        QuestConfig.useOverrides(-1, -1);
        quests.definitions().merge();
        trees.merge();
        views.clear();
        guard.clear();
    }

    public void forget(UUID player) {
        views.remove(player);
        guard.forget(player);
    }

    private void apply(MinecraftServer server) {
        WorldOverrides overrides = store.current();
        QuestConfig.useOverrides(overrides.resetHour(), overrides.dailyCount());
        quests.definitions().merge();
        trees.merge();
        quests.definitionsChanged(server);
    }

    // ---------------------------------------------------------------- réseau

    /**
     * Demande du client : fréquence, permission, puis action. Limitée ou refusée : rien n'est renvoyé. Un refus de
     * l'action renvoie une réponse courte ({@link AdminReply}) ; l'état complet ne revient qu'après une réussite.
     */
    public Answer onAction(ServerPlayer player, AdminAction action) {
        Answer guarded = guard(player);
        if (guarded != null) {
            return guarded;
        }
        Result result = dispatch(player, action);
        int answer = switch (result.answer()) {
            case OK -> action.action() == AdminAction.REQUEST || action.action() == AdminAction.VIEW_PLAYER
                    || action.action() == AdminAction.VIEW_DIALOGUE ? AdminState.NONE : AdminState.SAVED;
            case FULL -> AdminState.FULL;
            case FAILED -> AdminState.FAILED;
            default -> AdminState.REFUSED;
        };
        reply(player, result, answer);
        return result.answer();
    }

    /** {@code null} si la demande passe ; sinon la réponse (rien n'est envoyé, aucun log par paquet). */
    private Answer guard(ServerPlayer player) {
        return switch (guard.check(player, this::mayAdmin)) {
            case LIMITED -> Answer.LIMITED;
            case DENIED -> Answer.DENIED;
            case PASS -> null;
        };
    }

    /** Réussite : état complet ; refus : réponse courte, sans reconstruire l'état. */
    private void reply(ServerPlayer player, Result result, int answer) {
        if (result.ok()) {
            send.accept(player, AdminStates.build(this, player, answer, result.message()));
        } else {
            send.accept(player, AdminReply.of(StatePart.ADMIN, answer, result.message()));
        }
    }

    /** Triche (onglet Triche) : fréquence, permission, joueur visé en ligne, puis action ; l'état revient. */
    public Answer onCheat(ServerPlayer player, CheatAction action) {
        Answer guarded = guard(player);
        if (guarded != null) {
            return guarded;
        }
        ServerPlayer target = CheatService.target(player, action.target());
        Result result;
        if (target == null) {
            result = Result.invalid(Problem.of("admin_player_offline"));
        } else if (action.kind() == CheatAction.TARGET) {
            UUID chosen = target == player ? null : target.getUUID();
            views.merge(player.getUUID(), new View(null, "", "", chosen),
                    (old, value) -> new View(old.player(), old.tree(), old.node(), chosen));
            result = Result.OK;
        } else {
            result = cheats.apply(player.server, player.getGameProfile().getName(), target, action);
        }
        int answer = switch (result.answer()) {
            case OK -> action.kind() == CheatAction.TARGET ? AdminState.NONE : AdminState.APPLIED;
            case FULL -> AdminState.FULL;
            default -> AdminState.REFUSED;
        };
        if (!result.ok()) {
            ArcadiaDungeon.LOGGER.info("admin event=cheat_refused by={} kind={} reason={}",
                    player.getGameProfile().getName(), action.kind(), result.message());
        }
        reply(player, result, answer);
        return result.answer();
    }

    /** Triche par commande (permission vérifiée par la commande). */
    public Result cheat(MinecraftServer server, String by, ServerPlayer target, CheatAction action) {
        if (action.kind() == CheatAction.TARGET) {
            return Result.invalid(Problem.of("admin_cheat_unknown"));
        }
        return cheats.apply(server, by, target, action);
    }

    private Result dispatch(ServerPlayer player, AdminAction action) {
        MinecraftServer server = player.server;
        String by = player.getGameProfile().getName();
        return switch (action.action()) {
            case AdminAction.REQUEST -> Result.OK;
            case AdminAction.SAVE_QUEST -> saveQuest(server, action.id(), action.value(), by);
            case AdminAction.DELETE_QUEST -> deleteQuest(server, action.id(), by);
            case AdminAction.RESTORE_QUEST -> restoreQuest(server, action.id(), by);
            case AdminAction.RESET_HOUR -> resetHour(server, action.number(), by);
            case AdminAction.DAILY_COUNT -> dailyCount(server, action.number(), by);
            case AdminAction.RENEW -> renew(server, by);
            case AdminAction.VIEW_PLAYER -> viewPlayer(player, action.id());
            case AdminAction.RESET_PLAYER -> resetPlayer(server, action.id(), by);
            case AdminAction.VIEW_DIALOGUE -> viewDialogue(player, action.id(), action.node());
            case AdminAction.SET_LINE -> setLine(server, action.id(), action.node(), action.number(), action.value(), by);
            case AdminAction.RELOAD -> reload(server, by);
            default -> Result.invalid(Problem.of("admin_action_unknown"));
        };
    }

    /** Ouvre le hub d'un opérateur sur l'onglet Administration, avec l'état. */
    public boolean open(ServerPlayer player) {
        if (!mayAdmin(player)) {
            return false;
        }
        openHub.accept(player);
        send.accept(player, AdminStates.build(this, player, AdminState.NONE, ""));
        return true;
    }

    // ---------------------------------------------------------------- quêtes

    /** Écrit ou remplace une quête : lecture stricte du JSON, puis registres du jeu. */
    public Result saveQuest(MinecraftServer server, String id, String json, String by) {
        if (!WorldOverrides.isQuestId(id)) {
            return Result.invalid(Problem.of("admin_quest_id_invalid", id));
        }
        if (json.length() > AdminAction.MAX_JSON) {
            return Result.invalid(Problem.of("admin_quest_too_long"));
        }
        QuestDefinition quest;
        try {
            quest = QuestParser.parse(id, json);
        } catch (DataException e) {
            return Result.invalid(e.getMessage());
        }
        List<String> problems = check(quest);
        if (!problems.isEmpty()) {
            return Result.invalid(String.join(" ; ", problems));
        }
        return change(server, next -> next.putQuest(quest) ? Result.OK
                : new Result(Answer.FULL, Problem.of("admin_quests_full", WorldOverrides.MAX_QUESTS)), "save", id, by);
    }

    /** Supprime une quête : celle du monde est oubliée, celle du datapack retirée (restaurable). */
    public Result deleteQuest(MinecraftServer server, String id, String by) {
        boolean pack = quests.definitions().base(id).isPresent();
        if (!pack && !store.current().quests().containsKey(id)) {
            return Result.invalid(Problem.of("admin_quest_unknown", id));
        }
        return change(server, next -> next.deleteQuest(id, pack) ? Result.OK
                : new Result(Answer.FULL, Problem.of("admin_quest_removal_refused")), "delete", id, by);
    }

    /** Rend la quête du datapack (remplacement ou retrait annulé). */
    public Result restoreQuest(MinecraftServer server, String id, String by) {
        if (quests.definitions().base(id).isEmpty()) {
            return Result.invalid(Problem.of("admin_quest_no_pack", id));
        }
        return change(server, next -> next.restoreQuest(id) ? Result.OK : Result.invalid(Problem.of("admin_nothing_to_restore")),
                "restore", id, by);
    }

    /** Vérifications qui demandent les registres : entités, objets, donjon, compétence. */
    List<String> check(QuestDefinition quest) {
        List<String> problems = new ArrayList<>(GameContent.questProblems(quest));
        QuestObjective objective = quest.objective();
        boolean any = QuestObjective.ANY.equals(objective.target());
        if (objective.type() == QuestObjective.Type.DUNGEON && !any && dungeons.get(objective.target()).isEmpty()) {
            problems.add(Problem.of("admin_dungeon_unknown", objective.target()));
        }
        if (objective.type() == QuestObjective.Type.SKILL && !any && SkillEffect.byId(objective.target()) == null) {
            problems.add(Problem.of("admin_skill_unknown", objective.target()));
        }
        return problems;
    }

    // ---------------------------------------------------------------- réglages

    /** @param hour 0 à 23, -1 : celle du fichier de réglages serveur */
    public Result resetHour(MinecraftServer server, int hour, String by) {
        if (hour < -1 || hour > 23) {
            return Result.invalid(Problem.of("admin_hour_range"));
        }
        return change(server, next -> {
            next.resetHour(hour);
            return Result.OK;
        }, "reset_hour", Integer.toString(hour), by);
    }

    /** @param count 1 à 6, -1 : celui du fichier de réglages serveur */
    public Result dailyCount(MinecraftServer server, int count, String by) {
        if (count != -1 && (count < 1 || count > com.arcadia.dungeon.core.quest.QuestBoard.MAX_DAILY)) {
            return Result.invalid(Problem.of("admin_daily_count_range"));
        }
        return change(server, next -> {
            next.dailyCount(count);
            return Result.OK;
        }, "daily_count", Integer.toString(count), by);
    }

    /** Renouvellement forcé : nouvelle génération du tirage, nouveaux contrats pour tous les journaux. */
    public Result renew(MinecraftServer server, String by) {
        Result result = change(server, next -> {
            next.nextGeneration();
            return Result.OK;
        }, "renew", "", by);
        if (result.ok()) {
            quests.renewAll(server);
        }
        return result;
    }

    /** Relit le fichier de configuration du monde (modifié à la main). */
    public Result reload(MinecraftServer server, String by) {
        List<String> problems = start(server);
        ArcadiaDungeon.LOGGER.info("admin event=reload by={} problems={}", by, problems.size());
        return problems.isEmpty() ? Result.OK : new Result(Answer.OK, String.join(" ; ", problems));
    }

    // ---------------------------------------------------------------- joueurs

    private Result viewPlayer(ServerPlayer admin, String id) {
        UUID player = uuid(id);
        if (player == null && !id.isEmpty()) {
            return Result.invalid(Problem.of("admin_player_unknown"));
        }
        views.merge(admin.getUUID(), new View(player, "", "", null),
                (old, value) -> new View(player, old.tree(), old.node(), old.cheat()));
        return Result.OK;
    }

    /** Oublie le journal de quêtes d'un joueur (quêtes du jour retirées, permanentes et titres perdus). */
    public Result resetPlayer(MinecraftServer server, String id, String by) {
        UUID player = uuid(id);
        if (player == null) {
            return Result.invalid(Problem.of("admin_player_unknown"));
        }
        quests.resetLog(server, player);
        com.arcadia.dungeon.archive.ChangeLog.note(com.arcadia.dungeon.archive.ChangeLog.PLAYER, player.toString(),
                "reset_progress", by, "", "");
        ArcadiaDungeon.LOGGER.info("admin event=reset_player by={} player={}", by, player);
        return Result.OK;
    }

    private static UUID uuid(String id) {
        try {
            return id.isEmpty() ? null : UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- dialogues

    private Result viewDialogue(ServerPlayer admin, String tree, String node) {
        DialogueTree found = trees.base(tree).orElse(null);
        if (found == null) {
            return Result.invalid(Problem.of("admin_dialogue_unknown", tree));
        }
        String shown = found.node(node) != null ? node : AdminStates.firstNode(found);
        views.merge(admin.getUUID(), new View(null, tree, shown, null),
                (old, value) -> new View(old.player(), tree, shown, old.cheat()));
        return Result.OK;
    }

    /** Réécrit une réplique d'un nœud ; texte vide : rend celle du datapack. */
    public Result setLine(MinecraftServer server, String tree, String node, int line, String text, String by) {
        DialogueTree found = trees.base(tree).orElse(null);
        DialogueNode target = found == null ? null : found.node(node);
        if (target == null || line < 0 || line >= target.lines().size()) {
            return Result.invalid(Problem.of("admin_line_unknown"));
        }
        String value = text.strip();
        if (!value.isEmpty() && !WorldOverrides.isLineText(value)) {
            return Result.invalid(Problem.of("admin_line_length", DialogueTree.MAX_FALLBACK));
        }
        WorldOverrides.LineRef ref = new WorldOverrides.LineRef(tree, node, line);
        return change(server, next -> next.putLine(ref, value) || value.isEmpty() ? Result.OK
                : new Result(Answer.FULL, Problem.of("admin_lines_full", WorldOverrides.MAX_LINES)), "line",
                tree + " " + node + " " + line, by);
    }

    View view(UUID admin) {
        return views.getOrDefault(admin, View.EMPTY);
    }

    QuestService quests() {
        return quests;
    }

    DataRegistry<DialogueTree> trees() {
        return trees;
    }

    // ---------------------------------------------------------------- écriture

    /** Modifie une copie, l'écrit dans le monde, puis l'applique ; rien ne change si l'écriture échoue. */
    private Result change(MinecraftServer server, Function<WorldOverrides, Result> edit, String event, String target,
                          String by) {
        WorldOverrides next = store.copy();
        Result result = edit.apply(next);
        if (!result.ok()) {
            return result;
        }
        String kind = switch (event) {
            case "save", "delete", "restore" -> com.arcadia.dungeon.archive.ChangeLog.QUEST;
            case "line" -> com.arcadia.dungeon.archive.ChangeLog.LINE;
            default -> com.arcadia.dungeon.archive.ChangeLog.SETTING;
        };
        com.arcadia.dungeon.archive.ChangeLog.Pending pending = com.arcadia.dungeon.archive.ChangeLog.begin(kind,
                kind.equals(com.arcadia.dungeon.archive.ChangeLog.SETTING)
                        ? (event.equals("renew") ? "generation" : event) : target);
        try {
            store.save(server, next);
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.error("admin event=save_failed file={} : {}", AdminStore.path(server), e.getMessage());
            return new Result(Answer.FAILED, e.getMessage() == null ? Problem.of("admin_write_failed") : e.getMessage());
        }
        apply(server);
        pending.done(server, by, event);
        ArcadiaDungeon.LOGGER.info("admin event={} by={} target={}", event, by, target);
        return result;
    }
}
