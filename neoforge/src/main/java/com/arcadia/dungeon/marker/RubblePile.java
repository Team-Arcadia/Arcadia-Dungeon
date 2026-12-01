package com.arcadia.dungeon.marker;

import com.arcadia.dungeon.block.ModBlocks;
import com.arcadia.dungeon.world.WorldWork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;

/**
 * Gravats d'un éboulement : un tas irrégulier tiré par une graine (plus haut au centre, bords effrités), posé couche
 * par couche par {@link WorldWork} (budget du serveur), uniquement dans des cases d'air mémorisées : jamais dans un bloc
 * existant, jamais sur un joueur ni sur une créature vivante (la case attend puis est sautée). Seules les cases
 * réellement posées sont retenues et seules celles-là sont retirées (si elles sont encore des gravats). Un joueur ou une
 * créature pris dans le tas en fait sauter la case. Le retrait complet est synchrone et ne dépend de rien : fin de
 * partie, erreur, minuteur.
 */
final class RubblePile {

    /** Examens (toutes les {@link MarkerRuntime#SCAN} ticks) avant d'abandonner une case occupée. */
    static final int RETRIES = 12;

    private final long[] cells;
    private final int[] level;
    private final byte[] status;
    private int planned;
    private int placed;
    private int layers;
    private boolean cancelled;
    private boolean raising;
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private final List<LivingEntity> living = new ArrayList<>(4);

    private static final byte PLANNED = 0;
    private static final byte PLACED = 1;
    private static final byte SKIPPED = 2;
    private static final byte REMOVED = 3;

    RubblePile(int capacity) {
        this.cells = new long[capacity];
        this.level = new int[capacity];
        this.status = new byte[capacity];
    }

    static BlockState block() {
        return ModBlocks.RUBBLE.get().defaultBlockState();
    }

    static boolean ours(BlockState state) {
        return state.is(ModBlocks.RUBBLE.get());
    }

    int planned() {
        return planned;
    }

    /** Cases posées et encore en place. */
    int placed() {
        return placed;
    }

    /** Couche la plus haute (0 : la plus basse) qui porte encore une case posée, -1 s'il n'y en a plus. */
    int top() {
        int top = -1;
        for (int i = 0; i < planned; i++) {
            if (status[i] == PLACED) {
                top = Math.max(top, level[i]);
            }
        }
        return top;
    }

    boolean raising() {
        return raising;
    }

    long cell(int i) {
        return cells[i];
    }

    boolean isPlaced(int i) {
        return status[i] == PLACED;
    }

    /**
     * Tas sur la zone {@code [x0..x1] x [z0..z1]}, sol cherché autour de {@code y0}, {@code height} blocs au plus.
     * Couches rangées de bas en haut : chaque case repose sur la précédente.
     */
    void plan(ServerLevel world, long seed, int x0, int y0, int z0, int x1, int z1, int height) {
        planned = 0;
        layers = height;
        SplittableRandom random = new SplittableRandom(seed);
        int sx = x1 - x0 + 1;
        int sz = z1 - z0 + 1;
        int[] heights = new int[sx * sz];
        int[] grounds = new int[sx * sz];
        double cx = (sx - 1) / 2.0;
        double cz = (sz - 1) / 2.0;
        for (int dz = 0; dz < sz; dz++) {
            for (int dx = 0; dx < sx; dx++) {
                double ex = cx > 0 ? Math.abs(dx - cx) / (cx + 0.5) : 0;
                double ez = cz > 0 ? Math.abs(dz - cz) / (cz + 0.5) : 0;
                double edge = Math.max(ex, ez);
                // Tas : plein au centre, effrité au bord, rognures tirées par la graine ; jamais une case vide au sol.
                double h = height * (1 - 0.55 * edge * edge) + (random.nextDouble() - 0.5) * 1.4;
                int k = dx + dz * sx;
                heights[k] = Math.max(1, Math.min(height, (int) Math.round(h)));
                grounds[k] = ground(world, x0 + dx, y0, z0 + dz);
            }
        }
        for (int layer = 0; layer < height; layer++) {
            for (int dz = 0; dz < sz; dz++) {
                for (int dx = 0; dx < sx; dx++) {
                    int k = dx + dz * sx;
                    if (grounds[k] == Integer.MIN_VALUE || layer >= heights[k] || planned >= cells.length) {
                        continue;
                    }
                    BlockState state = world.getBlockState(cursor.set(x0 + dx, grounds[k] + layer, z0 + dz));
                    if (!state.isAir()) {
                        heights[k] = layer; // un bloc du décor : la colonne s'arrête dessous
                        continue;
                    }
                    cells[planned] = cursor.asLong();
                    level[planned] = layer;
                    status[planned] = PLANNED;
                    planned++;
                }
            }
        }
    }

