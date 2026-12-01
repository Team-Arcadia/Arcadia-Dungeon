package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.FragmentSteleBlock;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.MobGroup;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableRoller;
import com.arcadia.dungeon.core.gear.DungeonLoot;
import com.arcadia.dungeon.core.gear.GearRoller;
import com.arcadia.dungeon.core.gear.LootSource;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.entity.enemy.PeaksCaptainEntity;
import com.arcadia.dungeon.entity.enemy.PeaksChampionEntity;
import com.arcadia.dungeon.marker.CollapseEvent;
import com.arcadia.dungeon.marker.DecorSync;
import com.arcadia.dungeon.marker.FragmentMarker;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.run.RunInstance;
import com.arcadia.dungeon.run.RunManager;
import com.arcadia.dungeon.run.RunSite;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Le donjon des Cimes : kit et trois difficultés chargés et proposés, chaque pièce dans les quatre rotations avec ses
 * marqueurs sur leurs blocs, six donjons construits (reliés à pied, étanches, coffres), mécanismes démarrés (stèles
 * posées, éboulements prêts, décors), mise à l'échelle par joueurs et par difficulté, tables de butin tirées, et une
 * partie à un joueur (salle vidée, capitaine par sa vague, champion dans son arène). Espace
 * {@code arcadia_dungeon_peaks} ({@code -Pgametests=peaks}).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_peaks")
@PrefixGameTestTemplate(false)
public final class PeaksDungeonGameTests {

    private static final ResourceLocation KIT = ArcadiaDungeon.id("peaks");
    private static final ResourceLocation NORMAL = ArcadiaDungeon.id("peaks");
    private static final ResourceLocation HARD = ArcadiaDungeon.id("peaks_hard");
    private static final ResourceLocation HEROIC = ArcadiaDungeon.id("peaks_heroic");
    private static final int SEEDS = 6;
    private static final BlockPos FAR_AWAY = new BlockPos(-1_000_000, 64, 1_000_000);
    private static final BlockPos RUN_BASE = new BlockPos(-1_000_000, 64, 1_000_000 + 64 * InstanceSlots.SPACING);
    private static final AtomicInteger NAMES = new AtomicInteger();

    private PeaksDungeonGameTests() {}

    /** Kit valide, trois donjons proposés au hub, atmosphère des Cimes, boss et dialogue d'intro. */
    @GameTest(template = "empty", batch = "peaks_dungeon")
    public static void peaksKitAndDungeonsAreLoaded(GameTestHelper helper) {
        Kit kit = kit(helper);
        helper.assertTrue(kit.pieces().size() >= 40, "kit incomplet : " + kit.pieces().size() + " pièces");
        helper.assertTrue(kit.acts().acts().size() == 5, "actes : " + kit.acts().acts().size());
        for (ResourceLocation id : List.of(NORMAL, HARD, HEROIC)) {
            DungeonDefinition dungeon = dungeon(helper, id);
            helper.assertTrue(dungeon.kit().equals(KIT.toString()), id + " n'utilise pas le kit peaks");
            helper.assertTrue(ArcadiaDungeon.runs().dungeons().get(id).isPresent(), id + " absent du hub");
            helper.assertTrue(!dungeon.atmosphere().isNone(), id + " : pas d'atmosphère");
            helper.assertTrue(dungeon.boss().entity().equals("arcadia_dungeon:peaks_champion"), id + " : boss "
                    + dungeon.boss().entity());
            helper.assertTrue(ArcadiaDungeon.loot().tables().get(id).isPresent(), id + " : pas de table de butin");
        }
        helper.assertTrue(ArcadiaDungeon.dungeons().get(ArcadiaDungeon.id("sanctum")).isPresent(), "sanctum perdu");
        helper.succeed();
    }

