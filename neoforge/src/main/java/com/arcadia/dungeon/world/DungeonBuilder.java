package com.arcadia.dungeon.world;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Pose les donjons par la file commune {@link WorldWork} : attente du chargement asynchrone des chunks occupés, pose
 * bloc par bloc dans le budget en temps (coupe au milieu d'une pièce), puis passe des formes. Plusieurs constructions
 * avancent ensemble en se partageant le budget.
 */
public final class DungeonBuilder {

    private final List<Job> jobs = new ArrayList<>();
    /**
     * Suites des poses finies (entrée des joueurs, départ de la partie), une par tick au plus : cinq donjons finis dans
     * le même tick démarrent sur cinq ticks au lieu d'additionner leurs départs.
     */
    private final java.util.ArrayDeque<Runnable> completed = new java.util.ArrayDeque<>();

    /** Une construction en cours. */
    public final class Job implements WorldWork.Task {
        private final ServerLevel level;
        private final PreparedDungeon dungeon;
        private final BlockPos origin;
        private final InstanceChunks.Hold hold;
        private final boolean ownHold;
        private final Runnable onDone;
        private final Consumer<String> onFailure;
        private final IntConsumer progress;
        private final long started = System.nanoTime();
        private final long startedTick;
        private final List<TemplatePlacement> placements = new ArrayList<>();
        private boolean loaded;
        private int piece;
        private int shaped;
        private int lastPercent = -1;
        private long lastReport;
        private boolean over;

        private Job(ServerLevel level, PreparedDungeon dungeon, BlockPos origin, InstanceChunks.Hold hold,
                    Runnable onDone, Consumer<String> onFailure, IntConsumer progress) {
            this.level = level;
            this.startedTick = level.getGameTime();
            this.dungeon = dungeon;
            this.origin = origin;
            this.ownHold = hold == null;
            this.hold = hold != null ? hold : InstanceChunks.hold(level, dungeon.occupiedChunks(origin));
            this.onDone = onDone;
            this.onFailure = onFailure;
            this.progress = progress;
        }

        @Override
        public boolean step(WorldWork.Budget budget) {
            long elapsedTicks = (System.nanoTime() - started) / 50_000_000L;
            if (!loaded) {
                if (!hold.ready(budget)) {
                    if (elapsedTicks > BuildBudget.chunkWaitTicks()) {
                        throw new IllegalStateException("chunks non chargés après " + elapsedTicks + " ticks");
                    }
                    return false;
                }
                loaded = true;
            }
            if (elapsedTicks > BuildBudget.maxBuildTicks()) {
                throw new IllegalStateException("construction trop longue (" + elapsedTicks + " ticks)");
            }
            while (piece < dungeon.size()) {
                if (placements.size() <= piece) {
                    placements.add(dungeon.placement(origin, piece));
                }
                if (!placements.get(piece).step(level, budget)) {
                    report();
                    return false;
                }
                piece++;
            }
            while (shaped < placements.size()) {
                if (!placements.get(shaped).shapes(level, budget)) {
                    report();
                    return false;
                }
                shaped++;
            }
            finish();
            ArcadiaDungeon.LOGGER.info("Donjon construit : seed {}, {} pièces, origine {}, {} ms, {} ticks",
                    dungeon.layout().seed(), dungeon.size(), origin.toShortString(),
                    (System.nanoTime() - started) / 1_000_000, level.getGameTime() - startedTick);
            // Suite (entrée des joueurs) après le travail du tick, hors du budget de pose.
            completed.add(onDone);
            return true;
        }

        /** Avancement en pour cent (pose puis formes). */
        public int percent() {
            if (!loaded) {
                return 0;
            }
            int total = dungeon.size() * 2;
            double done = Math.min(piece, dungeon.size()) + shaped;
            if (piece < placements.size()) {
                TemplatePlacement current = placements.get(piece);
                done += current.size() == 0 ? 0 : (double) current.placed() / current.size();
            }
            return (int) Math.min(99, done * 100 / Math.max(1, total));
        }

        private void report() {
            long now = System.nanoTime();
            if (progress == null || now - lastReport < 1_000_000_000L) {
                return;
            }
            int percent = percent();
            if (percent != lastPercent) {
                lastPercent = percent;
                lastReport = now;
                progress.accept(percent);
            }
        }

        private void finish() {
            over = true;
            jobs.remove(this);
            if (ownHold) {
                hold.release();
            }
        }

        @Override
        public void failed(RuntimeException error) {
            if (over) {
                return;
            }
            finish();
            ArcadiaDungeon.LOGGER.error("Construction interrompue (seed {}, origine {})",
                    dungeon.layout().seed(), origin.toShortString(), error);
            onFailure.accept(error.getMessage());
        }

        @Override
        public void dropped() {
            if (!over) {
                finish();
            }
        }

        @Override
        public String toString() {
            return "construction seed " + dungeon.layout().seed() + " en " + origin.toShortString() + ", pièce "
                    + piece + ", formes " + shaped + "/" + dungeon.size();
        }
    }

    /** Pose avec sa propre prise de chunks (rendue à la fin). */
    public void submit(ServerLevel level, PreparedDungeon dungeon, BlockPos origin,
                       Runnable onDone, Consumer<String> onFailure) {
        submit(level, dungeon, origin, null, onDone, onFailure, null);
    }

    /**
     * @param hold     chunks déjà pris par l'appelant (gardés après la pose), ou {@code null} pour une prise propre
     * @param progress avancement en pour cent, au plus une fois par seconde, ou {@code null}
     */
    public Job submit(ServerLevel level, PreparedDungeon dungeon, BlockPos origin, InstanceChunks.Hold hold,
                      Runnable onDone, Consumer<String> onFailure, IntConsumer progress) {
        Job job = new Job(level, dungeon, origin, hold, onDone, onFailure, progress);
        jobs.add(job);
        WorldWork.submit(job);
        return job;
    }

    public boolean idle() {
        return jobs.isEmpty() && completed.isEmpty();
    }

    public int running() {
        return jobs.size();
    }

    /** Fait avancer toute la file commune (pose, nettoyage, salles). */
    public void tick() {
        InstanceChunks.keepAwake();
        WorldWork.tick();
        Runnable next = completed.poll();
        if (next != null) {
            next.run();
        }
    }

    /** Arrêt du serveur. */
    public void clear() {
        WorldWork.clear();
        completed.clear();
        jobs.clear();
    }
}
