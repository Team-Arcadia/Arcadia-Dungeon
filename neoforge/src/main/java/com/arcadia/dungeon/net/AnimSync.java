package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * S → C : morceau d'un clip d'animation publié (JSON découpé en morceaux de {@link ModelLimits#MAX_CHUNK} octets au
 * plus), ou retrait du clip ({@code total} = 0 : l'état revient au clip par défaut ou au code). Les morceaux d'un
 * clip se suivent dans l'ordre ; le morceau de rang 0 recommence l'assemblage. {@code rawLength} > 0 : le flux
 * recollé est compressé (deflate) et se décompresse en exactement ce nombre d'octets (même plafond qu'un clip).
 */
public record AnimSync(String model, String state, int index, int total, int rawLength, byte[] data)
        implements CustomPacketPayload {

    /** Flux non compressé ({@code rawLength} = 0). */
    public AnimSync(String model, String state, int index, int total, byte[] data) {
        this(model, state, index, total, 0, data);
    }

    /** Morceaux d'un clip au plus : {@code ceil(MAX_JSON_BYTES / MAX_CHUNK)}. */
    public static final int MAX_CHUNKS = (AnimJson.MAX_JSON_BYTES + ModelLimits.MAX_CHUNK - 1) / ModelLimits.MAX_CHUNK;

    public static final Type<AnimSync> TYPE = new Type<>(ArcadiaDungeon.id("anim_sync"));
    public static final StreamCodec<FriendlyByteBuf, AnimSync> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.model, ModelLimits.MAX_NAME);
                buf.writeUtf(value.state, AnimJson.MAX_STATE_NAME);
                buf.writeVarInt(value.index);
                buf.writeVarInt(value.total);
                buf.writeVarInt(value.rawLength);
                buf.writeByteArray(value.data);
            },
            buf -> {
                String model = buf.readUtf(ModelLimits.MAX_NAME);
                String state = buf.readUtf(AnimJson.MAX_STATE_NAME);
                int index = buf.readVarInt();
                int total = buf.readVarInt();
                int rawLength = buf.readVarInt();
                if (!bounds(index, total) || rawLength < 0 || rawLength > AnimJson.MAX_JSON_BYTES) {
                    throw new DecoderException("anim_sync hors bornes");
                }
                return new AnimSync(model, state, index, total, rawLength, buf.readByteArray(ModelLimits.MAX_CHUNK));
            });

    @Override
    public Type<AnimSync> type() {
        return TYPE;
    }

    /** Bornes communes aux deux sens : rang et nombre de morceaux. */
    static boolean bounds(int index, int total) {
        return total >= 0 && total <= MAX_CHUNKS && index >= 0 && (total == 0 ? index == 0 : index < total);
    }

    public static AnimSync removal(String model, String state) {
        return new AnimSync(model, state, 0, 0, new byte[0]);
    }

    /** Découpe un clip ; liste non modifiable, partagée entre tous les destinataires. */
    public static List<AnimSync> split(String model, String state, byte[] json) {
        byte[][] pieces = pieces(json);
        List<AnimSync> chunks = new ArrayList<>(pieces.length);
        for (int i = 0; i < pieces.length; i++) {
            chunks.add(new AnimSync(model, state, i, pieces.length, pieces[i]));
        }
        return List.copyOf(chunks);
    }

    /** Nombre de morceaux d'un clip (au moins un). */
    public static int count(byte[] json) {
        return Math.max(1, (json.length + ModelLimits.MAX_CHUNK - 1) / ModelLimits.MAX_CHUNK);
    }

    /** Un seul morceau, découpé au moment de l'envoi (rien n'est gardé en double). */
    public static AnimSync piece(String model, String state, byte[] json, int index) {
        int from = Math.min(json.length, index * ModelLimits.MAX_CHUNK);
        return new AnimSync(model, state, index, count(json),
                Arrays.copyOfRange(json, from, Math.min(json.length, from + ModelLimits.MAX_CHUNK)));
    }

    /** Un seul morceau, pris dans le flux compressé du clip ({@code packed} nul : le clip part tel quel). */
    public static AnimSync piece(String model, String state, byte[] json, byte[] packed, int index) {
        if (packed == null) {
            return piece(model, state, json, index);
        }
        int from = Math.min(packed.length, index * ModelLimits.MAX_CHUNK);
        return new AnimSync(model, state, index, count(packed), json.length,
                Arrays.copyOfRange(packed, from, Math.min(packed.length, from + ModelLimits.MAX_CHUNK)));
    }

    /** Morceaux de {@link ModelLimits#MAX_CHUNK} octets au plus (au moins un). */
    static byte[][] pieces(byte[] json) {
        int total = Math.max(1, (json.length + ModelLimits.MAX_CHUNK - 1) / ModelLimits.MAX_CHUNK);
        byte[][] out = new byte[total][];
        for (int i = 0; i < total; i++) {
            int from = i * ModelLimits.MAX_CHUNK;
            out[i] = Arrays.copyOfRange(json, from, Math.min(json.length, from + ModelLimits.MAX_CHUNK));
        }
        return out;
    }

    /**
     * Assemblage des morceaux d'un clip, d'un côté comme de l'autre : plafonné en nombre de morceaux et en octets, il
     * ne garde jamais plus qu'un clip au plafond.
     */
    public static final class Assembly {
        private final byte[][] parts;
        private final int rawLength;
        private int count;
        private int bytes;

        public Assembly(int total) {
            this(total, 0);
        }

        /** {@code rawLength} > 0 : le flux recollé est compressé et rend ce nombre d'octets. */
        public Assembly(int total, int rawLength) {
            this.parts = new byte[Math.max(0, Math.min(total, MAX_CHUNKS))][];
            this.rawLength = rawLength;
        }

        public boolean matches(int total) {
            return matches(total, 0);
        }

        public boolean matches(int total, int rawLength) {
            return parts.length == total && this.rawLength == rawLength;
        }

        /** Ajoute un morceau ; faux si l'ensemble dépasse le plafond (l'assemblage est alors à jeter). */
        public boolean add(int index, byte[] data) {
            if (index < 0 || index >= parts.length || data.length > ModelLimits.MAX_CHUNK) {
                return false;
            }
            if (parts[index] == null) {
                parts[index] = data;
                count++;
                bytes += data.length;
            }
            return bytes <= AnimJson.MAX_JSON_BYTES;
        }

        public boolean complete() {
            return count == parts.length;
        }

        /** JSON recollé, ou {@code null} tant qu'il manque un morceau. */
        public byte[] finish() {
            if (!complete()) {
                return null;
            }
            byte[] all = new byte[bytes];
            int at = 0;
            for (byte[] part : parts) {
                System.arraycopy(part, 0, all, at, part.length);
                at += part.length;
            }
            if (rawLength > 0) {
                return com.arcadia.dungeon.core.sync.SyncPack.unpack(all, rawLength, AnimJson.MAX_JSON_BYTES);
            }
            return all;
        }
    }
}
