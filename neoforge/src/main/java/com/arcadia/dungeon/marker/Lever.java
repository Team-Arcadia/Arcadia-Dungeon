package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.world.InstanceMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;

import java.util.List;

/**
 * Levier vanilla réel : abaissé, il ouvre ses portes ; relevé, il les referme ; chaque bascule déclenche ses pièges. Son état est lu dans le
 * monde, donc tout ce qui le bascule compte (clic d'un joueur autorisé par {@link MarkerEvents}, redstone).
 */
public final class Lever extends Mechanism {

    private final BlockPos pos;
    private final List<HiddenDoor> doors;
    /** Pièges {@code trap} et vagues liés : chaque bascule les déclenche. */
    private final List<Mechanism> traps;
    private boolean powered;

    Lever(InstanceMarkers.Placed placed, List<HiddenDoor> doors, List<Mechanism> traps) {
        super(placed);
        this.pos = placed.min();
        this.doors = List.copyOf(doors);
        this.traps = List.copyOf(traps);
    }

    public BlockPos pos() {
        return pos;
    }

    boolean isAt(BlockPos other) {
        return pos.getX() == other.getX() && pos.getY() == other.getY() && pos.getZ() == other.getZ();
    }

    @Override
    void start(MarkerContext context) {
        BlockState state = context.level().getBlockState(pos);
        if (!(state.getBlock() instanceof LeverBlock)) {
            // La structure n'a pas de levier ici : on en pose un, relevé, sans prévenir les voisins.
            state = placeholder(placed.marker().facing());
            context.level().setBlock(pos, state, Block.UPDATE_CLIENTS);
        }
        powered = state.getValue(LeverBlock.POWERED);
    }

    @Override
    void scan(MarkerContext context) {
        BlockState state = context.level().getBlockState(pos);
        if (!(state.getBlock() instanceof LeverBlock)) {
            return;
        }
        boolean now = state.getValue(LeverBlock.POWERED);
        if (now == powered) {
            return;
        }
        powered = now;
        // Interrupteur : chaque bascule déclenche les pièges liés.
        for (int i = 0; i < traps.size(); i++) {
            traps.get(i).trigger(context);
        }
        for (int i = 0; i < doors.size(); i++) {
            if (now) {
                doors.get(i).open(context);
            } else {
                doors.get(i).close();
            }
        }
    }

    private static BlockState placeholder(Facing facing) {
        BlockState state = Blocks.LEVER.defaultBlockState();
        if (facing == null || facing == Facing.UP) {
            return state.setValue(LeverBlock.FACE, AttachFace.FLOOR);
        }
        if (facing == Facing.DOWN) {
            return state.setValue(LeverBlock.FACE, AttachFace.CEILING);
        }
        Direction direction = switch (facing) {
            case EAST -> Direction.EAST;
            case SOUTH -> Direction.SOUTH;
            case WEST -> Direction.WEST;
            default -> Direction.NORTH;
        };
        return state.setValue(LeverBlock.FACE, AttachFace.WALL).setValue(LeverBlock.FACING, direction);
    }
}
