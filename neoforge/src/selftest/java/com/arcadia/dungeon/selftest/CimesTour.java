package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.creator.CreatorClient;
import com.arcadia.dungeon.client.creator.CreatorScreen;
import com.arcadia.dungeon.client.decor.DecorClient;
import com.arcadia.dungeon.client.fragment.FragmentScreen;
import com.arcadia.dungeon.core.creator.CreatorSpec;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.creator.CreatorPlan;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.fragment.FragmentSetup;
import com.arcadia.dungeon.marker.DecorSync;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.world.DungeonDimension;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

/**
 * Visite complète des Cimes (scénario {@code cimes} sans {@code -PcimesPieces}) : plan du Créateur sur trois seeds et
 * refus propre du mode manuel ; un donjon entier d'une seed fixe construit dans la dimension des donjons, mécanismes
 * démarrés (stèles, coffres), décors et atmosphère envoyés ; une capture par salle signature, une corniche, l'arène avec
 * le champion, un éboulement forcé (annonce puis gravats), une stèle lue. Captures {@code cimes-NN-donjon-*.png}.
 */
final class CimesTour {

    static final long SEED = 20261201L;
    private static final List<String> SIGNATURES = List.of("hall_of_colossi", "great_shaft", "great_forge",
            "cloud_ledge", "summit_arena");
    private static final List<String> LEDGES = List.of("ledge_path", "ledge_path_snow", "ledge_bend", "wind_gap");

    private static final AtomicReference<Layout> LAYOUT = new AtomicReference<>();
    private static final AtomicReference<BlockPos> ORIGIN = new AtomicReference<>();
    private static final AtomicBoolean BUILT = new AtomicBoolean();
    private static final AtomicReference<String> FAILED = new AtomicReference<>();
    private static final AtomicReference<InstanceMarkers.Placed> COLLAPSE = new AtomicReference<>();
    private static volatile MarkerRuntime runtime;
    private static boolean listening;
    private static EnemyEntity champion;

    private CimesTour() {}

