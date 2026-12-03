package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.sync.SyncManifest;
import com.arcadia.dungeon.core.sync.SyncPack;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * S → C : une page du manifeste des modèles et clips publiés (clé, empreinte SHA-256, taille). Envoyé à la connexion
 * et après une relecture, à la place des contenus eux-mêmes : le client répond par {@link ModelWant} avec ce qu'il
 * n'a ni appliqué ni en cache. Chaque page se traite seule. Bornes vérifiées au décodage.
 */
public record ModelManifest(int page, int pages, List<SyncManifest.Item> items) implements CustomPacketPayload {

    public static final Type<ModelManifest> TYPE = new Type<>(ArcadiaDungeon.id("model_manifest"));
    public static final StreamCodec<FriendlyByteBuf, ModelManifest> CODEC = StreamCodec.of(ModelManifest::write,
            ModelManifest::read);

    @Override
    public Type<ModelManifest> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, ModelManifest manifest) {
        buf.writeVarInt(manifest.page);
        buf.writeVarInt(manifest.pages);
        buf.writeVarInt(manifest.items.size());
        for (SyncManifest.Item item : manifest.items) {
            buf.writeUtf(item.key(), SyncManifest.MAX_KEY);
            buf.writeBytes(java.util.HexFormat.of().parseHex(item.sha()));
            buf.writeVarInt(item.size());
        }
    }

    private static ModelManifest read(FriendlyByteBuf buf) {
        int page = buf.readVarInt();
        int pages = buf.readVarInt();
        int count = buf.readVarInt();
        if (pages < 1 || pages > SyncManifest.MAX_PAGES || page < 0 || page >= pages || count < 0
                || count > SyncManifest.PAGE) {
            throw new DecoderException("model_manifest hors bornes");
        }
        List<SyncManifest.Item> items = new ArrayList<>(count);
        byte[] sha = new byte[SyncPack.SHA_BYTES];
        for (int i = 0; i < count; i++) {
            String key = buf.readUtf(SyncManifest.MAX_KEY);
            buf.readBytes(sha);
            int size = buf.readVarInt();
            if (!SyncManifest.validKey(key) || size < 1
                    || size > ModelLimits.MAX_JSON_BYTES + ModelLimits.MAX_PNG_BYTES) {
                throw new DecoderException("model_manifest : entrée hors bornes");
            }
            items.add(new SyncManifest.Item(key, SyncPack.hex(sha), size));
        }
        return new ModelManifest(page, pages, List.copyOf(items));
    }

    /** Les pages d'un manifeste entier (au moins une, même vide). */
    public static List<ModelManifest> pages(List<SyncManifest.Item> items) {
        List<List<SyncManifest.Item>> pages = SyncManifest.pages(items);
        List<ModelManifest> out = new ArrayList<>(pages.size());
        for (int i = 0; i < pages.size(); i++) {
            out.add(new ModelManifest(i, pages.size(), pages.get(i)));
        }
        return out;
    }
}
