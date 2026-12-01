package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.RegentEntity;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Le donjon sanctum en partie : ses salles font apparaître les ennemis du mod, son boss est le régent (arène connue,
 * phase 2 au seuil du donjon, victoire à sa mort), des ennemis retirés sans mourir ne bloquent rien, et un régent sans
 * cesse retiré arrête la partie sans victoire.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_enemies")
@PrefixGameTestTemplate(false)
public final class EnemyRunGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 160 * InstanceSlots.SPACING);
    private static final String DUNGEON = "arcadia_dungeon:sanctum";
    private static final int TIMEOUT = 14400;
    private static final AtomicInteger NAMES = new AtomicInteger();

    /** Salle : ennemis du mod, suivis ; retirés sans mourir, la salle se libère quand même. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "enemies_run")
    public static void sanctumRoomsUseModEnemiesAndNeverBlock(GameTestHelper helper) {
        Fixture f = start(helper);
        AtomicInteger room = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    room.set(f.combat.combatRooms(f.run()).getFirst());
                    BlockPos at = f.run().markers().spawnPoints(room.get()).getFirst().pos();
                    f.runs.teleport(f.player, f.run().level().orElseThrow(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                    for (int i = 0; i < CombatTracker.INTERVAL; i++) {
                        f.combat.tick(f.run());
                    }
                })
                .thenWaitUntil(() -> helper.assertTrue(f.run().run().isRoomDiscovered(room.get()), "salle non découverte"))
                .thenExecute(() -> {
                    List<Mob> mobs = f.combat.mobs(f.run());
                    helper.assertTrue(!mobs.isEmpty(), "salle vide");
                    for (Mob mob : mobs) {
                        helper.assertTrue(mob instanceof EnemyEntity, "mob vanilla dans le sanctum : " + mob.getType());
                    }
                    mobs.forEach(Mob::discard);
                })
                .thenWaitUntil(() -> helper.assertTrue(f.run().run().isRoomCleared(room.get()), "salle bloquée"))
                .thenExecute(() -> f.runs.stop(f.player.getUUID()))
                .thenSucceed();
    }

    /** Boss : le régent, avec son arène ; phase 2 au seuil du donjon ; sa mort donne la victoire. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "enemies_run")
    public static void regentPhaseTwoAndVictory(GameTestHelper helper) {
        Fixture f = start(helper);
        AtomicReference<RegentEntity> regent = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon"))
                .thenExecute(() -> enterBoss(f))
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    Mob boss = f.combat.boss(f.run()).orElseThrow();
                    helper.assertTrue(boss instanceof RegentEntity, "le boss n'est pas le régent : " + boss.getType());
                    regent.set((RegentEntity) boss);
                    helper.assertTrue(Math.abs(boss.getMaxHealth() - f.run().definition().bossHealth(1)) < 0.01,
                            "PV du donjon non appliqués");
                    helper.assertTrue(!regent.get().inPhaseTwo(), "phase 2 dès l'apparition");
                    boss.setHealth(boss.getMaxHealth() * 0.4F);
                })
                .thenWaitUntil(() -> helper.assertTrue(f.run().run().bossInPhaseTwo(), "phase 2 de la partie absente"))
                .thenExecute(() -> {
                    helper.assertTrue(regent.get().inPhaseTwo(), "le régent n'a pas changé de phase");
                    helper.assertTrue(f.combat.mobs(f.run()).stream().allMatch(m -> m instanceof EnemyEntity),
                            "renforts vanilla");
                    regent.get().kill();
                })
                .thenWaitUntil(() -> helper.assertTrue(f.runs.runOf(f.player.getUUID()).isEmpty(), "partie non finie"))
                .thenExecute(() -> helper.assertTrue(
                        f.instance.get().run().result().orElseThrow().outcome() == Outcome.VICTORY,
                        "pas de victoire à la mort du régent"))
                .thenSucceed();
    }

    /** Un régent sans cesse retiré arrête la partie, sans victoire. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "enemies_run")
    public static void removedRegentGivesNoVictory(GameTestHelper helper) {
        Fixture f = start(helper);
        AtomicInteger removals = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon"))
                .thenExecute(() -> enterBoss(f))
                .thenWaitUntil(() -> {
                    if (f.run().run().result().isEmpty()) {
                        f.combat.boss(f.run()).filter(boss -> !boss.isRemoved()).ifPresent(boss -> {
                            removals.incrementAndGet();
                            boss.discard();
                        });
                    }
                    helper.assertTrue(f.run().run().result().isPresent(), "la partie tourne encore");
                })
                .thenExecute(() -> {
                    helper.assertTrue(f.run().run().result().orElseThrow().outcome() == Outcome.ABANDON,
                            "un régent retiré ne doit pas donner la victoire");
                    helper.assertTrue(removals.get() >= 4, "arrêt trop tôt : " + removals.get());
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private record Fixture(RunManager runs, CombatTracker combat, ServerPlayer player,
                           AtomicReference<RunInstance> instance) {
        RunInstance run() {
            if (instance.get() == null) {
                instance.set(runs.runOf(player.getUUID()).orElseThrow());
            }
            return instance.get();
        }
    }

    private static Fixture start(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_e" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, "arcadia_dungeon:guardian").ok(), "classe refusée");
        helper.assertTrue(runs.create(player, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        return new Fixture(runs, ArcadiaDungeon.combat(), player, new AtomicReference<>());
    }

    private static void enterBoss(Fixture f) {
        BlockPos at = f.combat.bossRoom(f.run()).spawn();
        f.runs.teleport(f.player, f.run().level().orElseThrow(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
    }
}
