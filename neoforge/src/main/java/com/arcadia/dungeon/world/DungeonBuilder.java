package com.arcadia.dungeon.world;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayDeque;
import java.util.Queue;
import java.util.function.Consumer;

/** Pose les donjons sur plusieurs ticks, un donjon à la fois. */
public final class DungeonBuilder {

    /** Volume posé par tick (16 pièces d'une cellule au maximum représentent 65 536 blocs). */
    private static final int VOLUME_PER_TICK = 16_384;

    private static final class Job {
        private final ServerLevel level;
        private final PreparedDungeon dungeon;
        private final BlockPos origin;
        private final Runnable onDone;
        private final Consumer<String> onFailure;
        private int next;

        private Job(ServerLevel level, PreparedDungeon dungeon, BlockPos origin,
                    Runnable onDone, Consumer<String> onFailure) {
            this.level = level;
            this.dungeon = dungeon;
            this.origin = origin;
            this.onDone = onDone;
            this.onFailure = onFailure;
        }
    }

    private final Queue<Job> jobs = new ArrayDeque<>();

    public void submit(ServerLevel level, PreparedDungeon dungeon, BlockPos origin,
                       Runnable onDone, Consumer<String> onFailure) {
        jobs.add(new Job(level, dungeon, origin, onDone, onFailure));
    }

    public boolean idle() {
        return jobs.isEmpty();
    }

    public void clear() {
        jobs.clear();
    }

    public void tick() {
        Job job = jobs.peek();
        if (job == null) {
            return;
        }
        try {
            int volume = 0;
            while (job.next < job.dungeon.size() && volume < VOLUME_PER_TICK) {
                PlacedPiece piece = job.dungeon.layout().pieces().get(job.next);
                job.dungeon.place(job.level, job.origin, job.next);
                job.next++;
                volume += piece.definition().widthBlocks()
                        * piece.definition().heightBlocks()
                        * piece.definition().depthBlocks();
            }
        } catch (RuntimeException e) {
            jobs.remove();
            ArcadiaDungeon.LOGGER.error("Construction interrompue (seed {}, origine {})",
                    job.dungeon.layout().seed(), job.origin.toShortString(), e);
            job.onFailure.accept(e.getMessage());
            return;
        }
        if (job.next >= job.dungeon.size()) {
            jobs.remove();
            ArcadiaDungeon.LOGGER.info("Donjon construit : seed {}, {} pièces, origine {}",
                    job.dungeon.layout().seed(), job.dungeon.size(), job.origin.toShortString());
            job.onDone.run();
        }
    }
}