    /** Vie et nombre croissent avec les joueurs (1 contre 4) et avec la difficulté (normal, difficile, héroïque). */
    @GameTest(template = "empty", batch = "peaks_dungeon")
    public static void peaksScalesWithPlayersAndDifficulty(GameTestHelper helper) {
        DungeonDefinition normal = dungeon(helper, NORMAL);
        helper.assertTrue(normal.bossHealth(4) > normal.bossHealth(1) * 1.5, "boss à 4 joueurs : " + normal.bossHealth(4));
        helper.assertTrue(normal.mobCount(3, 4, 0) > normal.mobCount(3, 1, 0), "nombre à 4 joueurs");
        helper.assertTrue(normal.healthMultiplier(1, 10) > normal.healthMultiplier(1, 0), "profondeur");
        double previousBoss = 0;
        double previousHealth = 0;
        double previousDamage = 0;
        int previousCount = 0;
        for (ResourceLocation id : List.of(NORMAL, HARD, HEROIC)) {
            DungeonDefinition d = dungeon(helper, id);
            int count = d.mobGroups().stream().mapToInt(MobGroup::count).sum();
            helper.assertTrue(d.bossHealth(1) > previousBoss && d.healthMultiplier(1, 0) > previousHealth
                    && d.damageMultiplier(1, 0) > previousDamage && count > previousCount,
                    id + " ne monte pas : boss " + d.bossHealth(1) + ", vie " + d.healthMultiplier(1, 0) + ", nombre " + count);
            previousBoss = d.bossHealth(1);
            previousHealth = d.healthMultiplier(1, 0);
            previousDamage = d.damageMultiplier(1, 0);
            previousCount = count;
        }
        helper.succeed();
    }

    /** Butin : ennemis, coffres et boss du donjon tirés ; table des coffres « peaks » généreuse au sommet. */
    @GameTest(template = "empty", batch = "peaks_dungeon")
    public static void peaksLootTablesRoll(GameTestHelper helper) {
        DungeonLoot loot = ArcadiaDungeon.loot().tables().get(NORMAL).orElseThrow();
        for (LootSource source : List.of(LootSource.CHEST, LootSource.BOSS)) {
            var table = loot.table(source).orElseThrow();
            helper.assertTrue(!GearRoller.roll(table, ArcadiaDungeon.loot().bases()::get, 3L,
                    "arcadia_dungeon:guardian", 1).isEmpty(), "rien tiré pour " + source);
        }
        ChestTable chest = ArcadiaDungeon.lootAdmin().tables().registry().get("arcadia_dungeon:peaks").orElse(null);
        helper.assertTrue(chest != null, "table de coffres peaks absente");
        var tables = ArcadiaDungeon.lootAdmin().tables();
        int boss = 0;
        int common = 0;
        for (long seed = 0; seed < 40; seed++) {
            boss += size(ChestTableRoller.roll(chest, new ChestTable.Context(12, ChestStyle.BOSS, 1), seed,
                    tables.bases()::get, tables::slotBases, "arcadia_dungeon:guardian", 1));
            common += size(ChestTableRoller.roll(chest, new ChestTable.Context(1, ChestStyle.COMMON, 1), seed,
                    tables.bases()::get, tables::slotBases, "arcadia_dungeon:guardian", 1));
        }
        helper.assertTrue(common > 0, "coffres communs vides");
        helper.assertTrue(boss >= common, "coffre du sommet moins riche : " + boss + " contre " + common);
        helper.succeed();
    }

    private static int size(ChestTableRoller.Roll roll) {
        return roll.pieces().size() + roll.items().size();
    }

    /** Chaque pièce, seule et dans les quatre rotations : marqueurs dans la pièce et sur leurs blocs. */
    @GameTest(template = "empty", timeoutTicks = 2400, batch = "peaks_dungeon")
    public static void peaksPiecesLoadWithValidMarkers(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Kit kit = kit(helper);
        int index = 0;
        int checked = 0;
        for (PieceDefinition piece : kit.pieces()) {
            for (int rotation = 0; rotation < 4; rotation++) {
                Layout layout = new Layout(1, 0, List.of(new PlacedPiece(piece, rotation, Cell.ZERO, 0, -1)));
                PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
                BlockPos origin = FAR_AWAY.offset(64 * index++, 0, -4096);
                dungeon.place(level, origin, 0);
                BoundingBox bounds = dungeon.pieceBounds(origin, 0);
                for (InstanceMarkers.Placed placed : InstanceMarkers.of(layout, origin).all()) {
                    checkMarker(helper, level, bounds, piece.id() + " r" + rotation + " " + placed.id(), placed);
                    checked++;
                }
            }
        }
        helper.assertTrue(checked > 4 * 80, "marqueurs vérifiés : " + checked);
        helper.succeed();
    }

