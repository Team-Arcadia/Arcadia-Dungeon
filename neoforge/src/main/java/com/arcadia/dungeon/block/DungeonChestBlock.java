package com.arcadia.dungeon.block;

import com.arcadia.dungeon.core.gear.ChestStyle;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Coffre de donjon du mod ({@code arcadia_dungeon:dungeon_chest}). Rendu par le modèle de son allure
 * ({@link #STYLE} = rang de {@link ChestStyle}) ; ouverture, butin par joueur et écran de butin jugés par
 * {@link com.arcadia.dungeon.gear.ChestLootService} (le clic est lu à l'évènement de clic droit, côté serveur).
 * Boîte de visée d'un bloc plein (les grands modèles débordent : clic facile), collision un peu plus basse.
 */
public final class DungeonChestBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public static final MapCodec<DungeonChestBlock> CODEC = simpleCodec(DungeonChestBlock::new);
    public static final IntegerProperty STYLE = IntegerProperty.create("style", 0, ChestStyle.values().length - 1);

    private static final VoxelShape SHAPE = Shapes.block();
    private static final VoxelShape COLLISION = Block.box(0, 0, 0, 16, 14, 16);

    public DungeonChestBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STYLE, 0));
    }

    /** État posé par le marqueur : orientation et allure. */
    public static BlockState state(Direction facing, ChestStyle style) {
        return ModBlocks.DUNGEON_CHEST.get().defaultBlockState()
                .setValue(FACING, facing != null && facing.getAxis().isHorizontal() ? facing : Direction.NORTH)
                .setValue(STYLE, style == null ? 0 : style.ordinal());
    }

    public static ChestStyle style(BlockState state) {
        ChestStyle style = state.hasProperty(STYLE) ? ChestStyle.byOrdinal(state.getValue(STYLE)) : null;
        return style == null ? ChestStyle.COMMON : style;
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STYLE);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return COLLISION;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        // L'ouverture est jugée par le serveur à l'évènement de clic (ChestLootService) ; ici, seulement le geste.
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DungeonChestBlockEntity(pos, state);
    }
}
