package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : un opérateur demande l'état de sa session d'édition et la liste des pièces modifiables.
 * Lecture seule : les modifications passent par les actions d'outil (voir {@code editor.EditorService}).
 */
public record EditorRequest() implements CustomPacketPayload {

    public static final Type<EditorRequest> TYPE = new Type<>(ArcadiaDungeon.id("editor_request"));
    public static final StreamCodec<FriendlyByteBuf, EditorRequest> CODEC = StreamCodec.unit(new EditorRequest());

    @Override
    public Type<EditorRequest> type() {
        return TYPE;
    }
}
