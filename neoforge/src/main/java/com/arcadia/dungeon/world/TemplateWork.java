package com.arcadia.dungeon.world;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.util.function.Consumer;

/**
 * Pose d'un gabarit seul (lieu central, pièce de l'atelier) dans la file commune : prise asynchrone des chunks,
 * vidage facultatif d'une boîte, pose et passe des formes dans le budget, puis rappel. Les chunks pris ici sont
 * rendus à la fin, même en cas d'échec.
 */
public final class TemplateWork implements WorldWork.Task {

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private final ServerLevel level;
    private final InstanceChunks.Hold chunks;
    private final BoundingBox clear;
    private final TemplatePlacement placement;
    private final Runnable onDone;
    private final Consumer<String> onFailure;
    private final long started = System.nanoTime();
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private boolean clearing;
    private boolean over;

    /**
     * @param clear boîte vidée avant la pose, ou {@code null}
     * @param hold  boîte dont les chunks sont pris pendant la pose
     */
    public TemplateWork(ServerLevel level, StructureTemplate template, BlockPos position, StructurePlaceSettings settings,
                        RandomSource random, BoundingBox hold, BoundingBox clear, Runnable onDone,
                        Consumer<String> onFailure) {
        this.level = level;
        this.chunks = InstanceChunks.hold(level, InstanceChunks.chunksOf(hold));
        this.clear = clear;
        this.placement = new TemplatePlacement(template, position, settings, random);
        this.onDone = onDone;
        this.onFailure = onFailure;
        if (clear != null) {
            clearing = true;
            cursor.set(clear.minX(), clear.minY(), clear.minZ());
        }
    }

    /**
     * Pose immédiate, sans voisins ni recalcul de forme pendant la pose (passe des formes à la fin) : pour une pièce
     * seule qui doit être là au retour de l'appel (atelier de l'éditeur).
     */
    public static void placeNow(ServerLevel level, StructureTemplate template, BlockPos position,
                                StructurePlaceSettings settings, RandomSource random) {
        TemplatePlacement placement = new TemplatePlacement(template, position, settings, random);
        WorldWork.Budget budget = WorldWork.Budget.unlimited();
        placement.step(level, budget);
        placement.shapes(level, budget);
    }

    /** Vidage immédiat d'une boîte en sautant les sections vides, sans voisins. */
    public static void clearNow(ServerLevel level, BoundingBox box) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunk(cx, cz);
                for (int sy = box.minY() >> 4; sy <= box.maxY() >> 4; sy++) {
                    int index = level.getSectionIndexFromSectionY(sy);
                    if (index < 0 || index >= chunk.getSections().length || chunk.getSection(index).hasOnlyAir()) {
                        continue;
                    }
                    for (int y = Math.max(box.minY(), sy << 4); y <= Math.min(box.maxY(), (sy << 4) + 15); y++) {
                        for (int z = Math.max(box.minZ(), cz << 4); z <= Math.min(box.maxZ(), (cz << 4) + 15); z++) {
                            for (int x = Math.max(box.minX(), cx << 4); x <= Math.min(box.maxX(), (cx << 4) + 15); x++) {
                                if (!chunk.getBlockState(pos.set(x, y, z)).isAir()) {
                                    level.setBlock(pos, AIR, TemplatePlacement.FLAGS);
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    /** Met la tâche dans la file commune. */
    public TemplateWork submit() {
        WorldWork.submit(this);
        return this;
    }

    public boolean done() {
        return over;
    }

    @Override
    public boolean step(WorldWork.Budget budget) {
        if (!chunks.ready(budget)) {
            if ((System.nanoTime() - started) / 50_000_000L > BuildBudget.chunkWaitTicks()) {
                throw new IllegalStateException("chunks non chargés");
            }
            return false;
        }
        if (clearing && !clearBox(budget)) {
            return false;
        }
        if (!placement.step(level, budget) || !placement.shapes(level, budget)) {
            return false;
        }
        over = true;
        chunks.release();
        onDone.run();
        return true;
    }

    private boolean clearBox(WorldWork.Budget budget) {
        while (cursor.getY() <= clear.maxY()) {
            if (!budget.more()) {
                return false;
            }
            if (!level.getBlockState(cursor).isAir()) {
                level.setBlock(cursor, AIR, TemplatePlacement.FLAGS);
            }
            if (cursor.getX() < clear.maxX()) {
                cursor.move(1, 0, 0);
            } else if (cursor.getZ() < clear.maxZ()) {
                cursor.set(clear.minX(), cursor.getY(), cursor.getZ() + 1);
            } else {
                cursor.set(clear.minX(), cursor.getY() + 1, clear.minZ());
            }
        }
        clearing = false;
        return true;
    }

    @Override
    public void failed(RuntimeException error) {
        over = true;
        chunks.release();
        ArcadiaDungeon.LOGGER.error("Pose d'un gabarit interrompue en {}", cursor.toShortString(), error);
        onFailure.accept(error.getMessage());
    }

    @Override
    public void dropped() {
        over = true;
        chunks.release();
    }
}
