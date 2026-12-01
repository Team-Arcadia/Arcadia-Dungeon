package com.arcadia.dungeon.world;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Vide les instances finies par la file commune {@link WorldWork} (même budget en temps que la pose) : entités (hors
 * joueurs) puis blocs, chunk par chunk, en sautant les sections vides, sans rien faire tomber ni prévenir les voisins.
 * Rend ensuite les chunks (même en cas d'échec) et l'emplacement.
 */
public final class InstanceCleaner {

    /** Chunks pris à la fois quand l'instance n'est plus chargée (reprise après un arrêt). */
    private static final int WINDOW = 32;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    /** Tests : le prochain nettoyage échoue au premier pas. */
    public static volatile boolean failNextForTest;

    private final List<Job> jobs = new ArrayList<>();

    private final class Job implements WorldWork.Task {

        @Override
        public boolean cleaning() {
            return true;
        }
        private final ServerLevel level;
        private final int slot;
        private final BoundingBox box;
        private final long[] chunks;
        /** Prise de la partie, gardée jusqu'au bout, ou {@code null} : prises propres par fenêtres. */
        private final InstanceChunks.Hold inherited;
        private final long started = System.nanoTime();
        private InstanceChunks.Hold window;
        private int windowEnd;
        private boolean entitiesGone;
        private int chunk;
        private int section = Integer.MIN_VALUE;
        private int local;
        private boolean over;

        private Job(ServerLevel level, int slot, BoundingBox box, long[] chunks, InstanceChunks.Hold inherited) {
            this.level = level;
            this.slot = slot;
            this.box = box;
            this.chunks = chunks;
            this.inherited = inherited;
        }

        @Override
        public boolean step(WorldWork.Budget budget) {
            if (failNextForTest) {
                failNextForTest = false;
                throw new IllegalStateException("échec simulé du nettoyage");
            }
            if (!loaded(budget)) {
                if ((System.nanoTime() - started) / 50_000_000L > BuildBudget.chunkWaitTicks() * 4L) {
                    throw new IllegalStateException("chunks de l'instance non chargés");
                }
                return false;
            }
            if (!entitiesGone) {
                entitiesGone = true;
                removeEntities(level, box);
            }
            while (chunk < chunks.length) {
                if (inherited == null && chunk >= windowEnd) {
                    // Fenêtre suivante : la précédente est rendue, la suivante se charge sur les ticks qui viennent.
                    window.release();
                    window = null;
                    entitiesGone = false;
                    return false;
                }
                if (!clearChunk(budget)) {
                    return false;
                }
                chunk++;
                section = Integer.MIN_VALUE;
            }
            removeEntities(level, box);
            close();
            if (slot >= 0) {
                InstanceSlots.release(level, slot);
            }
            ArcadiaDungeon.LOGGER.info("Instance nettoyée : emplacement {}, {} chunks, {} ms", slot, chunks.length,
                    (System.nanoTime() - started) / 1_000_000);
            return true;
        }

        private boolean loaded(WorldWork.Budget budget) {
            if (inherited != null) {
                return inherited.ready(budget);
            }
            if (window == null) {
                windowEnd = Math.min(chunks.length, chunk + WINDOW);
                window = InstanceChunks.hold(level, Arrays.copyOfRange(chunks, chunk, windowEnd));
            }
            return window.ready(budget);
        }

        /** @return vrai quand le chunk courant est vidé */
        private boolean clearChunk(WorldWork.Budget budget) {
            long pos = chunks[chunk];
            LevelChunk loaded = level.getChunkSource().getChunkNow(ChunkPos.getX(pos), ChunkPos.getZ(pos));
            if (loaded == null) {
                return true;
            }
            int minX = Math.max(box.minX(), ChunkPos.getX(pos) << 4);
            int maxX = Math.min(box.maxX(), (ChunkPos.getX(pos) << 4) + 15);
            int minZ = Math.max(box.minZ(), ChunkPos.getZ(pos) << 4);
            int maxZ = Math.min(box.maxZ(), (ChunkPos.getZ(pos) << 4) + 15);
            if (minX > maxX || minZ > maxZ) {
                return true;
            }
            int firstSection = Math.max(SectionPos.blockToSectionCoord(box.minY()), level.getMinSection());
            int lastSection = Math.min(SectionPos.blockToSectionCoord(box.maxY()), level.getMaxSection() - 1);
            if (section == Integer.MIN_VALUE) {
                section = firstSection;
                local = 0;
            }
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (; section <= lastSection; section++, local = 0) {
                LevelChunkSection data = loaded.getSection(level.getSectionIndexFromSectionY(section));
                if (data.hasOnlyAir()) {
                    continue;
                }
                int baseY = SectionPos.sectionToBlockCoord(section);
                for (; local < 4096; local++) {
                    if (!budget.more()) {
                        return false;
                    }
                    int lx = local & 15;
                    int lz = (local >> 4) & 15;
                    int ly = local >> 8;
                    int x = (ChunkPos.getX(pos) << 4) + lx;
                    int z = (ChunkPos.getZ(pos) << 4) + lz;
                    int y = baseY + ly;
                    if (x < minX || x > maxX || z < minZ || z > maxZ || y < box.minY() || y > box.maxY()
                            || data.getBlockState(lx, ly, lz).isAir()) {
                        continue;
                    }
                    cursor.set(x, y, z);
                    // Un conteneur vidé d'abord ne répand pas son contenu.
                    Clearable.tryClear(level.getBlockEntity(cursor));
                    level.setBlock(cursor, AIR, TemplatePlacement.FLAGS);
                }
            }
            return true;
        }

        private void close() {
            over = true;
            jobs.remove(this);
            if (window != null) {
                window.release();
                window = null;
            }
            if (inherited != null) {
                inherited.release();
            }
        }

        @Override
        public void failed(RuntimeException error) {
            if (!over) {
                // Les chunks sont rendus ; l'emplacement reste occupé et sera repris au prochain démarrage.
                close();
                ArcadiaDungeon.LOGGER.error("Nettoyage interrompu : emplacement {}", slot, error);
            }
        }

        @Override
        public void dropped() {
            if (!over) {
                close();
            }
        }

        @Override
        public String toString() {
            return "nettoyage de l'emplacement " + slot;
        }
    }

    /** @param slot emplacement à libérer à la fin ; négatif pour n'en libérer aucun */
    public void submit(ServerLevel level, int slot, BoundingBox box) {
        submit(level, slot, box, InstanceChunks.chunksOf(box), null);
    }

    /**
     * @param chunks chunks à vider (ceux des pièces)
     * @param hold   prise de la partie, rendue à la fin du nettoyage (même en cas d'échec), ou {@code null}
     */
    public void submit(ServerLevel level, int slot, BoundingBox box, long[] chunks, InstanceChunks.Hold hold) {
        Job job = new Job(level, slot, box, chunks, hold);
        jobs.add(job);
        WorldWork.submit(job);
    }

    public boolean idle() {
        return jobs.isEmpty();
    }

    /** Rien : le nettoyage avance dans la file commune, que {@link DungeonBuilder#tick()} fait tourner. */
    public void tick() {
    }

    /** Arrêt du serveur : les emplacements restent occupés et seront nettoyés au prochain démarrage. */
    public void clear() {
        WorldWork.clear();
        jobs.clear();
        InstanceChunks.forgetAll();
    }

    /** Remet en file les emplacements restés occupés, par exemple après un arrêt brutal. */
    public void submitLeftovers(ServerLevel level) {
        if (level.dimension() == DungeonDimension.KEY) {
            // Seulement dans la dimension du mod : ailleurs, les chunks forcés appartiennent à d'autres.
            InstanceChunks.purgeLegacy(level);
        }
        InstanceSlots.occupied(level).forEach((slot, box) -> {
            ArcadiaDungeon.LOGGER.info("Nettoyage d'une ancienne instance : emplacement {}, {}", slot, box);
            submit(level, slot, box);
        });
    }

    private static void removeEntities(ServerLevel level, BoundingBox box) {
        AABB area = AABB.of(box).inflate(2);
        for (Entity entity : level.getEntities((Entity) null, area, entity -> !(entity instanceof Player))) {
            entity.discard();
        }
    }
}
