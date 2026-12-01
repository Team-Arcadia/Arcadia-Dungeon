package com.arcadia.dungeon.net;

import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;

/** Lecture et écriture bornées : un message trop long est refusé au décodage. */
public final class Wire {

    /** Identifiant de classe ou de donjon, nom de joueur, clé de traduction. */
    public static final int MAX_TEXT = 128;
    /** Seed saisie par le joueur. */
    public static final int MAX_SEED = 32;
    public static final int MAX_LIST = 64;

    private Wire() {}

    public static String text(FriendlyByteBuf buf) {
        return buf.readUtf(MAX_TEXT);
    }

    public static void text(FriendlyByteBuf buf, String value) {
        buf.writeUtf(value, MAX_TEXT);
    }

    public static <T> List<T> list(FriendlyByteBuf buf, Function<FriendlyByteBuf, T> reader) {
        int size = buf.readVarInt();
        if (size < 0 || size > MAX_LIST) {
            throw new DecoderException("Liste trop longue : " + size);
        }
        List<T> values = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            values.add(reader.apply(buf));
        }
        return values;
    }

    /** Écrit au plus {@link #MAX_LIST} éléments : une liste plus longue est coupée (un avertissement par type). */
    public static <T> void list(FriendlyByteBuf buf, List<T> values, BiConsumer<FriendlyByteBuf, T> writer) {
        list(buf, values, MAX_LIST, writer);
    }

    /** Écrit au plus {@code max} éléments ; au-delà, la liste est coupée plutôt que de déconnecter le destinataire. */
    public static <T> void list(FriendlyByteBuf buf, List<T> values, int max, BiConsumer<FriendlyByteBuf, T> writer) {
        int size = values.size();
        if (size > max) {
            truncated(writer.getClass().getName(), size, max);
            size = max;
        }
        buf.writeVarInt(size);
        for (int i = 0; i < size; i++) {
            writer.accept(buf, values.get(i));
        }
    }

    private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static void truncated(String where, int size, int max) {
        if (WARNED.add(where)) {
            com.arcadia.dungeon.ArcadiaDungeon.LOGGER.warn("net event=list_truncated where={} size={} max={}"
                    + " (avertissement unique)", where, size, max);
        }
    }
}
