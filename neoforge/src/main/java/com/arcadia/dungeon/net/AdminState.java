package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dialogue.DialogueTree;
import com.arcadia.dungeon.core.economy.Economy;
import com.arcadia.dungeon.core.progression.Levels;
import com.arcadia.dungeon.talent.TalentStore;
import com.arcadia.dungeon.core.quest.QuestBoard;
import com.arcadia.dungeon.core.quest.QuestLog;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * S → C : état du menu d'administration, envoyé aux seuls opérateurs, à la demande et après chaque action. Bornes
 * vérifiées au décodage.
 *
 * @param answer  réponse à la dernière action ({@link #NONE}, {@link #SAVED}, {@link #REFUSED}…)
 * @param message détail d'un refus (raison donnée par le serveur), vide sinon
 */
public record AdminState(int answer, String message, Settings settings, List<Quest> quests, List<PlayerRef> players,
                         PlayerView player, DialogueView dialogue, CheatView cheat) implements CustomPacketPayload {

    public static final int NONE = 0;
    public static final int SAVED = 1;
    public static final int REFUSED = 2;
    public static final int LIMITED = 3;
    public static final int FULL = 4;
    public static final int FAILED = 5;
    /** Triche appliquée (rien d'écrit dans la configuration du monde). */
    public static final int APPLIED = 6;
    private static final int ANSWER_MAX = APPLIED;

    /** Quête du datapack telle quelle. */
    public static final int DATAPACK = 0;
    /** Quête écrite dans la configuration du monde. */
    public static final int WORLD = 1;
    /** Quête du datapack remplacée par celle du monde. */
    public static final int OVERRIDDEN = 2;
    /** Quête du datapack retirée. */
    public static final int REMOVED = 3;

    public static final int MAX_QUESTS = 160;
    public static final int MAX_MESSAGE = 256;
    private static final long MAX_RESET = 2 * 86_400L;

    public static final Type<AdminState> TYPE = new Type<>(ArcadiaDungeon.id("admin_state"));
    public static final StreamCodec<FriendlyByteBuf, AdminState> CODEC = StreamCodec.of(AdminState::write,
            AdminState::read);

    /**
     * Réglages en vigueur.
     *
     * @param resetChosen heure choisie au menu (sinon celle du fichier de réglages serveur)
     * @param dailyChosen nombre choisi au menu
     */
    public record Settings(int resetHour, boolean resetChosen, int dailyCount, boolean dailyChosen, int generation,
                           long resetSeconds) {}

    /** @param json quête au format de {@code dungeon_quest} */
    public record Quest(String id, int source, String json) {}

    public record PlayerRef(String id, String name) {}

    /** @param status {@link QuestLog.Status} (ordinal) */
    public record Progress(String quest, boolean daily, int status, int progress, int goal) {}

    /** Journal d'un joueur ; {@code id} vide : aucun joueur choisi. */
    public record PlayerView(String id, String name, boolean accepted, List<Progress> quests) {
        public static final PlayerView EMPTY = new PlayerView("", "", false, List.of());
    }

    /** @param override texte réécrit au menu, vide : celui du datapack */
    public record Line(String key, String fallback, String override) {}

    /** Répliques d'un nœud ; {@code tree} vide : aucun arbre. */
    public record DialogueView(List<String> trees, String tree, List<String> nodes, String node, List<Line> lines) {
        public static final DialogueView EMPTY = new DialogueView(List.of(), "", List.of(), "", List.of());
    }

    /** Niveau d'une classe du joueur visé par l'onglet Triche. */
    public record ClassLevel(String id, int level) {}

    /**
     * Joueur visé par l'onglet Triche ; {@code id} vide : personne en ligne.
     *
     * @param classId classe active, vide : aucune
     * @param bonus   points de talent donnés en plus, pour la classe active
     * @param gear    modèles de pièces connus
     */
    public record CheatView(String id, String name, String classId, int level, int xp, int coins, int bonus,
                            List<ClassLevel> classes, List<String> gear) {
        public static final CheatView EMPTY = new CheatView("", "", "", 1, 0, 0, 0, List.of(), List.of());
    }

    @Override
    public Type<AdminState> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, AdminState state) {
        buf.writeByte(state.answer);
        buf.writeUtf(state.message, MAX_MESSAGE);
        Settings s = state.settings;
        buf.writeByte(s.resetHour);
        buf.writeBoolean(s.resetChosen);
        buf.writeByte(s.dailyCount);
        buf.writeBoolean(s.dailyChosen);
        buf.writeVarInt(s.generation);
        buf.writeVarLong(s.resetSeconds);
        list(buf, state.quests, MAX_QUESTS, (b, quest) -> {
            Wire.text(b, quest.id);
            b.writeByte(quest.source);
            b.writeUtf(quest.json, AdminAction.MAX_JSON);
        });
        Wire.list(buf, state.players, (b, player) -> {
            Wire.text(b, player.id);
            Wire.text(b, player.name);
        });
        PlayerView p = state.player;
        Wire.text(buf, p.id);
        Wire.text(buf, p.name);
        buf.writeBoolean(p.accepted);
        Wire.list(buf, p.quests, (b, q) -> {
            Wire.text(b, q.quest);
            b.writeBoolean(q.daily);
            b.writeByte(q.status);
            b.writeVarInt(q.progress);
            b.writeVarInt(q.goal);
        });
        DialogueView d = state.dialogue;
        Wire.list(buf, d.trees, Wire::text);
        Wire.text(buf, d.tree);
        Wire.list(buf, d.nodes, Wire::text);
        Wire.text(buf, d.node);
        list(buf, d.lines, DialogueTree.MAX_LINES, (b, line) -> {
            Wire.text(b, line.key);
            b.writeUtf(line.fallback, DialogueTree.MAX_FALLBACK);
            b.writeUtf(line.override, DialogueTree.MAX_FALLBACK);
        });
        CheatView c = state.cheat;
        Wire.text(buf, c.id);
        Wire.text(buf, c.name);
        Wire.text(buf, c.classId);
        buf.writeVarInt(c.level);
        buf.writeVarInt(c.xp);
        buf.writeVarInt(c.coins);
        buf.writeVarInt(c.bonus);
        Wire.list(buf, c.classes, (b, entry) -> {
            Wire.text(b, entry.id);
            b.writeVarInt(entry.level);
        });
        Wire.list(buf, c.gear, Wire::text);
    }

    private static AdminState read(FriendlyByteBuf buf) {
        int answer = buf.readUnsignedByte();
        if (answer > ANSWER_MAX) {
            throw new DecoderException("Réponse inconnue : " + answer);
        }
        String message = buf.readUtf(MAX_MESSAGE);
        int hour = buf.readUnsignedByte();
        boolean hourChosen = buf.readBoolean();
        int daily = buf.readUnsignedByte();
        boolean dailyChosen = buf.readBoolean();
        int generation = buf.readVarInt();
        long reset = buf.readVarLong();
        if (hour > 23 || daily < 1 || daily > QuestBoard.MAX_DAILY || generation < 0 || reset < 0
                || reset > MAX_RESET) {
            throw new DecoderException("Réglages hors bornes");
        }
        Settings settings = new Settings(hour, hourChosen, daily, dailyChosen, generation, reset);
        List<Quest> quests = list(buf, MAX_QUESTS, b -> {
            String id = Wire.text(b);
            int source = b.readUnsignedByte();
            if (source > REMOVED) {
                throw new DecoderException("Source de quête inconnue : " + source);
            }
            return new Quest(id, source, b.readUtf(AdminAction.MAX_JSON));
        });
        List<PlayerRef> players = Wire.list(buf, b -> new PlayerRef(Wire.text(b), Wire.text(b)));
        String playerId = Wire.text(buf);
        String playerName = Wire.text(buf);
        boolean accepted = buf.readBoolean();
        List<Progress> progress = Wire.list(buf, b -> {
            String quest = Wire.text(b);
            boolean isDaily = b.readBoolean();
            int status = b.readUnsignedByte();
            int value = b.readVarInt();
            int goal = b.readVarInt();
            if (status >= QuestLog.Status.values().length || goal < 1 || value < 0 || value > goal) {
                throw new DecoderException("Avancée invalide");
            }
            return new Progress(quest, isDaily, status, value, goal);
        });
        PlayerView player = new PlayerView(playerId, playerName, accepted, progress);
        List<String> trees = Wire.list(buf, Wire::text);
        String tree = Wire.text(buf);
        List<String> nodes = Wire.list(buf, Wire::text);
        String node = Wire.text(buf);
        List<Line> lines = list(buf, DialogueTree.MAX_LINES, b -> new Line(Wire.text(b),
                b.readUtf(DialogueTree.MAX_FALLBACK), b.readUtf(DialogueTree.MAX_FALLBACK)));
        String cheatId = Wire.text(buf);
        String cheatName = Wire.text(buf);
        String cheatClass = Wire.text(buf);
        int level = buf.readVarInt();
        int xp = buf.readVarInt();
        int coins = buf.readVarInt();
        int bonus = buf.readVarInt();
        if (level < 1 || level > Levels.MAX_LEVEL || xp < 0 || xp > Levels.MAX_XP || coins < 0
                || coins > Economy.MAX_BALANCE || bonus < 0 || bonus > TalentStore.MAX_BONUS) {
            throw new DecoderException("Joueur visé hors bornes");
        }
        List<ClassLevel> classes = Wire.list(buf, b -> {
            String id = Wire.text(b);
            int value = b.readVarInt();
            if (value < 1 || value > Levels.MAX_LEVEL) {
                throw new DecoderException("Niveau hors bornes : " + value);
            }
            return new ClassLevel(id, value);
        });
        List<String> gear = Wire.list(buf, Wire::text);
        return new AdminState(answer, message, settings, quests, players, player,
                new DialogueView(trees, tree, nodes, node, lines),
                new CheatView(cheatId, cheatName, cheatClass, level, xp, coins, bonus, classes, gear));
    }

    private static <T> List<T> list(FriendlyByteBuf buf, int max, Function<FriendlyByteBuf, T> reader) {
        int size = buf.readVarInt();
        if (size < 0 || size > max) {
            throw new DecoderException("Liste trop longue : " + size);
        }
        List<T> values = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            values.add(reader.apply(buf));
        }
        return values;
    }

    private static <T> void list(FriendlyByteBuf buf, List<T> values, int max, BiConsumer<FriendlyByteBuf, T> writer) {
        if (values.size() > max) {
            throw new IllegalArgumentException("Liste trop longue : " + values.size());
        }
        buf.writeVarInt(values.size());
        values.forEach(value -> writer.accept(buf, value));
    }
}
