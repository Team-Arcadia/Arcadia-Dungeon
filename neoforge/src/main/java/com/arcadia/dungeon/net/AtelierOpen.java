package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.ModelLimits;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S → C : ouvre l'Atelier de modèles (outil « Atelier de modèles » d'ArcadiaBuild ou {@code /arcadia_dungeon atelier [id]},
 * permission déjà jugée par le serveur) ; identifiant vide : la liste.
 */
public record AtelierOpen(String id) implements CustomPacketPayload {

    public static final Type<AtelierOpen> TYPE = new Type<>(ArcadiaDungeon.id("atelier_open"));
    public static final StreamCodec<FriendlyByteBuf, AtelierOpen> CODEC = StreamCodec.of(
            (buf, value) -> buf.writeUtf(value.id, ModelLimits.MAX_NAME),
            buf -> new AtelierOpen(buf.readUtf(ModelLimits.MAX_NAME)));

    @Override
    public Type<AtelierOpen> type() {
        return TYPE;
    }
}
