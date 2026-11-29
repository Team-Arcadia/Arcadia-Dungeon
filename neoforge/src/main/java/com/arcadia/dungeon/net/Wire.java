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

    public static <T> void list(FriendlyByteBuf buf, List<T> values, BiConsumer<FriendlyByteBuf, T> writer) {
        if (values.size() > MAX_LIST) {
            throw new IllegalArgumentException("Liste trop longue : " + values.size());
        }
        buf.writeVarInt(values.size());
        values.forEach(value -> writer.accept(buf, value));
    }
}
