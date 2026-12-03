package com.arcadia.dungeon.dialogue;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dialogue.DialogueAction;
import com.arcadia.dungeon.core.dialogue.DialogueChoice;
import com.arcadia.dungeon.core.dialogue.DialogueCondition;
import com.arcadia.dungeon.core.dialogue.DialogueFacts;
import com.arcadia.dungeon.core.dialogue.DialogueLine;
import com.arcadia.dungeon.core.dialogue.DialogueNode;
import com.arcadia.dungeon.core.dialogue.DialogueTree;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.net.DialogueReply;
import com.arcadia.dungeon.net.DialogueState;
import com.arcadia.dungeon.net.RateLimiter;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BiPredicate;

/**
 * Dialogues des personnages, jugés par le serveur : nœud de départ et choix montrés selon les conditions, choix revus
 * à la réponse (session, rang, conditions, distance au personnage, partie), actions faites ici (écrans, quêtes,
 * drapeaux). Le client ne fait que jouer les répliques et renvoyer un rang. Scènes sans choix pour l'intro des boss.
 */
public final class DialogueService {

    /** Au plus une réponse par joueur tous les 4 ticks. */
    public static final int REPLY_INTERVAL = 4;
    /** Distance au personnage au-delà de laquelle le dialogue se ferme. */
    public static final double MAX_DISTANCE = 8;
    /** Grâce supplémentaire d'un boss au plus (scène de 8 répliques). */
    public static final int MAX_SCENE_TICKS = DialogueTree.MAX_SCENE_LINES * DialogueState.SCENE_LINE_TICKS;

    /** Sort d'une réponse. */
    public enum Answer {
        OK, LIMITED, NO_SESSION, STALE, INVALID, TOO_FAR, IN_RUN;

        public boolean ok() {
            return this == OK;
        }
    }

    private record Session(DialogueTree tree, DialogueNode node, List<Integer> choices, int number, UUID npc,
                           boolean firstVisit) {}

    private final RunManager runs;
    private final DataRegistry<DialogueTree> trees;
    private final RateLimiter replies = new RateLimiter(REPLY_INTERVAL);
    /** Préférence « aller droit au but » : à part, pour ne pas manger la réponse suivante. */
    private final RateLimiter preferences = new RateLimiter(REPLY_INTERVAL);
    private final Map<UUID, Session> sessions = new HashMap<>();
    private BiConsumer<ServerPlayer, CustomPacketPayload> send = (player, payload) -> {};
    private BiPredicate<ServerPlayer, DialogueAction.Screen> screens = (player, screen) -> false;
    private DialogueQuests quests = DialogueQuests.STORE;
    private int counter;

    public DialogueService(RunManager runs, DataRegistry<DialogueTree> trees) {
        this.runs = runs;
        this.trees = trees;
    }

    /** Envoi des messages et ouverture des écrans (lieu central). */
    public void use(BiConsumer<ServerPlayer, CustomPacketPayload> sender,
                    BiPredicate<ServerPlayer, DialogueAction.Screen> opener) {
        this.send = sender;
        this.screens = opener;
    }

    /** Branche un système de quêtes ({@code null} : quêtes simples retenues par les dialogues). */
    public void useQuests(DialogueQuests quests) {
        this.quests = quests == null ? DialogueQuests.STORE : quests;
    }

    public DataRegistry<DialogueTree> trees() {
        return trees;
    }

    public boolean has(ResourceLocation tree) {
        return trees.get(tree).isPresent();
    }

    /** Vrai si le joueur a un dialogue ouvert. */
    public boolean talking(UUID player) {
        return sessions.containsKey(player);
    }

    // ---------------------------------------------------------------- ouverture

    /**
     * Ouvre le dialogue {@code treeId} avec le personnage {@code npc} (distance vérifiée à chaque réponse ;
     * {@code null} : sans personnage). Faux si l'arbre manque, si aucune entrée ne tient ou en partie.
     */
    public boolean open(ServerPlayer player, ResourceLocation treeId, Entity npc) {
        DialogueTree tree = trees.get(treeId).orElse(null);
        if (tree == null || runs.isInside(player)) {
            return false;
        }
        boolean first = !DialogueStore.get(player.server).visited(player.getUUID(), tree.id());
        Facts facts = new Facts(player, first);
        DialogueNode node = tree.begin(facts).orElse(null);
        if (node == null) {
            return false;
        }
        enter(player, tree, node, npc == null ? null : npc.getUUID(), first);
        return true;
    }

