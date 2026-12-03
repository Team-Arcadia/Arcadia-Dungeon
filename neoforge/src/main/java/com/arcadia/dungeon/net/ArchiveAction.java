package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : sections Export et Historique du menu d'administration (opérateurs). Valeurs brutes, bornées au décodage ;
 * le serveur vérifie la permission, la fréquence, les noms (pas de chemin) et l'élément visé.
 *
 * @param name      nom du pack exporté ou importé
 * @param namespace espace de noms de l'export ({@code arcadia_dungeon} par défaut)
 * @param category  ce qui est exporté (0 tout, 1 butin, 2 ennemis, 3 donjons, 4 quêtes, 5 donjons créés, 6 kits)
 * @param kind      filtre de l'historique par genre (vide : tous)
 * @param author    filtre de l'historique par auteur (vide : tous)
 * @param page      page de l'historique (0 : la plus récente)
 * @param entry     modification à annuler
 */
public record ArchiveAction(int op, String name, String namespace, int category, String kind, String author,
                            int page, long entry) implements CustomPacketPayload {

    public static final int STATE = 0;
    public static final int EXPORT = 1;
    public static final int IMPORT = 2;
    public static final int PAGE = 3;
    public static final int UNDO = 4;

    public static final int CATEGORIES = 8;
    public static final int MAX_NAME = 64;
    public static final int MAX_PAGE = 10_000;

    public static final Type<ArchiveAction> TYPE = new Type<>(ArcadiaDungeon.id("archive_action"));
    public static final StreamCodec<FriendlyByteBuf, ArchiveAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.op);
                buf.writeUtf(value.name, MAX_NAME);
                buf.writeUtf(value.namespace, MAX_NAME);
                buf.writeVarInt(value.category);
                buf.writeUtf(value.kind, MAX_NAME);
                Wire.text(buf, value.author);
                buf.writeVarInt(value.page);
                buf.writeVarLong(value.entry);
            },
            buf -> {
                int op = buf.readVarInt();
                String name = buf.readUtf(MAX_NAME);
                String namespace = buf.readUtf(MAX_NAME);
                int category = buf.readVarInt();
                String kind = buf.readUtf(MAX_NAME);
                String author = Wire.text(buf);
                int page = buf.readVarInt();
                long entry = buf.readVarLong();
                if (op < STATE || op > UNDO || category < 0 || category >= CATEGORIES || page < 0
                        || page > MAX_PAGE || entry < 0) {
                    throw new DecoderException("archive_action hors bornes");
                }
                return new ArchiveAction(op, name, namespace, category, kind, author, page, entry);
            });

    public static ArchiveAction of(int op) {
        return new ArchiveAction(op, "", "", 0, "", "", 0, 0);
    }

    public static ArchiveAction export(String name, String namespace, int category) {
        return new ArchiveAction(EXPORT, name, namespace, category, "", "", 0, 0);
    }

    public static ArchiveAction importPack(String name) {
        return new ArchiveAction(IMPORT, name, "", 0, "", "", 0, 0);
    }

    public static ArchiveAction page(String kind, String author, int page) {
        return new ArchiveAction(PAGE, "", "", 0, kind, author, page, 0);
    }

    public static ArchiveAction undo(long entry) {
        return new ArchiveAction(UNDO, "", "", 0, "", "", 0, entry);
    }

    @Override
    public Type<ArchiveAction> type() {
        return TYPE;
    }
}
