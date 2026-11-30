package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.world.DungeonDimension;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.arcadia.dungeon.world.InstanceSlots;
import com.arcadia.dungeon.world.PreparedDungeon;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Pièges tirés selon la seed dans un donjon généré ({@code -Pselftest=trapdungeon}) : un donjon sanctum est construit,
 * ses mécanismes démarrent sans joueur de partie (personne n'est blessé), puis, pour quelques pièges de types
 * différents, la caméra (spectateur) se place devant, le piège est déclenché, une capture au télégraphe, une au coup.
 */
final class TrapDungeonScenario {

    private static final ResourceLocation KIT = ArcadiaDungeon.id("sanctum");
    /** Pièges montrés, au plus. */
    private static final int SHOWN = 5;

    private static final AtomicReference<Layout> LAYOUT = new AtomicReference<>();
    private static final AtomicReference<BlockPos> ORIGIN = new AtomicReference<>();
    private static final AtomicReference<MarkerRuntime> RUNTIME = new AtomicReference<>();
    private static final AtomicBoolean BUILT = new AtomicBoolean();
    private static final AtomicReference<String> FAILED = new AtomicReference<>();
    private static final List<InstanceMarkers.Placed> PICKED = new ArrayList<>();

    private TrapDungeonScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("trapdungeon");
        s.act("seed du sanctum aux pièges variés", TrapDungeonScenario::chooseLayout)
                .act("donjon construit", TrapDungeonScenario::submit)
                .until("construction terminée", 1200, () -> BUILT.get() || FAILED.get() != null)
                .check("construction sans erreur", FAILED::get)
                .act("mécanismes démarrés, spectateur, interface masquée", () -> {
                    Scenarios.server(srv -> {
                        ServerLevel level = srv.getLevel(DungeonDimension.KEY);
                        MarkerRuntime runtime = new MarkerRuntime(new MarkerContext(level, List.of(),
                                LAYOUT.get().seed(), MarkerContext.WaveSink.NONE),
                                InstanceMarkers.of(LAYOUT.get(), ORIGIN.get()).all());
                        runtime.start();
                        RUNTIME.set(runtime);
                        return null;
                    });
                    Scenarios.mc().options.hideGui = true;
                    onPlayer(p -> p.setGameMode(GameType.SPECTATOR));
                })
                .check("pièges posés dans le donjon", () -> RUNTIME.get().traps().size() >= SHOWN ? null
                        : "pièges : " + RUNTIME.get().traps().size());
        for (int i = 0; i < SHOWN; i++) {
            int index = i;
            s.then(x -> show(x, index));
        }
        s.act("retour : mécanismes arrêtés, créatif, monde de départ", () -> {
                    MarkerRuntime runtime = RUNTIME.getAndSet(null);
                    Scenarios.server(srv -> {
                        if (runtime != null) {
                            runtime.close();
                        }
                        return null;
                    });
                    Scenarios.mc().options.hideGui = false;
                    onPlayer(p -> {
                        p.setGameMode(GameType.CREATIVE);
                        ServerLevel overworld = p.server.overworld();
                        BlockPos spawn = overworld.getSharedSpawnPos();
                        p.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
                    });
                }).always()
                .until("joueur revenu dans le monde de départ", 400,
                        () -> Scenarios.mc().level != null && Scenarios.mc().level.dimension() == Level.OVERWORLD);
        return s;
    }

    private static void chooseLayout() {
        Layout chosen = Scenarios.server(srv -> {
            Kit kit = ArcadiaDungeon.kits().get(KIT).orElseThrow(() -> new IllegalStateException("kit sanctum absent"));
            Layout best = null;
            int bestKinds = 0;
            for (long seed = 1; seed <= 400; seed++) {
                Layout layout = DungeonAssembler.assemble(kit, seed);
                int kinds = pick(layout, BlockPos.ZERO).size();
                if (kinds > bestKinds) {
                    best = layout;
                    bestKinds = kinds;
                }
            }
            return best;
        });
        LAYOUT.set(chosen);
        SelfTest.note("trapdungeon : seed " + chosen.seed());
    }

    /** Un piège par type, d'abord ceux des emplacements tirés (famille), au plus {@link #SHOWN}. */
    private static List<InstanceMarkers.Placed> pick(Layout layout, BlockPos origin) {
        List<InstanceMarkers.Placed> picked = new ArrayList<>();
        Set<TrapKind> kinds = EnumSet.noneOf(TrapKind.class);
        for (boolean pooled : new boolean[] {true, false}) {
            for (InstanceMarkers.Placed placed : InstanceMarkers.of(layout, origin).all()) {
                if (placed.type() != MarkerType.TRAP || picked.size() >= SHOWN
                        || "none".equals(placed.marker().params().text("pool")) == pooled) {
                    continue;
                }
                if (kinds.add(TrapKind.parse(placed.marker().params().text("kind")))) {
                    picked.add(placed);
                }
            }
        }
        return picked;
    }

    private static void submit() {
        BUILT.set(false);
        FAILED.set(null);
        Scenarios.server(srv -> {
            ServerLevel level = srv.getLevel(DungeonDimension.KEY);
            PreparedDungeon dungeon = PreparedDungeon.prepare(srv.getStructureManager(), LAYOUT.get());
            BlockPos origin = InstanceSlots.allocate(level);
            ORIGIN.set(origin);
            PICKED.clear();
            PICKED.addAll(pick(LAYOUT.get(), origin));
            ArcadiaDungeon.builder().submit(level, dungeon, origin, () -> BUILT.set(true), FAILED::set);
            return null;
        });
    }

    private static void show(Scenario s, int index) {
        AtomicReference<String> name = new AtomicReference<>("piege-" + index);
        AtomicInteger ticks = new AtomicInteger();
        AtomicReference<double[]> view = new AtomicReference<>();
        s.act("piège " + index + " : caméra placée", () -> {
                    if (index >= PICKED.size()) {
                        return;
                    }
                    InstanceMarkers.Placed placed = PICKED.get(index);
                    name.set("trapdungeon-" + placed.marker().params().text("kind"));
                    double[] v = viewOf(placed);
                    view.set(v);
                    onPlayer(p -> p.teleportTo(p.server.getLevel(DungeonDimension.KEY), v[0], v[1], v[2],
                            (float) v[3], (float) v[4]));
                })
                .until("piège " + index + " : caméra arrivée", 400, () -> {
                    double[] v = view.get();
                    return v == null || (Scenarios.mc().level.dimension() == DungeonDimension.KEY
                            && Scenarios.mc().player.distanceToSqr(v[0], v[1], v[2]) < 0.25);
                })
                .waitTicks(40)
                .act("piège " + index + " : déclenché", () -> {
                    ticks.set(0);
                    if (index < PICKED.size()) {
                        InstanceMarkers.Placed placed = PICKED.get(index);
                        Scenarios.server(srv -> RUNTIME.get().force(placed.room(), placed.id()));
                    }
                })
                .until("piège " + index + " : télégraphe", 200, () -> tick(ticks) >= 14)
                .shot("trapdungeon-" + index + "-telegraphe")
                .until("piège " + index + " : coup", 200, () -> tick(ticks) >= 40)
                .shot("trapdungeon-" + index + "-coup")
                .act("piège " + index + " : type noté", () -> SelfTest.note(name.get() + " = capture " + index))
                .until("piège " + index + " : recharge", 400, () -> tick(ticks) >= 120);
    }

    /** Un tick des mécanismes sur le serveur ; rend le nombre de ticks écoulés depuis le déclenchement. */
    private static int tick(AtomicInteger ticks) {
        Scenarios.server(srv -> {
            MarkerRuntime runtime = RUNTIME.get();
            if (runtime != null) {
                runtime.tick();
            }
            return null;
        });
        return ticks.incrementAndGet();
    }

    /** Position et regard : à 4 blocs du piège vers le milieu de sa pièce, 3 blocs plus haut, tourné vers lui. */
    private static double[] viewOf(InstanceMarkers.Placed placed) {
        double tx = (placed.min().getX() + placed.max().getX() + 1) / 2.0;
        double ty = placed.min().getY() + 0.5;
        double tz = (placed.min().getZ() + placed.max().getZ() + 1) / 2.0;
        PlacedPiece piece = LAYOUT.get().pieces().get(placed.room());
        BlockPos origin = ORIGIN.get();
        double cx = 0;
        double cz = 0;
        for (Cell cell : piece.footprint()) {
            cx += origin.getX() + cell.x() * Grid.CELL + 8.0;
            cz += origin.getZ() + cell.z() * Grid.CELL + 8.0;
        }
        cx /= piece.footprint().size();
        cz /= piece.footprint().size();
        double dx = cx - tx;
        double dz = cz - tz;
        double len = Math.max(0.001, Math.sqrt(dx * dx + dz * dz));
        double x = tx + dx / len * 4;
        double z = tz + dz / len * 4;
        double y = ty + 2.5;
        double ax = tx - x;
        double az = tz - z;
        double yaw = Math.toDegrees(Math.atan2(-ax, az));
        double pitch = Math.toDegrees(-Math.atan2(ty - (y + 1.62), Math.sqrt(ax * ax + az * az)));
        return new double[] {x, y, z, yaw, pitch};
    }

    private static void onPlayer(java.util.function.Consumer<ServerPlayer> action) {
        var id = Scenarios.mc().player.getUUID();
        Scenarios.server(srv -> {
            ServerPlayer p = srv.getPlayerList().getPlayer(id);
            if (p != null) {
                action.accept(p);
            }
            return null;
        });
    }
}
