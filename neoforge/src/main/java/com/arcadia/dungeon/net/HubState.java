package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;
import java.util.UUID;

/**
 * S â†’ C : profil, classes, donjons et lobbies, en un seul message.
 *
 * @param selectedClass classe choisie, vide si aucune
 * @param current       index dans {@code lobbies} de la partie du joueur, -1 sinon
 * @param open          onglet à ouvrir chez le client ({@link #OPEN_NONE} : aucun ; commande {@code hub}, personnages
 *                      du lieu central)
 * @param coins         rouages du joueur
 */
public record HubState(String selectedClass, List<ClassEntry> classes, List<DungeonEntry> dungeons,
                       List<LobbyEntry> lobbies, int current, int open, int coins) implements CustomPacketPayload {

    /** Rien à ouvrir. */
    public static final int OPEN_NONE = 0;
    /** Le dernier onglet vu (commande {@code hub}). */
    public static final int OPEN_LAST = 1;
    /** Onglet Donjons (maître des donjons). */
    public static final int OPEN_DUNGEONS = 2;
    /** Onglet Classes (maître des classes). */
    public static final int OPEN_CLASSES = 3;
    /** Onglet Talents (dialogue du maître des classes). */
    public static final int OPEN_TALENTS = 4;
    /** Onglet Quêtes (choix « journal » d'un dialogue). */
    public static final int OPEN_QUESTS = 5;
    /** Onglet Administration (commande {@code admin}, opérateurs). */
    public static final int OPEN_ADMIN = 6;
    private static final int OPEN_MAX = OPEN_ADMIN;

    public static final Type<HubState> TYPE = new Type<>(ArcadiaDungeon.id("hub_state"));
    public static final StreamCodec<FriendlyByteBuf, HubState> CODEC = StreamCodec.of(HubState::write, HubState::read);

    /** État sans rouages ; {@code open} vrai : dernier onglet vu. */
    public HubState(String selectedClass, List<ClassEntry> classes, List<DungeonEntry> dungeons,
                    List<LobbyEntry> lobbies, int current, boolean open) {
        this(selectedClass, classes, dungeons, lobbies, current, open ? OPEN_LAST : OPEN_NONE, 0);
    }

    public HubState {
        if (open < OPEN_NONE || open > OPEN_MAX) {
            throw new IllegalArgumentException("onglet à ouvrir inconnu : " + open);
        }
        classes = List.copyOf(classes);
        dungeons = List.copyOf(dungeons);
        lobbies = List.copyOf(lobbies);
    }

    /** Fiche d'une classe avec la progression du joueur. */
    public record ClassEntry(String id, String nameKey, String descriptionKey, int level, int xpIntoLevel,
                             int xpForNextLevel, int health, int energy, SkillEntry passive, List<SkillEntry> skills) {}

    /** CompÃ©tence ou passif ; coÃ»t et recharge Ã  0 pour un passif. */
    public record SkillEntry(String nameKey, String descriptionKey, int cost, int cooldownTicks) {}

    /** @param recordTicks record personnel, -1 si aucun */
    public record DungeonEntry(String id, String nameKey, String descriptionKey, int minPlayers, int maxPlayers,
                               long recordTicks) {}

    /** @param phase ordinal de {@code RunPhase} */
    public record LobbyEntry(UUID host, String dungeonNameKey, String seed, int phase, int maxPlayers,
                             List<Member> members) {}

    /** @param ready prêt à lancer (l'hôte l'est toujours) */
    public record Member(String name, String classNameKey, boolean ready) {
        public Member(String name, String classNameKey) {
            this(name, classNameKey, false);
        }
    }

    public LobbyEntry currentLobby() {
        return current >= 0 && current < lobbies.size() ? lobbies.get(current) : null;
    }

    @Override
    public Type<HubState> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, HubState state) {
        Wire.text(buf, state.selectedClass);
        Wire.list(buf, state.classes, (b, entry) -> {
            Wire.text(b, entry.id);
            Wire.text(b, entry.nameKey);
            Wire.text(b, entry.descriptionKey);
            b.writeVarInt(entry.level);
            b.writeVarInt(entry.xpIntoLevel);
            b.writeVarInt(entry.xpForNextLevel);
            b.writeVarInt(entry.health);
            b.writeVarInt(entry.energy);
            writeSkill(b, entry.passive);
            Wire.list(b, entry.skills, HubState::writeSkill);
        });
        Wire.list(buf, state.dungeons, (b, entry) -> {
            Wire.text(b, entry.id);
            Wire.text(b, entry.nameKey);
            Wire.text(b, entry.descriptionKey);
            b.writeVarInt(entry.minPlayers);
            b.writeVarInt(entry.maxPlayers);
            b.writeLong(entry.recordTicks);
        });
        Wire.list(buf, state.lobbies, (b, entry) -> {
            b.writeUUID(entry.host);
            Wire.text(b, entry.dungeonNameKey);
            Wire.text(b, entry.seed);
            b.writeVarInt(entry.phase);
            b.writeVarInt(entry.maxPlayers);
            Wire.list(b, entry.members, (m, member) -> {
                Wire.text(m, member.name);
                Wire.text(m, member.classNameKey);
                m.writeBoolean(member.ready);
            });
        });
        buf.writeVarInt(state.current);
        buf.writeByte(state.open);
        buf.writeVarInt(state.coins);
    }

    private static HubState read(FriendlyByteBuf buf) {
        return new HubState(Wire.text(buf),
                Wire.list(buf, b -> new ClassEntry(Wire.text(b), Wire.text(b), Wire.text(b), b.readVarInt(),
                        b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), readSkill(b),
                        Wire.list(b, HubState::readSkill))),
                Wire.list(buf, b -> new DungeonEntry(Wire.text(b), Wire.text(b), Wire.text(b), b.readVarInt(),
                        b.readVarInt(), b.readLong())),
                Wire.list(buf, b -> new LobbyEntry(b.readUUID(), Wire.text(b), Wire.text(b), b.readVarInt(),
                        b.readVarInt(), Wire.list(b, m -> new Member(Wire.text(m), Wire.text(m), m.readBoolean())))),
                buf.readVarInt(), readOpen(buf), readCoins(buf));
    }

    private static int readOpen(FriendlyByteBuf buf) {
        int open = buf.readUnsignedByte();
        if (open > OPEN_MAX) {
            throw new io.netty.handler.codec.DecoderException("Onglet inconnu : " + open);
        }
        return open;
    }

    private static int readCoins(FriendlyByteBuf buf) {
        int coins = buf.readVarInt();
        if (coins < 0 || coins > com.arcadia.dungeon.core.economy.Economy.MAX_BALANCE) {
            throw new io.netty.handler.codec.DecoderException("Rouages hors bornes : " + coins);
        }
        return coins;
    }

    private static void writeSkill(FriendlyByteBuf buf, SkillEntry skill) {
        Wire.text(buf, skill.nameKey);
        Wire.text(buf, skill.descriptionKey);
        buf.writeVarInt(skill.cost);
        buf.writeVarInt(skill.cooldownTicks);
    }

    private static SkillEntry readSkill(FriendlyByteBuf buf) {
        return new SkillEntry(Wire.text(buf), Wire.text(buf), buf.readVarInt(), buf.readVarInt());
    }
}
