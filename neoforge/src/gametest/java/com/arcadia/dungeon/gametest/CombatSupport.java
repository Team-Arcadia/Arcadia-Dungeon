package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.BossFxSink;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.combat.MobSpawner;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Aides communes des GameTests de combat : partie de test, joueur factice, écouteurs posés une fois. */
final class CombatSupport {

    private CombatSupport() {}

    static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 64 * InstanceSlots.SPACING);
    static final String GUARDIAN = "arcadia_dungeon:guardian";
    static final String DUNGEON = "arcadia_dungeon:test";
    static final int TIMEOUT = 12000;
    static final AtomicInteger NAMES = new AtomicInteger();

    /** Refuse l'arrivée des mobs de partie pendant le test qui le demande. */
    static final AtomicBoolean REFUSE_SPAWNS = new AtomicBoolean();
    /** Commandes passées pendant la partie complète. */
    static final AtomicInteger COMMANDS = new AtomicInteger();
    static final AtomicBoolean HOOKED = new AtomicBoolean();

    static final class Fixture {
        final RunManager runs;
        final CombatTracker combat;
        final ServerPlayer player;
        final AtomicReference<RunInstance> instance;

        Fixture(RunManager runs, CombatTracker combat, ServerPlayer player, AtomicReference<RunInstance> instance) {
            this.runs = runs;
            this.combat = combat;
            this.player = player;
            this.instance = instance;
        }

        RunInstance run() {
            if (instance.get() == null) {
                instance.set(runs.runOf(player.getUUID()).orElseThrow());
            }
            return instance.get();
        }
    }

    static Fixture start(GameTestHelper helper) {
        hook();
        RunManager runs = runs(helper);
        ServerPlayer player = player(helper, runs);
        helper.assertTrue(runs.create(player, DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        return new Fixture(runs, ArcadiaDungeon.combat(), player, new AtomicReference<>());
    }

    static void assertInside(GameTestHelper helper, Fixture f) {
        helper.assertTrue(f.runs.isInside(f.player), "pas encore dans le donjon");
        f.run();
    }

    static RunManager runs(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        return runs;
    }

    static ServerPlayer player(GameTestHelper helper, RunManager runs) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_c" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, GUARDIAN).ok(), "classe refusée");
        return player;
    }

    static PlacedPiece piece(RunInstance run, int room) {
        return run.dungeon().orElseThrow().layout().pieces().get(room);
    }

    /** Place le joueur sur le premier point d'apparition des mobs de la salle, puis fait l'examen. */
    static void enter(Fixture f, int room) {
        enter(f.runs, f.player, f.run(), room);
        for (int i = 0; i < CombatTracker.INTERVAL; i++) {
            f.combat.tick(f.run());
        }
    }

    static void enter(RunManager runs, ServerPlayer player, RunInstance run, int room) {
        BlockPos at = run.markers().spawnPoints(room).getFirst().pos();
        runs.teleport(player, run.level().orElseThrow(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
    }

    static void leaveAndEnter(Fixture f, int room) {
        BlockPos spawn = f.run().playerSpawn();
        f.runs.teleport(f.player, f.run().level().orElseThrow(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
        for (int i = 0; i < CombatTracker.INTERVAL; i++) {
            f.combat.tick(f.run());
        }
        enter(f, room);
    }

    static void enterBoss(Fixture f) {
        BlockPos at = f.combat.bossRoom(f.run()).spawn();
        f.runs.teleport(f.player, f.run().level().orElseThrow(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
    }

    static String testDungeonJson() {
        try (InputStream in = CombatSupport.class.getResourceAsStream("/data/arcadia_dungeon/dungeon/test.json")) {
            if (in == null) {
                throw new IllegalStateException("test.json introuvable");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Écouteurs propres aux tests, posés une seule fois. */
    static void hook() {
        if (!HOOKED.compareAndSet(false, true)) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (EntityJoinLevelEvent event) -> {
            if (REFUSE_SPAWNS.get() && !event.loadedFromDisk() && MobSpawner.tokenOf(event.getEntity()) != null) {
                event.setCanceled(true);
            }
        });
        NeoForge.EVENT_BUS.addListener((CommandEvent event) -> COMMANDS.incrementAndGet());
        CombatTracker combat = ArcadiaDungeon.combat();
        BossFxSink real = combat.fx();
        combat.useFx((run, viewers, event, x, y, z, yaw, bossId) -> {
            BOSS_FX.computeIfAbsent(run, r -> new CopyOnWriteArrayList<>()).add(event);
            real.bossFx(run, viewers, event, x, y, z, yaw, bossId);
        });
    }

    /** Moments visuels du boss émis par partie, dans l'ordre. */
    static final Map<RunInstance, List<String>> BOSS_FX = new ConcurrentHashMap<>();

    static List<String> bossFx(RunInstance run) {
        return BOSS_FX.getOrDefault(run, List.of());
    }
}
