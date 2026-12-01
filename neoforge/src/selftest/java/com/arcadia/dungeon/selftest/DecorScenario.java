package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.decor.DecorClient;
import com.arcadia.dungeon.core.dungeon.Atmosphere;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.marker.DecorSync;
import com.arcadia.dungeon.net.DecorState;
import com.arcadia.dungeon.world.DungeonDimension;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Décors en volume et ciel des Cimes en captures, dans la dimension des donjons : une salle sombre de roche construite
 * ici (chaînes à lanterne et à crochet, deux bannières, braises, brume, filon), chaque décor de près, de loin et sous un
 * angle rasant (volume), la bannière et le filon à deux instants (elle flotte, il pulse) ; puis une plateforme à ciel
 * ouvert avec l'atmosphère des Cimes : vue vers le couchant (mer de nuages, pics), vue vers l'est (étoiles), vue en
 * altitude (brume, neige) ; enfin la sortie (rendu normal revenu). Décors envoyés par le vrai chemin serveur
 * ({@link DecorSync}). Filtre : {@code -Pselftest=decor}.
 */
final class DecorScenario {

    private static final int BX = 24000;
    private static final int BY = 100;
    private static final int BZ = 24000;
    /** Plateforme à ciel ouvert. */
    private static final int PX = BX + 90;
    private static final int PY = 150;
    private static final int PZ = BZ;
    /** Origine fictive de l'instance : l'altitude se compte depuis là. */
    private static final BlockPos ORIGIN = new BlockPos(BX, 90, BZ);
    static final Atmosphere PEAKS = new Atmosphere(Atmosphere.SKY_PEAKS, 0x8C96AA, 32, 180, 0x141B2E, 0xD08A52,
            Atmosphere.PARTICLES_SNOW, true);

    private DecorScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("decor");
        s.act("salle de roche et plateforme dans la dimension des donjons", () -> {
            Scenarios.mc().options.hideGui = true;
            Scenarios.mc().options.fov().set(60);
            dungeon(level -> {
                room(level);
                platform(level);
                return null;
            });
            player(p -> {
                p.setGameMode(GameType.SPECTATOR);
                p.teleportTo(dungeonLevel(p), BX + 10.5, BY + 2, BZ + 10.5, 0, 0);
            });
        }).until("arrivée dans la dimension des donjons", 400, () -> Scenarios.mc().level != null
                && Scenarios.mc().level.dimension() == DungeonDimension.KEY)
                .waitTicks(40)
                .act("décors de la salle envoyés", () -> send(roomMarkers(), Atmosphere.NONE))
                .waitTicks(5)
                .check("décors reçus", () -> DecorClient.count() == 7 ? null : "reçus : " + DecorClient.count());

        // chaîne à lanterne, chaîne à crochet
        view(s, "chaine-pres", 9, 7, 13.5, 6.5, 7, 10.5);
        s.check("décors dessinés", () -> DecorClient.drawnCount() > 0 ? null : "aucun décor dessiné");
        view(s, "chaine-loin", 19, 8, 19, 7.5, 7, 9);
        view(s, "chaine-rasant", 6.9, 1.8, 11.4, 6.5, 11, 10.5);
        // bannières
        view(s, "banniere-pres", 15.5, 8.5, 7.5, 15.5, 9, 1.5);
        s.waitTicks(28).shot("banniere-pres-instant2");
        view(s, "banniere-loin", 10, 7, 19, 16, 8, 3);
        view(s, "banniere-rasant", 7, 9, 2.2, 15.5, 9, 1.6);
        view(s, "banniere-cote", 16.5, 9, 18, 20.5, 9, 12.5);
        // braises
        view(s, "braises-pres", 15.5, 3.4, 19.8, 15.5, 2.6, 15.5);
        view(s, "braises-loin", 4, 7, 4, 15.5, 2, 15.5);
        view(s, "braises-rasant", 10.5, 1.3, 15.5, 15.5, 1.8, 15.5);
        // brume
        view(s, "brume-pres", 7, 2.6, 11.2, 7, 1.4, 16.5);
        view(s, "brume-loin", 18, 8, 5, 6, 1.5, 16);
        view(s, "brume-rasant", 1.8, 1.3, 12.2, 11, 1.4, 19);
        // filon
        view(s, "filon-pres", 4.6, 4.5, 6.8, 1, 4.5, 6.8);
        s.waitTicks(57).shot("filon-pres-instant2");
        view(s, "filon-loin", 14, 6, 14, 1, 4.5, 6.5);
        view(s, "filon-rasant", 1.7, 4.4, 14.5, 1.2, 4.5, 5);

