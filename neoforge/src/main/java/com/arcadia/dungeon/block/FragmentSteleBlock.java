package com.arcadia.dungeon.block;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.Locale;

/**
 * Stèle de roche gravée à filon ambré, ou pupitre de bronze : porte un fragment de récit
 * ({@link FragmentSteleBlockEntity}). La lecture est jugée par le serveur à l'évènement de clic
 * ({@code FragmentService}) ; ici, seulement le geste.
 */
public final class FragmentSteleBlock extends HorizontalDirectionalBlock implements EntityBlock {

    public enum Style implements StringRepresentable {
        STELE, LECTERN;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Style of(String id) {
            return "lectern".equals(id) ? LECTERN : STELE;
        }
    }

    public static final MapCodec<FragmentSteleBlock> CODEC = simpleCodec(FragmentSteleBlock::new);
    public static final EnumProperty<Style> STYLE = EnumProperty.create("style", Style.class);
    /** Filon allumé (lumière douce) ; éteint : stèle muette (aperçus). */
    public static final BooleanProperty LIT = BooleanProperty.create("lit");

    private static final VoxelShape STELE_SHAPE = Block.box(2, 0, 3, 14, 16, 13);
    private static final VoxelShape LECTERN_SHAPE = Block.box(2, 0, 2, 14, 15, 14);

    public FragmentSteleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STYLE, Style.STELE)
                .setValue(LIT, true));
    }

    /** État posé par le marqueur. */
    public static BlockState state(Direction facing, Style style, boolean lit) {
        return FragmentBlocks.FRAGMENT_STELE.get().defaultBlockState()
                .setValue(FACING, facing != null && facing.getAxis().isHorizontal() ? facing : Direction.NORTH)
                .setValue(STYLE, style == null ? Style.STELE : style)
                .setValue(LIT, lit);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STYLE, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(STYLE) == Style.LECTERN ? LECTERN_SHAPE : STELE_SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
                                               BlockHitResult hit) {
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FragmentSteleBlockEntity(pos, state);
    }
}
