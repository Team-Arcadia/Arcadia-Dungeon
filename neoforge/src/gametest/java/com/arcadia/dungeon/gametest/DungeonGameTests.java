package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.Points;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;

@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DungeonGameTests {

    private static final int SEEDS = 40;
    /** Le serveur de test ne charge pas la dimension des donjons : on construit loin dans la sienne. */
    private static final BlockPos FAR_AWAY = new BlockPos(1_000_000, 64, 1_000_000);

    /** Dans le monde réel : tout est relié à pied depuis le départ, et rien ne donne sur le vide. */
    @GameTest(template = "empty", timeoutTicks = 2400)
    public static void generatedDungeonsAreWalkableAndSealed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        Kit kit = kit(helper);
        Set<Integer> rotations = new HashSet<>();
        for (long seed = 1; seed <= SEEDS; seed++) {
            Layout layout = DungeonAssembler.assemble(kit, seed);
            PreparedDungeon dungeon = PreparedDungeon.prepare(server.getStructureManager(), layout);
            BlockPos origin = FAR_AWAY.offset((int) seed * InstanceSlots.SPACING, 0, 0);
            for (int i = 0; i < dungeon.size(); i++) {
                dungeon.place(level, origin, i);
                rotations.add(layout.pieces().get(i).rotation());
            }
            checkWalkable(helper, level, dungeon, origin);
            checkSealed(helper, level, dungeon, origin);
            checkChests(helper, level, layout, origin);
        }
        helper.assertTrue(rotations.size() == 4, "les quatre rotations n'ont pas toutes été testées");
        helper.succeed();
    }

    /** La construction étalée pose toutes les pièces, en plusieurs ticks, puis prévient. */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "builder")
    public static void builderSpreadsTheWorkOverSeveralTicks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Layout layout = DungeonAssembler.assemble(kit(helper), 4242);
        PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
        BlockPos origin = FAR_AWAY.offset(0, 0, InstanceSlots.SPACING * 4);
        long submitted = level.getGameTime();
        AtomicLong finished = new AtomicLong(-1);
        ArcadiaDungeon.builder().submit(level, dungeon, origin,
                () -> finished.set(level.getGameTime()),
                helper::fail);
        helper.succeedWhen(() -> {
            helper.assertTrue(finished.get() >= 0, "construction en cours");
            helper.assertTrue(finished.get() - submitted > 1, "tout a été posé d'un coup");
            checkWalkable(helper, level, dungeon, origin);
        });
    }

    /** Les emplacements ne se chevauchent pas et sont mémorisés. */
    @GameTest(template = "empty")
    public static void instanceSlotsNeverRepeat(GameTestHelper helper) {
        BlockPos first = InstanceSlots.allocate(helper.getLevel());
        BlockPos second = InstanceSlots.allocate(helper.getLevel());
        helper.assertTrue(second.getX() - first.getX() == InstanceSlots.SPACING, "emplacements mal espacés");
        helper.succeed();
    }

    /** Les JSON de la dimension sont lisibles par le jeu. */
    @GameTest(template = "empty")
    public static void dimensionFilesAreValid(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        ResourceLocation file = ArcadiaDungeon.id("dimension/dungeon.json");
        try (Reader reader = server.getResourceManager().openAsReader(file)) {
            var types = server.registryAccess().registryOrThrow(Registries.DIMENSION_TYPE);
            helper.assertTrue(types.containsKey(ArcadiaDungeon.id("dungeon")), "type de dimension absent");
            LevelStem.CODEC
                    .parse(RegistryOps.create(JsonOps.INSTANCE, server.registryAccess()),
                            JsonParser.parseReader(reader))
                    .getOrThrow(message -> new GameTestAssertException("dimension invalide : " + message));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        helper.succeed();
    }

    private static Kit kit(GameTestHelper helper) {
        Kit kit = ArcadiaDungeon.kits().get(ArcadiaDungeon.id("test")).orElse(null);
        helper.assertTrue(kit != null, "kit de test non chargé");
        return kit;
    }

    private static void checkWalkable(GameTestHelper helper, ServerLevel level,
                                      PreparedDungeon dungeon, BlockPos origin) {
        long seed = dungeon.layout().seed();
        BlockPos start = dungeon.playerSpawn(origin);
        helper.assertTrue(standable(level, start), "seed " + seed + " : apparition impossible en " + start);
        Set<BlockPos> reached = new HashSet<>(Set.of(start));
        Deque<BlockPos> queue = new ArrayDeque<>(reached);
        while (!queue.isEmpty()) {
            BlockPos from = queue.pop();
            for (Direction direction : Direction.Plane.HORIZONTAL) {
                for (int dy : new int[] {0, 1, -1}) {
                    BlockPos to = from.relative(direction).above(dy);
                    if (!reached.contains(to) && standable(level, to)) {
                        reached.add(to);
                        queue.add(to);
                    }
                }
            }
        }
        for (PlacedPiece piece : dungeon.layout().pieces()) {
            for (String marker : List.of(Points.PLAYER_SPAWNS, Points.WAVE_SPAWNS, Points.BOSS_SPAWNS)) {
                for (BlockPoint point : piece.points(marker)) {
                    BlockPos position = PreparedDungeon.at(origin, point);
                    helper.assertTrue(reached.contains(position), "seed " + seed + " : " + marker
                            + " inaccessible dans " + piece.definition().id() + " en " + position.toShortString());
                }
            }
            // Marqueurs typés où se tiennent des mobs ou des joueurs.
            for (Marker marker : piece.markers()) {
                if (marker.type() == MarkerType.MOB_SPAWN || marker.type() == MarkerType.BOSS_SPAWN
                        || marker.type() == MarkerType.REST_POINT) {
                    BlockPos position = PreparedDungeon.at(origin, marker.min());
                    helper.assertTrue(reached.contains(position), "seed " + seed + " : marqueur " + marker.id()
                            + " inaccessible dans " + piece.definition().id() + " en " + position.toShortString());
                }
            }
        }
    }

    /** L'air accessible depuis le départ ne sort jamais des cellules du donjon. */
    private static void checkSealed(GameTestHelper helper, ServerLevel level,
                                    PreparedDungeon dungeon, BlockPos origin) {
        Set<Cell> cells = new HashSet<>();
        dungeon.layout().pieces().forEach(piece -> cells.addAll(piece.footprint()));
        BlockPos start = dungeon.playerSpawn(origin);
        Set<BlockPos> reached = new HashSet<>(Set.of(start));
        Deque<BlockPos> queue = new ArrayDeque<>(reached);
        while (!queue.isEmpty()) {
            BlockPos from = queue.pop();
            for (Direction direction : Direction.values()) {
                BlockPos to = from.relative(direction);
                if (reached.contains(to) || !passable(level, to)) {
                    continue;
                }
                Cell cell = new Cell(
                        Math.floorDiv(to.getX() - origin.getX(), Grid.CELL),
                        Math.floorDiv(to.getY() - origin.getY(), Grid.CELL),
                        Math.floorDiv(to.getZ() - origin.getZ(), Grid.CELL));
                helper.assertTrue(cells.contains(cell), "seed " + dungeon.layout().seed()
                        + " : ouverture sur le vide près de " + from.toShortString());
                reached.add(to);
                queue.add(to);
            }
        }
    }

    /** Points chests (schéma 1) : coffre avec butin ; marqueurs chest : coffre de la structure, tourné avec elle. */
    private static void checkChests(GameTestHelper helper, ServerLevel level, Layout layout, BlockPos origin) {
        for (PlacedPiece piece : layout.pieces()) {
            for (BlockPoint point : piece.points(Points.CHESTS)) {
                BlockEntity entity = level.getBlockEntity(PreparedDungeon.at(origin, point));
                helper.assertTrue(entity instanceof RandomizableContainerBlockEntity chest
                                && chest.getLootTable() != null,
                        "seed " + layout.seed() + " : coffre sans butin dans " + piece.definition().id());
            }
            for (Marker marker : piece.markers()) {
                if (marker.type() == MarkerType.CHEST) {
                    BlockEntity entity = level.getBlockEntity(PreparedDungeon.at(origin, marker.min()));
                    helper.assertTrue(entity instanceof RandomizableContainerBlockEntity,
                            "seed " + layout.seed() + " : marqueur " + marker.id() + " hors du coffre dans "
                                    + piece.definition().id());
                }
            }
        }
    }

    private static boolean passable(ServerLevel level, BlockPos position) {
        VoxelShape shape = level.getBlockState(position).getCollisionShape(level, position);
        // Un tapis ne gêne pas le passage.
        return shape.isEmpty() || shape.max(Direction.Axis.Y) <= 0.2;
    }

    private static boolean standable(ServerLevel level, BlockPos position) {
        if (!passable(level, position) || !passable(level, position.above())) {
            return false;
        }
        BlockPos below = position.below();
        VoxelShape floor = level.getBlockState(below).getCollisionShape(level, below);
        // Les murets et barrières, hauts d'un bloc et demi, ne sont pas des sols.
        return !floor.isEmpty() && floor.max(Direction.Axis.Y) > 0.2 && floor.max(Direction.Axis.Y) <= 1.0;
    }
}
