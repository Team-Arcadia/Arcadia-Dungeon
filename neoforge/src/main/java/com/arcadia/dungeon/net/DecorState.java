package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dungeon.Atmosphere;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * S → C : décors en volume (marqueurs {@code decor}) et atmosphère d'une instance, envoyés une fois à l'entrée (par
 * morceaux de {@value #MAX_PART} décors au plus), effacés à la sortie. Liste statique : rien par tick.
 *
 * @param op         {@link #RESET} (tout oublier : sortie), {@link #BEGIN} (nouvelle instance, premier morceau),
 *                   {@link #PART} (morceau suivant)
 * @param instance   clé de l'instance (origine du donjon, {@code BlockPos.asLong})
 * @param atmosphere atmosphère du donjon ({@link Atmosphere#NONE} : rendu habituel), lue seulement avec BEGIN
 * @param decors     décors de ce morceau, en coordonnées du monde
 */
public record DecorState(int op, long instance, Atmosphere atmosphere, List<Decor> decors)
        implements CustomPacketPayload {

    public static final int RESET = 0;
    public static final int BEGIN = 1;
    public static final int PART = 2;
    public static final int MAX_PART = 128;
    /** Au-delà, le reste est ignoré (un donjon n'en a jamais autant). */
    public static final int MAX_TOTAL = 2048;

    public static final String[] KINDS = {"chain", "banner", "embers", "mist", "vein"};

    /**
     * Un décor.
     *
     * @param kind    index dans {@link #KINDS}
     * @param facing  0 nord, 1 est, 2 sud, 3 ouest
     */
    public record Decor(int kind, int facing, int length, float scale, int variant,
                        int x0, int y0, int z0, int x1, int y1, int z1) {}

    public static final Type<DecorState> TYPE = new Type<>(ArcadiaDungeon.id("decor_state"));
    public static final StreamCodec<FriendlyByteBuf, DecorState> CODEC = StreamCodec.of(DecorState::write, DecorState::read);

    /** Réception côté client, branchée par le paquet {@code client} (le code commun ne nomme aucune classe cliente). */
    public static volatile Consumer<DecorState> handler = state -> {};

    public static DecorState reset() {
        return new DecorState(RESET, 0, Atmosphere.NONE, List.of());
    }

    @Override
    public Type<DecorState> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, DecorState s) {
        buf.writeByte(s.op);
        buf.writeLong(s.instance);
        Atmosphere a = s.atmosphere;
        buf.writeBoolean(!a.isNone());
        if (!a.isNone()) {
            buf.writeUtf(a.sky(), 16);
            buf.writeInt(a.fogColor());
            buf.writeFloat((float) a.fogStart());
            buf.writeFloat((float) a.fogEnd());
            buf.writeInt(a.skyTop());
            buf.writeInt(a.skyHorizon());
            buf.writeUtf(a.ambientParticles(), 16);
            buf.writeBoolean(a.altitudeFog());
        }
        buf.writeVarInt(s.decors.size());
        for (Decor d : s.decors) {
            buf.writeByte(d.kind);
            buf.writeByte(d.facing);
            buf.writeByte(d.length);
            buf.writeFloat(d.scale);
            buf.writeByte(d.variant);
            buf.writeInt(d.x0);
            buf.writeInt(d.y0);
            buf.writeInt(d.z0);
            buf.writeInt(d.x1);
            buf.writeInt(d.y1);
            buf.writeInt(d.z1);
        }
    }

    private static DecorState read(FriendlyByteBuf buf) {
        int op = buf.readUnsignedByte();
        long instance = buf.readLong();
        Atmosphere a = Atmosphere.NONE;
        if (buf.readBoolean()) {
            a = new Atmosphere(buf.readUtf(16), buf.readInt(), buf.readFloat(), buf.readFloat(), buf.readInt(),
                    buf.readInt(), buf.readUtf(16), buf.readBoolean());
            if (!a.problems().isEmpty()) {
                throw new IllegalArgumentException("Atmosphère hors bornes : " + a.problems());
            }
        }
        int count = buf.readVarInt();
        if (op > PART || count < 0 || count > MAX_PART) {
            throw new IllegalArgumentException("Décors hors bornes : " + op + "/" + count);
        }
        List<Decor> decors = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int kind = buf.readUnsignedByte();
            int facing = buf.readUnsignedByte();
            int length = buf.readUnsignedByte();
            float scale = buf.readFloat();
            int variant = buf.readUnsignedByte();
            if (kind >= KINDS.length || facing > 3 || !(scale >= 0.5f && scale <= 4f) || variant > 7) {
                throw new IllegalArgumentException("Décor hors bornes");
            }
            decors.add(new Decor(kind, facing, length, scale, variant, buf.readInt(), buf.readInt(), buf.readInt(),
                    buf.readInt(), buf.readInt(), buf.readInt()));
        }
        return new DecorState(op, instance, a, decors);
    }
}
