package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** C → S : ordre au familier du Chasseur ({@link #ATTACK} le mob visé, {@link #RECALL}), jugé par le serveur. */
public record FamiliarCommand(int action) implements CustomPacketPayload {

    public static final int ATTACK = 0;
    public static final int RECALL = 1;

    public static final Type<FamiliarCommand> TYPE = new Type<>(ArcadiaDungeon.id("familiar_command"));
    public static final StreamCodec<FriendlyByteBuf, FamiliarCommand> CODEC = StreamCodec.of(
            (buf, value) -> buf.writeByte(value.action), buf -> new FamiliarCommand(buf.readByte()));

    @Override
    public Type<FamiliarCommand> type() {
        return TYPE;
    }
}
