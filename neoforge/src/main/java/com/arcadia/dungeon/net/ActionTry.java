package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : essai en jeu d'une action composée en brouillon (lot FX3, compositeur de l'Atelier). Le JSON de l'action
 * ({@link #MAX_BYTES} octets au plus, refusé au décodage au-delà) ; le serveur vérifie débit et permission
 * {@code arcadia_dungeon.models.edit}, relit tout ({@code FxActionJson}), ignore les liaisons et la joue depuis le
 * lanceur avec les mêmes règles de combat qu'une action publiée. Rien n'est gardé.
 *
 * <p>{@code caster} (lot L11) désigne le lanceur voulu : vide ou {@link #LOOKED} (le mannequin regardé, sinon le
 * joueur), {@link #NEAREST_DUMMY} (le mannequin vivant le plus proche) ou l'UUID d'une entité. Le serveur juge :
 * mannequin de l'Atelier, vivant, dans la même dimension, à {@link #REACH} blocs au plus ; sinon l'essai est refusé.
 */
public record ActionTry(byte[] json, String caster) implements CustomPacketPayload {

    /** Une action pleine (toutes les pistes au maximum) tient en moins de 12 Kio ; marge comprise. */
    public static final int MAX_BYTES = 16 * 1024;
    public static final String LOOKED = "looked";
    public static final String NEAREST_DUMMY = "nearest_dummy";
    /** Distance au joueur au-delà de laquelle un mannequin n'est plus un lanceur permis. */
    public static final double REACH = 24;
    public static final int MAX_CASTER = 40;
    public static final Type<ActionTry> TYPE = new Type<>(ArcadiaDungeon.id("action_try"));
    public static final StreamCodec<FriendlyByteBuf, ActionTry> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeByteArray(value.json);
                buf.writeUtf(value.caster, MAX_CASTER);
            },
            buf -> new ActionTry(buf.readByteArray(MAX_BYTES), buf.readUtf(MAX_CASTER)));

    public ActionTry {
        caster = caster == null ? "" : caster;
    }

    /** Essai sans lanceur désigné : le mannequin regardé, sinon le joueur. */
    public ActionTry(byte[] json) {
        this(json, "");
    }

    @Override
    public Type<ActionTry> type() {
        return TYPE;
    }
}
