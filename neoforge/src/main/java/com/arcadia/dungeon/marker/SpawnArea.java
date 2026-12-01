package com.arcadia.dungeon.marker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;

/**
 * Zone d'apparition d'un {@code wave_trigger} : la boîte du marqueur, ou un disque de {@code radius} autour de son
 * point. Un mob apparaît au sol, pieds et tête hors des blocs pleins et des fluides. Servi au serveur (apparition) et
 * au client (aperçu de l'éditeur) : rien que des lectures de blocs.
 */
public final class SpawnArea {

    /** Essais au hasard avant de se rabattre sur le point du marqueur. */
    static final int TRIES = 12;
    /** Hauteur fouillée au-dessus et au-dessous de la zone pour trouver le sol (une marche, jamais le dessus d'un mur). */
    static final int ABOVE = 1;
    static final int BELOW = 3;

    private SpawnArea() {}

    /**
     * Position au sol au hasard dans la zone, {@code null} si aucune.
     *
     * @param radius 0 : la boîte {@code [x0..x1] x [y0..y1] x [z0..z1]} ; sinon un disque autour de {@code (x0, y0, z0)}
     */
    public static BlockPos pick(BlockGetter level, RandomSource random, int x0, int y0, int z0, int x1, int y1, int z1,
                                double radius) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int i = 0; i < TRIES; i++) {
            int x;
            int z;
            if (radius > 0) {
                double angle = random.nextDouble() * Math.PI * 2;
                double r = Math.sqrt(random.nextDouble()) * radius;
                x = x0 + (int) Math.round(Math.cos(angle) * r);
                z = z0 + (int) Math.round(Math.sin(angle) * r);
            } else {
                x = x0 + random.nextInt(x1 - x0 + 1);
                z = z0 + random.nextInt(z1 - z0 + 1);
            }
            int y = ground(level, cursor, x, z, (radius > 0 ? y0 : y1) + ABOVE, y0 - BELOW);
            if (y != Integer.MIN_VALUE) {
                return new BlockPos(x, y, z);
            }
        }
        return null;
    }

    /**
     * Toutes les places au sol de la zone, au plus {@code max}, en grille (aperçu de l'éditeur ; liste neuve, calculée
     * quand le marqueur change).
     */
    public static List<BlockPos> cells(BlockGetter level, int x0, int y0, int z0, int x1, int y1, int z1, double radius,
                                       int max) {
        List<BlockPos> cells = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int r = (int) Math.ceil(radius);
        int ax = radius > 0 ? x0 - r : x0;
        int bx = radius > 0 ? x0 + r : x1;
        int az = radius > 0 ? z0 - r : z0;
        int bz = radius > 0 ? z0 + r : z1;
        int top = (radius > 0 ? y0 : y1) + ABOVE;
        for (int x = ax; x <= bx && cells.size() < max; x++) {
            for (int z = az; z <= bz && cells.size() < max; z++) {
                if (radius > 0 && (x - x0) * (x - x0) + (z - z0) * (z - z0) > radius * radius) {
                    continue;
                }
                int y = ground(level, cursor, x, z, top, y0 - BELOW);
                if (y != Integer.MIN_VALUE) {
                    cells.add(new BlockPos(x, y, z));
                }
            }
        }
        return cells;
    }

    /** Hauteur des pieds sur le premier sol trouvé en descendant de {@code top} à {@code bottom}, sinon {@code MIN_VALUE}. */
    static int ground(BlockGetter level, BlockPos.MutableBlockPos cursor, int x, int z, int top, int bottom) {
        for (int y = top; y >= bottom; y--) {
            if (standable(level, cursor, x, y, z)) {
                return y;
            }
            // Sol porteur sous une place bouchée (mur, plafond bas) : jamais en dessous, sous le plancher.
            cursor.set(x, y - 1, z);
            if (level.getBlockState(cursor).isFaceSturdy(level, cursor, Direction.UP)) {
                return Integer.MIN_VALUE;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Pieds en {@code (x, y, z)} : sol porteur dessous, pieds et tête libres (ni bloc plein, ni fluide). */
    public static boolean standable(BlockGetter level, BlockPos.MutableBlockPos cursor, int x, int y, int z) {
        if (!free(level, cursor.set(x, y, z)) || !free(level, cursor.set(x, y + 1, z))) {
            return false;
        }
        cursor.set(x, y - 1, z);
        return level.getBlockState(cursor).isFaceSturdy(level, cursor, Direction.UP);
    }

    private static boolean free(BlockGetter level, BlockPos.MutableBlockPos at) {
        BlockState state = level.getBlockState(at);
        return state.getCollisionShape(level, at).isEmpty() && state.getFluidState().isEmpty();
    }
}
