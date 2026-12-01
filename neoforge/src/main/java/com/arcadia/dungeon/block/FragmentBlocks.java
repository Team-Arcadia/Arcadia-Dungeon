package com.arcadia.dungeon.block;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Stèle et pupitre des fragments de récit : posés par le marqueur {@code fragment} au début d'une partie, sans objet,
 * incassables en survie, sans butin.
 */
public final class FragmentBlocks {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ArcadiaDungeon.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ArcadiaDungeon.MOD_ID);

    public static final DeferredBlock<FragmentSteleBlock> FRAGMENT_STELE = BLOCKS.register("fragment_stele",
            () -> new FragmentSteleBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.DEEPSLATE)
                    .strength(-1.0F, 3_600_000.0F)
                    .noLootTable()
                    .noOcclusion()
                    .sound(SoundType.DEEPSLATE)
                    .pushReaction(PushReaction.BLOCK)
                    .lightLevel(state -> state.getValue(FragmentSteleBlock.LIT) ? 6 : 0)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FragmentSteleBlockEntity>>
            FRAGMENT_STELE_ENTITY = BLOCK_ENTITIES.register("fragment_stele",
                    () -> BlockEntityType.Builder.of(FragmentSteleBlockEntity::new, FRAGMENT_STELE.get()).build(null));

    private FragmentBlocks() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }
}