    /** Arrivée sur un nœud : ses actions, puis son envoi avec les choix montrés à ce joueur. */
    private void enter(ServerPlayer player, DialogueTree tree, DialogueNode node, UUID npc, boolean first) {
        for (DialogueAction action : node.actions()) {
            act(player, action);
        }
        show(player, tree, node, npc, first);
    }

    /** Envoie le nœud avec les choix montrés à ce joueur ; nouvelle session. */
    private void show(ServerPlayer player, DialogueTree tree, DialogueNode node, UUID npc, boolean first) {
        Facts facts = new Facts(player, first);
        List<Integer> visible = DialogueTree.visibleChoices(node, facts);
        Session session = new Session(tree, node, visible, ++counter & 0x3FFFFFFF, npc, first);
        sessions.put(player.getUUID(), session);
        List<DialogueState.Line> lines = new ArrayList<>(node.lines().size());
        for (DialogueLine line : node.lines()) {
            lines.add(new DialogueState.Line(line.expression().ordinal(), line.text(), line.fallback()));
        }
        List<DialogueState.Choice> choices = new ArrayList<>(visible.size());
        for (int index : visible) {
            DialogueChoice choice = node.choices().get(index);
            choices.add(new DialogueState.Choice(choice.text(), choice.fallback()));
        }
        boolean more = visible.isEmpty() && tree.node(node.next()) != null;
        send.accept(player, new DialogueState(session.number(), DialogueState.TALK,
                node.speaker() != null ? node.speaker() : tree.speaker(),
                node.name() != null ? node.name() : tree.name(), tree.voiceOf(node), lines, choices, more,
                DialogueStore.get(player.server).direct(player.getUUID())));
    }

    // ---------------------------------------------------------------- réponses

    public Answer onReply(ServerPlayer player, DialogueReply reply) {
        if (reply.action() == DialogueReply.DIRECT) {
            if (!preferences.tryAcquire(player.getUUID(), player.server.getTickCount())) {
                return Answer.LIMITED;
            }
            if (reply.index() != 0 && reply.index() != 1) {
                return Answer.INVALID;
            }
            DialogueStore.get(player.server).direct(player.getUUID(), reply.index() == 1);
            return Answer.OK;
        }
        if (!replies.tryAcquire(player.getUUID(), player.server.getTickCount())) {
            return Answer.LIMITED;
        }
        Session session = sessions.get(player.getUUID());
        if (session == null) {
            return Answer.NO_SESSION;
        }
        if (reply.session() != session.number()) {
            return Answer.STALE;
        }
        if (reply.action() == DialogueReply.CLOSE) {
            end(player, session);
            return Answer.OK;
        }
        if (runs.isInside(player)) {
            end(player, session);
            return Answer.IN_RUN;
        }
        if (!nearNpc(player, session)) {
            end(player, session);
            return Answer.TOO_FAR;
        }
        return switch (reply.action()) {
            case DialogueReply.NEXT -> next(player, session);
            case DialogueReply.CHOOSE -> choose(player, session, reply.index());
            default -> Answer.INVALID;
        };
    }

    private Answer next(ServerPlayer player, Session session) {
        if (!session.choices().isEmpty()) {
            return Answer.INVALID;
        }
        DialogueNode next = session.tree().node(session.node().next());
        if (next == null) {
            end(player, session);
        } else {
            enter(player, session.tree(), next, session.npc(), session.firstVisit());
        }
        return Answer.OK;
    }

    private Answer choose(ServerPlayer player, Session session, int rank) {
        if (rank < 0 || rank >= session.choices().size()) {
            return Answer.INVALID;
        }
        DialogueChoice choice = session.node().choices().get(session.choices().get(rank));
        // Conditions revues : l'état du joueur a pu changer depuis l'envoi.
        if (!DialogueCondition.all(choice.when(),
                new Facts(player, session.firstVisit()))) {
            show(player, session.tree(), session.node(), session.npc(), session.firstVisit());
            return Answer.INVALID;
        }
        DialogueAction.Screen screen = null;
        for (DialogueAction action : choice.actions()) {
            if (action.screen() != null) {
                screen = action.screen();
            } else {
                act(player, action);
            }
        }
        DialogueNode next = session.tree().node(choice.next());
        if (screen != null || next == null) {
            end(player, session);
            if (screen != null) {
                screens.test(player, screen);
            }
        } else {
            enter(player, session.tree(), next, session.npc(), session.firstVisit());
        }
        return Answer.OK;
    }

