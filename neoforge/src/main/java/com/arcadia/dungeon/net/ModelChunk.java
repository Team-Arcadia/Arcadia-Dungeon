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
 * S → C : morceau d'un modèle publié (JSON suivi du PNG, découpés en morceaux de {@link ModelLimits#MAX_CHUNK}
 * octets au plus), ou retrait du modèle ({@code total} = 0 : retour au modèle par défaut). Le client recolle les
 * morceaux d'une même {@code revision} ; une révision plus récente du même modèle remplace l'assemblage en cours.
 *
 * @param jsonLength octets du JSON dans le flux recollé et décompressé (le reste est le PNG)
 * @param rawLength  0 : flux tel quel ; sinon le flux recollé est compressé (deflate) et se décompresse en
 *                   exactement {@code rawLength} octets (plafonds inchangés : JSON et PNG au plus)
 */
public record ModelChunk(String id, int revision, int index, int total, int jsonLength, int rawLength, byte[] data)
        implements CustomPacketPayload {

    /** Flux non compressé ({@code rawLength} = 0), comme avant la compression. */
    public ModelChunk(String id, int revision, int index, int total, int jsonLength, byte[] data) {
        this(id, revision, index, total, jsonLength, 0, data);
    }

    public static final Type<ModelChunk> TYPE = new Type<>(ArcadiaDungeon.id("model_chunk"));
    public static final StreamCodec<FriendlyByteBuf, ModelChunk> CODEC = StreamCodec.of(ModelChunk::write,
            ModelChunk::read);

    @Override
    public Type<ModelChunk> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, ModelChunk chunk) {
        buf.writeUtf(chunk.id, ModelLimits.MAX_NAME);
        buf.writeVarInt(chunk.revision);
        buf.writeVarInt(chunk.index);
        buf.writeVarInt(chunk.total);
        buf.writeVarInt(chunk.jsonLength);
        buf.writeVarInt(chunk.rawLength);
        buf.writeByteArray(chunk.data);
    }

    private static ModelChunk read(FriendlyByteBuf buf) {
        String id = buf.readUtf(ModelLimits.MAX_NAME);
        int revision = buf.readVarInt();
        int index = buf.readVarInt();
        int total = buf.readVarInt();
        int jsonLength = buf.readVarInt();
        int rawLength = buf.readVarInt();
        if (!bounds(index, total, jsonLength) || rawLength < 0 || rawLength > MAX_RAW
                || rawLength > 0 && jsonLength > rawLength) {
            throw new DecoderException("model_chunk hors bornes");
        }
        return new ModelChunk(id, revision, index, total, jsonLength, rawLength,
                buf.readByteArray(ModelLimits.MAX_CHUNK));
    }

    /** Octets d'un modèle décompressé au plus : les plafonds du JSON et du PNG. */
    public static final int MAX_RAW = ModelLimits.MAX_JSON_BYTES + ModelLimits.MAX_PNG_BYTES;

    /** Bornes communes aux deux sens : rang, nombre de morceaux, taille du JSON. */
    static boolean bounds(int index, int total, int jsonLength) {
        return total >= 0 && total <= ModelLimits.MAX_CHUNKS && index >= 0 && (total == 0 ? index == 0 : index < total)
                && jsonLength >= 0 && jsonLength <= ModelLimits.MAX_JSON_BYTES;
    }

    public static ModelChunk removal(String id, int revision) {
        return new ModelChunk(id, revision, 0, 0, 0, new byte[0]);
    }

    /** Découpe un modèle ; liste non modifiable, partagée entre tous les destinataires. */
    public static List<ModelChunk> split(String id, int revision, byte[] json, byte[] png) {
        byte[][] pieces = pieces(json, png);
        List<ModelChunk> chunks = new ArrayList<>(pieces.length);
        for (int i = 0; i < pieces.length; i++) {
            chunks.add(new ModelChunk(id, revision, i, pieces.length, json.length, pieces[i]));
        }
        return List.copyOf(chunks);
    }

    /** Nombre de morceaux d'un modèle (au moins un). */
    public static int count(byte[] json, byte[] png) {
        return Math.max(1, (json.length + png.length + ModelLimits.MAX_CHUNK - 1) / ModelLimits.MAX_CHUNK);
    }

    /** Un seul morceau, découpé au moment de l'envoi (rien n'est gardé en double). */
    public static ModelChunk piece(String id, int revision, byte[] json, byte[] png, int index) {
        int size = json.length + png.length;
        int from = index * ModelLimits.MAX_CHUNK;
        byte[] piece = new byte[Math.max(0, Math.min(ModelLimits.MAX_CHUNK, size - from))];
        int fromJson = Math.min(piece.length, Math.max(0, json.length - from));
        if (fromJson > 0) {
            System.arraycopy(json, from, piece, 0, fromJson);
        }
        if (piece.length > fromJson) {
            System.arraycopy(png, from + fromJson - json.length, piece, fromJson, piece.length - fromJson);
        }
        return new ModelChunk(id, revision, index, count(json, png), json.length, piece);
    }

    /** Nombre de morceaux d'un flux de {@code length} octets (au moins un). */
    public static int count(int length) {
        return Math.max(1, (length + ModelLimits.MAX_CHUNK - 1) / ModelLimits.MAX_CHUNK);
    }

    /**
     * Un seul morceau d'un modèle, découpé au moment de l'envoi dans son flux compressé ({@code packed}) ; sans flux
     * compressé ({@code null}), le modèle part tel quel.
     */
    public static ModelChunk piece(String id, int revision, byte[] json, byte[] png, byte[] packed, int index) {
        if (packed == null) {
            return piece(id, revision, json, png, index);
        }
        int from = Math.min(packed.length, index * ModelLimits.MAX_CHUNK);
        return new ModelChunk(id, revision, index, count(packed.length), json.length, json.length + png.length,
                java.util.Arrays.copyOfRange(packed, from, Math.min(packed.length, from + ModelLimits.MAX_CHUNK)));
    }

    /** JSON puis PNG, en morceaux de {@link ModelLimits#MAX_CHUNK} octets au plus (au moins un). */
    static byte[][] pieces(byte[] json, byte[] png) {
        int size = json.length + png.length;
        int total = Math.max(1, (size + ModelLimits.MAX_CHUNK - 1) / ModelLimits.MAX_CHUNK);
        byte[][] out = new byte[total][];
        for (int i = 0; i < total; i++) {
            int from = i * ModelLimits.MAX_CHUNK;
            byte[] piece = new byte[Math.min(ModelLimits.MAX_CHUNK, size - from)];
            for (int k = 0; k < piece.length; k++) {
                int at = from + k;
                piece[k] = at < json.length ? json[at] : png[at - json.length];
            }
            out[i] = piece;
        }
        return out;
    }

    /**
     * Assemblage des morceaux d'un modèle, d'un côté comme de l'autre : plafonné en nombre de morceaux et en octets,
     * il ne garde jamais plus qu'un modèle aux plafonds.
     */
    public static final class Assembly {
        private final byte[][] parts;
        private final int jsonLength;
        private final int rawLength;
        private int count;
        private int bytes;

        public Assembly(int total, int jsonLength) {
            this(total, jsonLength, 0);
        }

        /** {@code rawLength} > 0 : le flux recollé est compressé et rend ce nombre d'octets. */
        public Assembly(int total, int jsonLength, int rawLength) {
            this.parts = new byte[total][];
            this.jsonLength = jsonLength;
            this.rawLength = rawLength;
        }

        public boolean matches(int total, int jsonLength) {
            return matches(total, jsonLength, 0);
        }

        public boolean matches(int total, int jsonLength, int rawLength) {
            return parts.length == total && this.jsonLength == jsonLength && this.rawLength == rawLength;
        }

        /** Ajoute un morceau ; faux si l'ensemble dépasse les plafonds (l'assemblage est alors à jeter). */
        public boolean add(int index, byte[] data) {
            if (index < 0 || index >= parts.length || data.length > ModelLimits.MAX_CHUNK) {
                return false;
            }
            if (parts[index] == null) {
                parts[index] = data;
                count++;
                bytes += data.length;
            }
            return bytes <= ModelLimits.MAX_JSON_BYTES + ModelLimits.MAX_PNG_BYTES;
        }

        public boolean complete() {
            return count == parts.length;
        }

        /** JSON et PNG recollés, ou {@code null} si les tailles annoncées ne tiennent pas. */
        public byte[][] finish() {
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
                all = com.arcadia.dungeon.core.sync.SyncPack.unpack(all, rawLength, MAX_RAW);
                if (all == null) {
                    return null;
                }
            }
            if (jsonLength > all.length || all.length - jsonLength > ModelLimits.MAX_PNG_BYTES) {
                return null;
            }
            byte[] json = java.util.Arrays.copyOfRange(all, 0, jsonLength);
            byte[] png = java.util.Arrays.copyOfRange(all, jsonLength, all.length);
            return new byte[][] {json, png};
        }
    }
}
