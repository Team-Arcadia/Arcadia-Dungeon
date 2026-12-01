package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.block.FragmentSteleBlock;
import com.arcadia.dungeon.block.FragmentSteleBlockEntity;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.MarkerParams;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.WorldWork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;

/**
 * Fragment de récit : au début de la partie, une stèle gravée ou un pupitre de bronze ({@link FragmentSteleBlock}) est
 * posé à la place du marqueur par le travail du monde ({@link WorldWork}, au budget), avec l'id du fragment. La lecture
 * se fait au clic ({@code FragmentService}) ; rien au tick.
 */
public final class FragmentMarker extends Mechanism {

    private final BlockPos pos;
    private final String fragment;
    private final FragmentSteleBlock.Style style;
    private boolean posed;

    FragmentMarker(InstanceMarkers.Placed placed) {
        super(placed);
        MarkerParams params = placed.marker().params();
        this.pos = placed.min();
        String id = params.text("fragment");
        this.fragment = id == null ? "" : id;
        this.style = FragmentSteleBlock.Style.of(params.text("style"));
    }

    public BlockPos pos() {
        return pos;
    }

    public String fragment() {
        return fragment;
    }

    /** Vrai une fois la stèle posée. */
    public boolean isPlaced() {
        return posed;
    }

    @Override
    void start(MarkerContext context) {
        ServerLevel level = context.level();
        Direction facing = facing(placed.marker().facing());
        WorldWork.submit(budget -> {
            level.setBlock(pos, FragmentSteleBlock.state(facing, style, true), Block.UPDATE_CLIENTS);
            if (level.getBlockEntity(pos) instanceof FragmentSteleBlockEntity stele) {
                stele.setFragment(fragment);
            }
            posed = true;
            return true;
        });
    }

    static Direction facing(Facing facing) {
        return facing == null ? Direction.NORTH : switch (facing) {
            case EAST -> Direction.EAST;
            case SOUTH -> Direction.SOUTH;
            case WEST -> Direction.WEST;
            default -> Direction.NORTH;
        };
    }
}
