package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.core.kit.marker.Facing;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.marker.CollapseEvent;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.marker.TrapPreviews;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.google.gson.JsonParser;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Éboulements en captures ({@code -Pselftest=rockfall}) : une galerie de roche sombre couverte (plafond à 7 blocs), de
 * nuit, éclairée bas. D'abord le piège {@code rockfall} (essai sans dégâts : télégraphe puis coup), puis l'événement
 * {@code collapse} joué par un vrai {@link MarkerRuntime} : télégraphe (poussière et ombres), chute, gravats en place,
 * dégagement en cours (jauge), passage libéré.
 */
final class RockfallScenario {

    private static final int X = 420;
    private static final int Z = 64;
    private static final int SX = 11;
    private static final int SZ = 15;
    private static final int CEILING = 7;
    private static int floorY;
    private static MarkerRuntime runtime;
    private static boolean listening;
    private static final List<ServerPlayer> PLAYERS = new ArrayList<>();

    private RockfallScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("rockfall");
        s.act("galerie de nuit", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.cmd("time set 18000");
                    Scenarios.server(server -> {
                        stage(server.overworld());
                        if (!listening) {
                            listening = true;
                            NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
                                if (runtime != null) {
                                    runtime.tick();
                                }
                            });
                        }
                        return null;
                    });
                    onPlayer(p -> {
                        TrapPreviews.stop(p.getUUID());
                        p.setGameMode(GameType.CREATIVE);
                        camera(p, 5.5, 3.6, 12.0, 5.5, 0.4, 6.0);
                    });
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.mc().options.hideGui = true;
                })
                .until("joueur dans la galerie", 200, () -> Math.abs(Scenarios.mc().player.getX() - (X + 5.5)) < 3
                        && Math.abs(Scenarios.mc().player.getZ() - (Z + 13.2)) < 3)
                .waitTicks(30);
        trap(s);
        collapse(s);
        s.act("retour : jour, interface", () -> {
            Scenarios.mc().options.hideGui = false;
            Scenarios.cmd("time set 6000");
            close();
            onPlayer(p -> TrapPreviews.stop(p.getUUID()));
        }).always();
        return s;
    }

    private static void trap(Scenario s) {
        int telegraph = TrapKind.ROCKFALL.minTelegraph() + 1;
        s.act("piège rockfall", () -> onPlayer(p -> {
                    if (!TrapPreviews.spawnAt(p, TrapKind.ROCKFALL, new BlockPos(X + 5, floorY + 1, Z + 6), Facing.NORTH, 6)) {
                        throw new IllegalStateException("essai refusé : rockfall");
                    }
                }))
                .waitTicks(telegraph * 7 / 10)
                .shot("chute-rochers-1-telegraphe")
                .waitTicks(telegraph - telegraph * 7 / 10 + 6)
                .shot("chute-rochers-2-coup")
                .waitTicks(60);
    }

    private static void collapse(Scenario s) {
        s.act("éboulement posé et déclenché", () -> Scenarios.server(server -> {
                    ServerLevel level = server.overworld();
                    ServerPlayer player = server.getPlayerList().getPlayer(Scenarios.mc().player.getUUID());
                    PLAYERS.clear();
                    PLAYERS.add(player);
                    String json = "[{ \"id\": \"fall\", \"type\": \"collapse\", \"box\": { \"min\": [" + (X + 2) + ", "
                            + (floorY + 1) + ", " + (Z + 4) + "], \"max\": [" + (X + 8) + ", " + (floorY + 4) + ", "
                            + (Z + 8) + "] }, \"params\": { \"trigger\": \"linked\", \"height\": 3, \"hits\": 6,"
                            + " \"clear_seconds\": 120, \"telegraph_seconds\": 3 } }]";
                    List<Marker> markers = MarkerParser.parse(JsonParser.parseString(json), "selftest");
                    List<InstanceMarkers.Placed> placed = new ArrayList<>();
                    for (Marker marker : markers) {
                        placed.add(InstanceMarkers.Placed.of(0, marker));
                    }
                    if (runtime != null) {
                        runtime.close();
                        runtime = null;
                    }
                    MarkerRuntime built = new MarkerRuntime(new MarkerContext(level, PLAYERS, 20261201L,
                            MarkerContext.WaveSink.NONE, MarkerContext.Rooms.NONE, false), placed);
                    built.start();
                    runtime = built;
                    // Déclencheur « linked » sans zone : l'événement part comme visé par un levier.
                    built.force(0, "fall");
                    return null;
                }))
                .waitTicks(40)
                .shot("eboulement-1-telegraphe")
                .until("chute", 120, () -> state() == CollapseEvent.FALLING)
                .waitTicks(9)
                .shot("eboulement-2-chute")
                .until("gravats posés", 200, () -> state() == CollapseEvent.BLOCKED && rubble() > 10)
                .waitTicks(20)
                .shot("eboulement-3-gravats")
                .act("trois coups sur les gravats", () -> hit())
                .waitTicks(6)
                .act("coup", () -> hit())
                .waitTicks(6)
                .act("coup", () -> hit())
                .waitTicks(8)
                .shot("eboulement-4-degagement")
                .act("trois derniers coups", () -> hit())
                .waitTicks(6)
                .act("coup", () -> hit())
                .waitTicks(6)
                .act("coup", () -> hit())
                .waitTicks(10)
                .shot("eboulement-5-cede")
                .until("passage libéré", 200, () -> state() == CollapseEvent.DONE)
                .waitTicks(30)
                .shot("eboulement-6-libre")
                .check("gravats retirés", () -> rubble() == 0 ? null : "gravats restés : " + rubble());
    }

    private static CollapseEvent event() {
        MarkerRuntime built = runtime;
        return built == null ? null : built.mechanism(0, "fall", CollapseEvent.class).orElse(null);
    }

    private static int state() {
        return Scenarios.server(server -> {
            CollapseEvent fall = event();
            return fall == null ? -1 : fall.state();
        });
    }

    private static int rubble() {
        return Scenarios.server(server -> {
            CollapseEvent fall = event();
            return fall == null ? 0 : fall.rubble();
        });
    }

    private static void hit() {
        Scenarios.server(server -> {
            CollapseEvent fall = event();
            ServerPlayer player = PLAYERS.isEmpty() ? null : PLAYERS.getFirst();
            if (fall != null && fall.grip() != null && player != null) {
                fall.grip().hurt(server.overworld().damageSources().playerAttack(player), 1);
            }
            return null;
        });
    }

    private static void close() {
        MarkerRuntime built = runtime;
        runtime = null;
        if (built != null) {
            Scenarios.server(server -> {
                built.close();
                return null;
            });
        }
    }

    /** Galerie de roche : sol, murs et plafond sombres, côté sud ouvert vers la caméra, lumières basses. */
    private static void stage(ServerLevel level) {
        for (int cx = (X - 2) >> 4; cx <= (X + SX + 2) >> 4; cx++) {
            for (int cz = (Z - 2) >> 4; cz <= (Z + SZ + 2) >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
        floorY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, X, Z) - 1;
        BlockState floor = Blocks.POLISHED_TUFF.defaultBlockState();
        BlockState wall = Blocks.TUFF_BRICKS.defaultBlockState();
        BlockState roof = Blocks.SMOOTH_BASALT.defaultBlockState();
        for (int x = -1; x <= SX; x++) {
            for (int z = -1; z <= SZ; z++) {
                boolean edge = x < 0 || x >= SX || z < 0;
                level.setBlock(new BlockPos(X + x, floorY, Z + z), (x + z) % 3 == 0 ? Blocks.TUFF.defaultBlockState()
                        : floor, 2);
                for (int y = 1; y <= CEILING + 1; y++) {
                    BlockState state = y == CEILING + 1 ? roof : edge ? wall : Blocks.AIR.defaultBlockState();
                    level.setBlock(new BlockPos(X + x, floorY + y, Z + z), state, 2);
                }
                if (!edge && (x == 0 || x == SX - 1) && z % 4 == 1) {
                    level.setBlock(new BlockPos(X + x, floorY + 2, Z + z),
                            Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 10), 2);
                }
            }
        }
    }

    private static void camera(ServerPlayer p, double cx, double cy, double cz, double lx, double ly, double lz) {
        double dx = lx - cx;
        double dz = lz - cz;
        double dy = ly - (cy + p.getEyeHeight());
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.teleportTo(p.server.overworld(), X + cx, floorY + 1 + cy, Z + cz, yaw, pitch);
    }

    private static void onPlayer(Consumer<ServerPlayer> action) {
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
