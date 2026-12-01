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
 * Blocs du mod. Le coffre de donjon n'a pas d'objet : il est posé par le marqueur {@code chest} au début d'une partie,
 * jamais fabriqué ni ramassé (aucun doublon du coffre vanilla dans l'inventaire ou l'onglet créatif).
 */
public final class ModBlocks {

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ArcadiaDungeon.MOD_ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ArcadiaDungeon.MOD_ID);

    /** Coffre de donjon : incassable en survie, sans butin vanilla, résistant aux explosions, immobile. */
    public static final DeferredBlock<DungeonChestBlock> DUNGEON_CHEST = BLOCKS.register("dungeon_chest",
            () -> new DungeonChestBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.WOOD)
                    .strength(-1.0F, 3_600_000.0F)
                    .noLootTable()
                    .noOcclusion()
                    .sound(SoundType.WOOD)
                    .pushReaction(PushReaction.BLOCK)
                    .lightLevel(state -> 4)));

    @SuppressWarnings("DataFlowIssue")
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DungeonChestBlockEntity>>
            DUNGEON_CHEST_ENTITY = BLOCK_ENTITIES.register("dungeon_chest",
                    () -> BlockEntityType.Builder.of(DungeonChestBlockEntity::new, DUNGEON_CHEST.get()).build(null));

    private ModBlocks() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
    }
}
