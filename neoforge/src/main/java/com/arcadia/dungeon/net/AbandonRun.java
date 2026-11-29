package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** C → S : abandon de la partie en cours. */
public record AbandonRun() implements CustomPacketPayload {

    public static final Type<AbandonRun> TYPE = new Type<>(ArcadiaDungeon.id("abandon_run"));
    public static final StreamCodec<FriendlyByteBuf, AbandonRun> CODEC = StreamCodec.unit(new AbandonRun());

    @Override
    public Type<AbandonRun> type() {
        return TYPE;
    }
}
