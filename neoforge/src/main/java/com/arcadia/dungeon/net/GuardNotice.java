package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S → C : un message d'éditeur ou d'administration a été ignoré par {@link PacketGuard}. Deux champs bornés : le nom
 * de la garde (au plus {@value #MAX_CHANNEL} caractères) et la raison. Envoyé au plus une fois toutes les
 * {@link PacketGuard#NOTICE_GAP} ticks par joueur, toutes gardes confondues : un client abusif n'en tire rien.
 */
public record GuardNotice(String channel, byte reason) implements CustomPacketPayload {
    public static final int MAX_CHANNEL = 32;
    /** Trop tôt : le limiteur de fréquence a refusé. */
    public static final byte TOO_SOON = 0;
    /** Permission absente. */
    public static final byte DENIED = 1;
    /** Message trop gros. */
    public static final byte TOO_BIG = 2;
    /** Message invalide (identifiant, forme). */
    public static final byte INVALID = 3;
    private static final String[] CODES = {"too_soon", "denied", "too_big", "invalid"};

    public static final Type<GuardNotice> TYPE = new Type<>(ArcadiaDungeon.id("guard_notice"));
    public static final StreamCodec<FriendlyByteBuf, GuardNotice> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeUtf(value.channel, MAX_CHANNEL);
                buf.writeByte(value.reason);
            },
            buf -> new GuardNotice(buf.readUtf(MAX_CHANNEL), buf.readByte()));

    public GuardNotice {
        channel = channel.length() > MAX_CHANNEL ? channel.substring(0, MAX_CHANNEL) : channel;
        reason = reason < 0 || reason >= CODES.length ? INVALID : reason;
    }

    /** Code stable de la raison ({@code too_soon}, {@code denied}, {@code too_big}, {@code invalid}). */
    public String code() {
        return CODES[reason];
    }

    @Override
    public Type<GuardNotice> type() {
        return TYPE;
    }
}
