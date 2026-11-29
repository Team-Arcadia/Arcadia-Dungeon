package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** C → S : le client demande l'état du hub. */
public record HubRequest() implements CustomPacketPayload {

    public static final Type<HubRequest> TYPE = new Type<>(ArcadiaDungeon.id("hub_request"));
    public static final StreamCodec<FriendlyByteBuf, HubRequest> CODEC = StreamCodec.unit(new HubRequest());

    @Override
    public Type<HubRequest> type() {
        return TYPE;
    }
}