    static void build(Scenario s) {
        plans(s);
        s.act("seed fixe du kit peaks", CimesTour::chooseLayout)
                .act("donjon construit dans la dimension des donjons", CimesTour::submit)
                .until("construction terminée", 2400, () -> BUILT.get() || FAILED.get() != null)
                .check("construction sans erreur", FAILED::get)
                .act("mécanismes démarrés (stèles, coffres)", CimesTour::startRuntime)
                .act("spectateur", () -> EnemyScenario.onPlayer(p -> p.setGameMode(GameType.SPECTATOR)));
        for (String id : SIGNATURES) {
            look(s, "donjon-" + id, () -> entryView(id));
        }
        look(s, "donjon-corniche", () -> {
            for (String id : LEDGES) {
                SanctumScenario.View v = entryView(id);
                if (v != null) {
                    return v;
                }
            }
            return null;
        });
        s.act("champion posé dans l'arène", CimesTour::spawnChampion);
        look(s, "donjon-arene-champion", CimesTour::championView);
        look(s, "donjon-eboulement-avant", CimesTour::collapseView);
        s.act("éboulement forcé", () -> Scenarios.server(srv -> {
                    InstanceMarkers.Placed c = COLLAPSE.get();
                    if (c != null && runtime != null) {
                        runtime.force(c.room(), c.id());
                    }
                    return null;
                }))
                .waitTicks(25)
                .shot("donjon-eboulement-annonce")
                .waitTicks(80)
                .shot("donjon-eboulement-gravats")
                .act("stèle du premier fragment lue", () -> EnemyScenario.onPlayer(
                        p -> FragmentSetup.SERVICE.read(p, "arcadia_dungeon:peaks_fragment_1")))
                .until("écran de lecture", 100, () -> Scenarios.mc().screen instanceof FragmentScreen)
                .waitTicks(20)
                .shot("donjon-stele-lue")
                .act("fin de visite : mécanismes fermés, champion retiré", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.server(srv -> {
                        if (runtime != null) {
                            runtime.close();
                            runtime = null;
                        }
                        if (champion != null) {
                            champion.discard();
                            champion = null;
                        }
                        return null;
                    });
                }).always();
    }

    // ---------------------------------------------------------------- Créateur

    private static void plans(Scenario s) {
        s.act("commande /arcadia_dungeon creator", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().options.hideGui = false;
                    Scenarios.cmd("arcadia_dungeon creator");
                })
                .until("écran du Créateur ouvert", 100, () -> Scenarios.mc().screen instanceof CreatorScreen
                        && CreatorClient.plan() != null);
        for (long seed : new long[] {1, 2, 3}) {
            s.act("kit peaks, seed " + seed, () -> {
                        CreatorClient.kit = CimesScenario.KIT.toString();
                        CreatorClient.mode = CreatorSpec.Mode.SEED;
                        screen().seed(Long.toString(seed));
                        CreatorClient.changed();
                    })
                    .until("plan de la seed " + seed, 100, () -> plan(seed))
                    .expect("plan peaks complet", () -> CreatorClient.plan().valid()
                            && CreatorClient.plan().rooms().size() >= 18, () -> "plan : "
                            + CreatorClient.plan().rooms().size() + " " + CreatorClient.plan().message())
                    .waitTicks(10)
                    .shot("plan-seed-" + seed);
        }
        s.act("mode manuel sur un kit à actes", () -> {
                    CreatorClient.mode = CreatorSpec.Mode.MANUAL;
                    CreatorClient.STEPS.clear();
                    CreatorClient.door = -1;
                    CreatorClient.changed();
                })
                .until("plan manuel reçu", 100, () -> CreatorClient.plan().spec().mode() == CreatorSpec.Mode.MANUAL)
                .expect("refus clair", () -> !CreatorClient.plan().valid()
                        && CreatorClient.plan().message().contains("actes"), () -> "message : "
                        + CreatorClient.plan().message())
                .waitTicks(10)
                .shot("plan-manuel-refuse")
                .act("retour au mode seed, écran fermé", () -> {
                    CreatorClient.mode = CreatorSpec.Mode.SEED;
                    CreatorClient.changed();
                    Scenarios.mc().setScreen(null);
                    Scenarios.mc().options.hideGui = true;
                });
    }

    private static boolean plan(long seed) {
        CreatorPlan plan = CreatorClient.plan();
        return plan != null && plan.seed() == seed && plan.spec().kit().equals(CimesScenario.KIT.toString())
                && plan.spec().mode() == CreatorSpec.Mode.SEED && !plan.rooms().isEmpty();
    }

    private static CreatorScreen screen() {
        if (!(Scenarios.mc().screen instanceof CreatorScreen screen)) {
            CreatorScreen screen = new CreatorScreen();
            Scenarios.mc().setScreen(screen);
            return screen;
        }
        return screen;
    }

    // ---------------------------------------------------------------- donjon

    private static void chooseLayout() {
        Layout layout = Scenarios.server(srv -> {
            Kit kit = ArcadiaDungeon.kits().get(CimesScenario.KIT).orElseThrow(() -> new IllegalStateException("kit peaks absent"));
            return DungeonAssembler.assemble(kit, SEED);
        });
        LAYOUT.set(layout);
        List<String> ids = new ArrayList<>();
        layout.pieces().forEach(p -> ids.add(p.definition().id()));
        SelfTest.note("cimes : seed " + SEED + ", " + ids.size() + " pièces : " + ids);
    }

    private static void submit() {
        BUILT.set(false);
        FAILED.set(null);
        Scenarios.server(srv -> {
            ServerLevel level = srv.getLevel(DungeonDimension.KEY);
            PreparedDungeon dungeon = PreparedDungeon.prepare(srv.getStructureManager(), LAYOUT.get());
            BlockPos origin = InstanceSlots.allocate(level);
            ORIGIN.set(origin);
            ArcadiaDungeon.builder().submit(level, dungeon, origin, () -> BUILT.set(true), FAILED::set);
            return null;
        });
    }

    private static void startRuntime() {
        Scenarios.server(srv -> {
            if (!listening) {
                listening = true;
                NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
                    MarkerRuntime r = runtime;
                    if (r != null) {
                        r.tick();
                    }
                });
            }
            ServerLevel level = srv.getLevel(DungeonDimension.KEY);
            List<InstanceMarkers.Placed> markers = InstanceMarkers.of(LAYOUT.get(), ORIGIN.get()).all();
            MarkerRuntime built = new MarkerRuntime(new MarkerContext(level, new ArrayList<>(), SEED,
                    MarkerContext.WaveSink.NONE, MarkerContext.Rooms.NONE, false), markers);
            built.start();
            runtime = built;
            for (InstanceMarkers.Placed placed : markers) {
                if (placed.type() == MarkerType.COLLAPSE && COLLAPSE.get() == null) {
                    COLLAPSE.set(placed);
                }
            }
            SelfTest.note("cimes : " + markers.size() + " marqueurs, éboulement "
                    + (COLLAPSE.get() == null ? "aucun" : LAYOUT.get().pieces().get(COLLAPSE.get().room()).definition().id()));
            return null;
        });
    }

    private static void spawnChampion() {
        Scenarios.server(srv -> {
            ServerLevel level = srv.getLevel(DungeonDimension.KEY);
            Layout layout = LAYOUT.get();
            int index = layout.pieces().indexOf(layout.boss());
            BlockPos at = InstanceMarkers.of(layout, ORIGIN.get()).bossSpawn(index).orElse(null);
            if (at == null) {
                return null;
            }
            EnemyEntity boss = ModEnemies.PEAKS_CHAMPION.get().create(level);
            boss.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 180, 0);
            boss.setNoAi(true);
            boss.getAttribute(Attributes.SCALE).setBaseValue(1.6);
            level.addFreshEntity(boss);
            champion = boss;
            return null;
        });
    }

    // ---------------------------------------------------------------- caméra

    private static void look(Scenario s, String name, Supplier<SanctumScenario.View> where) {
        AtomicReference<SanctumScenario.View> view = new AtomicReference<>();
        s.act(name + " : caméra placée", () -> {
                    view.set(where.get());
                    SanctumScenario.View v = view.get();
                    if (v == null) {
                        SelfTest.note("cimes : pas de « " + name + " » dans ce donjon");
                        return;
                    }
                    EnemyScenario.onPlayer(p -> p.teleportTo(p.server.getLevel(DungeonDimension.KEY), v.x(), v.y(), v.z(),
                            v.yaw(), v.pitch()));
                })
                .until(name + " : caméra arrivée", 400, () -> {
                    SanctumScenario.View v = view.get();
                    return v == null || (Scenarios.mc().level.dimension() == DungeonDimension.KEY
                            && Scenarios.mc().player.distanceToSqr(v.x(), v.y(), v.z()) < 0.25);
                })
                .act(name + " : décors et atmosphère", () -> EnemyScenario.onPlayer(p -> DecorSync.send(p,
                        ORIGIN.get().asLong(), DecorScenario.PEAKS, DecorSync.decors(InstanceMarkers.of(LAYOUT.get(), ORIGIN.get())))))
                .waitTicks(50)
                .check(name + " : décors reçus", () -> view.get() == null || DecorClient.count() > 0 ? null
                        : "aucun décor reçu")
                .shot(name);
    }

    /** La porte par laquelle on arrive : celle qui donne sur la pièce parente (le départ : sa première). */
    private static Exit entry(Layout layout, PlacedPiece piece) {
        if (piece.parent() < 0) {
            return piece.worldExits().getFirst();
        }
        List<Cell> parent = layout.pieces().get(piece.parent()).footprint();
        for (Exit exit : piece.worldExits()) {
            if (parent.contains(exit.cell().neighbor(exit.side()))) {
                return exit;
            }
        }
        return piece.worldExits().getFirst();
    }

    /** À 1,5 bloc dans la pièce depuis sa porte d'entrée, à hauteur d'homme surélevée, vers le milieu. */
    private static SanctumScenario.View entryView(String id) {
        Layout layout = LAYOUT.get();
        BlockPos origin = ORIGIN.get();
        for (PlacedPiece piece : layout.pieces()) {
            if (!piece.definition().id().equals(id)) {
                continue;
            }
            Exit entry = entry(layout, piece);
            int bx = origin.getX() + entry.cell().x() * Grid.CELL;
            int by = origin.getY() + entry.cell().y() * Grid.CELL;
            int bz = origin.getZ() + entry.cell().z() * Grid.CELL;
            double x = bx + 8.0;
            double z = bz + 8.0;
            switch (entry.side()) {
                case NORTH -> z = bz + 2.0;
                case SOUTH -> z = bz + 14.0;
                case WEST -> x = bx + 2.0;
                case EAST -> x = bx + 14.0;
                default -> { }
            }
            BoundingBox box = boxOf(origin, piece);
            double tx = (box.minX() + box.maxX() + 1) / 2.0;
            double tz = (box.minZ() + box.maxZ() + 1) / 2.0;
            return aim(x, by + 4.5, z, tx, by + 6.5, tz);
        }
        return null;
    }

    private static SanctumScenario.View collapseView() {
        InstanceMarkers.Placed c = COLLAPSE.get();
        if (c == null) {
            return null;
        }
        double cx = (c.min().getX() + c.max().getX() + 1) / 2.0;
        double cz = (c.min().getZ() + c.max().getZ() + 1) / 2.0;
        PlacedPiece piece = LAYOUT.get().pieces().get(c.room());
        Exit door = entry(LAYOUT.get(), piece);
        BlockPos o = ORIGIN.get();
        double dx = o.getX() + door.cell().x() * Grid.CELL + 8.0 - cx;
        double dz = o.getZ() + door.cell().z() * Grid.CELL + 8.0 - cz;
        double len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
        double back = Math.min(11, len);
        return aim(cx + dx / len * back, c.min().getY() + 2.5, cz + dz / len * back, cx, c.min().getY() + 1, cz);
    }

    /** Le champion à dix blocs, depuis le côté de la porte de l'arène, un peu en hauteur. */
    private static SanctumScenario.View championView() {
        Layout layout = LAYOUT.get();
        PlacedPiece arena = layout.boss();
        BlockPos boss = InstanceMarkers.of(layout, ORIGIN.get()).bossSpawn(layout.pieces().indexOf(arena)).orElse(null);
        if (boss == null) {
            return null;
        }
        Exit door = entry(layout, arena);
        BlockPos o = ORIGIN.get();
        double dx = o.getX() + door.cell().x() * Grid.CELL + 8.0 - (boss.getX() + 0.5);
        double dz = o.getZ() + door.cell().z() * Grid.CELL + 8.0 - (boss.getZ() + 0.5);
        double len = Math.max(0.01, Math.sqrt(dx * dx + dz * dz));
        return aim(boss.getX() + 0.5 + dx / len * 10, boss.getY() + 1.5, boss.getZ() + 0.5 + dz / len * 10,
                boss.getX() + 0.5, boss.getY() + 3, boss.getZ() + 0.5);
    }

    private static BoundingBox boxOf(BlockPos origin, PlacedPiece piece) {
        int minX = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (Cell cell : piece.footprint()) {
            minX = Math.min(minX, cell.x());
            minZ = Math.min(minZ, cell.z());
            maxX = Math.max(maxX, cell.x());
            maxZ = Math.max(maxZ, cell.z());
        }
        return new BoundingBox(origin.getX() + minX * Grid.CELL, 0, origin.getZ() + minZ * Grid.CELL,
                origin.getX() + (maxX + 1) * Grid.CELL - 1, 0, origin.getZ() + (maxZ + 1) * Grid.CELL - 1);
    }

    private static SanctumScenario.View aim(double x, double y, double z, double tx, double ty, double tz) {
        double dx = tx - x;
        double dz = tz - z;
        double eye = y + 1.62;
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(ty - eye, Math.sqrt(dx * dx + dz * dz)));
        return new SanctumScenario.View("", x, y, z, yaw, pitch);
    }
}
