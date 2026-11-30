package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : une demande au marchand. Codes et numéros bruts : le serveur les vérifie (offre, pièce, distance, partie,
 * fonds).
 *
 * @param index numéro de l'offre ({@link #BUY}) ou de la pièce du sac ({@link #SELL})
 * @param stamp nombre d'achats vu par l'écran : la vitrine a changé depuis, l'achat est refusé
 */
public record ShopAction(int action, int index, int stamp) implements CustomPacketPayload {

    public static final int REQUEST = 0;
    public static final int BUY = 1;
    public static final int SELL = 2;

    public static final Type<ShopAction> TYPE = new Type<>(ArcadiaDungeon.id("shop_action"));
    public static final StreamCodec<FriendlyByteBuf, ShopAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.action);
                buf.writeVarInt(value.index);
                buf.writeVarInt(value.stamp);
            },
            buf -> new ShopAction(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

    public static ShopAction request() {
        return new ShopAction(REQUEST, 0, 0);
    }

    @Override
    public Type<ShopAction> type() {
        return TYPE;
    }
}
