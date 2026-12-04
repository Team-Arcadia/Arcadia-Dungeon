package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.model.ModelLimits;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.Arrays;

/**
 * S → C : morceau d'un effet publié (découpé comme un clip, {@link AnimSync.Assembly} pour le recoller), ou retrait
 * de l'effet ({@code total} = 0 : l'effet livré revient s'il existe). {@code rawLength} > 0 : flux compressé qui se
 * décompresse en exactement ce nombre d'octets.
 */
public record FxSync(String id, int index, int total, int rawLength, byte[] data) implements CustomPacketPayload {

    public static final Type<FxSync> TYPE = new Type<>(ArcadiaDungeon.id("fx_sync"));
    public static final StreamCodec<FriendlyByteBuf, FxSync> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.id, FxEffectLimits.MAX_ENTRY);
                buf.writeVarInt(value.index);
                buf.writeVarInt(value.total);
                buf.writeVarInt(value.rawLength);
                buf.writeByteArray(value.data);
            },
            buf -> {
                String id = buf.readUtf(FxEffectLimits.MAX_ENTRY);
                int index = buf.readVarInt();
                int total = buf.readVarInt();
                int rawLength = buf.readVarInt();
                if (!AnimSync.bounds(index, total) || rawLength < 0 || rawLength > FxEffectLimits.MAX_JSON_BYTES) {
                    throw new DecoderException("fx_sync hors bornes");
                }
                return new FxSync(id, index, total, rawLength, buf.readByteArray(ModelLimits.MAX_CHUNK));
            });

    @Override
    public Type<FxSync> type() {
        return TYPE;
    }

    public static FxSync removal(String id) {
        return new FxSync(id, 0, 0, 0, new byte[0]);
    }

    /** Un morceau, pris dans le flux compressé quand il existe ({@code packed} nul : l'effet part tel quel). */
    public static FxSync piece(String id, byte[] json, byte[] packed, int index) {
        byte[] source = packed == null ? json : packed;
        int from = Math.min(source.length, index * ModelLimits.MAX_CHUNK);
        return new FxSync(id, index, AnimSync.count(source), packed == null ? 0 : json.length,
                Arrays.copyOfRange(source, from, Math.min(source.length, from + ModelLimits.MAX_CHUNK)));
    }
}
