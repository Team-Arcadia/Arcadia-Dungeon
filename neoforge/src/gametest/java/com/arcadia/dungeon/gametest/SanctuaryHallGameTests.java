package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.arcadia.dungeon.sanctuary.SanctuaryService;
import com.arcadia.dungeon.sanctuary.SanctuaryStore;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Mise à jour d'un lieu central déjà posé : un lieu d'une version précédente est signalé, {@code sanctuary rebuild}
 * le reconstruit à sa place (mêmes étendue et arrivée, blocs de la version actuelle) et repose ses personnages sans
 * doublon ; sans lieu posé, la reconstruction est refusée. Espace de tests à part ({@code arcadia_dungeon_sanctuary}) :
 * {@code -Pgametests=sanctuary} les joue seuls.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_sanctuary")
@PrefixGameTestTemplate(false)
public final class SanctuaryHallGameTests {

    private static final BlockPos HALL = new BlockPos(-1_000_000, 90, -1_000_000);

    private SanctuaryHallGameTests() {}

    /** Sans lieu posé : rien à reconstruire, rien de signalé. */
    @GameTest(template = "empty", batch = "sanctuary_hall_none")
    public static void rebuildWithoutSiteIsRefused(GameTestHelper helper) {
        SanctuaryStore store = SanctuaryStore.get(helper.getLevel().getServer());
        SanctuaryStore.Site saved = store.site();
        int version = store.hallVersion();
        store.set(null);
        try {
            helper.assertTrue(ArcadiaDungeon.sanctuary().rebuild(helper.getLevel().getServer())
                    == SanctuaryService.Placed.NONE, "reconstruction sans lieu acceptée");
            helper.assertFalse(SanctuaryService.outdated(helper.getLevel().getServer()), "absence de lieu signalée");
        } finally {
            store.set(saved);
            store.hallVersion(version);
        }
        helper.succeed();
    }

    /** Un lieu d'avant la version actuelle se reconstruit à sa place, trois personnages, un par rôle. */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "sanctuary_hall_rebuild")
    public static void oldHallIsRebuiltInPlaceWithoutDuplicates(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SanctuaryService sanctuary = ArcadiaDungeon.sanctuary();
        SanctuaryStore store = SanctuaryStore.get(level.getServer());
        forceChunks(level, true);
        helper.assertTrue(sanctuary.place(level, HALL).ok(), "pose refusée");
        com.arcadia.dungeon.world.WorldWork.finishNowForTest();
        // Lieu posé par une version précédente (version des blocs non comptée).
        store.hallVersion(0);
        helper.assertTrue(SanctuaryService.outdated(level.getServer()), "ancien lieu non signalé");
        SanctuaryStore.Site before = store.site();
        // Un bloc de l'ancien astrolabe, à retirer par la reconstruction.
        BlockPos oldRing = HALL.offset(19, 8, 16);
        level.setBlockAndUpdate(oldRing, Blocks.WAXED_OXIDIZED_CHISELED_COPPER.defaultBlockState());
        helper.assertTrue(sanctuary.rebuild(level.getServer()).ok(), "reconstruction refusée");
        com.arcadia.dungeon.world.WorldWork.finishNowForTest();
        SanctuaryStore.Site after = store.site();
        helper.assertTrue(after.bounds().equals(before.bounds()) && after.dimension() == before.dimension()
                && after.x() == before.x() && after.y() == before.y() && after.z() == before.z(),
                "lieu déplacé par la reconstruction");
        helper.assertFalse(SanctuaryService.outdated(level.getServer()), "lieu reconstruit encore signalé");
        helper.assertTrue(level.getBlockState(oldRing).isAir(), "ancien anneau de l'astrolabe resté");
        helper.assertTrue(level.getBlockState(HALL.offset(18, 2, 3)).is(Blocks.CARTOGRAPHY_TABLE),
                "table de cartes du maître des donjons absente");
        helper.startSequence()
                .thenIdle(70)
                .thenExecute(() -> {
                    long stamp = store.stamp();
                    List<SanctuaryNpc> npcs = level.getEntitiesOfClass(SanctuaryNpc.class,
                            AABB.of(after.bounds()).inflate(1), SanctuaryNpc::isAlive);
                    helper.assertTrue(npcs.size() == NpcRole.values().length
                                    && npcs.stream().allMatch(n -> n.stamp() == stamp)
                                    && npcs.stream().map(SanctuaryNpc::role).distinct().count()
                                    == NpcRole.values().length,
                            "personnages après reconstruction : " + npcs.size() + " "
                                    + npcs.stream().map(n -> n.role().id() + ":" + n.stamp()).toList()
                                    + " pose " + stamp);
                })
                .thenExecute(() -> {
                    level.getEntitiesOfClass(SanctuaryNpc.class, AABB.of(after.bounds()).inflate(1))
                            .forEach(SanctuaryNpc::discard);
                    forceChunks(level, false);
                })
                .thenSucceed();
    }

    private static void forceChunks(ServerLevel level, boolean forced) {
        for (int cx = HALL.getX() >> 4; cx <= (HALL.getX() + 40) >> 4; cx++) {
            for (int cz = HALL.getZ() >> 4; cz <= (HALL.getZ() + 40) >> 4; cz++) {
                level.setChunkForced(cx, cz, forced);
            }
        }
    }
}
