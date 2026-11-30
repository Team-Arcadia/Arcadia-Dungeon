package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.GearPiece;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * S → C : le message {@code RunResult} du réseau (nommé ainsi pour ne pas le confondre avec le bilan de
 * {@code core.run}) : résultat, durée, record, expérience, objets, butin d'équipement de la partie.
 *
 * @param outcome      ordinal de {@code Outcome}
 * @param previousBest record avant la partie en ticks, -1 si aucun
 * @param coins        rouages gagnés
 */
public record RunResultPayload(String dungeonId, String dungeonNameKey, String seed, int outcome,
                               long durationTicks, int roomsCleared, int roomsTotal, String classNameKey, int xp,
                               int levelBefore, int levelAfter, long previousBest, boolean newRecord,
                               List<Item> items, List<GearPiece> loot, int coins) implements CustomPacketPayload {

    public static final Type<RunResultPayload> TYPE = new Type<>(ArcadiaDungeon.id("run_result"));
    public static final StreamCodec<FriendlyByteBuf, RunResultPayload> CODEC =
            StreamCodec.of(RunResultPayload::write, RunResultPayload::read);

    /** Résultat sans rouages gagnés. */
    public RunResultPayload(String dungeonId, String dungeonNameKey, String seed, int outcome, long durationTicks,
                            int roomsCleared, int roomsTotal, String classNameKey, int xp, int levelBefore,
                            int levelAfter, long previousBest, boolean newRecord, List<Item> items, List<GearPiece> loot) {
        this(dungeonId, dungeonNameKey, seed, outcome, durationTicks, roomsCleared, roomsTotal, classNameKey, xp,
                levelBefore, levelAfter, previousBest, newRecord, items, loot, 0);
    }

    public RunResultPayload {
        if (coins < 0 || coins > com.arcadia.dungeon.core.economy.Economy.MAX_BALANCE) {
            throw new IllegalArgumentException("rouages hors bornes : " + coins);
        }
        items = List.copyOf(items);
        loot = List.copyOf(loot);
    }

    /** @param item identifiant de l'objet */
    public record Item(String item, int count) {}

    @Override
    public Type<RunResultPayload> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, RunResultPayload result) {
        Wire.text(buf, result.dungeonId);
        Wire.text(buf, result.dungeonNameKey);
        Wire.text(buf, result.seed);
        buf.writeVarInt(result.outcome);
        buf.writeVarLong(result.durationTicks);
        buf.writeVarInt(result.roomsCleared);
        buf.writeVarInt(result.roomsTotal);
        Wire.text(buf, result.classNameKey);
        buf.writeVarInt(result.xp);
        buf.writeVarInt(result.levelBefore);
        buf.writeVarInt(result.levelAfter);
        buf.writeLong(result.previousBest);
        buf.writeBoolean(result.newRecord);
        Wire.list(buf, result.items, (b, item) -> {
            Wire.text(b, item.item);
            b.writeVarInt(item.count);
        });
        Wire.list(buf, result.loot, GearWire::write);
        buf.writeVarInt(result.coins);
    }

    private static RunResultPayload read(FriendlyByteBuf buf) {
        return new RunResultPayload(Wire.text(buf), Wire.text(buf), Wire.text(buf), buf.readVarInt(),
                buf.readVarLong(), buf.readVarInt(), buf.readVarInt(), Wire.text(buf), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readLong(), buf.readBoolean(),
                Wire.list(buf, b -> new Item(Wire.text(b), b.readVarInt())), Wire.list(buf, GearWire::read),
                coins(buf.readVarInt()));
    }

    private static int coins(int value) {
        if (value < 0 || value > com.arcadia.dungeon.core.economy.Economy.MAX_BALANCE) {
            throw new io.netty.handler.codec.DecoderException("Rouages hors bornes : " + value);
        }
        return value;
    }
}
