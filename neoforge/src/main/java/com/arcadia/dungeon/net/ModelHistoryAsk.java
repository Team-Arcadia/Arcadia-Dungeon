package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.ModelLimits;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : historique d'un modèle (Atelier). {@code stamp} vide : demande la liste des versions gardées ; sinon
 * demande la restauration de cette version (republiée comme une publication). Deux chaînes bornées, rien d'autre.
 */
public record ModelHistoryAsk(String id, String stamp) implements CustomPacketPayload {

    public static final int MAX_STAMP = 40;
    public static final Type<ModelHistoryAsk> TYPE = new Type<>(ArcadiaDungeon.id("model_history_ask"));
    public static final StreamCodec<FriendlyByteBuf, ModelHistoryAsk> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.id, ModelLimits.MAX_NAME);
                buf.writeUtf(value.stamp, MAX_STAMP);
            },
            buf -> new ModelHistoryAsk(buf.readUtf(ModelLimits.MAX_NAME), buf.readUtf(MAX_STAMP)));

    /** Forme d'un nom de version : horodatage en millisecondes, tiret, révision. */
    public static boolean validStamp(String stamp) {
        return stamp.matches("[0-9]{1,20}-[0-9]{1,10}");
    }

    @Override
    public Type<ModelHistoryAsk> type() {
        return TYPE;
    }
}
