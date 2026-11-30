package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : une demande sur l'équipement de donjon. Codes bruts : le serveur les vérifie.
 *
 * @param piece numéro de la pièce ({@link #EQUIP}, {@link #DISCARD})
 * @param slot  emplacement ({@link #UNEQUIP})
 */
public record GearAction(int action, int piece, int slot) implements CustomPacketPayload {

    public static final int REQUEST = 0;
    public static final int EQUIP = 1;
    public static final int UNEQUIP = 2;
    public static final int DISCARD = 3;
    /** Les pièces trouvées ont été vues (fin du marquage « nouveau »). */
    public static final int SEEN = 4;

    public static final Type<GearAction> TYPE = new Type<>(ArcadiaDungeon.id("gear_action"));
    public static final StreamCodec<FriendlyByteBuf, GearAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.action);
                buf.writeVarInt(value.piece);
                buf.writeVarInt(value.slot);
            },
            buf -> new GearAction(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

    public static GearAction of(int action) {
        return new GearAction(action, 0, 0);
    }

    @Override
    public Type<GearAction> type() {
        return TYPE;
    }
}
