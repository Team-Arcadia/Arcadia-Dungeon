package com.arcadia.dungeon.world;

import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * Chargement forcé des chunks d'une instance. L'emplacement appartient au mod : tous ses chunks sont
 * libérés à la fin, y compris ceux restés forcés après un arrêt brutal.
 */
public final class InstanceChunks {

    private InstanceChunks() {}

    public static void force(ServerLevel level, BoundingBox box) {
        set(level, box, true);
    }

    public static void release(ServerLevel level, BoundingBox box) {
        set(level, box, false);
    }

    public static boolean isForced(ServerLevel level, BoundingBox box) {
        return level.getForcedChunks().contains(net.minecraft.world.level.ChunkPos.asLong(
                SectionPos.blockToSectionCoord(box.minX()), SectionPos.blockToSectionCoord(box.minZ())));
    }

    private static void set(ServerLevel level, BoundingBox box, boolean forced) {
        for (int x = SectionPos.blockToSectionCoord(box.minX()); x <= SectionPos.blockToSectionCoord(box.maxX()); x++) {
            for (int z = SectionPos.blockToSectionCoord(box.minZ()); z <= SectionPos.blockToSectionCoord(box.maxZ()); z++) {
                level.setChunkForced(x, z, forced);
            }
        }
    }
}
