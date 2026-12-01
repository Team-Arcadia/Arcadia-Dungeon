package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import com.arcadia.dungeon.core.gear.ChestTableRoller;
import com.arcadia.dungeon.core.gear.Rarity;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * S → C : état de l'écran Butin (opérateurs seuls) : réponse à la dernière demande, tables (JSON compact et source),
 * modèles de pièces, donjons, et le résultat de la dernière simulation.
 */
public record LootAdminState(int answer, String message, List<TableRef> tables, List<GearRef> gear,
                             List<String> dungeons, Simulation simulation) implements CustomPacketPayload {

    public static final int NONE = 0;
    public static final int SAVED = 1;
    public static final int REFUSED = 2;
    public static final int LIMITED = 3;
    public static final int FAILED = 4;
    public static final int SIMULATED = 5;

    /** Table du datapack seul, du monde seul, du monde à la place du pack, du pack retirée par le monde. */
    public static final int PACK = 0;
    public static final int WORLD = 1;
    public static final int MODIFIED = 2;
    public static final int REMOVED = 3;

    public static final int MAX_MESSAGE = 256;

    public record TableRef(String id, int source, String json) {}

    public record GearRef(String id, int slot) {}

    public record Count(String id, int count) {}

    public record Simulation(String table, int style, int depth, int players, String dungeon, int opened,
                             List<Integer> rarities, List<Count> objects, int coinsMin, int coinsMax, long coinsTotal,
                             long xpTotal, int empty) {

        public static Simulation of(String table, int style, int depth, int players, String dungeon,
                                    ChestTableRoller.Distribution d) {
            List<Integer> rarities = new java.util.ArrayList<>();
            for (int n : d.rarities()) {
                rarities.add(n);
            }
            List<Count> objects = d.objects().entrySet().stream().map(e -> new Count(e.getKey(), e.getValue()))
                    .toList();
            return new Simulation(table, style, depth, players, dungeon, d.opened(), rarities, objects,
                    d.coinsMin(), d.coinsMax(), d.coinsTotal(), d.xpTotal(), d.empty());
        }

        public int pieces() {
            return rarities.stream().mapToInt(Integer::intValue).sum();
        }
    }

    public static final Type<LootAdminState> TYPE = new Type<>(ArcadiaDungeon.id("loot_admin_state"));
    public static final StreamCodec<FriendlyByteBuf, LootAdminState> CODEC = StreamCodec.of(
            LootAdminState::write, LootAdminState::read);

    private static void write(FriendlyByteBuf buf, LootAdminState value) {
        buf.writeVarInt(value.answer);
        buf.writeUtf(value.message, MAX_MESSAGE);
        Wire.list(buf, value.tables, (b, t) -> {
            Wire.text(b, t.id());
            b.writeVarInt(t.source());
            b.writeUtf(t.json(), ChestTableJson.MAX_JSON);
        });
        Wire.list(buf, value.gear, (b, g) -> {
            Wire.text(b, g.id());
            b.writeVarInt(g.slot());
        });
        Wire.list(buf, value.dungeons, Wire::text);
        buf.writeBoolean(value.simulation != null);
        if (value.simulation != null) {
            writeSimulation(buf, value.simulation);
        }
    }

    static void writeSimulation(FriendlyByteBuf buf, Simulation s) {
        {
            Wire.text(buf, s.table());
            buf.writeVarInt(s.style());
            buf.writeVarInt(s.depth());
            buf.writeVarInt(s.players());
            Wire.text(buf, s.dungeon());
            buf.writeVarInt(s.opened());
            Wire.list(buf, s.rarities(), FriendlyByteBuf::writeVarInt);
            Wire.list(buf, s.objects(), (b, c) -> {
                Wire.text(b, c.id());
                b.writeVarInt(c.count());
            });
            buf.writeVarInt(s.coinsMin());
            buf.writeVarInt(s.coinsMax());
            buf.writeVarLong(s.coinsTotal());
            buf.writeVarLong(s.xpTotal());
            buf.writeVarInt(s.empty());
        }
    }

    private static LootAdminState read(FriendlyByteBuf buf) {
        int answer = buf.readVarInt();
        String message = buf.readUtf(MAX_MESSAGE);
        List<TableRef> tables = Wire.list(buf, b -> new TableRef(Wire.text(b), b.readVarInt(),
                b.readUtf(ChestTableJson.MAX_JSON)));
        List<GearRef> gear = Wire.list(buf, b -> new GearRef(Wire.text(b), b.readVarInt()));
        List<String> dungeons = Wire.list(buf, Wire::text);
        Simulation simulation = buf.readBoolean() ? readSimulation(buf) : null;
        return new LootAdminState(answer, message, tables, gear, dungeons, simulation);
    }

    static Simulation readSimulation(FriendlyByteBuf buf) {
        String table = Wire.text(buf);
        int style = buf.readVarInt();
        int depth = buf.readVarInt();
        int players = buf.readVarInt();
        String dungeon = Wire.text(buf);
        int opened = buf.readVarInt();
        List<Integer> rarities = Wire.list(buf, FriendlyByteBuf::readVarInt);
        if (rarities.size() != Rarity.values().length) {
            throw new DecoderException("raretés : " + rarities.size());
        }
        List<Count> objects = Wire.list(buf, b -> new Count(Wire.text(b), b.readVarInt()));
        return new Simulation(table, style, depth, players, dungeon, opened, rarities, objects,
                buf.readVarInt(), buf.readVarInt(), buf.readVarLong(), buf.readVarLong(), buf.readVarInt());
    }

    @Override
    public Type<LootAdminState> type() {
        return TYPE;
    }
}
