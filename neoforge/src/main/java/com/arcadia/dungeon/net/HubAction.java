package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : une action du hub. Le code d'action reste un entier brut : le serveur le vérifie.
 *
 * @param argument identifiant de classe ou de donjon, ou UUID d'un membre du lobby à rejoindre
 * @param seed     seed saisie (vide : tirée au hasard), seulement pour {@link #CREATE}
 */
public record HubAction(int action, String argument, String seed) implements CustomPacketPayload {

    public static final int SELECT_CLASS = 0;
    public static final int CREATE = 1;
    public static final int JOIN = 2;
    public static final int LEAVE = 3;
    public static final int START = 4;
    /** Bascule « prêt » d'un membre du lobby. */
    public static final int READY = 5;

    public static final Type<HubAction> TYPE = new Type<>(ArcadiaDungeon.id("hub_action"));
    public static final StreamCodec<FriendlyByteBuf, HubAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.action);
                Wire.text(buf, value.argument);
                buf.writeUtf(value.seed, Wire.MAX_SEED);
            },
            buf -> new HubAction(buf.readVarInt(), Wire.text(buf), buf.readUtf(Wire.MAX_SEED)));

    public static HubAction of(int action) {
        return new HubAction(action, "", "");
    }

    @Override
    public Type<HubAction> type() {
        return TYPE;
    }
}
