package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import io.netty.buffer.Unpooled;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * S → C : morceau d'un état d'écran d'administration. Un état est encodé une fois, puis découpé en morceaux de
 * {@link #MAX_PART} octets au plus : aucun paquet ne dépasse cette borne, quelle que soit la taille des tables. Le
 * client recolle les morceaux d'un même envoi ({@code seq}) et décode l'état complet.
 *
 * @param kind  écran ({@link #ADMIN}, {@link #CONTENT}, {@link #LOOT})
 * @param seq   numéro d'envoi
 * @param index rang du morceau, de 0 à {@code total - 1}
 */
public record StatePart(int kind, int seq, int index, int total, byte[] data) implements CustomPacketPayload {

    public static final int ADMIN = 0;
    public static final int CONTENT = 1;
    public static final int LOOT = 2;
    private static final int KIND_MAX = LOOT;

    /** Octets d'état par paquet au plus (bien sous la borne de 64 Kio). */
    public static final int MAX_PART = 48 * 1024;
    /** Morceaux d'un état au plus (3 Mio). */
    public static final int MAX_PARTS = 64;

    public static final Type<StatePart> TYPE = new Type<>(ArcadiaDungeon.id("state_part"));
    public static final StreamCodec<FriendlyByteBuf, StatePart> CODEC = StreamCodec.of(StatePart::write,
            StatePart::read);

    private static int sequence;

    @Override
    public Type<StatePart> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, StatePart part) {
        buf.writeByte(part.kind);
        buf.writeVarInt(part.seq);
        buf.writeVarInt(part.index);
        buf.writeVarInt(part.total);
        buf.writeByteArray(part.data);
    }

    private static StatePart read(FriendlyByteBuf buf) {
        int kind = buf.readUnsignedByte();
        int seq = buf.readVarInt();
        int index = buf.readVarInt();
        int total = buf.readVarInt();
        if (kind > KIND_MAX || total < 1 || total > MAX_PARTS || index < 0 || index >= total) {
            throw new DecoderException("Morceau d'état hors bornes");
        }
        return new StatePart(kind, seq, index, total, buf.readByteArray(MAX_PART));
    }

    /** Écran d'un état découpable, ou -1. */
    public static int kindOf(CustomPacketPayload payload) {
        if (payload instanceof AdminState) {
            return ADMIN;
        }
        if (payload instanceof ContentState) {
            return CONTENT;
        }
        if (payload instanceof LootAdminState) {
            return LOOT;
        }
        return -1;
    }

    /** Encode {@code payload} et le découpe ; liste vide si ce n'est pas un état découpable ou s'il est trop gros. */
    public static List<StatePart> split(CustomPacketPayload payload) {
        int kind = kindOf(payload);
        if (kind < 0) {
            return List.of();
        }
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            switch (kind) {
                case ADMIN -> AdminState.CODEC.encode(buf, (AdminState) payload);
                case CONTENT -> ContentState.CODEC.encode(buf, (ContentState) payload);
                default -> LootAdminState.CODEC.encode(buf, (LootAdminState) payload);
            }
            int size = buf.readableBytes();
            int total = Math.max(1, (size + MAX_PART - 1) / MAX_PART);
            if (total > MAX_PARTS) {
                ArcadiaDungeon.LOGGER.error("net event=state_too_big kind={} bytes={}", kind, size);
                return List.of();
            }
            int seq;
            synchronized (StatePart.class) {
                seq = ++sequence;
            }
            List<StatePart> parts = new ArrayList<>(total);
            for (int i = 0; i < total; i++) {
                byte[] data = new byte[Math.min(MAX_PART, buf.readableBytes())];
                buf.readBytes(data);
                parts.add(new StatePart(kind, seq, i, total, data));
            }
            return parts;
        } finally {
            buf.release();
        }
    }

    // ---------------------------------------------------------------- côté client

    private static final Object ASSEMBLY = new Object();
    private static int asmKind = -1;
    private static int asmSeq;
    private static byte[][] asmParts;
    private static int asmCount;

    /** Recolle un morceau reçu ; l'état complet part au {@link ClientSink}. Un envoi plus récent remplace l'ancien. */
    public static void receive(StatePart part) {
        CustomPacketPayload done = null;
        synchronized (ASSEMBLY) {
            if (part.kind != asmKind || part.seq != asmSeq || asmParts == null || asmParts.length != part.total) {
                asmKind = part.kind;
                asmSeq = part.seq;
                asmParts = new byte[part.total][];
                asmCount = 0;
            }
            if (asmParts[part.index] == null) {
                asmParts[part.index] = part.data;
                asmCount++;
            }
            if (asmCount == asmParts.length) {
                done = decode(part.kind, asmParts);
                asmParts = null;
                asmKind = -1;
            }
        }
        if (done instanceof AdminState state) {
            ClientSink.get().adminState(state);
        } else if (done instanceof ContentState state) {
            ClientSink.get().contentState(state);
        } else if (done instanceof LootAdminState state) {
            ClientSink.get().lootAdminState(state);
        }
    }

    /** Décode un état recollé (aussi pour les tests). */
    public static CustomPacketPayload decode(int kind, byte[][] parts) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(parts));
        try {
            return switch (kind) {
                case ADMIN -> AdminState.CODEC.decode(buf);
                case CONTENT -> ContentState.CODEC.decode(buf);
                default -> LootAdminState.CODEC.decode(buf);
            };
        } finally {
            buf.release();
        }
    }
}
