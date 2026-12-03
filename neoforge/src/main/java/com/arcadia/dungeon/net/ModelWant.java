package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.sync.SyncManifest;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * C → S : les clés d'une page de manifeste que le client n'a pas (ni appliquées, ni en cache disque). Le serveur met
 * en file les contenus demandés, étalés comme tout envoi. Une page au plus par message ; clés vérifiées au décodage.
 */
public record ModelWant(List<String> keys) implements CustomPacketPayload {

    public static final Type<ModelWant> TYPE = new Type<>(ArcadiaDungeon.id("model_want"));
    public static final StreamCodec<FriendlyByteBuf, ModelWant> CODEC = StreamCodec.of(
            (buf, want) -> {
                buf.writeVarInt(want.keys.size());
                for (String key : want.keys) {
                    buf.writeUtf(key, SyncManifest.MAX_KEY);
                }
            },
            buf -> {
                int count = buf.readVarInt();
                if (count < 0 || count > SyncManifest.PAGE) {
                    throw new DecoderException("model_want hors bornes");
                }
                List<String> keys = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    String key = buf.readUtf(SyncManifest.MAX_KEY);
                    if (!SyncManifest.validKey(key)) {
                        throw new DecoderException("model_want : clé invalide");
                    }
                    keys.add(key);
                }
                return new ModelWant(List.copyOf(keys));
            });

    @Override
    public Type<ModelWant> type() {
        return TYPE;
    }
}
