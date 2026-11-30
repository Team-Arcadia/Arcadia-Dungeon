package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : une demande sur les talents de la classe choisie. Valeurs brutes : le serveur les vérifie.
 *
 * @param target nœud acheté ({@link #BUY}) ou compétence mise en place ({@link #ASSIGN}), id court
 * @param slot   emplacement actif ({@link #ASSIGN})
 */
public record TalentAction(int action, String target, int slot) implements CustomPacketPayload {

    public static final int REQUEST = 0;
    public static final int BUY = 1;
    public static final int RESET = 2;
    public static final int ASSIGN = 3;

    public static final Type<TalentAction> TYPE = new Type<>(ArcadiaDungeon.id("talent_action"));
    public static final StreamCodec<FriendlyByteBuf, TalentAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.action);
                Wire.text(buf, value.target);
                buf.writeVarInt(value.slot);
            },
            buf -> new TalentAction(buf.readVarInt(), Wire.text(buf), buf.readVarInt()));

    public static TalentAction of(int action) {
        return new TalentAction(action, "", 0);
    }

    @Override
    public Type<TalentAction> type() {
        return TYPE;
    }
}
