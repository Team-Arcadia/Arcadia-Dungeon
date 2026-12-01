package com.arcadia.dungeon.entity.enemy;

import com.arcadia.dungeon.world.WorldWork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Piliers de roche que le champion fait surgir : de vrais blocs, posés et retirés par {@link WorldWork} (budget du
 * serveur), jamais dans un bloc occupé ni sur un joueur. Seuls les blocs réellement posés sont retenus, et seuls
 * ceux-là sont retirés (s'ils sont encore des blocs de pilier) : rien d'autre dans l'arène n'est touché. Le retrait
 * ne dépend plus du boss une fois demandé : il aboutit même si le boss a disparu.
 */
final class PeaksPillars {

    static final int MAX = 6;
    static final int HEIGHT = 3;

    /** Blocs posés, partagés entre la pose en cours et le retrait. */
    static final class Columns {
        final long[] placed = new long[MAX * HEIGHT];
        int count;
        boolean cancelled;
        int full;
        volatile boolean done;
    }

    private final long[] bases = new long[MAX];
    private int planned;
    private Columns columns;

    static BlockState state(int level) {
        return level == HEIGHT - 1 ? Blocks.CHISELED_TUFF.defaultBlockState()
                : Blocks.POLISHED_BASALT.defaultBlockState();
    }

    static boolean ours(BlockState state) {
        return state.is(Blocks.CHISELED_TUFF) || state.is(Blocks.POLISHED_BASALT);
    }

    void clearPlan() {
        this.planned = 0;
    }

    boolean plan(BlockPos base) {
        long key = base.asLong();
        for (int i = 0; i < this.planned; i++) {
            if (this.bases[i] == key) {
                return false;
            }
        }
        if (this.planned >= MAX) {
            return false;
        }
        this.bases[this.planned++] = key;
        return true;
    }

    int planned() {
        return this.planned;
    }

    long base(int i) {
        return this.bases[i];
    }

    /** Vrai tant que des piliers sont debout ou en train de surgir. */
    boolean standing() {
        return this.columns != null;
    }

    /** Vrai quand la pose est finie et qu'au moins un pilier est monté sur toute sa hauteur : seul abri sûr. */
    boolean sheltering() {
        return this.columns != null && this.columns.done && this.columns.full > 0;
    }

    /** Blocs de pilier posés jusqu'ici (tests). */
    int placed() {
        return this.columns == null ? 0 : this.columns.count;
    }

    /** Fait surgir les piliers prévus. */
    void raise(ServerLevel level) {
        if (this.columns != null || this.planned == 0) {
            return;
        }
        Columns target = new Columns();
        this.columns = target;
        long[] at = java.util.Arrays.copyOf(this.bases, this.planned);
        WorldWork.submit(new WorldWork.Task() {
            private int index;

            @Override
            public boolean step(WorldWork.Budget budget) {
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                while (this.index < at.length * HEIGHT) {
                    if (target.cancelled) {
                        return true;
                    }
                    if (!budget.more()) {
                        return false;
                    }
                    int column = this.index / HEIGHT;
                    int height = this.index % HEIGHT;
                    this.index++;
                    pos.set(at[column]).move(0, height, 0);
                    if (!level.isLoaded(pos) || !level.getBlockState(pos).isAir()) {
                        // Occupé : la colonne s'arrête là.
                        this.index = (column + 1) * HEIGHT;
                        continue;
                    }
                    if (height == 0 && !level.getEntitiesOfClass(Player.class,
                            new AABB(pos.getX(), pos.getY(), pos.getZ(), pos.getX() + 1, pos.getY() + HEIGHT,
                                    pos.getZ() + 1)).isEmpty()) {
                        this.index = (column + 1) * HEIGHT;
                        continue;
                    }
                    level.setBlock(pos, state(height), Block.UPDATE_CLIENTS);
                    target.placed[target.count++] = pos.asLong();
                    if (height == HEIGHT - 1) {
                        target.full++;
                    }
                }
                target.done = true;
                return true;
            }
        });
    }

    /** Retire les piliers (éclats de roche à chaque bloc). Sans effet s'il n'y en a pas. */
    void crumble(ServerLevel level) {
        Columns target = this.columns;
        this.columns = null;
        if (target == null) {
            return;
        }
        target.cancelled = true;
        if (target.count > 0) {
            WorldWork.submit(remover(level, target));
        }
    }

    private static WorldWork.Task remover(ServerLevel level, Columns target) {
        return new WorldWork.Task() {
            private int index;

            @Override
            public boolean step(WorldWork.Budget budget) {
                BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
                while (this.index < target.count) {
                    if (!budget.more()) {
                        return false;
                    }
                    pos.set(target.placed[this.index++]);
                    BlockState state = level.getBlockState(pos);
                    if (ours(state)) {
                        level.levelEvent(2001, pos, Block.getId(state));
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                    }
                }
                return true;
            }

            @Override
            public boolean cleaning() {
                return true;
            }
        };
    }

    /** Blocs posés, pour la sauvegarde du boss. */
    long[] save() {
        return this.columns == null ? new long[0] : java.util.Arrays.copyOf(this.columns.placed, this.columns.count);
    }

    void load(long[] placed) {
        if (placed.length == 0) {
            return;
        }
        Columns target = new Columns();
        target.count = Math.min(placed.length, target.placed.length);
        System.arraycopy(placed, 0, target.placed, 0, target.count);
        target.full = target.count / HEIGHT;
        target.done = true;
        this.columns = target;
    }
}
