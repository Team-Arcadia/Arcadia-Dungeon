package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.DungeonChestBlock;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.marker.ArrowTrap;
import com.arcadia.dungeon.marker.ChestMarker;
import com.arcadia.dungeon.marker.FireJet;
import com.arcadia.dungeon.marker.HiddenDoor;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.marker.PitTrap;
import com.arcadia.dungeon.marker.SpikeTrap;
import com.arcadia.dungeon.marker.WaveTrigger;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.PreparedDungeon;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Marqueurs en partie, une famille par test, sur un banc d'essai loin de tout : pièges qui blessent,
 * porte cachée et levier, coffres, point de repos, vague déclenchée, et rotation des marqueurs avec
 * les structures du kit. Les marqueurs sont lus depuis du JSON, comme dans un manifeste.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MarkerGameTests {

    private static final AtomicInteger NAMES = new AtomicInteger();
    /** Ticks laissés au jet pour une bouffée, et à la fosse pour réessayer de se refermer. */
    private static final int JET_TICKS = 6;
    private static final int PIT_RETRY_TICKS = 12;

    // ---------------------------------------------------------------- pièges

    /** Le piège à flèches tire une vraie flèche dans sa direction, qui blesse ; ses flèches partent en fin. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "markers")
    public static void arrowTrapShootsAndHurts(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 0);
        BlockPos target = bench.at(6, 5, 7);
        Zombie zombie = EntityType.ZOMBIE.create(bench.level);
        zombie.moveTo(target.getX() + 0.5, target.getY(), target.getZ() + 0.5, 90, 0);
        zombie.setNoAi(true);
        zombie.setPersistenceRequired();
        helper.assertTrue(bench.level.addFreshEntity(zombie), "zombie refusé");
        MarkerRuntime runtime = bench.build("""
                [{ "id": "arrows", "type": "arrow_trap", "pos": [1, 5, 7], "facing": "east",
                   "params": { "interval_seconds": 0.5, "damage": 4 } }]""");
        ArrowTrap trap = runtime.mechanism(0, "arrows", ArrowTrap.class).orElseThrow();
        helper.startSequence()
                // Chunks forcés chargés en différé : sans entités qui tickent, les flèches resteraient figées.
                .thenWaitUntil(() -> helper.assertTrue(bench.level.isPositionEntityTicking(target)
                        && bench.level.isPositionEntityTicking(bench.at(1, 5, 7)), "banc pas encore chargé"))
                .thenExecuteFor(40, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(trap.fired() >= 2, "tirs : " + trap.fired());
                    helper.assertTrue(zombie.getHealth() < zombie.getMaxHealth(), "le zombie n'a pas été touché");
                    List<Arrow> arrows = bench.level.getEntitiesOfClass(Arrow.class, bench.area());
                    for (Arrow arrow : arrows) {
                        helper.assertTrue(arrow.pickup == AbstractArrow.Pickup.DISALLOWED, "flèche ramassable");
                    }
                    runtime.close();
                    helper.assertTrue(trap.arrowsInWorld() == 0, "flèches restées après la fin");
                    zombie.discard();
                    bench.release();
                })
                .thenSucceed();
    }

    /** Les pointes blessent le joueur qui marche sur la zone, après le délai, et lui seul. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "markers")
    public static void spikeTrapHurtsWhoStepsOnIt(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 1);
        Victim onTrap = bench.player(5, 5, 5);
        Victim aside = bench.player(10, 5, 10);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "spikes", "type": "spike_trap", "box": { "min": [4, 5, 4], "max": [6, 5, 6] },
                   "params": { "damage": 5, "delay_seconds": 0.5, "interval_seconds": 2 } }]""");
        SpikeTrap trap = runtime.mechanism(0, "spikes", SpikeTrap.class).orElseThrow();
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN + 5, () -> runtime.tick())
                .thenExecute(() -> helper.assertTrue(trap.fired() == 0 && onTrap.taken == 0, "coup avant le délai"))
                .thenExecuteFor(6, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(trap.fired() == 1, "coups : " + trap.fired());
                    helper.assertTrue(onTrap.taken == 5 && onTrap.last.is(DamageTypes.STALAGMITE), "dégâts : " + onTrap.taken);
                    helper.assertTrue(aside.taken == 0, "joueur hors de la zone blessé");
                    bench.release();
                })
                .thenSucceed();
    }

    /** Une trigger_zone liée allume le jet de flammes : le joueur dans le jet brûle et perd des PV. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "markers")
    public static void triggerZoneFiresTheFireJet(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 2);
        Victim walker = bench.player(1, 5, 1);
        Victim inJet = bench.player(8, 5, 12);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "plate", "type": "trigger_zone", "box": { "min": [2, 5, 2], "max": [3, 5, 3] }, "links": ["jet"] },
                 { "id": "jet", "type": "fire_jet", "pos": [8, 5, 14], "facing": "north",
                   "params": { "trigger": "linked", "length": 4, "damage": 1, "duration_seconds": 1 } }]""");
        FireJet jet = runtime.mechanism(0, "jet", FireJet.class).orElseThrow();
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN * 2, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(!jet.isBurning() && inJet.taken == 0, "jet allumé sans déclencheur");
                    walker.moveTo(bench.at(2, 5, 3).getX() + 0.5, bench.at(2, 5, 3).getY(), bench.at(2, 5, 3).getZ() + 0.5);
                })
                .thenExecuteFor(MarkerRuntime.SCAN + 1, () -> runtime.tick())
                .thenExecute(() -> helper.assertTrue(jet.isBurning(), "la zone n'a pas déclenché le jet"))
                .thenExecuteFor(JET_TICKS, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(inJet.getRemainingFireTicks() > 0, "joueur du jet pas en feu");
                    helper.assertTrue(inJet.taken > 0 && inJet.last.is(DamageTypes.IN_FIRE), "aucun dégât de feu");
                    helper.assertTrue(walker.getRemainingFireTicks() <= 0, "joueur hors du jet en feu");
                    bench.release();
                })
                .thenSucceed();
    }

    /** La fosse s'effondre sous le joueur après le délai, puis revient, jamais sur lui. */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "markers")
    public static void pitCollapsesThenComesBack(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 3);
        Victim victim = bench.player(6, 5, 6);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "pit", "type": "pit", "box": { "min": [6, 4, 6], "max": [7, 4, 7] },
                   "params": { "delay_seconds": 0.5, "restore_seconds": 1 } }]""");
        PitTrap pit = runtime.mechanism(0, "pit", PitTrap.class).orElseThrow();
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN + 11, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(pit.isCollapsed(), "la fosse ne s'est pas effondrée");
                    helper.assertTrue(bench.state(6, 4, 6).isAir() && bench.state(7, 4, 7).isAir(), "sol encore là");
                    helper.assertTrue(!bench.state(5, 4, 6).isAir(), "le sol autour est parti");
                })
                .thenExecuteFor(40, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(pit.isCollapsed(), "la fosse s'est refermée sur le joueur");
                    victim.moveTo(bench.at(12, 5, 12).getX() + 0.5, bench.at(12, 5, 12).getY(), bench.at(12, 5, 12).getZ() + 0.5);
                })
                .thenExecuteFor(PIT_RETRY_TICKS, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(!pit.isCollapsed(), "la fosse n'est pas revenue");
                    helper.assertTrue(bench.state(6, 4, 6).is(Blocks.STONE), "sol non remis");
                    bench.release();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- passages

    /**
     * Levier vanilla réel : abaissé, la porte cachée disparaît couche par couche depuis le haut ; relevé,
     * elle revient depuis le bas, sans se refermer sur un joueur.
     */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "markers")
    public static void hiddenDoorOpensWithLeverLayerByLayer(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 4);
        for (int x = 6; x <= 9; x++) {
            for (int y = 5; y <= 8; y++) {
                bench.set(x, y, 8, Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
            }
        }
        bench.set(4, 6, 8, Blocks.STONE.defaultBlockState());
        MarkerRuntime runtime = bench.build("""
                [{ "id": "door", "type": "hidden_door", "box": { "min": [6, 5, 8], "max": [9, 8, 8] },
                   "params": { "layer_seconds": 0.25 } },
                 { "id": "lever", "type": "lever", "pos": [4, 6, 7], "facing": "north", "links": ["door"] }]""");
        HiddenDoor door = runtime.mechanism(0, "door", HiddenDoor.class).orElseThrow();
        BlockPos leverPos = bench.at(4, 6, 7);
        Victim victim = bench.player(1, 5, 1);
        helper.startSequence()
                .thenExecute(() -> {
                    BlockState lever = bench.level.getBlockState(leverPos);
                    helper.assertTrue(lever.getBlock() instanceof LeverBlock && lever.getValue(LeverBlock.FACING) == Direction.NORTH,
                            "levier absent ou mal tourné : " + lever);
                    helper.assertTrue(runtime.hasLeverAt(leverPos), "levier inconnu");
                    ((LeverBlock) lever.getBlock()).pull(lever, bench.level, leverPos, null);
                })
                .thenExecuteFor(MarkerRuntime.SCAN + 1, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(bench.state(7, 8, 8).isAir(), "la couche du haut est encore là");
                    helper.assertTrue(bench.state(7, 5, 8).is(Blocks.CRACKED_STONE_BRICKS), "tout a disparu d'un coup");
                })
                .thenExecuteFor(5 * 4, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(door.isOpen(), "porte non ouverte");
                    for (int y = 5; y <= 8; y++) {
                        helper.assertTrue(bench.state(6, y, 8).isAir() && bench.state(9, y, 8).isAir(), "bloc resté en y " + y);
                    }
                    victim.moveTo(bench.at(7, 5, 8).getX() + 0.5, bench.at(7, 5, 8).getY(), bench.at(7, 5, 8).getZ() + 0.5);
                    BlockState lever = bench.level.getBlockState(leverPos);
                    ((LeverBlock) lever.getBlock()).pull(lever, bench.level, leverPos, null);
                })
                .thenExecuteFor(MarkerRuntime.SCAN + 30, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(bench.state(7, 5, 8).isAir(), "la porte s'est refermée sur le joueur");
                    victim.moveTo(bench.at(1, 5, 1).getX() + 0.5, bench.at(1, 5, 1).getY(), bench.at(1, 5, 1).getZ() + 0.5);
                })
                .thenExecuteFor(5 * 5, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(door.isClosed(), "porte non refermée");
                    for (int y = 5; y <= 8; y++) {
                        helper.assertTrue(bench.state(6, y, 8).is(Blocks.CRACKED_STONE_BRICKS), "bloc non remis en y " + y);
                    }
                    bench.release();
                })
                .thenSucceed();
    }

    /** Une trigger_zone lance une vague une seule fois, aux mob_spawn liés. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "markers")
    public static void triggerZoneStartsAWaveOnce(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 5);
        bench.player(2, 5, 2);
        List<String> calls = new ArrayList<>();
        bench.waves = (room, entity, at, count) -> {
            calls.add(entity + " x" + count + " " + at);
            return count;
        };
        MarkerRuntime runtime = bench.build("""
                [{ "id": "zone", "type": "trigger_zone", "box": { "min": [1, 5, 1], "max": [3, 6, 3] },
                   "params": { "once": false, "cooldown_seconds": 0.25 }, "links": ["wave"] },
                 { "id": "a", "type": "mob_spawn", "pos": [10, 5, 10] },
                 { "id": "b", "type": "mob_spawn", "pos": [12, 5, 10] },
                 { "id": "wave", "type": "wave_trigger", "pos": [11, 5, 12],
                   "params": { "group": "minecraft:skeleton", "count": 4 }, "links": ["a", "b"] }]""");
        WaveTrigger wave = runtime.mechanism(0, "wave", WaveTrigger.class).orElseThrow();
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN * 6, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(wave.hasFired() && wave.spawned() == 4, "vague non lancée");
                    helper.assertTrue(calls.size() == 1, "vagues : " + calls);
                    String expected = "minecraft:skeleton x4 " + List.of(bench.at(10, 5, 10), bench.at(12, 5, 10));
                    helper.assertTrue(calls.getFirst().equals(expected), calls.getFirst() + " au lieu de " + expected);
                    bench.release();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- coffres et repos

    /**
     * Coffre marqué au début : le coffre vanilla de la structure devient un coffre du mod (même orientation), un coffre
     * est posé s'il manque ; chaque joueur tire ses objets à l'ouverture (liste copiée, ou table de butin).
     */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "markers")
    public static void chestsAreFilledAtStart(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 6);
        bench.set(3, 5, 3, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST));
        MarkerRuntime runtime = bench.build("""
                [{ "id": "listed", "type": "chest", "pos": [3, 5, 3],
                   "params": { "items": [ { "item": "minecraft:bread", "count": 5 }, { "item": "minecraft:emerald", "count": 2 } ] } },
                 { "id": "looted", "type": "chest", "pos": [9, 5, 9], "facing": "west",
                   "params": { "loot_table": "minecraft:chests/simple_dungeon" } }]""");
        BlockState converted = bench.state(3, 5, 3);
        helper.assertTrue(converted.getBlock() instanceof DungeonChestBlock
                && converted.getValue(DungeonChestBlock.FACING) == Direction.EAST, "coffre vanilla non converti");
        List<ItemStack> listed = runtime.mechanism(0, "listed", ChestMarker.class).orElseThrow()
                .rollItems(bench.level, 7, null);
        helper.assertTrue(listed.size() == 2 && listed.get(0).is(Items.BREAD) && listed.get(0).getCount() == 5
                && listed.get(1).is(Items.EMERALD) && listed.get(1).getCount() == 2, "objets de la liste : " + listed);
        BlockState placed = bench.state(9, 5, 9);
        helper.assertTrue(placed.getBlock() instanceof DungeonChestBlock
                && placed.getValue(DungeonChestBlock.FACING) == Direction.WEST, "coffre non posé");
        ChestMarker looted = runtime.mechanism(0, "looted", ChestMarker.class).orElseThrow();
        helper.assertTrue(looted.isFilled() && !looted.rollItems(bench.level, 7, null).isEmpty(), "table non tirée");
        bench.release();
        helper.succeed();
    }

    /** Le point de repos soigne les joueurs à portée, pas les autres. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "markers")
    public static void restPointHealsNearbyPlayers(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 7);
        Victim near = bench.player(8, 5, 9);
        Victim far = bench.player(1, 5, 1);
        near.setHealth(10);
        far.setHealth(10);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "rest", "type": "rest_point", "pos": [8, 5, 8],
                   "params": { "radius": 3, "heal": 3, "interval_seconds": 0.5 } }]""");
        helper.startSequence()
                .thenExecuteFor(21, () -> runtime.tick())
                .thenExecute(() -> {
                    helper.assertTrue(near.getHealth() >= 15, "soin : " + near.getHealth());
                    helper.assertTrue(far.getHealth() == 10, "joueur loin soigné");
                    bench.release();
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- fiabilité

    /** Mécanismes au repos, joueurs présents : le tick n'alloue pas. */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "markers")
    public static void markerTickDoesNotAllocate(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 8);
        bench.player(13, 5, 13);
        bench.player(12, 5, 2);
        for (int x = 6; x <= 9; x++) {
            bench.set(x, 5, 8, Blocks.STONE.defaultBlockState());
        }
        MarkerRuntime runtime = bench.build("""
                [{ "id": "door", "type": "hidden_door", "box": { "min": [6, 5, 8], "max": [9, 5, 8] } },
                 { "id": "lever", "type": "lever", "pos": [4, 6, 7], "facing": "up", "links": ["door"] },
                 { "id": "zone", "type": "trigger_zone", "box": { "min": [1, 5, 1], "max": [2, 5, 2] }, "links": ["arrows", "pit"] },
                 { "id": "arrows", "type": "arrow_trap", "pos": [0, 6, 4], "facing": "east", "params": { "trigger": "linked" } },
                 { "id": "pit", "type": "pit", "box": { "min": [6, 4, 2], "max": [7, 4, 3] }, "params": { "trigger": "linked" } },
                 { "id": "spikes", "type": "spike_trap", "box": { "min": [3, 5, 12], "max": [4, 5, 13] } },
                 { "id": "rest", "type": "rest_point", "pos": [13, 5, 13], "params": { "safe": false } }]""");
        com.sun.management.ThreadMXBean bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (int i = 0; i < 200; i++) {
            runtime.tick(); // chauffe
        }
        long thread = Thread.currentThread().threadId();
        long before = bean.getThreadAllocatedBytes(thread);
        for (int i = 0; i < 1000; i++) {
            runtime.tick();
        }
        long allocated = bean.getThreadAllocatedBytes(thread) - before;
        helper.assertTrue(allocated < 32 * 1024, "le tick des marqueurs a alloué " + allocated + " octets");
        bench.release();
        helper.succeed();
    }

    /**
     * Rotation : pour chaque quart de tour, les marqueurs du kit tombent sur les blocs que la structure
     * tournée par le jeu a posés (levier, coffre, distributeur orientés pareil, porte dans le mur).
     */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "markers")
    public static void markersFollowTheRotatedStructures(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Kit kit = ArcadiaDungeon.kits().get(ArcadiaDungeon.id("test")).orElseThrow();
        int checked = 0;
        for (String id : List.of("treasure", "trap_room")) {
            for (int rotation = 0; rotation < 4; rotation++) {
                Layout layout = new Layout(1, 0, List.of(new PlacedPiece(kit.piece(id), rotation, Cell.ZERO, 0, -1)));
                PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
                BlockPos origin = MarkerBench.BASE.offset(64 * (10 + rotation), 0, id.equals("treasure") ? 64 : 128);
                dungeon.place(level, origin, 0);
                for (InstanceMarkers.Placed placed : InstanceMarkers.of(layout, origin).all()) {
                    String where = id + " r" + rotation + " " + placed.id();
                    BlockState state = level.getBlockState(placed.min());
                    switch (placed.type()) {
                        case LEVER -> helper.assertTrue(state.getBlock() instanceof LeverBlock
                                && state.getValue(LeverBlock.FACING) == direction(placed.marker().facing()), where + " : " + state);
                        case CHEST -> helper.assertTrue(state.getBlock() instanceof ChestBlock
                                && state.getValue(ChestBlock.FACING) == direction(placed.marker().facing()), where + " : " + state);
                        case ARROW_TRAP -> {
                            helper.assertTrue(state.getBlock() instanceof DispenserBlock
                                    && state.getValue(DispenserBlock.FACING) == direction(placed.marker().facing()), where + " : " + state);
                            Facing f = placed.marker().facing();
                            helper.assertTrue(level.getBlockState(placed.min().offset(f.dx(), f.dy(), f.dz())).isAir(),
                                    where + " : tire dans un mur");
                        }
                        case HIDDEN_DOOR -> {
                            for (BlockPos pos : BlockPos.betweenClosed(placed.min(), placed.max())) {
                                helper.assertTrue(level.getBlockState(pos).is(Blocks.CRACKED_STONE_BRICKS), where + " : " + pos);
                            }
                        }
                        default -> { }
                    }
                    checked++;
                }
            }
        }
        helper.assertTrue(checked == 4 * 5, "marqueurs vérifiés : " + checked); // caveau 3, salle piégée 2
        helper.succeed();
    }

    // ---------------------------------------------------------------- banc d'essai

    private static Direction direction(Facing facing) {
        return Direction.valueOf(facing.name());
    }

    /** Joueur de test qui encaisse : un FakePlayer ne tick pas, son invulnérabilité d'apparition ne passerait jamais. */
    static final class Victim extends FakePlayer {

        float taken;
        DamageSource last;

        Victim(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "ad_m" + NAMES.incrementAndGet()));
        }

        @Override
        public boolean hurt(DamageSource source, float amount) {
            taken += amount;
            last = source;
            setHealth(getHealth() - amount);
            return true;
        }
    }
}