    /** Sol de la colonne : première case d'air posée sur du solide, de {@code y0 + 1} à trois blocs plus bas. */
    private int ground(ServerLevel world, int x, int y0, int z) {
        for (int y = y0 + 1; y >= y0 - 3; y--) {
            if (world.getBlockState(cursor.set(x, y, z)).isAir()
                    && !world.getBlockState(cursor.set(x, y - 1, z)).getCollisionShape(world, cursor).isEmpty()) {
                return y;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Pose les cases prévues par {@link WorldWork} ; une case occupée attend les examens suivants ({@link #retry}). */
    void raise(ServerLevel world, MarkerContext context) {
        cancelled = false;
        raising = true;
        WorldWork.submit(new WorldWork.Task() {
            private int index;

            @Override
            public boolean step(WorldWork.Budget budget) {
                while (index < planned) {
                    if (cancelled) {
                        raising = false;
                        return true;
                    }
                    if (!budget.more()) {
                        return false;
                    }
                    place(world, context, index++);
                }
                raising = false;
                return true;
            }

            @Override
            public void failed(RuntimeException error) {
                raising = false;
                removeAll(world);
            }

            @Override
            public void dropped() {
                raising = false;
            }
        });
    }

    /** Une case : posée si elle est encore de l'air et que rien de vivant ne s'y trouve. */
    private boolean place(ServerLevel world, MarkerContext context, int i) {
        if (status[i] != PLANNED || cancelled) {
            return false;
        }
        cursor.set(cells[i]);
        if (!world.isLoaded(cursor) || !world.getBlockState(cursor).isAir()) {
            status[i] = SKIPPED;
            return false;
        }
        if (occupied(world, context, cursor)) {
            return false; // attend : réessayée aux examens suivants
        }
        // Une case ne flotte pas : celle du dessous (si elle est du tas) doit être posée.
        if (level[i] > 0) {
            cursor.move(0, -1, 0);
            boolean support = !world.getBlockState(cursor).getCollisionShape(world, cursor).isEmpty();
            cursor.move(0, 1, 0);
            if (!support) {
                return false; // la case du dessous attend encore
            }
        }
        world.setBlock(cursor, block(), Block.UPDATE_CLIENTS);
        status[i] = PLACED;
        placed++;
        return true;
    }

    private boolean occupied(ServerLevel world, MarkerContext context, BlockPos pos) {
        AABB box = new AABB(pos);
        List<ServerPlayer> players = context.players();
        for (int p = 0; p < players.size(); p++) {
            ServerPlayer player = players.get(p);
            if (!player.isRemoved() && player.level() == world && player.getBoundingBox().intersects(box)) {
                return true;
            }
        }
        living.clear();
        world.getEntities(EntityTypeTest.forClass(LivingEntity.class), box, LivingEntity::isAlive, living, 1);
        boolean any = !living.isEmpty();
        living.clear();
        return any;
    }

    /** Examen : cases prévues encore libres posées, cases occupées depuis trop longtemps abandonnées. */
    void retry(ServerLevel world, MarkerContext context, int scans) {
        if (raising) {
            return;
        }
        for (int i = 0; i < planned; i++) {
            if (status[i] == PLANNED && !place(world, context, i) && status[i] == PLANNED && scans >= RETRIES) {
                status[i] = SKIPPED;
            }
        }
    }

    /**
     * Examen : un joueur ou une créature dans un bloc du tas en fait sauter la case (jamais d'étouffement ni de mob
     * coincé). Sans allocation hors de la recherche des créatures, faite dans la boîte du tas seulement.
     */
    void free(ServerLevel world, MarkerContext context, AABB pile) {
        if (placed == 0) {
            return;
        }
        List<ServerPlayer> players = context.players();
        for (int p = 0; p < players.size(); p++) {
            ServerPlayer player = players.get(p);
            if (!player.isRemoved() && player.level() == world && player.getBoundingBox().intersects(pile)) {
                carve(world, player.getBoundingBox());
            }
        }
        living.clear();
        world.getEntities(EntityTypeTest.forClass(LivingEntity.class), pile, LivingEntity::isAlive, living, 16);
        for (int i = 0; i < living.size(); i++) {
            carve(world, living.get(i).getBoundingBox());
        }
        living.clear();
    }

    private void carve(ServerLevel world, AABB body) {
        AABB inner = body.deflate(0.01);
        for (int i = 0; i < planned; i++) {
            if (status[i] != PLACED) {
                continue;
            }
            cursor.set(cells[i]);
            if (inner.intersects(cursor.getX(), cursor.getY(), cursor.getZ(), cursor.getX() + 1, cursor.getY() + 1,
                    cursor.getZ() + 1)) {
                remove(world, i, true);
            }
        }
    }

    /** Retire la couche {@code layer} (poussière à chaque case) ; rend le nombre de cases retirées. */
    int dropLayer(ServerLevel world, int layer) {
        int removed = 0;
        for (int i = 0; i < planned; i++) {
            if (status[i] == PLACED && level[i] == layer) {
                remove(world, i, removed % 3 == 0);
                removed++;
            }
        }
        return removed;
    }

    /** Tout retirer, tout de suite (fin de partie, erreur, minuteur). Rien ne sera plus posé ensuite. */
    void removeAll(ServerLevel world) {
        cancelled = true;
        for (int i = 0; i < planned; i++) {
            if (status[i] == PLACED) {
                remove(world, i, false);
            } else if (status[i] == PLANNED) {
                status[i] = SKIPPED;
            }
        }
    }

    private void remove(ServerLevel world, int i, boolean dust) {
        cursor.set(cells[i]);
        BlockState state = world.getBlockState(cursor);
        if (ours(state)) {
            world.setBlock(cursor, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            if (dust) {
                world.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), cursor.getX() + 0.5,
                        cursor.getY() + 0.5, cursor.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.05);
            }
        }
        status[i] = REMOVED;
        placed--;
    }

    int layers() {
        return layers;
    }
}
