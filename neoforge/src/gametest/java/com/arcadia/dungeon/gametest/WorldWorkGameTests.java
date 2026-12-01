package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.world.BuildBudget;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.InstanceCleaner;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import com.arcadia.dungeon.world.WorldWork;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Travail lourd sur le monde : pose étalée dans le budget en temps, identique à la pose vanilla, constructions
 * simultanées qui se partagent le budget, chunks pris de façon asynchrone et toujours rendus.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_world")
@PrefixGameTestTemplate(false)
public final class WorldWorkGameTests {

    /** Loin de tout autre test (le serveur de test n'a pas la dimension des donjons). */
    private static final BlockPos FAR = new BlockPos(-3_000_000, 64, -3_000_000);
    /** Seuil large d'un tick de travail (budget de 2 ms par défaut). */
    private static final long TICK_LIMIT = 25_000_000L;

    private WorldWorkGameTests() {}

    private static Kit kit(GameTestHelper helper, String id) {
        Kit kit = ArcadiaDungeon.kits().get(ArcadiaDungeon.id(id)).orElse(null);
        helper.assertTrue(kit != null, "kit " + id + " non chargé");
        return kit;
    }

    /** Même donjon, posé à l'ancienne (gabarit vanilla d'un bloc) et par la file étalée : identiques bloc pour bloc. */
    @GameTest(template = "empty", timeoutTicks = 60000, batch = "world_identical")
    public static void spreadPlacementMatchesVanillaBlockForBlock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(),
                DungeonAssembler.assemble(kit(helper, "sanctum"), 42));
        BlockPos legacy = FAR;
        BlockPos spread = FAR.offset(InstanceSlots.SPACING * 2, 0, 0);
        for (int i = 0; i < dungeon.size(); i++) {
            dungeon.place(level, legacy, i);
        }
        WorldWork.resetStats();
        AtomicLong finished = new AtomicLong(-1);
        long submitted = level.getGameTime();
        ArcadiaDungeon.builder().submit(level, dungeon, spread, () -> finished.set(level.getGameTime()), helper::fail);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(finished.get() >= 0, "construction en cours"))
                .thenExecute(() -> {
                    helper.assertTrue(finished.get() - submitted > 2, "tout posé d'un coup");
                    ArcadiaDungeon.LOGGER.info("Pose étalée : tick de travail le plus long {} µs", WorldWork.maxTickNanos() / 1000);
                    helper.assertTrue(WorldWork.maxTickNanos() < TICK_LIMIT,
                            "tick de pose trop long : " + WorldWork.maxTickNanos() / 1000 + " µs");
                    compare(helper, level, dungeon, legacy, spread);
                    ArcadiaDungeon.cleaner().submit(level, -1, dungeon.bounds(legacy));
                    ArcadiaDungeon.cleaner().submit(level, -1, dungeon.bounds(spread));
                })
                .thenWaitUntil(() -> helper.assertTrue(!InstanceChunks.isForced(level, dungeon.bounds(legacy))
                        && !InstanceChunks.isForced(level, dungeon.bounds(spread))
                        && level.getBlockState(dungeon.playerSpawn(spread).below()).isAir()
                        && level.getBlockState(dungeon.playerSpawn(legacy).below()).isAir(),
                        "nettoyage ou libération en cours"))
                .thenSucceed();
    }

    private static void compare(GameTestHelper helper, ServerLevel level, PreparedDungeon dungeon, BlockPos a,
                                BlockPos b) {
        int dx = b.getX() - a.getX();
        int checked = 0;
        BlockPos.MutableBlockPos other = new BlockPos.MutableBlockPos();
        for (int i = 0; i < dungeon.size(); i++) {
            BoundingBox box = dungeon.pieceBounds(a, i);
            for (BlockPos pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(),
                    box.maxZ())) {
                other.set(pos.getX() + dx, pos.getY(), pos.getZ());
                BlockState expected = level.getBlockState(pos);
                BlockState actual = level.getBlockState(other);
                if (expected != actual) {
                    helper.fail("bloc différent en " + other.toShortString() + " (pièce " + i + ") : " + actual
                            + " au lieu de " + expected);
                }
                BlockEntity left = level.getBlockEntity(pos);
                BlockEntity right = level.getBlockEntity(other);
                if ((left == null) != (right == null) || left != null && left.getType() != right.getType()) {
                    helper.fail("entité de bloc différente en " + other.toShortString());
                }
                checked++;
            }
        }
        helper.assertTrue(checked > 4096, "trop peu de blocs comparés : " + checked);
    }

    /** Cinq constructions lancées ensemble avancent ensemble, sans dépasser le budget d'un tick. */
    @GameTest(template = "empty", timeoutTicks = 60000, batch = "world_five")
    public static void fiveBuildsShareOneBudget(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int baseline = InstanceChunks.heldChunks();
        Kit kit = kit(helper, "sanctum");
        List<PreparedDungeon> dungeons = new ArrayList<>();
        List<BlockPos> origins = new ArrayList<>();
        AtomicInteger done = new AtomicInteger();
        WorldWork.resetStats();
        for (int k = 0; k < 5; k++) {
            PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(),
                    DungeonAssembler.assemble(kit, 100 + k));
            BlockPos origin = FAR.offset(InstanceSlots.SPACING * k, 0, InstanceSlots.SPACING * 4);
            dungeons.add(dungeon);
            origins.add(origin);
            ArcadiaDungeon.builder().submit(level, dungeon, origin, done::incrementAndGet, helper::fail);
        }
        helper.assertTrue(ArcadiaDungeon.builder().running() >= 5, "constructions non lancées ensemble");
        helper.assertTrue(InstanceChunks.heldChunks() > baseline, "aucun chunk pris");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(done.get() == 5, "constructions finies : " + done.get()))
                .thenExecute(() -> {
                    ArcadiaDungeon.LOGGER.info("Pose étalée : tick de travail le plus long {} µs", WorldWork.maxTickNanos() / 1000);
                    helper.assertTrue(WorldWork.maxTickNanos() < TICK_LIMIT,
                            "tick de pose trop long : " + WorldWork.maxTickNanos() / 1000 + " µs");
                    for (int k = 0; k < 5; k++) {
                        DungeonGameTests.checkWalkable(helper, level, dungeons.get(k), origins.get(k));
                        ArcadiaDungeon.cleaner().submit(level, -1, dungeons.get(k).bounds(origins.get(k)),
                                dungeons.get(k).occupiedChunks(origins.get(k)), null);
                    }
                })
                .thenWaitUntil(() -> {
                    for (int k = 0; k < 5; k++) {
                        BoundingBox box = dungeons.get(k).bounds(origins.get(k));
                        helper.assertTrue(!InstanceChunks.isForced(level, box), "chunks encore tenus : " + k);
                        helper.assertTrue(level.getBlockState(dungeons.get(k).playerSpawn(origins.get(k)).below())
                                .isAir(), "instance non vidée : " + k);
                    }
                })
                .thenSucceed();
    }

    /** Un nettoyage qui échoue rend quand même ses chunks ; un nettoyage normal aussi. */
    @GameTest(template = "empty", timeoutTicks = 20000, batch = "world_release")
    public static void chunksAreReleasedEvenWhenCleaningFails(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int baseline = InstanceChunks.heldChunks();
        BlockPos at = FAR.offset(0, 0, -InstanceSlots.SPACING * 4);
        BoundingBox box = new BoundingBox(at.getX(), 60, at.getZ(), at.getX() + 40, 80, at.getZ() + 40);
        long[] chunks = InstanceChunks.chunksOf(box);
        InstanceChunks.Hold failing = InstanceChunks.hold(level, chunks);
        InstanceChunks.Hold normal = InstanceChunks.hold(level, chunks);
        helper.assertTrue(InstanceChunks.heldChunks() >= baseline + 2 * chunks.length, "chunks non comptés");
        InstanceCleaner cleaner = ArcadiaDungeon.cleaner();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(failing.ready() && normal.ready(), "chunks en chargement"))
                .thenExecute(() -> {
                    InstanceCleaner.failNextForTest = true;
                    cleaner.submit(level, -1, box, chunks, failing);
                })
                .thenWaitUntil(() -> helper.assertTrue(failing.released(), "échec non traité"))
                .thenExecute(() -> {
                    level.setBlockAndUpdate(at.above(4), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                    cleaner.submit(level, -1, box, chunks, normal);
                })
                .thenWaitUntil(() -> helper.assertTrue(normal.released()
                        && !InstanceChunks.isForced(level, box), "chunks encore tenus"))
                .thenExecute(() -> helper.assertTrue(level.getBlockState(at.above(4)).isAir(), "bloc non retiré"))
                .thenSucceed();
    }

    /** Budgets : valeurs ramenées dans leurs bornes. */
    @GameTest(template = "empty", batch = "world_budget")
    public static void budgetsAreClamped(GameTestHelper helper) {
        long before = BuildBudget.tickNanos();
        BuildBudget.tickMillis(-5);
        helper.assertTrue(BuildBudget.tickNanos() == 250_000L, "budget négatif accepté");
        helper.assertTrue(BuildBudget.cleanTickNanos() == 250_000L, "budget de nettoyage non imposé");
        BuildBudget.useSettings();
        helper.assertTrue(BuildBudget.tickNanos() == before, "budget non rendu");
        helper.assertTrue(BuildBudget.tickNanos() == com.arcadia.dungeon.server.ServerSettings.buildBudgetMs() * 1_000_000L
                && BuildBudget.cleanTickNanos() == com.arcadia.dungeon.server.ServerSettings.cleanBudgetMs() * 1_000_000L,
                "réglages serveur non lus");
        helper.succeed();
    }
}