        // ciel et brouillard des Cimes
        s.act("plateforme : atmosphère des Cimes", () -> send(platformMarkers(), PEAKS))
                .waitTicks(5)
                .check("atmosphère reçue", () -> DecorClient.atmosphere().equals(PEAKS) ? null
                        : "atmosphère : " + DecorClient.atmosphere());
        sky(s, "ciel-couchant", PX + 8.5, PY + 1, PZ + 12.5, -0.89, -0.06, -0.45);
        sky(s, "ciel-est", PX + 8.5, PY + 1, PZ + 8.5, 0.9, 0.18, 0.4);
        sky(s, "ciel-plateforme", PX + 8.5, PY + 4, PZ + 15.5, 0, -0.18, -1);
        sky(s, "ciel-altitude", PX + 8.5, PY + 85, PZ + 8.5, -0.85, -0.12, -0.5);
        s.waitTicks(20).shot("ciel-altitude-neige");

        // sortie : rendu normal
        s.act("sortie de l'instance", () -> player(p -> p.teleportTo(p.server.overworld(), p.getX() - BX, 120,
                        p.getZ() - BZ, p.getYRot(), 0)))
                .until("retour au monde normal", 400, () -> Scenarios.mc().level != null
                        && Scenarios.mc().level.dimension() != DungeonDimension.KEY)
                .waitTicks(30)
                .check("atmosphère et décors oubliés", () -> DecorClient.atmosphere().isNone()
                        && DecorClient.count() == 0 ? null : "restés : " + DecorClient.count())
                .shot("sortie-rendu-normal");
        s.act("retour", () -> {
            Scenarios.mc().options.hideGui = false;
            Scenarios.mc().options.fov().set(70);
            player(p -> p.setGameMode(GameType.CREATIVE));
        }).always();
        return s;
    }

    // ---------------------------------------------------------------- caméra

    /** Œil en {@code (x, y, z)} de la salle (y au-dessus du sol), regard vers la cible. */
    private static void view(Scenario s, String name, double x, double y, double z, double tx, double ty, double tz) {
        double ex = BX + x;
        double ey = BY + 1 + y;
        double ez = BZ + z;
        look(s, name, ex, ey, ez, BX + tx - ex, BY + 1 + ty - ey, BZ + tz - ez);
        s.shot(name);
    }

    private static void sky(Scenario s, String name, double x, double eye, double z, double dx, double dy, double dz) {
        look(s, name, x, eye + 1.62, z, dx, dy, dz);
        s.waitTicks(10).shot(name);
    }

    private static void look(Scenario s, String name, double ex, double ey, double ez, double dx, double dy, double dz) {
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) Math.toDegrees(-Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        s.act(name + " : caméra", () -> player(p -> p.teleportTo(dungeonLevel(p), ex, ey - 1.62, ez, yaw, pitch)))
                .until(name + " : caméra arrivée", 200, () -> Scenarios.mc().player.distanceToSqr(ex, ey - 1.62, ez) < 0.05)
                .waitTicks(8);
    }

    // ---------------------------------------------------------------- envoi

    private static void send(String json, Atmosphere atmosphere) {
        List<Marker> markers = MarkerParser.parse(JsonParser.parseString(json), "decor_selftest");
        List<InstanceMarkers.Placed> placed = new ArrayList<>();
        for (Marker m : markers) {
            placed.add(InstanceMarkers.Placed.of(0, m));
        }
        List<DecorState.Decor> decors = DecorSync.decors(placed);
        player(p -> DecorSync.send(p, ORIGIN.asLong(), atmosphere, decors));
    }

    private static String point(String id, int x, int y, int z, String facing, String params) {
        return "{ \"id\": \"" + id + "\", \"type\": \"decor\", \"pos\": [" + (BX + x) + ", " + (BY + 1 + y) + ", "
                + (BZ + z) + "]" + (facing == null ? "" : ", \"facing\": \"" + facing + "\"") + ", \"params\": { "
                + params + " } }";
    }

    private static String box(String id, int x0, int y0, int z0, int x1, int y1, int z1, String facing, String params) {
        return "{ \"id\": \"" + id + "\", \"type\": \"decor\", \"box\": { \"min\": [" + (BX + x0) + ", " + (BY + 1 + y0)
                + ", " + (BZ + z0) + "], \"max\": [" + (BX + x1) + ", " + (BY + 1 + y1) + ", " + (BZ + z1) + "] }"
                + (facing == null ? "" : ", \"facing\": \"" + facing + "\"") + ", \"params\": { " + params + " } }";
    }

    private static String roomMarkers() {
        return "[" + String.join(",",
                point("lanterne", 6, 11, 10, null, "\"kind\": \"chain\", \"length\": 7, \"variant\": 1"),
                point("crochet", 9, 11, 6, null, "\"kind\": \"chain\", \"length\": 9, \"scale\": 1.5"),
                point("banniere_nord", 15, 11, 1, "south", "\"kind\": \"banner\", \"length\": 7, \"scale\": 1.5"),
                point("banniere_est", 20, 11, 12, "west", "\"kind\": \"banner\", \"length\": 6, \"variant\": 2"),
                box("braises", 14, 0, 14, 16, 2, 16, null, "\"kind\": \"embers\""),
                box("brume", 2, 0, 13, 11, 1, 19, null, "\"kind\": \"mist\""),
                box("filon", 1, 2, 4, 1, 6, 9, "east", "\"kind\": \"vein\"")) + "]";
    }

    private static String platformMarkers() {
        int x = PX - BX;
        int z = PZ - BZ;
        return "[" + String.join(",",
                "{ \"id\": \"banniere_arche\", \"type\": \"decor\", \"pos\": [" + (PX + 8) + ", " + (PY + 7) + ", "
                        + (PZ + 3) + "], \"facing\": \"south\", \"params\": { \"kind\": \"banner\", \"length\": 5,"
                        + " \"scale\": 1.25, \"variant\": 1 } }",
                box("brume_bord", x, PY - BY, z, x + 15, PY - BY, z + 2, null, "\"kind\": \"mist\""),
                box("braises_brasero", x + 3, PY - BY, z + 12, x + 3, PY - BY + 1, z + 12, null,
                        "\"kind\": \"embers\", \"scale\": 0.75")) + "]";
    }

    // ---------------------------------------------------------------- construction

    /** Salle de 20 x 13 x 20 : sol de basalte et de tuf, murs d'ardoise et de basalte, voûte, ambre aux coins. */
    private static void room(ServerLevel level) {
        for (int x = 0; x <= 21; x++) {
            for (int z = 0; z <= 21; z++) {
                for (int y = 0; y <= 14; y++) {
                    boolean wall = x == 0 || z == 0 || x == 21 || z == 21;
                    boolean floor = y == 0;
                    boolean roof = y == 14;
                    BlockState state;
                    if (floor) {
                        state = x >= 14 && x <= 16 && z >= 14 && z <= 16 ? Blocks.MAGMA_BLOCK.defaultBlockState()
                                : (x + z) % 5 == 0 ? Blocks.TUFF_BRICKS.defaultBlockState()
                                : Blocks.POLISHED_BASALT.defaultBlockState();
                    } else if (roof) {
                        state = Blocks.DEEPSLATE_TILES.defaultBlockState();
                    } else if (wall) {
                        state = y % 4 == 0 ? Blocks.POLISHED_BASALT.defaultBlockState()
                                : (x + y + z) % 3 == 0 ? Blocks.CRACKED_DEEPSLATE_BRICKS.defaultBlockState()
                                : Blocks.DEEPSLATE_BRICKS.defaultBlockState();
                    } else {
                        state = Blocks.AIR.defaultBlockState();
                    }
                    level.setBlock(new BlockPos(BX + x, BY + y, BZ + z), state, 2);
                }
            }
        }
        for (int[] c : new int[][] {{1, 1}, {20, 1}, {1, 20}, {20, 20}}) {
            level.setBlock(new BlockPos(BX + c[0], BY + 1, BZ + c[1]), Blocks.OCHRE_FROGLIGHT.defaultBlockState(), 2);
        }
    }

    /** Plateforme de basalte de 16 x 16 à ciel ouvert, parapet bas, arche de pierre qui porte une bannière. */
    private static void platform(ServerLevel level) {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                boolean edge = x == 0 || z == 0 || x == 15 || z == 15;
                level.setBlock(new BlockPos(PX + x, PY, PZ + z), (x * 7 + z * 3) % 5 == 0
                        ? Blocks.TUFF_BRICKS.defaultBlockState() : Blocks.POLISHED_BASALT.defaultBlockState(), 2);
                for (int y = 1; y < 12; y++) {
                    level.setBlock(new BlockPos(PX + x, PY + y, PZ + z), edge && y == 1 && (x + z) % 2 == 0
                            ? Blocks.DEEPSLATE_BRICK_WALL.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        for (int y = 1; y <= 8; y++) {
            level.setBlock(new BlockPos(PX + 5, PY + y, PZ + 3), Blocks.POLISHED_BASALT.defaultBlockState(), 2);
            level.setBlock(new BlockPos(PX + 11, PY + y, PZ + 3), Blocks.POLISHED_BASALT.defaultBlockState(), 2);
        }
        for (int x = 5; x <= 11; x++) {
            level.setBlock(new BlockPos(PX + x, PY + 8, PZ + 3), Blocks.DEEPSLATE_TILES.defaultBlockState(), 2);
        }
        level.setBlock(new BlockPos(PX + 3, PY, PZ + 12), Blocks.MAGMA_BLOCK.defaultBlockState(), 2);
    }

    // ---------------------------------------------------------------- aides

    private static ServerLevel dungeonLevel(ServerPlayer p) {
        return p.server.getLevel(DungeonDimension.KEY);
    }

    private static <T> T dungeon(java.util.function.Function<ServerLevel, T> f) {
        return Scenarios.server(srv -> f.apply(srv.getLevel(DungeonDimension.KEY)));
    }

    private static void player(Consumer<ServerPlayer> action) {
        EnemyScenario.onPlayer(action);
    }
}
