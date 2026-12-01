package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * S → C : état des sections Export et Historique (opérateurs seuls) : réponse, export ou import en cours, packs
 * importables, page de l'historique filtrée.
 */
public record ArchiveState(int answer, String message, boolean busy, List<String> packs, List<Row> rows, int page,
                           int pages, int total, List<String> kinds, List<String> authors, String kind,
                           String author) implements CustomPacketPayload {

    public static final int NONE = 0;
    public static final int DONE = 1;
    public static final int STARTED = 2;
    public static final int REFUSED = 3;
    public static final int LIMITED = 4;
    public static final int BUSY = 5;
    public static final int FAILED = 6;

    public static final int MAX_MESSAGE = 256;
    public static final int MAX_STATE = 160;
    public static final int PER_PAGE = 12;

    /** Une modification de l'historique ; avant et après résumés (texte tronqué). */
    public record Row(long id, long time, String author, String kind, String target, String action, String before,
                      String after, boolean undoable) {}

    public static final Type<ArchiveState> TYPE = new Type<>(ArcadiaDungeon.id("archive_state"));
    public static final StreamCodec<FriendlyByteBuf, ArchiveState> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.answer);
                buf.writeUtf(value.message, MAX_MESSAGE);
                buf.writeBoolean(value.busy);
                Wire.list(buf, value.packs, (b, s) -> b.writeUtf(s, ArchiveAction.MAX_NAME));
                if (value.rows.size() > PER_PAGE) {
                    throw new IllegalArgumentException("page trop longue");
                }
                Wire.list(buf, value.rows, (b, row) -> {
                    b.writeVarLong(row.id());
                    b.writeLong(row.time());
                    Wire.text(b, row.author());
                    b.writeUtf(row.kind(), ArchiveAction.MAX_NAME);
                    Wire.text(b, row.target());
                    b.writeUtf(row.action(), ArchiveAction.MAX_NAME);
                    b.writeUtf(row.before(), MAX_STATE);
                    b.writeUtf(row.after(), MAX_STATE);
                    b.writeBoolean(row.undoable());
                });
                buf.writeVarInt(value.page);
                buf.writeVarInt(value.pages);
                buf.writeVarInt(value.total);
                Wire.list(buf, value.kinds, (b, s) -> b.writeUtf(s, ArchiveAction.MAX_NAME));
                Wire.list(buf, value.authors, Wire::text);
                buf.writeUtf(value.kind, ArchiveAction.MAX_NAME);
                Wire.text(buf, value.author);
            },
            buf -> {
                int answer = buf.readVarInt();
                String message = buf.readUtf(MAX_MESSAGE);
                boolean busy = buf.readBoolean();
                List<String> packs = Wire.list(buf, b -> b.readUtf(ArchiveAction.MAX_NAME));
                List<Row> rows = Wire.list(buf, b -> new Row(b.readVarLong(), b.readLong(), Wire.text(b),
                        b.readUtf(ArchiveAction.MAX_NAME), Wire.text(b), b.readUtf(ArchiveAction.MAX_NAME),
                        b.readUtf(MAX_STATE), b.readUtf(MAX_STATE), b.readBoolean()));
                if (rows.size() > PER_PAGE) {
                    throw new DecoderException("page trop longue");
                }
                int page = buf.readVarInt();
                int pages = buf.readVarInt();
                int total = buf.readVarInt();
                List<String> kinds = Wire.list(buf, b -> b.readUtf(ArchiveAction.MAX_NAME));
                List<String> authors = Wire.list(buf, Wire::text);
                return new ArchiveState(answer, message, busy, packs, rows, page, pages, total, kinds, authors,
                        buf.readUtf(ArchiveAction.MAX_NAME), Wire.text(buf));
            });

    @Override
    public Type<ArchiveState> type() {
        return TYPE;
    }
}
