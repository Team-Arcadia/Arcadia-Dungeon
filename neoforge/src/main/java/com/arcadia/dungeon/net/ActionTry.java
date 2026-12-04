package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : essai en jeu d'une action composée en brouillon (lot FX3, compositeur de l'Atelier). Le JSON de l'action
 * ({@link #MAX_BYTES} octets au plus, refusé au décodage au-delà) ; le serveur vérifie débit et permission
 * {@code arcadia_dungeon.models.edit}, relit tout ({@code FxActionJson}), ignore les liaisons et la joue depuis le
 * joueur avec les mêmes règles de combat qu'une action publiée. Rien n'est gardé.
 */
public record ActionTry(byte[] json) implements CustomPacketPayload {

    /** Une action pleine (toutes les pistes au maximum) tient en moins de 12 Kio ; marge comprise. */
    public static final int MAX_BYTES = 16 * 1024;
    public static final Type<ActionTry> TYPE = new Type<>(ArcadiaDungeon.id("action_try"));
    public static final StreamCodec<FriendlyByteBuf, ActionTry> CODEC = StreamCodec.of(
            (buf, value) -> buf.writeByteArray(value.json),
            buf -> new ActionTry(buf.readByteArray(MAX_BYTES)));

    @Override
    public Type<ActionTry> type() {
        return TYPE;
    }
}
