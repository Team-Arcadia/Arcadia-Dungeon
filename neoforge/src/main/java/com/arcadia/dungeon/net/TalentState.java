package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.talent.TalentEffect;
import com.arcadia.dungeon.core.talent.TalentTree;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * S → C : l'arbre de talents de la classe choisie et les choix du joueur, envoyé sur demande et après chaque
 * changement. Le client ne fait qu'afficher : chaque achat repasse par le serveur.
 *
 * @param classId  classe choisie, vide si aucune ou sans arbre
 * @param points   points encore à dépenser
 * @param ranks    rang acheté de chaque nœud, dans l'ordre de {@code nodes}
 * @param skills   compétences connues (de la classe puis de l'arbre), talents compris
 * @param slots    compétences des deux emplacements actifs (id courts)
 * @param editable faux en partie : les talents ne changent pas en donjon
 */
public record TalentState(String classId, int level, int points, boolean editable, List<Node> nodes,
                          List<Integer> ranks, List<Skill> skills, List<String> slots)
        implements CustomPacketPayload {

    public static final Type<TalentState> TYPE = new Type<>(ArcadiaDungeon.id("talent_state"));
    public static final StreamCodec<FriendlyByteBuf, TalentState> CODEC = StreamCodec.of(TalentState::write,
            TalentState::read);
    /** Aucun arbre (pas de classe choisie). */
    public static final TalentState NONE = new TalentState("", 1, 0, false, List.of(), List.of(), List.of(),
            List.of());
    private static final int MAX_REQUIRES = TalentTree.MAX_REQUIRES;
    private static final int MAX_SKILLS = TalentTree.MAX_SKILLS;
    private static final int MAX_LEVEL = 1000;

    /**
     * Un nœud tel qu'affiché.
     *
     * @param requires numéros des nœuds requis dans {@code nodes}
     * @param skill    compétence visée (id court), vide sinon
     * @param param    paramètre visé, vide sinon
     */
    public record Node(String id, int column, int row, int maxRank, List<Integer> requires, int level,
                       TalentEffect effect, String skill, String param, float value) {

        public Node {
            requires = List.copyOf(requires);
        }
    }

    /**
     * Une compétence connue.
     *
     * @param effect   id court de l'effet
     * @param unlocked utilisable dans un emplacement
     */
    public record Skill(String effect, int cost, int cooldownTicks, boolean unlocked) {}

    public TalentState {
        nodes = List.copyOf(nodes);
        ranks = List.copyOf(ranks);
        skills = List.copyOf(skills);
        slots = List.copyOf(slots);
        if (ranks.size() != nodes.size()) {
            throw new IllegalArgumentException("Un rang par nœud");
        }
    }

    public boolean hasTree() {
        return !classId.isEmpty() && !nodes.isEmpty();
    }

    public int rank(int node) {
        return ranks.get(node);
    }

    /** Numéro d'un nœud par identifiant, -1 si absent. */
    public int indexOf(String id) {
        for (int i = 0; i < nodes.size(); i++) {
            if (nodes.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    public Skill skill(String effect) {
        for (Skill skill : skills) {
            if (skill.effect().equals(effect)) {
                return skill;
            }
        }
        return null;
    }

    @Override
    public Type<TalentState> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, TalentState state) {
        Wire.text(buf, state.classId);
        buf.writeVarInt(state.level);
        buf.writeVarInt(state.points);
        buf.writeBoolean(state.editable);
        Wire.list(buf, state.nodes, TalentState::writeNode);
        for (int rank : state.ranks) {
            buf.writeVarInt(rank);
        }
        Wire.list(buf, state.skills, (b, skill) -> {
            Wire.text(b, skill.effect());
            b.writeVarInt(skill.cost());
            b.writeVarInt(skill.cooldownTicks());
            b.writeBoolean(skill.unlocked());
        });
        Wire.list(buf, state.slots, Wire::text);
    }

    private static void writeNode(FriendlyByteBuf buf, Node node) {
        Wire.text(buf, node.id());
        buf.writeByte(node.column());
        buf.writeByte(node.row());
        buf.writeByte(node.maxRank());
        Wire.list(buf, node.requires(), FriendlyByteBuf::writeVarInt);
        buf.writeVarInt(node.level());
        buf.writeByte(node.effect().ordinal());
        Wire.text(buf, node.skill());
        Wire.text(buf, node.param());
        buf.writeFloat(node.value());
    }

    private static TalentState read(FriendlyByteBuf buf) {
        String classId = Wire.text(buf);
        int level = bounded(buf.readVarInt(), 0, MAX_LEVEL, "niveau");
        int points = bounded(buf.readVarInt(), -MAX_LEVEL, MAX_LEVEL + com.arcadia.dungeon.talent.TalentStore.MAX_BONUS,
                "points");
        boolean editable = buf.readBoolean();
        List<Node> nodes = Wire.list(buf, TalentState::readNode);
        if (nodes.size() > TalentTree.MAX_NODES) {
            throw new DecoderException("Trop de nœuds : " + nodes.size());
        }
        List<Integer> ranks = new ArrayList<>(nodes.size());
        for (Node node : nodes) {
            ranks.add(bounded(buf.readVarInt(), 0, node.maxRank(), "rang"));
            for (int parent : node.requires()) {
                bounded(parent, 0, nodes.size() - 1, "nœud requis");
            }
        }
        List<Skill> skills = Wire.list(buf, b -> new Skill(Wire.text(b), bounded(b.readVarInt(), 0, 100_000, "coût"),
                bounded(b.readVarInt(), 0, 1_000_000, "recharge"), b.readBoolean()));
        if (skills.size() > MAX_SKILLS) {
            throw new DecoderException("Trop de compétences : " + skills.size());
        }
        List<String> slots = Wire.list(buf, Wire::text);
        if (!slots.isEmpty() && slots.size() != ClassDefinition.SKILL_SLOTS) {
            throw new DecoderException("Emplacements actifs : " + slots.size());
        }
        return new TalentState(classId, level, points, editable, nodes, ranks, skills, slots);
    }

    private static Node readNode(FriendlyByteBuf buf) {
        String id = Wire.text(buf);
        int column = bounded(buf.readUnsignedByte(), 0, TalentTree.COLUMNS - 1, "colonne");
        int row = bounded(buf.readUnsignedByte(), 0, TalentTree.ROWS - 1, "ligne");
        int maxRank = bounded(buf.readUnsignedByte(), 1, TalentTree.MAX_RANK, "rang maximal");
        List<Integer> requires = Wire.list(buf, FriendlyByteBuf::readVarInt);
        if (requires.size() > MAX_REQUIRES) {
            throw new DecoderException("Trop de nœuds requis : " + requires.size());
        }
        int level = bounded(buf.readVarInt(), 1, MAX_LEVEL, "niveau du nœud");
        TalentEffect effect = TalentEffect.byOrdinal(buf.readUnsignedByte());
        if (effect == null) {
            throw new DecoderException("Effet de talent inconnu");
        }
        String skill = Wire.text(buf);
        String param = Wire.text(buf);
        float value = buf.readFloat();
        if (!Float.isFinite(value)) {
            throw new DecoderException("Valeur de talent invalide");
        }
        return new Node(id, column, row, maxRank, requires, level, effect, skill, param, value);
    }

    private static int bounded(int value, int min, int max, String what) {
        if (value < min || value > max) {
            throw new DecoderException(what + " hors bornes : " + value);
        }
        return value;
    }
}
