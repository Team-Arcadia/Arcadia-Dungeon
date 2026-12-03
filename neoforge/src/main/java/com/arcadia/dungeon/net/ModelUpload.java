package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.ModelLimits;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * C → S : morceau d'un modèle que le staff publie (JSON suivi du PNG, {@link ModelLimits#MAX_CHUNK} octets au plus
 * par morceau), ou demande de retour au modèle par défaut ({@code total} = 0). Gardé par {@code PacketGuard}
 * (limiteur à seau de jetons, puis permission {@code arcadia_dungeon.models.edit}) ; le serveur revalide tout.
 *
 * @param base empreinte ({@link ModelLimits#fingerprint}) de la version publiée dont part ce travail, 0 pour le
 *             modèle par défaut : si elle n'est plus la version du serveur, la publication est refusée (un autre
 *             a publié entre-temps)
 */
public record ModelUpload(String id, int index, int total, int jsonLength, long base, byte[] data)
        implements CustomPacketPayload {

    public static final Type<ModelUpload> TYPE = new Type<>(ArcadiaDungeon.id("model_upload"));
    public static final StreamCodec<FriendlyByteBuf, ModelUpload> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.id, ModelLimits.MAX_NAME);
                buf.writeVarInt(value.index);
                buf.writeVarInt(value.total);
                buf.writeVarInt(value.jsonLength);
                buf.writeLong(value.base);
                buf.writeByteArray(value.data);
            },
            buf -> {
                String id = buf.readUtf(ModelLimits.MAX_NAME);
                int index = buf.readVarInt();
                int total = buf.readVarInt();
                int jsonLength = buf.readVarInt();
                long base = buf.readLong();
                if (!ModelChunk.bounds(index, total, jsonLength)) {
                    throw new DecoderException("model_upload hors bornes");
                }
                return new ModelUpload(id, index, total, jsonLength, base, buf.readByteArray(ModelLimits.MAX_CHUNK));
            });

    @Override
    public Type<ModelUpload> type() {
        return TYPE;
    }

    /** Retour au modèle par défaut. */
    public static ModelUpload reset(String id) {
        return new ModelUpload(id, 0, 0, 0, 0, new byte[0]);
    }

    /** Morceaux d'une publication, à envoyer un par tick au plus. */
    public static List<ModelUpload> split(String id, byte[] json, byte[] png) {
        return split(id, json, png, 0);
    }

    public static List<ModelUpload> split(String id, byte[] json, byte[] png, long base) {
        byte[][] pieces = ModelChunk.pieces(json, png);
        List<ModelUpload> out = new ArrayList<>(pieces.length);
        for (int i = 0; i < pieces.length; i++) {
            out.add(new ModelUpload(id, i, pieces.length, json.length, base, pieces[i]));
        }
        return out;
    }
}
