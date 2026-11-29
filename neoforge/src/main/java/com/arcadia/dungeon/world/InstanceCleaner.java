package com.arcadia.dungeon.world;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.ArrayDeque;
import java.util.Queue;

/**
 * Vide les instances finies sur plusieurs ticks : entités (hors joueurs) puis blocs, sans rien faire
 * tomber. Libère ensuite les chunks et l'emplacement.
 */
public final class InstanceCleaner {

    /** Positions examinées par tick. */
    private static final int BLOCKS_PER_TICK = 32_768;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private static final class Job {
        private final ServerLevel level;
        private final int slot;
        private final BoundingBox box;
        private final BlockPos.MutableBlockPos cursor;
        private boolean started;

        private Job(ServerLevel level, int slot, BoundingBox box) {
            this.level = level;
            this.slot = slot;
            this.box = box;
            this.cursor = new BlockPos.MutableBlockPos(box.minX(), box.minY(), box.minZ());
        }
    }

    private final Queue<Job> jobs = new ArrayDeque<>();

    /** @param slot emplacement à libérer à la fin ; négatif pour n'en libérer aucun */
    public void submit(ServerLevel level, int slot, BoundingBox box) {
        jobs.add(new Job(level, slot, box));
    }

    public boolean idle() {
        return jobs.isEmpty();
    }

    /** Arrêt du serveur : les emplacements restent occupés et seront nettoyés au prochain démarrage. */
    public void clear() {
        jobs.clear();
    }

    /** Remet en file les emplacements restés occupés, par exemple après un arrêt brutal. */
    public void submitLeftovers(ServerLevel level) {
        InstanceSlots.occupied(level).forEach((slot, box) -> {
            ArcadiaDungeon.LOGGER.info("Nettoyage d'une ancienne instance : emplacement {}, {}", slot, box);
            submit(level, slot, box);
        });
    }

    public void tick() {
        Job job = jobs.peek();
        if (job == null) {
            return;
        }
        try {
            if (!job.started) {
                job.started = true;
                InstanceChunks.force(job.level, job.box);
                removeEntities(job);
            }
            if (clearBlocks(job)) {
                removeEntities(job);
                InstanceChunks.release(job.level, job.box);
                if (job.slot >= 0) {
                    InstanceSlots.release(job.level, job.slot);
                }
                jobs.remove();
                ArcadiaDungeon.LOGGER.info("Instance nettoyée : emplacement {}", job.slot);
            }
        } catch (RuntimeException e) {
            // L'emplacement reste occupé : il sera repris au prochain démarrage.
            jobs.remove();
            ArcadiaDungeon.LOGGER.error("Nettoyage interrompu : emplacement {}", job.slot, e);
        }
    }

    private static void removeEntities(Job job) {
        AABB area = AABB.of(job.box).inflate(2);
        for (Entity entity : job.level.getEntities((Entity) null, area, entity -> !(entity instanceof Player))) {
            entity.discard();
        }
    }

    /** @return vrai quand tout le volume a été parcouru */
    private static boolean clearBlocks(Job job) {
        BlockPos.MutableBlockPos cursor = job.cursor;
        BoundingBox box = job.box;
        for (int done = 0; done < BLOCKS_PER_TICK; done++) {
            if (cursor.getY() > box.maxY()) {
                return true;
            }
            if (!job.level.getBlockState(cursor).isAir()) {
                // Un conteneur vidé d'abord ne répand pas son contenu.
                Clearable.tryClear(job.level.getBlockEntity(cursor));
                job.level.setBlock(cursor, AIR, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
            if (cursor.getX() < box.maxX()) {
                cursor.move(1, 0, 0);
            } else if (cursor.getZ() < box.maxZ()) {
                cursor.set(box.minX(), cursor.getY(), cursor.getZ() + 1);
            } else {
                cursor.set(box.minX(), cursor.getY() + 1, box.minZ());
            }
        }
        return cursor.getY() > box.maxY();
    }
}
