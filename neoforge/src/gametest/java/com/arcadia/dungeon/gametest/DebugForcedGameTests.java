package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.gear.GearStore;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.server.ServerSettings;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Commandes de débogage qui faussent une partie, {@code -Pgametests=debug} : avec l'option {@code debugLoot} éteinte
 * (le défaut), {@code debug tp room}, {@code debug boss phase} et {@code debug spawn} marquent la partie « fin
 * forcée » comme {@code debug boss kill} ; un boss tué ensuite normalement ne donne ni butin ni progression.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_debug")
@PrefixGameTestTemplate(false)
public final class DebugForcedGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 404 * InstanceSlots.SPACING);
    private static final String SANCTUM = "arcadia_dungeon:sanctum";
    private static final int TIMEOUT = 14400;
    private static final AtomicInteger NAMES = new AtomicInteger();

    private DebugForcedGameTests() {}

    @AfterBatch(batch = "debug_forced")
    public static void after(ServerLevel level) {
        ServerSettings.testDebugCommands(false);
        ServerSettings.testDebugLoot(false);
    }

    /**
     * {@code debug tp room boss} puis mort du boss sans commande : victoire, mais partie marquée et sac inchangé.
     * {@code debug boss phase} marque aussi, à lui seul.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "debug_forced")
    public static void teleportToBossThenNormalKillGivesNoLoot(GameTestHelper helper) {
        ServerSettings.testDebugLoot(false);
        Fixture f = start(helper);
        AtomicInteger bag = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    bag.set(GearStore.get(f.player.server).bag(f.player.getUUID()).pieces().size());
                    helper.assertTrue(!f.run().debugForced(), "partie marquée avant toute commande");
                    // Un refus ne marque rien.
                    helper.assertTrue(run(f.player, "debug tp room nulle_part") == 0, "pièce inconnue acceptée");
                    helper.assertTrue(run(f.player, "debug boss phase 2") == 0, "phase sans boss");
                    helper.assertTrue(!f.run().debugForced(), "partie marquée par un refus");
                    helper.assertTrue(run(f.player, "debug tp room boss") == 1, "tp boss refusé");
                    helper.assertTrue(f.run().debugForced(), "tp room boss : partie non marquée « fin forcée »");
                })
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenWaitUntil(() -> helper.assertTrue(f.combat.introTicksLeft(f.run()) == 0, "intro en cours"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    // La phase forcée marque à elle seule.
                    run.clearDebugForced();
                    helper.assertTrue(run(f.player, "debug boss phase 2") == 1, "phase 2 refusée");
                    helper.assertTrue(run.debugForced(), "boss phase : partie non marquée « fin forcée »");
                    // Mort sans commande de débogage : le chemin normal de la victoire.
                    Mob boss = f.combat.boss(run).orElseThrow();
                    boss.setInvulnerable(false);
                    boss.kill();
                    helper.assertTrue(boss.isDeadOrDying(), "boss encore en vie");
                })
                .thenWaitUntil(() -> helper.assertTrue(f.runs.runOf(f.player.getUUID()).isEmpty(), "partie non finie"))
                .thenExecute(() -> {
                    RunResult result = f.instance.get().run().result().orElseThrow();
                    helper.assertTrue(result.outcome() == Outcome.VICTORY, "fin : " + result.outcome());
                    helper.assertTrue(f.instance.get().debugForced(), "marque perdue à la fin");
                    int now = GearStore.get(f.player.server).bag(f.player.getUUID()).pieces().size();
                    helper.assertTrue(now == bag.get(), "butin donné pour une partie faussée : " + bag.get() + " -> "
                            + now);
                })
                .thenSucceed();
    }

    /** {@code debug spawn} marque la partie ; avec {@code debugLoot} allumée, rien n'est marqué. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "debug_forced")
    public static void spawnMarksTheRunUnlessDebugLoot(GameTestHelper helper) {
        ServerSettings.testDebugLoot(false);
        Fixture f = start(helper);
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    helper.assertTrue(run(f.player, "debug spawn minecraft:zombie 1") == 0, "hors catalogue accepté");
                    helper.assertTrue(!run.debugForced(), "partie marquée par un refus");
                    helper.assertTrue(run(f.player, "debug spawn sanctum_soldier 1") == 1, "apparition refusée");
                    helper.assertTrue(run.debugForced(), "spawn : partie non marquée « fin forcée »");
                    // Option allumée : les commandes laissent la partie réelle.
                    run.clearDebugForced();
                    ServerSettings.testDebugLoot(true);
                    try {
                        helper.assertTrue(run(f.player, "debug spawn sanctum_soldier 1") == 1, "apparition refusée");
                        int room = f.combat.combatRooms(run).getFirst();
                        helper.assertTrue(run(f.player, "debug tp room " + room) == 1, "tp refusé");
                        helper.assertTrue(!run.debugForced(), "partie marquée malgré debugLoot");
                    } finally {
                        ServerSettings.testDebugLoot(false);
                    }
                    f.runs.stop(f.player.getUUID());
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
        ServerSettings.testDebugCommands(true);
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_dbf" + NAMES.incrementAndGet()));
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        // Opérateur de niveau 4 (le serveur de GameTests donne le niveau 0 par op).
        player.server.getPlayerList().getOps().add(
                new net.minecraft.server.players.ServerOpListEntry(player.getGameProfile(), 4, false));
        runs.trackPlayer(player);
        helper.assertTrue(runs.selectClass(player, "arcadia_dungeon:guardian").ok(), "classe refusée");
        helper.assertTrue(runs.create(player, SANCTUM, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        return new Fixture(runs, ArcadiaDungeon.combat(), player, new AtomicReference<>());
    }

    /** Résultat de la commande du mod tapée par le joueur ; -1 si elle n'existe pas pour lui. */
    private static int run(ServerPlayer player, String line) {
        try {
            return player.server.getCommands().getDispatcher().execute(ArcadiaDungeon.MOD_ID + " " + line,
                    player.createCommandSourceStack());
        } catch (CommandSyntaxException e) {
            return -1;
        }
    }
}
