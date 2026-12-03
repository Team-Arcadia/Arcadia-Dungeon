package com.arcadia.dungeon.editor;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.world.BuildBudget;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.TemplatePlacement;
import com.arcadia.dungeon.world.WorldWork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Ouverture d'une pièce dans l'atelier sans bloquer le thread serveur : chunks pris par tickets asynchrones (jamais
 * de chargement bloquant), emplacement vidé puis pièce posée dans le budget commun de {@link WorldWork}. Pendant ce
 * temps le joueur reçoit l'état « en préparation » ; la session ne s'ouvre qu'une fois la pièce posée, avec le même
 * résultat bloc pour bloc que la pose immédiate ({@code TemplateWork.placeNow}). Thread serveur seulement.
 */
final class EditorPreparation {

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final Map<UUID, Job> jobs = new HashMap<>();

    /** Une pièce en préparation pour un joueur. */
    final class Job implements WorldWork.Task {
        private final EditorSession session;
        private final BoundingBox margin;
        private final InstanceChunks.Hold hold;
        private final TemplatePlacement placement;
        private final Consumer<EditorSession> ready;
        private final BiConsumer<EditorSession, String> failure;
        private final long started = System.nanoTime();
        private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        /** 0 : attente des chunks ; 1 : vidage ; 2 : pose ; 3 : vidage après une annulation. */
        private int stage;
        private boolean cancelled;
        private boolean over;

        private Job(EditorSession session, BoundingBox margin, StructureTemplate template,
                    Consumer<EditorSession> ready, BiConsumer<EditorSession, String> failure) {
            this.session = session;
            this.margin = margin;
            this.hold = InstanceChunks.holdBox(session.level(), margin);
            this.placement = new TemplatePlacement(template, session.origin(), new StructurePlaceSettings(),
                    RandomSource.create(0));
            this.ready = ready;
            this.failure = failure;
        }

        EditorSession session() {
            return session;
        }

        @Override
        public boolean step(WorldWork.Budget budget) {
            ServerLevel level = session.level();
            if (stage == 0) {
                if (cancelled) {
                    return end(false);
                }
                if (!hold.ready(budget)) {
                    if ((System.nanoTime() - started) / 50_000_000L > BuildBudget.chunkWaitTicks()) {
                        throw new IllegalStateException(Problem.of("editor_chunks_unloaded"));
                    }
                    return false;
                }
                stage = 1;
                cursor.set(margin.minX(), margin.minY(), margin.minZ());
            }
            if (stage == 1 && clear(level, budget)) {
                if (cancelled) {
                    return end(false);
                }
                stage = 2;
            }
            if (stage == 2) {
                if (cancelled) {
                    stage = 3;
                    cursor.set(margin.minX(), margin.minY(), margin.minZ());
                } else if (placement.step(level, budget) && placement.shapes(level, budget)) {
                    return end(true);
                }
            }
            if (stage == 3 && clear(level, budget)) {
                return end(false);
            }
            return false;
        }

        /** Vide la marge de la pièce dans le budget ; vrai une fois fini. */
        private boolean clear(ServerLevel level, WorldWork.Budget budget) {
            while (cursor.getY() <= margin.maxY()) {
                if (!budget.more()) {
                    return false;
                }
                if (!level.getBlockState(cursor).isAir()) {
                    level.setBlock(cursor, AIR, TemplatePlacement.FLAGS);
                }
                if (cursor.getX() < margin.maxX()) {
                    cursor.move(1, 0, 0);
                } else if (cursor.getZ() < margin.maxZ()) {
                    cursor.set(margin.minX(), cursor.getY(), cursor.getZ() + 1);
                } else {
                    cursor.set(margin.minX(), cursor.getY() + 1, margin.minZ());
                }
            }
            cursor.set(margin.minX(), margin.minY(), margin.minZ());
            return true;
        }

        private boolean end(boolean opened) {
            over = true;
            jobs.remove(session.player(), this);
            if (opened) {
                ready.accept(session);
            } else {
                InstanceChunks.release(session.level(), margin);
            }
            return true;
        }

        @Override
        public void failed(RuntimeException error) {
            if (over) {
                return;
            }
            over = true;
            jobs.remove(session.player(), this);
            InstanceChunks.release(session.level(), margin);
            ArcadiaDungeon.LOGGER.error("Éditeur : préparation de {} interrompue", session.piece().id(), error);
            if (!cancelled) {
                failure.accept(session, String.valueOf(error.getMessage()));
            }
        }

        @Override
        public void dropped() {
            if (!over) {
                over = true;
                InstanceChunks.release(session.level(), margin);
            }
        }

        @Override
        public String toString() {
            return "atelier : " + session.key() + " (étape " + stage + ")";
        }
    }

    /** Lance la préparation ; {@code ready} ouvre la session (chunks gardés jusqu'à sa fermeture). */
    void start(EditorSession session, BoundingBox margin, StructureTemplate template, Consumer<EditorSession> ready,
               BiConsumer<EditorSession, String> failure) {
        Job job = new Job(session, margin, template, ready, failure);
        jobs.put(session.player(), job);
        WorldWork.submit(job);
    }

    boolean preparing(UUID player) {
        return jobs.containsKey(player);
    }

    /** Sessions en préparation (emplacements et pièces déjà pris). */
    Collection<EditorSession> sessions() {
        List<EditorSession> sessions = new ArrayList<>(jobs.size());
        jobs.values().forEach(job -> sessions.add(job.session()));
        return sessions;
    }

    /** Abandon (fermeture, déconnexion) : ce qui a été posé est retiré, puis les chunks sont rendus. */
    boolean cancel(UUID player) {
        Job job = jobs.remove(player);
        if (job == null) {
            return false;
        }
        job.cancelled = true;
        return true;
    }

    /** Arrêt du serveur : la file commune abandonne les tâches elle-même. */
    void clear() {
        jobs.clear();
    }
}
