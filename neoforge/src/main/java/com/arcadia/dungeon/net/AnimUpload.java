package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * C → S : morceau d'un clip d'animation que le staff publie ({@link ModelLimits#MAX_CHUNK} octets au plus par
 * morceau, {@link AnimSync#MAX_CHUNKS} morceaux au plus), ou retrait du clip ({@code total} = 0 : retour au clip par
 * défaut ou au code). Gardé par {@code PacketGuard} (limiteur d'un morceau par tick, puis permission
 * {@code arcadia_dungeon.models.edit}) ; le serveur revalide tout.
 */
public record AnimUpload(String model, String state, int index, int total, byte[] data)
        implements CustomPacketPayload {

    public static final Type<AnimUpload> TYPE = new Type<>(ArcadiaDungeon.id("anim_upload"));
    public static final StreamCodec<FriendlyByteBuf, AnimUpload> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.model, ModelLimits.MAX_NAME);
                buf.writeUtf(value.state, AnimJson.MAX_STATE_NAME);
                buf.writeVarInt(value.index);
                buf.writeVarInt(value.total);
                buf.writeByteArray(value.data);
            },
            buf -> {
                String model = buf.readUtf(ModelLimits.MAX_NAME);
                String state = buf.readUtf(AnimJson.MAX_STATE_NAME);
                int index = buf.readVarInt();
                int total = buf.readVarInt();
                if (!AnimSync.bounds(index, total)) {
                    throw new DecoderException("anim_upload hors bornes");
                }
                return new AnimUpload(model, state, index, total, buf.readByteArray(ModelLimits.MAX_CHUNK));
            });

    @Override
    public Type<AnimUpload> type() {
        return TYPE;
    }

    /** Retrait du clip publié. */
    public static AnimUpload reset(String model, String state) {
        return new AnimUpload(model, state, 0, 0, new byte[0]);
    }

    /** Morceaux d'une publication, à envoyer un par tick au plus. */
    public static List<AnimUpload> split(String model, String state, byte[] json) {
        byte[][] pieces = AnimSync.pieces(json);
        List<AnimUpload> out = new ArrayList<>(pieces.length);
        for (int i = 0; i < pieces.length; i++) {
            out.add(new AnimUpload(model, state, i, pieces.length, pieces[i]));
        }
        return out;
    }
}