    /** Six seeds : tout est relié à pied depuis le départ jusqu'au boss, rien ne donne sur le vide, coffres présents. */
    @GameTest(template = "empty", timeoutTicks = 4800, batch = "peaks_dungeon")
    public static void peaksDungeonsAreWalkableAndSealed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Kit kit = kit(helper);
        for (long seed = 1; seed <= SEEDS; seed++) {
            Layout layout = DungeonAssembler.assemble(kit, seed);
            PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
            BlockPos origin = FAR_AWAY.offset((int) seed * InstanceSlots.SPACING, 0, 0);
            BoundingBox bounds = dungeon.bounds(origin);
            helper.assertTrue(bounds.minY() >= level.getMinBuildHeight() && bounds.maxY() < level.getMaxBuildHeight(),
                    "seed " + seed + " hors du monde en hauteur : " + bounds.minY() + ".." + bounds.maxY());
            for (int i = 0; i < dungeon.size(); i++) {
                dungeon.place(level, origin, i);
            }
            DungeonGameTests.checkWalkable(helper, level, dungeon, origin);
            DungeonGameTests.checkSealed(helper, level, dungeon, origin);
            DungeonGameTests.checkChests(helper, level, layout, origin);
        }
        helper.succeed();
    }

    /** Mécanismes d'un donjon complet : stèles posées, éboulements et vagues prêts, décors envoyables, coffres. */
    @GameTest(template = "empty", timeoutTicks = 1200, batch = "peaks_dungeon")
    public static void peaksMechanismsStart(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Kit kit = kit(helper);
        Layout layout = DungeonAssembler.assemble(kit, 11);
        PreparedDungeon dungeon = PreparedDungeon.prepare(level.getServer().getStructureManager(), layout);
        BlockPos origin = FAR_AWAY.offset(0, 0, 4096);
        for (int i = 0; i < dungeon.size(); i++) {
            dungeon.place(level, origin, i);
        }
        InstanceMarkers instance = InstanceMarkers.of(layout, origin);
        List<InstanceMarkers.Placed> markers = instance.all();
        MarkerRuntime runtime = new MarkerRuntime(
                new MarkerContext(level, List.of(), layout.seed(), MarkerContext.WaveSink.NONE), markers);
        runtime.start();
        List<FragmentMarker> fragments = new ArrayList<>();
        int collapses = 0;
        for (InstanceMarkers.Placed placed : markers) {
            if (placed.type() == MarkerType.FRAGMENT) {
                fragments.add(runtime.mechanism(placed.room(), placed.id(), FragmentMarker.class).orElseThrow());
            } else if (placed.type() == MarkerType.COLLAPSE
                    && runtime.mechanism(placed.room(), placed.id(), CollapseEvent.class).isPresent()) {
                collapses++;
            }
        }
        helper.assertTrue(fragments.size() >= 5, "fragments : " + fragments.size());
        helper.assertTrue(!DecorSync.decors(instance).isEmpty(), "aucun décor");
        helper.assertTrue(!runtime.chests().isEmpty(), "aucun coffre");
        helper.assertTrue(!runtime.waves().isEmpty(), "aucune vague");
        int seenCollapses = collapses;
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN * 4, runtime::tick)
                .thenWaitUntil(() -> {
                    for (FragmentMarker fragment : fragments) {
                        helper.assertTrue(fragment.isPlaced(), "stèle non posée : " + fragment.fragment());
                        helper.assertTrue(level.getBlockState(fragment.pos()).getBlock() instanceof FragmentSteleBlock,
                                "pas de stèle en " + fragment.pos().toShortString());
                    }
                })
                .thenExecute(() -> {
                    ArcadiaDungeon.LOGGER.info("[peaks] seed 11 : {} pièces, {} stèles, {} éboulements, {} décors",
                            layout.pieces().size(), fragments.size(), seenCollapses, DecorSync.decors(instance).size());
                    runtime.close();
                })
                .thenSucceed();
    }

    /** Partie à un joueur : salle vidée puis libérée, capitaine sorti par sa vague, champion dans son arène. */
    @GameTest(template = "empty", timeoutTicks = 14400, batch = "peaks_dungeon_run")
    public static void peaksRunWithOnePlayer(GameTestHelper helper) {
        RunManager runs = ArcadiaDungeon.runs();
        CombatTracker combat = ArcadiaDungeon.combat();
        runs.useSite(RunSite.fixed(helper.getLevel(), RUN_BASE));
        runs.setCountdownTicks(0);
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_pk" + NAMES.incrementAndGet()));
        runs.trackPlayer(player);
        player.setGameMode(GameType.SURVIVAL);
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        player.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        helper.assertTrue(runs.selectClass(player, "arcadia_dungeon:guardian").ok(), "classe refusée");
        helper.assertTrue(runs.create(player, NORMAL.toString(), 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        AtomicReference<RunInstance> instance = new AtomicReference<>();
        AtomicInteger room = new AtomicInteger();
        AtomicReference<BoundingBox> captainBox = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(runs.isInside(player), "pas encore dans le donjon"))
                .thenExecute(() -> {
                    instance.set(runs.runOf(player.getUUID()).orElseThrow());
                    RunInstance run = instance.get();
                    room.set(combat.combatRooms(run).getFirst());
                    // Zones des actes (musique par acte) : une par pièce, les 5 actes présents, le départ au Seuil.
                    var zones = DecorSync.zones(run);
                    Layout plan = run.dungeon().orElseThrow().layout();
                    helper.assertTrue(!zones.zones().isEmpty() && zones.zones().size() <= plan.pieces().size() && zones.kit().equals(
                            run.definition().kit()), "zones d'acte : " + zones.zones().size());
                    helper.assertTrue(zones.zones().stream().map(z -> z.act()).distinct().count() == 5,
                            "actes des zones");
                    helper.assertTrue(zones.zones().stream().anyMatch(z -> z.holds(player.getX(), player.getY(),
                            player.getZ())), "joueur hors de toute zone à l'entrée");
                    BlockPos spot = spot(run, room.get());
                    runs.teleport(player, run.level().orElseThrow(), spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0, 0);
                })
                .thenWaitUntil(() -> helper.assertTrue(instance.get().run().isRoomDiscovered(room.get()), "salle non découverte"))
                .thenWaitUntil(() -> helper.assertTrue(!combat.mobs(instance.get()).isEmpty(), "salle vide"))
                .thenExecute(() -> combat.mobs(instance.get()).forEach(Mob::kill))
                .thenWaitUntil(() -> {
                    combat.mobs(instance.get()).forEach(Mob::kill);
                    helper.assertTrue(instance.get().run().isRoomCleared(room.get()), "salle non libérée");
                })
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    Layout layout = run.dungeon().orElseThrow().layout();
                    int captain = -1;
                    for (int i = 0; i < layout.pieces().size(); i++) {
                        if (layout.pieces().get(i).definition().id().equals("captain_hall")) {
                            captain = i;
                        }
                    }
                    helper.assertTrue(captain >= 0, "pas de salle du capitaine");
                    captainBox.set(run.dungeon().orElseThrow().pieceBounds(run.origin().orElseThrow(), captain));
                    BlockPos spot = spot(run, captain);
                    runs.teleport(player, run.level().orElseThrow(), spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, 0, 0);
                })
                .thenWaitUntil(() -> {
                    BoundingBox b = captainBox.get();
                    AABB box = new AABB(b.minX(), b.minY(), b.minZ(), b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1);
                    helper.assertTrue(!instance.get().level().orElseThrow()
                            .getEntitiesOfClass(PeaksCaptainEntity.class, box).isEmpty(), "capitaine absent");
                })
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    BlockPos spawn = combat.bossRoom(run).spawn();
                    runs.teleport(player, run.level().orElseThrow(), spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
                })
                .thenWaitUntil(() -> helper.assertTrue(combat.boss(instance.get()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    RunInstance run = instance.get();
                    Mob boss = combat.boss(run).orElseThrow();
                    helper.assertTrue(boss instanceof PeaksChampionEntity, "boss : " + boss.getType());
                    helper.assertTrue(Math.abs(boss.getMaxHealth() - run.definition().bossHealth(1)) < 0.01,
                            "PV du donjon non appliqués : " + boss.getMaxHealth());
                    BoundingBox arena = combat.bossRoom(run).box();
                    helper.assertTrue(arena != null && arena.getXSpan() >= 25 && arena.getZSpan() >= 25,
                            "arène trop petite : " + arena);
                    helper.assertTrue(arena.isInside(boss.blockPosition()), "boss hors de l'arène");
                    ArcadiaDungeon.LOGGER.info("[peaks] partie : salle {} libérée, capitaine vu, champion {} PV, arène {}x{}",
                            room.get(), boss.getMaxHealth(), arena.getXSpan(), arena.getZSpan());
                    runs.stop(player.getUUID());
                })
                .thenSucceed();
    }

    // ---------------------------------------------------------------- outils

    /** Où poser le joueur dans une salle : un point d'apparition, sinon un déclencheur de vague, sinon le milieu. */
    private static BlockPos spot(RunInstance run, int room) {
        var points = run.markers().spawnPoints(room);
        if (!points.isEmpty()) {
            return points.getFirst().pos();
        }
        for (InstanceMarkers.Placed placed : run.markers().all()) {
            if (placed.room() == room && placed.type() == MarkerType.WAVE_TRIGGER) {
                return placed.min();
            }
        }
        BoundingBox b = run.dungeon().orElseThrow().pieceBounds(run.origin().orElseThrow(), room);
        return new BlockPos(b.getCenter().getX(), b.minY() + 5, b.getCenter().getZ());
    }

    private static Kit kit(GameTestHelper helper) {
        Kit kit = ArcadiaDungeon.kits().get(KIT).orElse(null);
        helper.assertTrue(kit != null, "kit peaks non chargé (invalide ?)");
        return kit;
    }

    private static DungeonDefinition dungeon(GameTestHelper helper, ResourceLocation id) {
        Optional<DungeonDefinition> dungeon = ArcadiaDungeon.dungeons().get(id);
        helper.assertTrue(dungeon.isPresent(), "donjon absent : " + id);
        return dungeon.get();
    }

    private static void checkMarker(GameTestHelper helper, ServerLevel level, BoundingBox bounds, String where,
                                    InstanceMarkers.Placed placed) {
        helper.assertTrue(bounds.isInside(placed.min()) && bounds.isInside(placed.max()), where + " : hors de la pièce");
        BlockState state = level.getBlockState(placed.min());
        Facing facing = placed.marker().facing();
        switch (placed.type()) {
            case LEVER -> helper.assertTrue(state.getBlock() instanceof LeverBlock
                    && state.getValue(LeverBlock.FACING) == direction(facing), where + " : " + state);
            case CHEST -> helper.assertTrue(state.getBlock() instanceof ChestBlock
                    && state.getValue(ChestBlock.FACING) == direction(facing), where + " : " + state);
            case TRAP -> helper.assertTrue(!level.getBlockState(placed.min().below()).isAir()
                    || placed.min().getY() != placed.max().getY(), where + " : noyau sans sol " + state);
            case MOB_SPAWN, BOSS_SPAWN, REST_POINT -> helper.assertTrue(
                    DungeonGameTests.standable(level, placed.min()), where + " : on ne peut pas s'y tenir");
            case FRAGMENT -> helper.assertTrue(state.isAir() || !state.isCollisionShapeFullBlock(level, placed.min()),
                    where + " : stèle dans un bloc plein " + state);
            default -> { }
        }
    }

    private static Direction direction(Facing facing) {
        return Direction.valueOf(facing.name());
    }
}
