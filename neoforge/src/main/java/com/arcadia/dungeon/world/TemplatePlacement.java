package com.arcadia.dungeon.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.material.FluidState;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Pose d'un gabarit comme {@link StructureTemplate#placeInWorld}, mais découpée bloc par bloc : interruptible entre
 * deux blocs, sans mise à jour des voisins pendant la pose ({@link Block#UPDATE_KNOWN_SHAPE}). Les formes (clôtures,
 * escaliers, vitres) sont recalculées ensuite par {@link #shapes}, une fois tout posé. Même ordre de blocs et même
 * tirage des graines de butin que la pose vanilla.
 */
public final class TemplatePlacement {

    /** Pose sans voisins ni recalcul de forme ; les clients sont prévenus. */
    public static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Direction[] LIQUID_SIDES = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH,
            Direction.WEST};
    private static final MethodHandle PALETTES;
    private static final MethodHandle ENTITIES;
    private static final MethodHandle ADD_ENTITIES;

    static {
        try {
            MethodHandles.Lookup lookup = MethodHandles.privateLookupIn(StructureTemplate.class, MethodHandles.lookup());
            PALETTES = lookup.findGetter(StructureTemplate.class, "palettes", List.class);
            ENTITIES = lookup.findGetter(StructureTemplate.class, "entityInfoList", List.class);
            ADD_ENTITIES = lookup.findVirtual(StructureTemplate.class, "addEntitiesToWorld", MethodType.methodType(
                    void.class, net.minecraft.world.level.ServerLevelAccessor.class, BlockPos.class,
                    StructurePlaceSettings.class));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private final StructureTemplate template;
    private final BlockPos position;
    private final StructurePlaceSettings settings;
    private final RandomSource random;
    private List<StructureTemplate.StructureBlockInfo> blocks;
    /** Vrai si {@link #blocks} est déjà en coordonnées du monde (gabarit à processeurs). */
    private boolean processed;
    private int next;
    private int shaped;
    private boolean finished;
    private final List<BlockPos> waterlogged = new ArrayList<>();
    private final List<BlockPos> sources = new ArrayList<>();

    public TemplatePlacement(StructureTemplate template, BlockPos position, StructurePlaceSettings settings,
                             RandomSource random) {
        this.template = template;
        this.position = position.immutable();
        this.settings = settings;
        this.random = random;
    }

    public boolean finished() {
        return finished;
    }

    /** Blocs du gabarit (posés ou non). */
    public int size() {
        return blocks == null ? 0 : blocks.size();
    }

    public int placed() {
        return next;
    }

    /**
     * Pose des blocs tant que le budget le permet.
     *
     * @return vrai quand tout le gabarit est posé
     */
    public boolean step(ServerLevel level, WorldWork.Budget budget) {
        if (finished) {
            return true;
        }
        if (blocks == null) {
            start(level);
        }
        while (next < blocks.size()) {
            if (!budget.more()) {
                return false;
            }
            placeOne(level, blocks.get(next++));
        }
        liquids(level);
        if (!settings.isIgnoreEntities() && !entities().isEmpty()) {
            try {
                ADD_ENTITIES.invoke(template, level, position, settings);
            } catch (Throwable e) {
                throw new IllegalStateException("entités du gabarit non posées", e);
            }
        }
        finished = true;
        return true;
    }

    /**
     * Passe des formes, après la pose de tout ce qui touche ce gabarit : chaque bloc posé prend la forme que lui
     * donnent ses voisins (même résultat que la passe vanilla, sans prévenir les voisins).
     *
     * @return vrai quand tout le gabarit est passé
     */
    public boolean shapes(ServerLevel level, WorldWork.Budget budget) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        while (shaped < next) {
            if (!budget.more()) {
                return false;
            }
            StructureTemplate.StructureBlockInfo info = blocks.get(shaped++);
            if (info.state().isAir()) {
                continue;
            }
            worldPos(info, cursor);
            BlockState state = level.getBlockState(cursor);
            BlockState shaped = Block.updateFromNeighbourShapes(state, level, cursor);
            if (shaped != state) {
                level.setBlock(cursor, shaped, FLAGS);
            }
        }
        return true;
    }

    private void start(ServerLevel level) {
        List<StructureTemplate.StructureBlockInfo> palette = palette();
        if (settings.getProcessors().isEmpty()) {
            blocks = palette;
        } else {
            blocks = StructureTemplate.processBlockInfos(level, position, position, settings, palette, template);
            processed = true;
        }
    }

    @SuppressWarnings("unchecked")
    private List<StructureTemplate.StructureBlockInfo> palette() {
        try {
            List<StructureTemplate.Palette> palettes = (List<StructureTemplate.Palette>) PALETTES.invoke(template);
            return palettes.isEmpty() ? List.of() : settings.getRandomPalette(palettes, position).blocks();
        } catch (Throwable e) {
            throw new IllegalStateException("gabarit illisible", e);
        }
    }

    @SuppressWarnings("unchecked")
    private List<StructureTemplate.StructureEntityInfo> entities() {
        try {
            return (List<StructureTemplate.StructureEntityInfo>) ENTITIES.invoke(template);
        } catch (Throwable e) {
            throw new IllegalStateException("gabarit illisible", e);
        }
    }

    private BlockPos worldPos(StructureTemplate.StructureBlockInfo info, BlockPos.MutableBlockPos out) {
        if (processed) {
            return out.set(info.pos());
        }
        return out.set(StructureTemplate.calculateRelativePosition(settings, info.pos())).move(position);
    }

    private void placeOne(ServerLevel level, StructureTemplate.StructureBlockInfo info) {
        BlockPos pos = processed ? info.pos()
                : StructureTemplate.calculateRelativePosition(settings, info.pos()).offset(position);
        CompoundTag nbt = info.nbt() == null ? null : info.nbt().copy();
        FluidState fluid = settings.shouldApplyWaterlogging() ? level.getFluidState(pos) : null;
        BlockState state = info.state().mirror(settings.getMirror()).rotate(settings.getRotation());
        if (nbt != null) {
            Clearable.tryClear(level.getBlockEntity(pos));
            level.setBlock(pos, Blocks.BARRIER.defaultBlockState(), Block.UPDATE_INVISIBLE | Block.UPDATE_KNOWN_SHAPE);
        }
        if (!level.setBlock(pos, state, FLAGS)) {
            return;
        }
        if (nbt != null) {
            BlockEntity entity = level.getBlockEntity(pos);
            if (entity != null) {
                if (entity instanceof RandomizableContainer) {
                    nbt.putLong("LootTableSeed", random.nextLong());
                }
                entity.loadWithComponents(nbt, level.registryAccess());
                entity.setChanged();
            }
        }
        if (fluid != null) {
            if (state.getFluidState().isSource()) {
                sources.add(pos);
            } else if (state.getBlock() instanceof LiquidBlockContainer container) {
                container.placeLiquid(level, pos, state, fluid);
                if (!fluid.isSource()) {
                    waterlogged.add(pos);
                }
            }
        }
    }

    /** Blocs à eau à côté d'une source posée : même passe que la pose vanilla. */
    private void liquids(ServerLevel level) {
        boolean changed = true;
        while (changed && !waterlogged.isEmpty()) {
            changed = false;
            Iterator<BlockPos> it = waterlogged.iterator();
            while (it.hasNext()) {
                BlockPos pos = it.next();
                FluidState fluid = level.getFluidState(pos);
                for (int i = 0; i < LIQUID_SIDES.length && !fluid.isSource(); i++) {
                    BlockPos side = pos.relative(LIQUID_SIDES[i]);
                    FluidState near = level.getFluidState(side);
                    if (near.isSource() && !sources.contains(side)) {
                        fluid = near;
                    }
                }
                if (fluid.isSource()) {
                    BlockState state = level.getBlockState(pos);
                    if (state.getBlock() instanceof LiquidBlockContainer container) {
                        container.placeLiquid(level, pos, state, fluid);
                        changed = true;
                        it.remove();
                    }
                }
            }
        }
        waterlogged.clear();
        sources.clear();
    }
}
