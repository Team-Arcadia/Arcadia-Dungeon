package com.arcadia.dungeon.marker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Blocs d'une zone mémorisés au début de la partie, retirés et remis couche par couche (y croissant).
 * Les changements ne préviennent pas les voisins : rien ne se casse autour.
 */
final class MovingBlocks {

    private static final int FLAGS = Block.UPDATE_CLIENTS;

    private final int minX, minY, minZ, sizeX, sizeY, sizeZ;
    private final BlockState[] saved;
    private final AABB[] layers;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

    MovingBlocks(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        this.minX = minX;
        this.minY = minY;
        this.minZ = minZ;
        this.sizeX = maxX - minX + 1;
        this.sizeY = maxY - minY + 1;
        this.sizeZ = maxZ - minZ + 1;
        this.saved = new BlockState[sizeX * sizeY * sizeZ];
        this.layers = new AABB[sizeY];
        for (int y = 0; y < sizeY; y++) {
            layers[y] = Mechanism.blocks(minX, minY + y, minZ, maxX, minY + y, maxZ);
        }
    }

    int layers() {
        return sizeY;
    }

    AABB layerBox(int layer) {
        return layers[layer];
    }

    void capture(ServerLevel level) {
        int i = 0;
        for (int y = 0; y < sizeY; y++) {
            for (int z = 0; z < sizeZ; z++) {
                for (int x = 0; x < sizeX; x++) {
                    saved[i++] = level.getBlockState(cursor.set(minX + x, minY + y, minZ + z));
                }
            }
        }
    }

    /** Retire une couche (0 : la plus basse). */
    void remove(ServerLevel level, int layer) {
        BlockState sample = null;
        int i = layer * sizeX * sizeZ;
        for (int z = 0; z < sizeZ; z++) {
            for (int x = 0; x < sizeX; x++) {
                BlockState state = saved[i++];
                if (!state.isAir()) {
                    sample = state;
                    level.setBlock(cursor.set(minX + x, minY + layer, minZ + z), Blocks.AIR.defaultBlockState(), FLAGS);
                }
            }
        }
        dust(level, layer, sample);
    }

    /** Remet une couche telle qu'au début. */
    void restore(ServerLevel level, int layer) {
        BlockState sample = null;
        int i = layer * sizeX * sizeZ;
        for (int z = 0; z < sizeZ; z++) {
            for (int x = 0; x < sizeX; x++) {
                BlockState state = saved[i++];
                if (!state.isAir()) {
                    sample = state;
                    level.setBlock(cursor.set(minX + x, minY + layer, minZ + z), state, FLAGS);
                }
            }
        }
        dust(level, layer, sample);
    }

    /** Vrai si chaque bloc mémorisé de la couche est en place. */
    boolean isRestored(ServerLevel level, int layer) {
        int i = layer * sizeX * sizeZ;
        for (int z = 0; z < sizeZ; z++) {
            for (int x = 0; x < sizeX; x++) {
                if (level.getBlockState(cursor.set(minX + x, minY + layer, minZ + z)) != saved[i++]) {
                    return false;
                }
            }
        }
        return true;
    }

    private void dust(ServerLevel level, int layer, BlockState sample) {
        if (sample == null) {
            return;
        }
        AABB box = layers[layer];
        level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, sample),
                (box.minX + box.maxX) / 2, box.minY + 0.5, (box.minZ + box.maxZ) / 2,
                Math.min(24, sizeX * sizeZ * 2), sizeX / 3.0, 0.3, sizeZ / 3.0, 0.05);
    }
}