    private void act(ServerPlayer player, DialogueAction action) {
        DialogueStore store = DialogueStore.get(player.server);
        boolean done = switch (action.type()) {
            case GIVE_QUEST -> quests.give(player, action.value());
            case COMPLETE_QUEST -> quests.complete(player, action.value());
            case SET_FLAG -> {
                store.flag(player.getUUID(), action.value(), true);
                yield true;
            }
            case CLEAR_FLAG -> {
                store.flag(player.getUUID(), action.value(), false);
                yield true;
            }
            case OPEN -> screens.test(player, action.screen());
        };
        if (!done) {
            ArcadiaDungeon.LOGGER.debug("Action de dialogue refusée : {} {} pour {}", action.type(), action.value(),
                    player.getGameProfile().getName());
        }
    }

    private boolean nearNpc(ServerPlayer player, Session session) {
        if (session.npc() == null) {
            return true;
        }
        Entity npc = player.serverLevel().getEntity(session.npc());
        return npc != null && npc.isAlive() && npc.distanceToSqr(player) <= MAX_DISTANCE * MAX_DISTANCE;
    }

    /** Fin du dialogue : retenu comme vu, fermé chez le client. */
    private void end(ServerPlayer player, Session session) {
        sessions.remove(player.getUUID());
        DialogueStore.get(player.server).visit(player.getUUID(), session.tree().id());
        send.accept(player, DialogueState.close(session.number()));
    }

    /** Ferme le dialogue ouvert du joueur, s'il y en a un (entrée en partie...). */
    public void close(ServerPlayer player) {
        Session session = sessions.get(player.getUUID());
        if (session != null) {
            end(player, session);
        }
    }

    // ---------------------------------------------------------------- boss

    /** Préférence « aller droit au but » du joueur : l'introduction mise en scène d'un boss est écourtée. */
    public boolean direct(ServerPlayer player) {
        return DialogueStore.get(player.server).direct(player.getUUID());
    }

    /**
     * Intro de boss : la scène de {@code <ns>:boss/<donjon>} jouée chez chaque joueur (première visite ou non, pour
     * chacun). Rend la grâce à ajouter au boss : la scène la plus longue, {@link #MAX_SCENE_TICKS} au plus ; 0 sans
     * dialogue.
     */
    public int bossIntro(String dungeonId, List<ServerPlayer> players) {
        ResourceLocation dungeon = ResourceLocation.tryParse(dungeonId);
        if (dungeon == null) {
            return 0;
        }
        DialogueTree tree = trees.get(dungeon.withPrefix("boss/")).orElse(null);
        if (tree == null) {
            return 0;
        }
        int longest = 0;
        for (ServerPlayer player : players) {
            DialogueStore store = DialogueStore.get(player.server);
            boolean first = !store.visited(player.getUUID(), tree.id());
            List<DialogueLine> scene = tree.scene(new Facts(player, first));
            if (scene.isEmpty()) {
                continue;
            }
            store.visit(player.getUUID(), tree.id());
            List<DialogueState.Line> lines = new ArrayList<>(scene.size());
            for (DialogueLine line : scene) {
                lines.add(new DialogueState.Line(line.expression().ordinal(), line.text(), line.fallback()));
            }
            send.accept(player, new DialogueState(++counter & 0x3FFFFFFF, DialogueState.SCENE, tree.speaker(),
                    tree.name(), tree.voice(), lines, List.of(), false, false));
            longest = Math.max(longest, lines.size() * DialogueState.SCENE_LINE_TICKS);
        }
        return Math.min(longest, MAX_SCENE_TICKS);
    }

    // ---------------------------------------------------------------- joueurs

    public void forget(UUID player) {
        replies.forget(player);
        preferences.forget(player);
        sessions.remove(player);
    }

    public void clear() {
        replies.clear();
        preferences.clear();
        sessions.clear();
    }

    /** Dialogues ouverts (diagnostic). */
    public int sessionCount() {
        return sessions.size();
    }

    /** Faits d'un joueur pour les conditions. */
    private final class Facts implements DialogueFacts {
        private final ServerPlayer player;
        private final boolean first;
        private final PlayerProgress progress;

        Facts(ServerPlayer player, boolean first) {
            this.player = player;
            this.first = first;
            this.progress = ProfileStore.get(player.server).get(player.getUUID());
        }

        @Override
        public int level() {
            return progress.selected().map(progress::level).orElse(0);
        }

        @Override
        public String classId() {
            return progress.selected().orElse(null);
        }

        @Override
        public boolean questActive(String quest) {
            return quests.active(player, quest);
        }

        @Override
        public boolean questReady(String quest) {
            return quests.ready(player, quest);
        }

        @Override
        public boolean questDone(String quest) {
            return quests.done(player, quest);
        }

        @Override
        public boolean firstVisit() {
            return first;
        }

        @Override
        public boolean flag(String flag) {
            return DialogueStore.get(player.server).flag(player.getUUID(), flag);
        }
    }
}
