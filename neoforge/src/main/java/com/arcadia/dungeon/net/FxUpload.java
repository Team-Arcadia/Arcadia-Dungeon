package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.model.ModelLimits;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * C → S : morceau d'un effet en données que le staff publie ({@link ModelLimits#MAX_CHUNK} octets au plus par
 * morceau, {@link AnimSync#MAX_CHUNKS} morceaux au plus : même plafond qu'un clip), ou retrait de l'effet publié
 * ({@code total} = 0 : l'effet livré revient s'il existe). Gardé par {@code PacketGuard} (limiteur d'un morceau par
 * tick, puis permission {@code arcadia_dungeon.models.edit}) ; le serveur revalide tout.
 */
public record FxUpload(String id, int index, int total, byte[] data) implements CustomPacketPayload {

    public static final Type<FxUpload> TYPE = new Type<>(ArcadiaDungeon.id("fx_upload"));
    public static final StreamCodec<FriendlyByteBuf, FxUpload> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.id, FxEffectLimits.MAX_ENTRY);
                buf.writeVarInt(value.index);
                buf.writeVarInt(value.total);
                buf.writeByteArray(value.data);
            },
            buf -> {
                String id = buf.readUtf(FxEffectLimits.MAX_ENTRY);
                int index = buf.readVarInt();
                int total = buf.readVarInt();
                if (!AnimSync.bounds(index, total)) {
                    throw new DecoderException("fx_upload hors bornes");
                }
                return new FxUpload(id, index, total, buf.readByteArray(ModelLimits.MAX_CHUNK));
            });

    @Override
    public Type<FxUpload> type() {
        return TYPE;
    }

    /** Retrait de l'effet publié. */
    public static FxUpload reset(String id) {
        return new FxUpload(id, 0, 0, new byte[0]);
    }

    /** Morceaux d'une publication, à envoyer un par tick au plus. */
    public static List<FxUpload> split(String id, byte[] json) {
        byte[][] pieces = AnimSync.pieces(json);
        List<FxUpload> out = new ArrayList<>(pieces.length);
        for (int i = 0; i < pieces.length; i++) {
            out.add(new FxUpload(id, i, pieces.length, pieces[i]));
        }
        return out;
    }
}
