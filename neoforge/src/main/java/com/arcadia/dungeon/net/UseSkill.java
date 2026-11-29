package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** C → S : utiliser la compétence d'un emplacement (0 ou 1, vérifié par le serveur). */
public record UseSkill(int slot) implements CustomPacketPayload {

    public static final Type<UseSkill> TYPE = new Type<>(ArcadiaDungeon.id("use_skill"));
    public static final StreamCodec<FriendlyByteBuf, UseSkill> CODEC = StreamCodec.of(
            (buf, value) -> buf.writeVarInt(value.slot), buf -> new UseSkill(buf.readVarInt()));

    @Override
    public Type<UseSkill> type() {
        return TYPE;
    }
}
