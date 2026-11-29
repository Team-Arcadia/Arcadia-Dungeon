package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Un marqueur qui vit pendant la partie. Les méthodes sont appelées sur le thread serveur ; aucune
 * n'alloue au tick courant, seulement quand quelque chose se produit (tir, ouverture…).
 */
public abstract class Mechanism {

    protected final InstanceMarkers.Placed placed;
    /** Bornes du marqueur en blocs, pour les tests de présence sans allocation. */
    protected final int minX, minY, minZ, maxX, maxY, maxZ;

    protected Mechanism(InstanceMarkers.Placed placed) {
        this.placed = placed;
        BlockPos min = placed.min();
        BlockPos max = placed.max();
        this.minX = min.getX();
        this.minY = min.getY();
        this.minZ = min.getZ();
        this.maxX = max.getX();
        this.maxY = max.getY();
        this.maxZ = max.getZ();
    }

    public InstanceMarkers.Placed placed() {
        return placed;
    }

    /** Le donjon est posé : préparer le monde (blocs à mémoriser, coffres…). */
    void start(MarkerContext context) {}

    /** Chaque tick de la partie active. */
    void tick(MarkerContext context) {}

    /** Tous les {@link MarkerRuntime#SCAN} ticks : présence des joueurs. */
    void scan(MarkerContext context) {}

    /** Déclenché par un lien (zone, levier). */
    void trigger(MarkerContext context) {}

    /** Fin de partie : retirer ce qui a été ajouté au monde hors des blocs (flèches…). */
    void close(MarkerContext context) {}

    // ---------------------------------------------------------------- présence

    /** Joueur qui compte : en jeu, pas spectateur, dans le niveau de l'instance. */
    static boolean counts(ServerPlayer player, MarkerContext context) {
        return !player.isSpectator() && !player.isRemoved() && player.isAlive() && player.level() == context.level();
    }

    /** Vrai si les pieds du joueur sont dans la zone {@code [x0..x1] x [y0..y1] x [z0..z1]}. */
    static boolean feetIn(ServerPlayer player, int x0, int y0, int z0, int x1, int y1, int z1) {
        int x = net.minecraft.util.Mth.floor(player.getX());
        int y = net.minecraft.util.Mth.floor(player.getY() + 0.01);
        int z = net.minecraft.util.Mth.floor(player.getZ());
        return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1;
    }

    /** Un joueur qui compte a les pieds dans le marqueur. */
    boolean anyFeetInside(MarkerContext context) {
        return anyFeetIn(context, minX, minY, minZ, maxX, maxY, maxZ);
    }

    static boolean anyFeetIn(MarkerContext context, int x0, int y0, int z0, int x1, int y1, int z1) {
        List<ServerPlayer> players = context.players();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer player = players.get(i);
            if (counts(player, context) && feetIn(player, x0, y0, z0, x1, y1, z1)) {
                return true;
            }
        }
        return false;
    }

    /** Un joueur qui compte touche la boîte (portes et fosses ne se referment pas sur lui). */
    static boolean anyPlayerTouches(MarkerContext context, AABB box) {
        List<ServerPlayer> players = context.players();
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer player = players.get(i);
            if (counts(player, context) && player.getBoundingBox().intersects(box)) {
                return true;
            }
        }
        return false;
    }

    /** Boîte des blocs {@code [x0..x1] x [y0..y1] x [z0..z1]}. */
    static AABB blocks(int x0, int y0, int z0, int x1, int y1, int z1) {
        return new AABB(x0, y0, z0, x1 + 1, y1 + 1, z1 + 1);
    }

    double centerX() {
        return (minX + maxX + 1) / 2.0;
    }

    double centerY() {
        return (minY + maxY + 1) / 2.0;
    }

    double centerZ() {
        return (minZ + maxZ + 1) / 2.0;
    }
}
