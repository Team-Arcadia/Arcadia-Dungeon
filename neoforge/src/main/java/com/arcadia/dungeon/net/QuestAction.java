package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : une demande sur le journal de quêtes. Valeurs brutes : le serveur les vérifie.
 *
 * @param value quête réclamée ({@link #CLAIM}) ou titre porté ({@link #TITLE}, vide : aucun)
 */
public record QuestAction(int action, String value) implements CustomPacketPayload {

    public static final int REQUEST = 0;
    public static final int CLAIM = 1;
    public static final int TITLE = 2;

    public static final Type<QuestAction> TYPE = new Type<>(ArcadiaDungeon.id("quest_action"));
    public static final StreamCodec<FriendlyByteBuf, QuestAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.action);
                Wire.text(buf, value.value);
            },
            buf -> new QuestAction(buf.readVarInt(), Wire.text(buf)));

    public static QuestAction request() {
        return new QuestAction(REQUEST, "");
    }

    @Override
    public Type<QuestAction> type() {
        return TYPE;
    }
}
