package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.run.LeaveReason;
import com.arcadia.dungeon.core.run.RunPhase;
import com.arcadia.dungeon.inventory.InventoryIsolation;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.inventory.InventoryVault;
import com.arcadia.dungeon.inventory.PlayerSnapshot;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunAnswer;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Cycle de vie des parties avec des FakePlayer : restauration dans chaque cas, vies, abandon, nettoyage. */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RunGameTests {

    /** Loin des autres tests : les instances s'alignent en x depuis ce point. */
    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 32 * InstanceSlots.SPACING);
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final int TIMEOUT = 12000;
    private static final AtomicInteger NAMES = new AtomicInteger();

    // ---------------------------------------------------------------- restauration

    /** Quitter rend tout de suite inventaire, armure, main secondaire, mode, expérience, effets, position. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "runs")
    public static void quitRestoresEverything(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        BlockPos start = player.blockPosition();
        equip(player);
        create(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, runs, player))
                .thenExecute(() -> {
                    // L'inventaire d'origine est mis de côté ; seul le kit de classe (T4) est donné.
                    helper.assertTrue(count(player, Items.DIAMOND_SWORD) == 0 && count(player, Items.APPLE) == 0
                            && count(player, Items.GOLDEN_HELMET) == 0 && count(player, Items.TORCH) == 0,
                            "inventaire non vidé en donjon");
                    helper.assertTrue(player.getInventory().getItem(0).is(ModItems.GUARDIAN_HAMMER.get()), "kit de classe absent");
                    helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "pas en aventure");
                    helper.assertTrue(InventoryVault.get(player.server).has(player.getUUID()), "état non enregistré");
                    helper.assertTrue(runs.leave(player, LeaveReason.QUIT).ok(), "départ refusé");
                    assertRestored(helper, player, start);
                    helper.assertTrue(runs.runOf(player.getUUID()).isEmpty(), "toujours dans la partie");
                    helper.assertTrue(xp(player) == 0, "récompense après un départ");
                })
                .thenSucceed();
    }

    /** Victoire : restauration d'abord, puis expérience, record et objets. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "runs")
    public static void victoryRestoresThenRewards(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        BlockPos start = player.blockPosition();
        equip(player);
        create(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, runs, player))
                .thenExecute(() -> {
                    helper.assertTrue(runs.forceVictory(player.getUUID()), "victoire refusée");
                    assertRestored(helper, player, start);
                    helper.assertTrue(count(player, Items.EMERALD) == 4 && count(player, Items.DIAMOND) == 1,
                            "objets de victoire absents");
                    helper.assertTrue(xp(player) > 0, "aucune expérience de classe");
                    helper.assertTrue(ProfileStore.get(player.server).get(player.getUUID()).record(DUNGEON).isPresent(),
                            "record non enregistré");
                })
                .thenSucceed();
    }

    /** Trois vies pour le groupe : la mort est annulée, spectateur, retour au départ ; à 0, défaite. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "runs")
    public static void sharedLivesThenDefeat(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        BlockPos start = player.blockPosition();
        equip(player);
        create(helper, runs, player);
        AtomicReference<RunInstance> run = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, runs, player))
                .thenExecute(() -> {
                    run.set(runs.runOf(player.getUUID()).orElseThrow());
                    die(helper, runs, player);
                    helper.assertTrue(run.get().run().livesLeft() == 2, "vie non retirée");
                    helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SPECTATOR, "pas spectateur");
                    helper.assertTrue(InventoryVault.get(player.server).has(player.getUUID()), "état perdu à la mort");
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "pas encore réapparu"))
                .thenExecute(() -> {
                    helper.assertTrue(player.blockPosition().closerThan(run.get().playerSpawn(), 2), "pas au départ");
                    die(helper, runs, player);
                })
                .thenWaitUntil(() -> helper.assertTrue(
                        player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "pas encore réapparu"))
                .thenExecute(() -> {
                    die(helper, runs, player);
                    helper.assertTrue(run.get().phase() == RunPhase.ENDED, "pas de défaite à 0 vie");
                    assertRestored(helper, player, start);
                })
                .thenSucceed();
    }

    /** Déconnexion : la partie vide finit en abandon ; tout est rendu à la reconnexion. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "runs")
    public static void disconnectRestoresAtLogin(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        BlockPos start = player.blockPosition();
        equip(player);
        create(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, runs, player))
                .thenExecute(() -> {
                    RunInstance run = runs.runOf(player.getUUID()).orElseThrow();
                    runs.onLogout(player);
                    helper.assertTrue(run.phase() == RunPhase.ENDED, "partie vide non finie");
                    helper.assertTrue(InventoryVault.get(player.server).has(player.getUUID()), "état effacé sans restauration");
                    runs.onLogin(player);
                    assertRestored(helper, player, start);
                    helper.assertTrue(xp(player) == 0, "récompense après un abandon");
                })
                .thenSucceed();
    }

    /** Un abandon retire le joueur seul ; le dernier départ finit la partie en abandon. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "runs")
    public static void abandonKeepsOthersPlaying(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer first = player(helper, runs);
        ServerPlayer second = player(helper, runs);
        BlockPos firstStart = first.blockPosition();
        BlockPos secondStart = second.blockPosition();
        equip(first);
        equip(second);
        helper.assertTrue(runs.create(first, DUNGEON, 7).ok(), "création refusée");
        helper.assertTrue(runs.join(second, first.getUUID()).ok(), "jonction refusée");
        helper.assertTrue(runs.start(first).ok(), "lancement refusé");
        helper.startSequence()
                .thenWaitUntil(() -> {
                    assertInside(helper, runs, first);
                    assertInside(helper, runs, second);
                })
                .thenExecute(() -> {
                    RunInstance run = runs.runOf(first.getUUID()).orElseThrow();
                    runs.leave(first, LeaveReason.QUIT);
                    assertRestored(helper, first, firstStart);
                    helper.assertTrue(run.phase() == RunPhase.ACTIVE, "la partie s'est arrêtée pour tous");
                    helper.assertTrue(run.run().host().equals(second.getUUID()), "hôte non transmis");
                    runs.leave(second, LeaveReason.QUIT);
                    helper.assertTrue(run.phase() == RunPhase.ENDED, "partie vide non finie");
                    assertRestored(helper, second, secondStart);
                    helper.assertTrue(xp(first) == 0 && xp(second) == 0, "récompense après un abandon");
                })
                .thenSucceed();
    }

    /** Un enregistrement existant n'est jamais écrasé, et rien n'est vidé tant qu'il existe. */
    @GameTest(template = "empty", batch = "runs")
    public static void existingRecordIsNeverOverwritten(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        equip(player);
        InventoryVault vault = InventoryVault.get(player.server);
        CompoundTag first = PlayerSnapshot.capture(player);
        helper.assertTrue(vault.store(player.getUUID(), first), "premier enregistrement refusé");
        player.getInventory().setItem(0, new ItemStack(Items.STICK));
        helper.assertTrue(!InventoryIsolation.isolate(player), "enregistrement écrasé");
        helper.assertTrue(player.getInventory().getItem(0).is(Items.STICK), "inventaire vidé malgré l'enregistrement");
        helper.assertTrue(vault.get(player.getUUID()).orElseThrow().equals(first), "enregistrement modifié");
        vault.remove(player.getUUID());
        helper.succeed();
    }

    /** Un joueur n'est que dans une partie à la fois, et il faut une classe. */
    @GameTest(template = "empty", batch = "runs")
    public static void onePartyAtATime(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer host = player(helper, runs);
        ServerPlayer other = player(helper, runs);
        helper.assertTrue(runs.create(host, DUNGEON, 1).ok(), "création refusée");
        helper.assertTrue(runs.create(host, DUNGEON, 2) == RunAnswer.ALREADY_IN_RUN, "deux parties pour un joueur");
        helper.assertTrue(runs.create(other, DUNGEON, 3).ok(), "création refusée");
        helper.assertTrue(runs.join(other, host.getUUID()) == RunAnswer.ALREADY_IN_RUN, "rejoint une seconde partie");
        helper.assertTrue(runs.create(host, "arcadia_dungeon:nope", 1) == RunAnswer.UNKNOWN_DUNGEON, "donjon inconnu accepté");
        ServerPlayer classless = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "ad_noclass"));
        runs.trackPlayer(classless);
        helper.assertTrue(runs.join(classless, host.getUUID()) == RunAnswer.NO_CLASS, "accepté sans classe");
        runs.leave(host, LeaveReason.QUIT);
        runs.leave(other, LeaveReason.QUIT);
        helper.assertTrue(runs.runOf(host.getUUID()).isEmpty() && runs.runOf(other.getUUID()).isEmpty(), "lobbies restants");
        helper.succeed();
    }

    /** En donjon : ni casse, ni jet d'objet, ni commande de téléportation, ni changement de dimension. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "runs")
    public static void protectionInsideDungeon(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        create(helper, runs, player);
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, runs, player))
                .thenExecute(() -> {
                    ServerLevel level = helper.getLevel();
                    BlockPos below = player.blockPosition().below();
                    helper.assertTrue(NeoForge.EVENT_BUS.post(
                            new BlockEvent.BreakEvent(level, below, level.getBlockState(below), player)).isCanceled(),
                            "casse permise");
                    // Le kit de classe contient déjà du pain : on compare avant et après le jet.
                    int breadBefore = count(player, Items.BREAD);
                    ItemEntity thrown = new ItemEntity(level, player.getX(), player.getY(), player.getZ(),
                            new ItemStack(Items.BREAD, 3));
                    helper.assertTrue(NeoForge.EVENT_BUS.post(new ItemTossEvent(thrown, player)).isCanceled(), "jet permis");
                    helper.assertTrue(count(player, Items.BREAD) == breadBefore + 3, "objet jeté perdu");
                    var parse = player.server.getCommands().getDispatcher()
                            .parse("tp ~ ~10 ~", player.createCommandSourceStack());
                    helper.assertTrue(NeoForge.EVENT_BUS.post(new CommandEvent(parse)).isCanceled(), "tp permis");
                    helper.assertTrue(NeoForge.EVENT_BUS.post(
                            new EntityTravelToDimensionEvent(player, Level.NETHER)).isCanceled(), "portail permis");
                    helper.assertTrue(!runs.onDeath(FakePlayerFactory.get(level,
                            new GameProfile(UUID.randomUUID(), "ad_outside"))), "mort annulée hors partie");
                    runs.leave(player, LeaveReason.QUIT);
                    helper.assertTrue(!NeoForge.EVENT_BUS.post(
                            new BlockEvent.BreakEvent(level, below, level.getBlockState(below), player)).isCanceled(),
                            "protection restée après la sortie");
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- nettoyage et redémarrage

    /** Après la fin, l'instance est vidée sur plusieurs ticks, ses chunks libérés et son emplacement réutilisé. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "run_cleanup")
    public static void endedInstanceIsClearedAndReused(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        create(helper, runs, player);
        AtomicReference<RunInstance> run = new AtomicReference<>();
        AtomicReference<Long> endedAt = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, runs, player))
                .thenExecute(() -> {
                    run.set(runs.runOf(player.getUUID()).orElseThrow());
                    BoundingBox box = run.get().bounds().orElseThrow();
                    helper.assertTrue(InstanceChunks.isForced(helper.getLevel(), box), "chunks non forcés");
                    helper.assertTrue(!helper.getLevel().getBlockState(run.get().playerSpawn().below()).isAir(),
                            "donjon non posé");
                    runs.leave(player, LeaveReason.QUIT);
                    endedAt.set(helper.getLevel().getGameTime());
                })
                .thenWaitUntil(() -> assertCleaned(helper, run.get()))
                .thenExecute(() -> {
                    helper.assertTrue(helper.getLevel().getGameTime() - endedAt.get() > 1, "nettoyé d'un coup");
                    int index = InstanceSlots.claim(helper.getLevel(), BASE, origin -> new BoundingBox(origin)).index();
                    InstanceSlots.release(helper.getLevel(), index);
                    int previous = (run.get().origin().orElseThrow().getX() - BASE.getX()) / InstanceSlots.SPACING;
                    helper.assertTrue(index <= previous, "emplacement libéré non réutilisé");
                })
                .thenSucceed();
    }

    /** Arrêt du serveur : la partie est perdue, l'état rendu à la connexion, l'instance nettoyée au démarrage. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "run_restart")
    public static void restartRestoresAndCleans(GameTestHelper helper) {
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        BlockPos start = player.blockPosition();
        equip(player);
        create(helper, runs, player);
        AtomicReference<RunInstance> run = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, runs, player))
                .thenExecute(() -> {
                    run.set(runs.runOf(player.getUUID()).orElseThrow());
                    runs.onServerStopped();
                    ArcadiaDungeon.cleaner().clear();
                    helper.assertTrue(runs.runs().isEmpty(), "partie gardée après l'arrêt");
                    helper.assertTrue(InventoryVault.get(player.server).has(player.getUUID()), "état perdu à l'arrêt");
                    runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
                    runs.onServerStarted(player.server);
                    runs.onLogin(player);
                    assertRestored(helper, player, start);
                })
                .thenWaitUntil(() -> assertCleaned(helper, run.get()))
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        return runs;
    }

    private static ServerPlayer player(GameTestHelper helper, RunManager runs) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, GUARDIAN).ok(), "classe refusée");
        return player;
    }

    private static void create(GameTestHelper helper, RunManager runs, ServerPlayer player) {
        helper.assertTrue(runs.create(player, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
    }

    private static void equip(ServerPlayer player) {
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_SWORD));
        player.getInventory().setItem(20, new ItemStack(Items.APPLE, 10));
        player.getInventory().setItem(39, new ItemStack(Items.GOLDEN_HELMET));
        player.getInventory().setItem(40, new ItemStack(Items.TORCH, 5));
        player.experienceLevel = 7;
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 20 * 600));
    }

    private static void assertRestored(GameTestHelper helper, ServerPlayer player, BlockPos start) {
        String name = player.getGameProfile().getName() + " : ";
        helper.assertTrue(player.getInventory().getItem(0).is(Items.DIAMOND_SWORD), name + "épée non rendue");
        helper.assertTrue(player.getInventory().getItem(20).getCount() == 10, name + "pommes non rendues");
        helper.assertTrue(player.getInventory().getItem(39).is(Items.GOLDEN_HELMET), name + "armure non rendue");
        helper.assertTrue(player.getInventory().getItem(40).is(Items.TORCH), name + "main secondaire non rendue");
        helper.assertTrue(player.experienceLevel == 7, name + "expérience non rendue");
        helper.assertTrue(player.hasEffect(MobEffects.MOVEMENT_SPEED), name + "effets non rendus");
        helper.assertTrue(player.gameMode.getGameModeForPlayer() == GameType.SURVIVAL, name + "mode non rendu");
        helper.assertTrue(player.blockPosition().closerThan(start, 1.5), name + "position non rendue");
        helper.assertTrue(!InventoryVault.get(player.server).has(player.getUUID()), name + "enregistrement non effacé");
    }

    private static void assertInside(GameTestHelper helper, RunManager runs, ServerPlayer player) {
        helper.assertTrue(runs.isInside(player), "pas encore dans le donjon");
    }

    private static void assertCleaned(GameTestHelper helper, RunInstance run) {
        BoundingBox box = run.bounds().orElseThrow();
        int index = (run.origin().orElseThrow().getX() - BASE.getX()) / InstanceSlots.SPACING;
        helper.assertTrue(!InstanceSlots.occupied(helper.getLevel()).containsKey(index)
                || !InstanceSlots.occupied(helper.getLevel()).get(index).equals(box), "emplacement encore occupé");
        helper.assertTrue(helper.getLevel().getBlockState(run.playerSpawn().below()).isAir(), "blocs restants");
        helper.assertTrue(!InstanceChunks.isForced(helper.getLevel(), box), "chunks encore forcés");
    }

    private static void die(GameTestHelper helper, RunManager runs, ServerPlayer player) {
        helper.assertTrue(runs.onDeath(player), "mort non annulée en donjon");
    }

    private static int xp(ServerPlayer player) {
        return ProfileStore.get(player.server).get(player.getUUID()).xp(GUARDIAN);
    }

    private static int count(ServerPlayer player, net.minecraft.world.item.Item item) {
        return player.getInventory().countItem(item);
    }
}
