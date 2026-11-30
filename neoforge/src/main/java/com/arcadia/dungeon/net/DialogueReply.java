package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : réponse du joueur au dialogue en cours. Numéros bruts : le serveur vérifie la session, le choix (parmi ceux
 * montrés, conditions revues), la distance au personnage et la partie.
 *
 * @param index choix ({@link #CHOOSE}, rang parmi les choix montrés) ou préférence ({@link #DIRECT}, 0 ou 1)
 */
public record DialogueReply(int action, int index, int session) implements CustomPacketPayload {

    public static final int NEXT = 0;
    public static final int CHOOSE = 1;
    public static final int CLOSE = 2;
    public static final int DIRECT = 3;

    public static final Type<DialogueReply> TYPE = new Type<>(ArcadiaDungeon.id("dialogue_reply"));
    public static final StreamCodec<FriendlyByteBuf, DialogueReply> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.action);
                buf.writeVarInt(value.index);
                buf.writeVarInt(value.session);
            },
            buf -> new DialogueReply(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<DialogueReply> type() {
        return TYPE;
    }
}
