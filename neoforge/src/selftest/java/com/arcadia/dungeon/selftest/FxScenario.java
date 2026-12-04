package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.client.fx.FxPublish;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.levelgen.Heightmap;

import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * Effets en données en captures : dalle de nuit, chaque effet livré joué par la vraie commande
 * {@code /arcadia_dungeon fx play <id>} depuis le centre de la dalle, puis le joueur s'envole vers un point de vue en
 * biais (l'effet reste où il a été lancé) ; deux captures par effet. Puis un effet publié depuis ce client
 * ({@link FxPublish}, mêmes paquets que l'écran et le MCP) revient du serveur, est joué et capturé, puis retiré.
 * Filtre : {@code -Pselftest=fx}. Les captures choisies vont dans {@code docs/images/fx}.
 */
final class FxScenario {

    private static final int X = 320;
    private static final int Z = 64;
    private static final int SIZE = 16;
    private static final double CX = X + SIZE / 2.0 + 0.5;
    private static final double CZ = Z + SIZE / 2.0 + 0.5;
    private static final String PUBLISHED = "selftest_star";

    private static int floorY;

    private FxScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("fx");
        s.act("dalle de nuit, créatif", () -> {
                    Scenarios.mc().setScreen(null);
                    Scenarios.cmd("time set 18000");
                    Scenarios.server(server -> {
                        stage(server.overworld());
                        return null;
                    });
                    onPlayer(p -> p.setGameMode(GameType.CREATIVE));
                    Scenarios.mc().options.setCameraType(CameraType.FIRST_PERSON);
                    Scenarios.mc().options.hideGui = true;
                })
                .waitTicks(20);
        play(s, "magic_circle", "cercle", 28, 56);
        play(s, "rune_burst", "explosion", 13, 20);
        play(s, "storm_pillar", "orage", 18, 34);
        play(s, "class_aura", "aura", 20, 60);
        s.act("publication d'un effet depuis ce client", () -> {
                    FxLibrary.applyPublished(PUBLISHED, null);
                    FxPublish.publish(PUBLISHED, STAR.getBytes(StandardCharsets.UTF_8));
                })
                .until("effet publié revenu du serveur", 200, () -> FxLibrary.published(PUBLISHED))
                .check("réponse acceptée", () -> FxPublish.lastResult() != null && FxPublish.lastResult().ok() ? null
                        : "réponse : " + FxPublish.lastResult());
        play(s, PUBLISHED, "publie", 16, 40);
        FxFreeScenario.world(s);
        FxTrailScenario.world(s);
        FxShapeScenario.world(s);
        FxComposeScenario.world(s);
        FxDistortScenario.world(s);
        s.act("retour : effet publié retiré, jour, interface", () -> {
            FxPublish.reset(PUBLISHED);
            Scenarios.mc().options.hideGui = false;
            Scenarios.cmd("time set 6000");
            onPlayer(p -> {
                p.getAbilities().flying = false;
                p.onUpdateAbilities();
            });
        }).always();
        s.until("effet publié retiré", 200, () -> !FxLibrary.published(PUBLISHED));
        FxBindScenario.add(s);
        FxAtelierScenario.add(s);
        return s;
    }

    /** Joueur au centre, commande, envol vers le point de vue ; captures à {@code first} et {@code second} ticks. */
    static void play(Scenario s, String id, String shot, int first, int second) {
        play(s, id, shot, first, second, "");
    }

    /** Comme {@link #play}, avec les arguments de contexte de la commande (rayon, portée, durée). */
    static void play(Scenario s, String id, String shot, int first, int second, String context) {
        play(s, id, shot, first, second, context, null);
    }

    /** Comme {@link #play}, avec une vérification juste après la première capture ({@code null} : aucune). */
    static void play(Scenario s, String id, String shot, int first, int second, String context,
                     java.util.function.Supplier<String> during) {
        s.act("au centre pour " + id, () -> onPlayer(p -> {
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                    p.teleportTo(p.serverLevel(), CX, floorY + 1, CZ, 200, 0);
                }))
                .until("joueur au centre", 100, () -> Scenarios.mc().player.distanceToSqr(CX, floorY + 1, CZ) < 0.2)
                .act("commande fx play " + id, () -> Scenarios.cmd("arcadia_dungeon fx play " + id
                        + (context.isEmpty() ? "" : " " + context)))
                .until("effet reçu " + id, 60, () -> FxEngine.activeCount() > 0)
                .act("point de vue", () -> onPlayer(FxScenario::view))
                .waitTicks(Math.max(1, first - 2))
                .check("effet actif " + id, () -> FxEngine.activeCount() > 0 ? null : "aucun effet actif")
                .shot("fx-" + shot + "-1");
        if (during != null) {
            s.check("pendant l'effet " + id, during);
        }
        s.waitTicks(Math.max(1, second - first))
                .shot("fx-" + shot + "-2")
                .until("effet fini " + id, 700, () -> FxEngine.activeCount() == 0)
                .waitTicks(10);
    }

    /** Point de vue en biais et en hauteur, regard sur le centre de la dalle. */
    private static void view(ServerPlayer p) {
        double x = CX - 5.5;
        double y = floorY + 1 + 4.2;
        double z = CZ - 6.5;
        double dx = CX - x;
        double dz = CZ - z;
        double dy = (floorY + 1.6) - (y + p.getEyeHeight());
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        p.teleportTo(p.serverLevel(), x, y, z, yaw, pitch);
    }

    private static void stage(ServerLevel level) {
        for (int cx = (X - 1) >> 4; cx <= (X + SIZE) >> 4; cx++) {
            for (int cz = (Z - 1) >> 4; cz <= (Z + SIZE) >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
        floorY = level.getHeight(Heightmap.Types.MOTION_BLOCKING, X, Z) - 1;
        for (int x = -1; x <= SIZE; x++) {
            for (int z = -1; z <= SIZE; z++) {
                boolean edge = x < 0 || z < 0 || x >= SIZE || z >= SIZE;
                var block = edge ? Blocks.OXIDIZED_CUT_COPPER : (x + z) % 2 == 0 ? Blocks.POLISHED_DEEPSLATE
                        : Blocks.DEEPSLATE_TILES;
                level.setBlock(new BlockPos(X + x, floorY, Z + z), block.defaultBlockState(), 2);
                for (int y = 1; y < 14; y++) {
                    level.setBlock(new BlockPos(X + x, floorY + y, Z + z), Blocks.AIR.defaultBlockState(), 2);
                }
                if (!edge && x % 6 == 1 && z % 6 == 1) {
                    level.setBlock(new BlockPos(X + x, floorY + 4, Z + z),
                            Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, 9), 2);
                }
            }
        }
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

    /** Effet publié par le client : une étoile à cinq branches et deux anneaux, couleur fixe ambre. */
    private static final String STAR = """
            {"schema_version": 1, "label": "Étoile d'essai", "length": 60, "layers": [
              {"type": "ring", "segments": 64, "keys": {"size": [{"t": 0, "v": 0.5}, {"t": 12, "v": 2.6, "e": "out"}],
                "width": [{"t": 0, "v": 0.14}], "color": [{"t": 0, "v": "#ffffb347"}],
                "opacity": [{"t": 0, "v": 1}, {"t": 48, "v": 1}, {"t": 60, "v": 0}]}},
              {"type": "polygon", "sides": 5, "step": 2, "keys": {"size": [{"t": 0, "v": 2.3}],
                "width": [{"t": 0, "v": 0.1}], "progress": [{"t": 4, "v": 0}, {"t": 20, "v": 1, "e": "smooth"}],
                "rotation": [{"t": 0, "v": 0}, {"t": 60, "v": 72}], "color": [{"t": 0, "v": "#ffffd27a"}],
                "opacity": [{"t": 0, "v": 1}, {"t": 48, "v": 1}, {"t": 60, "v": 0}]}},
              {"type": "ring", "dash": 0.5, "segments": 40, "keys": {"size": [{"t": 0, "v": 1.2}],
                "width": [{"t": 0, "v": 0.08}], "rotation": [{"t": 0, "v": 0}, {"t": 60, "v": -120}],
                "color": [{"t": 0, "v": "#ffffe0a0"}], "opacity": [{"t": 0, "v": 0}, {"t": 10, "v": 1}, {"t": 60, "v": 0}]}},
              {"type": "light", "keys": {"size": [{"t": 0, "v": 2.4}], "y": [{"t": 0, "v": 0.3}],
                "color": [{"t": 0, "v": "#ffffb347"}], "opacity": [{"t": 0, "v": 0.5}, {"t": 60, "v": 0}]}}
            ]}
            """;
}
