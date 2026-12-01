package com.arcadia.dungeon.mist;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.WorldWork;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Construit la salle au-dessus de la brume, entièrement par code et en blocs vanilla (rien d'externe) : île flottante
 * en cône sous la plate-forme, sol d'encre incrusté de cercles de quartz, colonnade de seize fûts de quartz aux
 * chapiteaux de cuivre, architrave, coupole de verre laiteux à nervures de cuivre et oculus, longue table de cuivre,
 * sièges à hauts dossiers, estrade et alcôve du siège du haut, arche de la porte, lumières invisibles. Déterministe.
 * Le plan est d'abord enregistré (sans toucher au monde), puis posé dans le budget commun de {@link WorldWork}.
 */
final class MistHallBuilder {

    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState INK = Blocks.POLISHED_DEEPSLATE.defaultBlockState();
    private static final BlockState INK_TILE = Blocks.DEEPSLATE_TILES.defaultBlockState();
    private static final BlockState QUARTZ = Blocks.SMOOTH_QUARTZ.defaultBlockState();
    private static final BlockState QUARTZ_PILLAR = Blocks.QUARTZ_PILLAR.defaultBlockState()
            .setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
    private static final BlockState QUARTZ_CHISELED = Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState();
    private static final BlockState BRASS = Blocks.WAXED_CUT_COPPER.defaultBlockState();
    private static final BlockState BRASS_DARK = Blocks.WAXED_EXPOSED_CUT_COPPER.defaultBlockState();
    private static final BlockState BRASS_GRATE = Blocks.WAXED_COPPER_GRATE.defaultBlockState();
    private static final BlockState BRASS_SLAB = Blocks.WAXED_CUT_COPPER_SLAB.defaultBlockState()
            .setValue(SlabBlock.TYPE, SlabType.TOP);
    private static final BlockState STONE = Blocks.SMOOTH_STONE.defaultBlockState();
    private static final BlockState GLASS = Blocks.WHITE_STAINED_GLASS.defaultBlockState();
    private static final BlockState BLACKSTONE = Blocks.POLISHED_BLACKSTONE.defaultBlockState();
    private static final BlockState BLACKSTONE_BRICKS = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
    private static final BlockState LIGHT = Blocks.LIGHT.defaultBlockState();
    private static final BlockState[] ROCK = {Blocks.DEEPSLATE.defaultBlockState(), Blocks.TUFF.defaultBlockState(),
            Blocks.CALCITE.defaultBlockState(), Blocks.COBBLED_DEEPSLATE.defaultBlockState()};

    /** Opération « vider si plein » (restes d'une version précédente au-dessus du sol). */
    private static final int CLEAR = -1;

    private final LongArrayList positions = new LongArrayList(300_000);
    private final IntArrayList ops = new IntArrayList(300_000);
    private final List<BlockState> palette = new ArrayList<>();
    private final Map<BlockState, Integer> paletteIndex = new HashMap<>();

    private MistHallBuilder() {}

    /** Plan de toute la salle, enregistré sans toucher au monde. */
    static MistHallBuilder plan() {
        MistHallBuilder b = new MistHallBuilder();
        b.island();
        b.floor();
        b.steps();
        b.colonnade();
        b.dome();
        b.alcove();
        b.table();
        b.seats();
        b.door();
        b.lights();
        return b;
    }

    /** Opérations du plan. */
    int size() {
        return ops.size();
    }

    /**
     * Tâche de pose dans la file commune : attend que les chunks soient chargés (prise asynchrone), pose dans le
     * budget, rend les chunks à la fin (même en cas d'échec), puis appelle {@code onDone} avec le nombre de blocs.
     */
    WorldWork.Task task(ServerLevel level, java.util.function.IntConsumer onDone, Runnable onFailure) {
        return new WorldWork.Task() {
            private final InstanceChunks.Hold chunks = InstanceChunks.hold(level, InstanceChunks.chunksOf(
                    new BoundingBox(-MistHall.PLATFORM_R - 16, 0, -MistHall.PLATFORM_R - 16,
                            MistHall.PLATFORM_R + 16, 0, MistHall.PLATFORM_R + 16)));
            private final BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            private int next;
            private int placed;

            @Override
            public boolean step(WorldWork.Budget budget) {
                if (!chunks.ready(budget)) {
                    return false;
                }
                while (next < ops.size()) {
                    if (!budget.more()) {
                        return false;
                    }
                    pos.set(positions.getLong(next));
                    int op = ops.getInt(next++);
                    if (op == CLEAR) {
                        if (!level.getBlockState(pos).isAir()) {
                            level.setBlock(pos, AIR, FLAGS);
                            placed++;
                        }
                    } else {
                        level.setBlock(pos, palette.get(op), FLAGS);
                        placed++;
                    }
                }
                chunks.release();
                onDone.accept(placed);
                return true;
            }

            @Override
            public void failed(RuntimeException error) {
                chunks.release();
                onFailure.run();
            }

            @Override
            public void dropped() {
                chunks.release();
            }

            @Override
            public String toString() {
                return "salle de brume";
            }
        };
    }

    private void set(int x, int y, int z, BlockState state) {
        positions.add(BlockPos.asLong(x, y, z));
        ops.add(paletteIndex.computeIfAbsent(state, key -> {
            palette.add(key);
            return palette.size() - 1;
        }));
    }

    private void clearIfSolid(int x, int y, int z) {
        positions.add(BlockPos.asLong(x, y, z));
        ops.add(CLEAR);
    }

    private static int hash(int x, int y, int z) {
        int h = x * 73856093 ^ y * 19349663 ^ z * 83492791;
        h ^= h >>> 13;
        return h * 0x5bd1e995 >>> 1;
    }

    /** Cône de roche sous la plate-forme, bord déchiqueté : la pointe plonge dans la mer de brume. */
    private void island() {
        int r0 = MistHall.PLATFORM_R;
        for (int y = MistHall.FLOOR - 1; y >= MistHall.MIST_LOW - 8; y--) {
            double t = (double) (y - (MistHall.MIST_LOW - 9)) / (MistHall.FLOOR - (MistHall.MIST_LOW - 9));
            double r = r0 * Math.pow(Math.max(0, t), 0.75);
            int ri = (int) Math.ceil(r);
            for (int x = -ri; x <= ri; x++) {
                for (int z = -ri; z <= ri; z++) {
                    double d = Math.sqrt(x * x + z * z) + (hash(x, y, z) % 100) / 60.0;
                    if (d <= r) {
                        set(x, y, z, ROCK[hash(x, y * 3, z) % ROCK.length]);
                    }
                }
            }
        }
    }

    /** Sol d'encre, dalles en anneaux, deux cercles de quartz, rayons de cuivre vers la table, margelle de quartz. */
    private void floor() {
        int r0 = MistHall.PLATFORM_R;
        int y = MistHall.FLOOR;
        for (int x = -r0; x <= r0; x++) {
            for (int z = -r0; z <= r0; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > r0 + 0.3) {
                    continue;
                }
                BlockState s = ((int) d / 3) % 2 == 0 ? INK : INK_TILE;
                if (Math.abs(d - 9.5) < 0.6 || Math.abs(d - 17.5) < 0.6 || d > r0 - 1.2) {
                    s = QUARTZ;
                }
                double a = Math.toDegrees(Math.atan2(z, x));
                double spoke = Math.abs(((a % 22.5) + 22.5) % 22.5 - 11.25);
                if (d > 10.5 && d < 17 && spoke < 0.9 * 11.25 / d * 3) {
                    s = BRASS_DARK;
                }
                set(x, y, z, s);
                for (int h = 1; h <= 80; h++) {
                    clearIfSolid(x, y + h, z);
                }
            }
        }
    }

    /** Seize fûts de quartz, base ciselée, chapiteau de cuivre ; un vide plein est (porte) et plein ouest (alcôve). */
    private void colonnade() {
        for (int i = 0; i < MistHall.COLUMNS; i++) {
            double a = Math.toRadians(180.0 / MistHall.COLUMNS + i * 360.0 / MistHall.COLUMNS);
            int cx = (int) Math.round(Math.cos(a) * MistHall.COLUMN_R);
            int cz = (int) Math.round(Math.sin(a) * MistHall.COLUMN_R);
            for (int y = MistHall.FLOOR + 1; y <= MistHall.COLUMN_TOP; y++) {
                boolean base = y <= MistHall.FLOOR + 2;
                boolean capital = y >= MistHall.COLUMN_TOP - 1;
                double r = base || capital ? 3.4 : 2.6;
                for (int dx = -4; dx <= 4; dx++) {
                    for (int dz = -4; dz <= 4; dz++) {
                        if (dx * dx + dz * dz <= r * r) {
                            BlockState s = base ? QUARTZ_CHISELED : capital ? BRASS : QUARTZ_PILLAR;
                            if (!base && !capital && (y - MistHall.FLOOR) % 9 == 0) {
                                s = BRASS_DARK;
                            }
                            set(cx + dx, y, cz + dz, s);
                        }
                    }
                }
            }
        }
        // Architrave : anneau de pierre lisse et bandeau de cuivre ; tambour plein percé de baies, corniche de cuivre.
        for (int x = -30; x <= 30; x++) {
            for (int z = -30; z <= 30; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d >= MistHall.COLUMN_R - 3.4 && d <= MistHall.COLUMN_R + 3.4) {
                    set(x, MistHall.COLUMN_TOP + 1, z, STONE);
                    set(x, MistHall.COLUMN_TOP + 2, z, d > MistHall.COLUMN_R + 2.4 ? BRASS : STONE);
                    set(x, MistHall.COLUMN_TOP + 3, z, d > MistHall.COLUMN_R + 2.4 ? BRASS_GRATE : QUARTZ);
                }
                if (d >= MistHall.COLUMN_R - 1.2 && d <= MistHall.COLUMN_R + 1.2) {
                    double a = Math.toDegrees(Math.atan2(z, x));
                    double bay = Math.abs(((a % 15) + 15) % 15 - 7.5);
                    for (int y = MistHall.DRUM_BASE; y < MistHall.DOME_BASE; y++) {
                        boolean window = bay < 3.2 && y > MistHall.DRUM_BASE && y < MistHall.DOME_BASE - 1;
                        set(x, y, z, window ? GLASS : y == MistHall.DOME_BASE - 1 ? BRASS : QUARTZ);
                    }
                }
            }
        }
    }

    /** Coupole : coque d'ellipsoïde, verre laiteux, nervures de cuivre tous les 22,5 degrés, oculus cerclé. */
    private void dome() {
        int base = MistHall.DOME_BASE;
        double rr = MistHall.COLUMN_R + 1.2;
        double hh = MistHall.DOME_H;
        for (int y = base; y <= base + MistHall.DOME_H; y++) {
            for (int x = -MistHall.DOME_R; x <= MistHall.DOME_R; x++) {
                for (int z = -MistHall.DOME_R; z <= MistHall.DOME_R; z++) {
                    double d = Math.sqrt(x * x + z * z);
                    double e = Math.sqrt((d / rr) * (d / rr) + ((y - base) / hh) * ((y - base) / hh));
                    double inner = Math.sqrt((d / (rr - 1.25)) * (d / (rr - 1.25))
                            + ((y - base) / (hh - 1.25)) * ((y - base) / (hh - 1.25)));
                    if (e > 1 || inner < 1 || d < MistHall.OCULUS_R) {
                        continue;
                    }
                    double a = Math.toDegrees(Math.atan2(z, x));
                    double rib = Math.abs(((a % 22.5) + 22.5) % 22.5 - 11.25);
                    boolean ring = d < MistHall.OCULUS_R + 1.3 || y == base + 10 || y == base + 20;
                    set(x, y, z, ring || rib > 10.4 - Math.min(4, 30 / Math.max(d, 1)) ? BRASS : GLASS);
                }
            }
        }
    }

    /** Soubassement : deux degrés autour de la plate-forme. */
    private void steps() {
        for (int x = -35; x <= 35; x++) {
            for (int z = -35; z <= 35; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > MistHall.PLATFORM_R + 0.3 && d <= MistHall.PLATFORM_R + 2) {
                    set(x, MistHall.FLOOR - 1, z, QUARTZ);
                } else if (d > MistHall.PLATFORM_R + 2 && d <= MistHall.PLATFORM_R + 3.6) {
                    set(x, MistHall.FLOOR - 2, z, INK);
                }
            }
        }
    }

    /** Estrade à trois marches, siège du haut sous un dais plein (dans l'ombre), parois d'encre. */
    private void alcove() {
        int hx = MistHall.HIGH_X;
        for (int step = 0; step < 3; step++) {
            int r = 4 - step;
            for (int x = hx - r; x <= hx + r; x++) {
                for (int z = -r; z <= r; z++) {
                    set(x, MistHall.FLOOR + 1 + step, z, step == 2 ? BLACKSTONE : BLACKSTONE_BRICKS);
                }
            }
        }
        for (int y = MistHall.FLOOR + 1; y <= MistHall.FLOOR + 14; y++) {
            for (int x = hx - 5; x <= hx + 3; x++) {
                BlockState wall = x == hx + 3 ? BRASS_DARK : INK;
                set(x, y, -5, wall);
                set(x, y, 5, wall);
            }
            for (int z = -5; z <= 5; z++) {
                set(hx - 5, y, z, INK);
            }
        }
        for (int x = hx - 5; x <= hx + 3; x++) {
            for (int z = -5; z <= 5; z++) {
                set(x, MistHall.FLOOR + 15, z, x == hx + 3 || z == -5 || z == 5 ? BRASS : INK_TILE);
            }
        }
        // Siège : assise, accoudoirs, dossier très haut couronné de cuivre.
        set(hx, MistHall.HIGH_Y, 0, Blocks.POLISHED_BLACKSTONE_STAIRS.defaultBlockState()
                .setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, Half.BOTTOM));
        set(hx, MistHall.HIGH_Y, -1, BRASS);
        set(hx, MistHall.HIGH_Y, 1, BRASS);
        for (int y = MistHall.HIGH_Y; y <= MistHall.HIGH_Y + 7; y++) {
            set(hx - 1, y, 0, y == MistHall.HIGH_Y + 7 ? BRASS : BLACKSTONE);
            if (y <= MistHall.HIGH_Y + 5) {
                set(hx - 1, y, -1, BLACKSTONE_BRICKS);
                set(hx - 1, y, 1, BLACKSTONE_BRICKS);
            }
        }
    }

    /** Longue table de cuivre, plateau en dalle haute, socle de grille au centre sous la boule. */
    private void table() {
        int y = MistHall.FLOOR + 1;
        for (int x = -MistHall.TABLE_HALF; x <= MistHall.TABLE_HALF; x++) {
            for (int z = -1; z <= 1; z++) {
                boolean center = Math.abs(x) <= 1;
                boolean leg = Math.abs(x) == MistHall.TABLE_HALF || x % 5 == 0;
                if (center) {
                    set(x, y, z, BRASS_GRATE);
                } else {
                    set(x, y, z, leg || z == 0 ? BRASS : BRASS_SLAB);
                }
            }
        }
        set(0, y + 1, 0, BRASS_GRATE);
    }

    /** Sièges latéraux tournés vers la table, hauts dossiers d'encre à liseré de cuivre. */
    private void seats() {
        int y = MistHall.FLOOR + 1;
        for (int sx : MistHall.SIDE_SEATS) {
            for (int side = -1; side <= 1; side += 2) {
                int z = side * MistHall.SIDE_Z;
                int back = z + side;
                set(sx, y, z, Blocks.POLISHED_BLACKSTONE_STAIRS.defaultBlockState()
                        .setValue(StairBlock.FACING, side > 0 ? Direction.SOUTH : Direction.NORTH));
                for (int h = 0; h <= 4; h++) {
                    set(sx, y + h, back, h == 4 ? BRASS : BLACKSTONE);
                }
                set(sx - 1, y, z, BRASS_SLAB.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                set(sx + 1, y, z, BRASS_SLAB.setValue(SlabBlock.TYPE, SlabType.BOTTOM));
            }
        }
    }

    /** Arche de la porte de lumière, à l'est dans le vide de la colonnade. */
    private void door() {
        int x = MistHall.DOOR_X;
        int top = MistHall.FLOOR + MistHall.DOOR_H + 1;
        for (int y = MistHall.FLOOR + 1; y <= top + 1; y++) {
            for (int z = -MistHall.DOOR_HALF - 2; z <= MistHall.DOOR_HALF + 2; z++) {
                boolean jamb = z < -MistHall.DOOR_HALF || z > MistHall.DOOR_HALF;
                if (jamb || y >= top) {
                    set(x, y, z, y == top + 1 || Math.abs(z) == MistHall.DOOR_HALF + 2 ? BRASS : QUARTZ_CHISELED);
                }
            }
        }
    }

    /** Lumières invisibles sous la coupole (pas dans l'alcôve, gardée dans l'ombre). */
    private void lights() {
        for (int x = -18; x <= 22; x += 8) {
            for (int z = -18; z <= 18; z += 8) {
                if (x > MistHall.HIGH_X + 6 && x * x + z * z < 23 * 23) {
                    set(x, MistHall.FLOOR + 9, z, LIGHT);
                }
            }
        }
    }
}
