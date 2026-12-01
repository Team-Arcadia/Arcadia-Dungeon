package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * S → C : zones des actes d'un donjon à actes, envoyées une fois à l'entrée (liste vide : tout oublier). Le client en
 * tire l'acte où se tient le joueur, pour la musique par acte ({@code <kit>.music.<acte>}). Liste statique, bornée.
 *
 * @param kit   identifiant du kit ({@code espace:chemin}), base du nom des musiques
 * @param zones une boîte par pièce, en coordonnées du monde
 */
public record ActZones(String kit, List<Zone> zones) implements CustomPacketPayload {

    public static final int MAX = 256;

    /** Une pièce et son acte. */
    public record Zone(String act, int x0, int y0, int z0, int x1, int y1, int z1) {

        public boolean holds(double x, double y, double z) {
            return x >= x0 && x < x1 + 1 && y >= y0 && y < y1 + 1 && z >= z0 && z < z1 + 1;
        }
    }

    public static final Type<ActZones> TYPE = new Type<>(ArcadiaDungeon.id("act_zones"));
    public static final StreamCodec<FriendlyByteBuf, ActZones> CODEC = StreamCodec.of(ActZones::write, ActZones::read);

    /** Réception côté client, branchée par le paquet {@code client}. */
    public static volatile Consumer<ActZones> handler = zones -> {};

    public static ActZones none() {
        return new ActZones("", List.of());
    }

    @Override
    public Type<ActZones> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, ActZones s) {
        buf.writeUtf(s.kit, 128);
        buf.writeVarInt(s.zones.size());
        for (Zone z : s.zones) {
            buf.writeUtf(z.act, 32);
            buf.writeInt(z.x0);
            buf.writeInt(z.y0);
            buf.writeInt(z.z0);
            buf.writeInt(z.x1);
            buf.writeInt(z.y1);
            buf.writeInt(z.z1);
        }
    }

    private static ActZones read(FriendlyByteBuf buf) {
        String kit = buf.readUtf(128);
        int count = buf.readVarInt();
        if (count < 0 || count > MAX) {
            throw new IllegalArgumentException("Zones hors bornes : " + count);
        }
        List<Zone> zones = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            zones.add(new Zone(buf.readUtf(32), buf.readInt(), buf.readInt(), buf.readInt(), buf.readInt(),
                    buf.readInt(), buf.readInt()));
        }
        return new ActZones(kit, zones);
    }
}
