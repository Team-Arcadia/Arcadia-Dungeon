package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.BodyShape;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.RegentEntity;
import com.arcadia.dungeon.entity.enemy.SoldierEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Navigation des gros corps : un régent d'échelle 3 (6 blocs de large) rejoint un joueur dans le coin d'une salle
 * à piliers. Avant le correctif, aucun chemin assez large n'existait et il restait planté au milieu.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_enemies")
@PrefixGameTestTemplate(false)
public final class BigEnemyNavGameTests {

    private static final int SIDE = 21;
    private static final int HEIGHT = 14;

    /** Salle de 21 x 21 murée, quatre piliers de 3 x 3 ; le régent part du centre, le joueur attend dans un coin. */
    @GameTest(template = "empty", batch = "enemies", timeoutTicks = 400)
    public static void bigRegentReachesPlayerBetweenPillars(GameTestHelper helper) {
        EnemyGameTests.Bench b = new EnemyGameTests.Bench(helper);
        EnemyGameTests.Ref<RegentEntity> regent = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<MarkerGameTests.Victim> player = new EnemyGameTests.Ref<>();
        b.ready()
                .thenExecute(() -> {
                    build(b);
                    regent.set(b.spawn(ModEnemies.REGENT.get(), 12, 12));
                    // Échelle 2,9 sur une boîte 2 x 4 : corps de 5,8 x 11,6 blocs.
                    regent.get().shape(new BodyShape(2.9, 2, 4));
                    // Centre du passage du milieu (cases 10 à 15).
                    regent.get().moveTo(b.at(13, 1, 13).getX(), regent.get().getY(), b.at(13, 1, 13).getZ(), 0, 0);
                    player.set(b.victim(2, 2));
                    player.get().setInvulnerable(true);
                    regent.get().setTarget(player.get());
                })
                .thenWaitUntil(() -> {
                    RegentEntity r = regent.get();
                    // Mesuré du bord du corps : son centre ne peut approcher le coin à moins de la moitié de sa largeur.
                    double gap = Math.sqrt(r.distanceToSqr(player.get())) - r.getBbWidth() / 2;
                    helper.assertTrue(gap < 2, "régent bloqué à " + String.format("%.1f", gap)
                            + " blocs du joueur (centre " + String.format("%.1f %.1f", r.getX() - b.origin.getX(),
                            r.getZ() - b.origin.getZ()) + ")");
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /**
     * Audit M-6 : un soldat (petit corps) voit le joueur de l'autre côté d'une tranchée profonde ; il garde la
     * navigation vanilla (pas de guidage direct) et le pas vanilla : il ne tombe pas dans le vide.
     */
    @GameTest(template = "empty", batch = "enemies", timeoutTicks = 300)
    public static void smallEnemyDoesNotWalkIntoAGap(GameTestHelper helper) {
        EnemyGameTests.Bench b = new EnemyGameTests.Bench(helper);
        EnemyGameTests.Ref<SoldierEntity> soldier = new EnemyGameTests.Ref<>();
        b.ready()
                .thenExecute(() -> {
                    for (int x = 8; x <= 11; x++) {
                        for (int z = 0; z <= SIDE + 1; z++) {
                            for (int y = -5; y <= 0; y++) {
                                b.level.setBlock(b.at(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                            }
                        }
                    }
                    soldier.set(b.spawn(ModEnemies.SOLDIER.get(), 4, 10));
                    helper.assertTrue(soldier.get().maxUpStep() < 1F, "petit corps : pas d'un bloc entier");
                    MarkerGameTests.Victim victim = b.victim(16, 10);
                    victim.setInvulnerable(true);
                    soldier.get().setTarget(victim);
                })
                .thenIdle(160)
                .thenExecute(() -> helper.assertTrue(soldier.get().getY() > b.at(0, 1, 0).getY() - 0.5,
                        "soldat tombé dans la tranchée (y " + String.format("%.1f",
                                soldier.get().getY() - b.origin.getY()) + ")"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /**
     * Murs autour de la salle (cases 1 à 21), piliers aux cases 7-9 et 16-18 : passages de 6 blocs (1-6, 10-15),
     * assez pour le corps de 6 blocs, trop étroits pour la recherche de chemin du jeu (7 cases). Air jusqu'à 14.
     */
    private static void build(EnemyGameTests.Bench b) {
        for (int x = 0; x <= SIDE + 1; x++) {
            for (int z = 0; z <= SIDE + 1; z++) {
                boolean wall = x == 0 || z == 0 || x == SIDE + 1 || z == SIDE + 1;
                boolean pillar = (inPillar(x) && inPillar(z));
                for (int y = 1; y <= HEIGHT; y++) {
                    BlockPos pos = b.at(x, y, z);
                    b.level.setBlock(pos, wall || pillar ? Blocks.STONE_BRICKS.defaultBlockState()
                            : Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
    }

    private static boolean inPillar(int c) {
        return (c >= 7 && c <= 9) || (c >= 16 && c <= 18);
    }
}
