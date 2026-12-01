package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : une demande à l'écran de butin d'un coffre de donjon. Codes bruts : le serveur vérifie la partie, le coffre,
 * la distance et l'objet ({@link com.arcadia.dungeon.gear.ChestLootService}).
 *
 * @param pos   position du coffre ({@link net.minecraft.core.BlockPos#asLong})
 * @param entry numéro de l'objet ({@link #TAKE})
 */
public record ChestLootAction(long pos, int action, int entry) implements CustomPacketPayload {

    public static final int TAKE = 0;
    public static final int TAKE_ALL = 1;
    /** Écran fermé : ce qui reste reste au coffre pour ce joueur. */
    public static final int CLOSE = 2;

    public static final Type<ChestLootAction> TYPE = new Type<>(ArcadiaDungeon.id("chest_loot_action"));
    public static final StreamCodec<FriendlyByteBuf, ChestLootAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeLong(value.pos);
                buf.writeByte(value.action);
                buf.writeVarInt(value.entry);
            },
            buf -> new ChestLootAction(buf.readLong(), buf.readUnsignedByte(), buf.readVarInt()));

    @Override
    public Type<ChestLootAction> type() {
        return TYPE;
    }
}
