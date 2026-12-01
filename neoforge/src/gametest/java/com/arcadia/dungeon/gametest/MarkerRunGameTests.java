package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.dungeon.MobGroup;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.marker.HiddenDoor;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.InstanceSlots;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.LeverBlock;
import com.arcadia.dungeon.block.DungeonChestBlock;
import com.arcadia.dungeon.marker.ChestMarker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Marqueurs du kit de test dans une vraie partie : points de mobs, coffre, levier en mode aventure, nettoyage. */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MarkerRunGameTests {

    private static final BlockPos BASE = new BlockPos(1_000_000, 64, 1_000_000 + 96 * InstanceSlots.SPACING);
    private static final String DUNGEON = "arcadia_dungeon:test";
    private static final String GUARDIAN = "arcadia_dungeon:guardian";
    private static final AtomicInteger NAMES = new AtomicInteger();

    /**
     * La salle à marqueurs mob_spawn reçoit sa vague à ces points, répartie selon les poids, à la place
     * des wave_spawns ; les mécanismes de la partie disparaissent à la fin.
     */
    @GameTest(template = "empty", timeoutTicks = 12000, batch = "markers_run")
    public static void mobSpawnMarkersPlaceTheWave(GameTestHelper helper) {
        Fixture f = start(helper, "pillar_room");
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                // Comme un joueur réel dans la salle : ses chunks font vivre les entités.
                .thenWaitUntil(() -> helper.assertTrue(f.run().level().orElseThrow().isPositionEntityTicking(
                        f.run().markers().spawnPoints(f.room("pillar_room")).getFirst().pos()), "salle pas encore chargée"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    int room = f.room("pillar_room");
                    List<InstanceMarkers.SpawnPoint> points = run.markers().spawnPoints(room);
                    List<BlockPos> markers = run.markers().all().stream()
                            .filter(p -> p.room() == room && p.type() == MarkerType.MOB_SPAWN)
                            .map(InstanceMarkers.Placed::min).toList();
                    helper.assertTrue(markers.size() == 3 && points.size() == 4, "points : " + points);
                    for (InstanceMarkers.SpawnPoint point : points) {
                        helper.assertTrue(markers.contains(point.pos()), "point hors des marqueurs : " + point);
                    }
                    BlockPos at = points.getFirst().pos();
                    f.runs.teleport(f.player, run.level().orElseThrow(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                    for (int i = 0; i < CombatTracker.INTERVAL; i++) {
                        ArcadiaDungeon.combat().tick(run);
                    }
                    helper.assertTrue(run.run().isRoomDiscovered(room), "salle non découverte");
                    MobGroup group = run.definition().mobGroup(run.run().seed(), room);
                    int count = run.definition().mobCount(group.count(), 1, run.dungeon().orElseThrow().layout()
                            .pieces().get(room).depth());
                    List<BlockPos> expected = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        expected.add(points.get(i % points.size()).pos());
                    }
                    List<BlockPos> spawned = new ArrayList<>();
                    for (Mob mob : ArcadiaDungeon.combat().mobs(run)) {
                        helper.assertTrue(EntityType.getKey(mob.getType()).toString().equals(group.entity()), "mauvais type");
                        spawned.add(mob.blockPosition());
                    }
                    expected.sort(Comparator.naturalOrder());
                    spawned.sort(Comparator.naturalOrder());
                    helper.assertTrue(expected.equals(spawned), "mobs en " + spawned + " au lieu de " + expected);
                    f.runs.stop(f.player.getUUID());
                    helper.assertTrue(ArcadiaDungeon.markers().runtime(run).isEmpty(), "mécanismes gardés après la fin");
                })
                .thenSucceed();
    }

    /**
     * Partie réelle, mode aventure : le coffre du caveau est rempli au début, le clic sur le levier marqué
     * est autorisé explicitement (et lui seul), et le levier ouvre la porte cachée.
     */
    @GameTest(template = "empty", timeoutTicks = 12000, batch = "markers_run")
    public static void leverOpensTheVaultInARun(GameTestHelper helper) {
        Fixture f = start(helper, "treasure");
        AtomicReference<HiddenDoor> door = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(f.inside(), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    ServerLevel level = run.level().orElseThrow();
                    int room = f.room("treasure");
                    MarkerRuntime runtime = ArcadiaDungeon.markers().runtime(run).orElseThrow();
                    InstanceMarkers.Placed lever = f.marker(room, MarkerType.LEVER);
                    InstanceMarkers.Placed chest = f.marker(room, MarkerType.CHEST);
                    door.set(runtime.mechanism(room, "vault_door", HiddenDoor.class).orElseThrow());
                    helper.assertTrue(level.getBlockState(chest.min()).getBlock() instanceof DungeonChestBlock,
                            "coffre du caveau non converti");
                    ChestMarker vault = runtime.chestAt(chest.min());
                    helper.assertTrue(vault != null && vault.isFilled()
                            && !vault.rollItems(level, run.run().seed(), f.player).isEmpty(), "coffre du caveau vide");
                    helper.assertTrue(f.player.gameMode.getGameModeForPlayer() == GameType.ADVENTURE, "pas en aventure");
                    PlayerInteractEvent.RightClickBlock click = click(f.player, lever.min());
                    helper.assertTrue(click.getUseBlock() == TriState.TRUE && click.getUseItem() == TriState.FALSE,
                            "levier non autorisé");
                    PlayerInteractEvent.RightClickBlock other = click(f.player, chest.min());
                    helper.assertTrue(other.getUseBlock() != TriState.TRUE, "autorisation hors des leviers");
                    BlockState state = level.getBlockState(lever.min());
                    ((LeverBlock) state.getBlock()).pull(state, level, lever.min(), f.player);
                })
                .thenWaitUntil(() -> helper.assertTrue(door.get().isOpen(), "porte cachée fermée"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    InstanceMarkers.Placed placed = f.marker(f.room("treasure"), MarkerType.HIDDEN_DOOR);
                    for (BlockPos pos : BlockPos.betweenClosed(placed.min(), placed.max())) {
                        helper.assertTrue(run.level().orElseThrow().getBlockState(pos).isAir(), "bloc resté en " + pos);
                    }
                    f.runs.stop(f.player.getUUID());
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    private record Fixture(RunManager runs, ServerPlayer player, AtomicReference<RunInstance> instance) {

        boolean inside() {
            return runs.isInside(player) && runs.runOf(player.getUUID()).isPresent();
        }

        RunInstance run() {
            if (instance.get() == null) {
                instance.set(runs.runOf(player.getUUID()).orElseThrow());
            }
            return instance.get();
        }

        int room(String piece) {
            List<com.arcadia.dungeon.core.generation.PlacedPiece> pieces = run().dungeon().orElseThrow().layout().pieces();
            for (int i = 0; i < pieces.size(); i++) {
                if (pieces.get(i).definition().id().equals(piece)) {
                    return i;
                }
            }
            throw new IllegalStateException(piece + " absent du plan");
        }

        InstanceMarkers.Placed marker(int room, MarkerType type) {
            return run().markers().all().stream().filter(p -> p.room() == room && p.type() == type)
                    .findFirst().orElseThrow();
        }
    }

    /** Partie lancée sur la première seed dont le plan contient la pièce voulue. */
    private static Fixture start(GameTestHelper helper, String piece) {
        Kit kit = ArcadiaDungeon.kits().get(ArcadiaDungeon.id("test")).orElseThrow();
        long seed = 1;
        while (!contains(DungeonAssembler.assemble(kit, seed), piece)) {
            seed++;
        }
        RunManager runs = ArcadiaDungeon.runs();
        runs.useSite(RunSite.fixed(helper.getLevel(), BASE));
        runs.setCountdownTicks(0);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_k" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, GUARDIAN).ok(), "classe refusée");
        helper.assertTrue(runs.create(player, DUNGEON, seed).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        return new Fixture(runs, player, new AtomicReference<>());
    }

    private static boolean contains(Layout layout, String piece) {
        return layout.pieces().stream().anyMatch(p -> p.definition().id().equals(piece));
    }

    private static PlayerInteractEvent.RightClickBlock click(ServerPlayer player, BlockPos pos) {
        PlayerInteractEvent.RightClickBlock event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND,
                pos, new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false));
        NeoForge.EVENT_BUS.post(event);
        return event;
    }
}
