package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.ModelLimits;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * S → C : versions précédentes d'un modèle gardées par le serveur (les plus récentes d'abord, {@value #MAX} au
 * plus). Chaque nom est « horodatage-révision ».
 */
public record ModelHistoryList(String id, List<String> stamps) implements CustomPacketPayload {

    public static final int MAX = 16;
    public static final Type<ModelHistoryList> TYPE = new Type<>(ArcadiaDungeon.id("model_history_list"));
    public static final StreamCodec<FriendlyByteBuf, ModelHistoryList> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.id, ModelLimits.MAX_NAME);
                buf.writeByte(value.stamps.size());
                for (String stamp : value.stamps) {
                    buf.writeUtf(stamp, ModelHistoryAsk.MAX_STAMP);
                }
            },
            buf -> {
                String id = buf.readUtf(ModelLimits.MAX_NAME);
                int count = Math.min(MAX, buf.readUnsignedByte());
                List<String> stamps = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    stamps.add(buf.readUtf(ModelHistoryAsk.MAX_STAMP));
                }
                return new ModelHistoryList(id, stamps);
            });

    public ModelHistoryList {
        stamps = List.copyOf(stamps.size() > MAX ? stamps.subList(0, MAX) : stamps);
    }

    @Override
    public Type<ModelHistoryList> type() {
        return TYPE;
    }
}
