package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.entity.enemy.EnemyRenderer;
import com.arcadia.dungeon.client.fx.EnemyFx;
import com.arcadia.dungeon.entity.enemy.ArcanistEntity;
import com.arcadia.dungeon.entity.enemy.ColossusEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import com.arcadia.dungeon.entity.enemy.MarksmanEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.RegentEntity;
import com.arcadia.dungeon.entity.enemy.SoldierEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Ennemis du sanctuaire et leur boss en captures, sur une scène d'encre et de cuivre posée dans le monde de départ :
 * les quatre rôles au repos, en anticipation (alertes au sol, lignes de visée), au coup, un effondrement, puis le boss
 * au repos, fracas, charge, salve, appel et phase 2 (arène embrasée). Les attaques sont lancées directement, sans cible :
 * le joueur reste spectateur. Filtre : {@code -Pselftest=enemies}.
 */
final class EnemyScenario {

    /** Scène : à l'écart du point d'apparition, au niveau du sol plat. */
    private static final int X = 64;
    private static final int Z = 64;
    private static final int SIZE = 28;

    private static final List<UUID> LINEUP = new ArrayList<>();
    private static UUID regent;
    private static int floorY;
    private static double fovBefore;

    private EnemyScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("enemies");
        s.act("difficulté normale, spectateur, interface masquée, scène posée", () -> {
                    var o = Scenarios.mc().options;
                    fovBefore = o.fov().get();
                    o.fov().set(70);
                    o.hideGui = true;
                    server(level -> {
                        level.getServer().setDifficulty(Difficulty.NORMAL, true);
                        stage(level);
                        return null;
                    });
                    onPlayer(p -> p.setGameMode(GameType.SPECTATOR));
                })
                .act("quatre ennemis alignés", () -> server(level -> {
                    LINEUP.clear();
                    LINEUP.add(spawn(level, ModEnemies.SOLDIER.get(), 7, 14).getUUID());
                    LINEUP.add(spawn(level, ModEnemies.MARKSMAN.get(), 11, 14).getUUID());
                    LINEUP.add(spawn(level, ModEnemies.ARCANIST.get(), 15, 14).getUUID());
                    LINEUP.add(spawn(level, ModEnemies.COLOSSUS.get(), 20, 14).getUUID());
                    return null;
                }))
                .then(x -> camera(x, 13.5, 1.6, 7.5, 13.5, 1.1, 14))
                .check("ennemis présents et rendus par le mod", EnemyScenario::rendered)
                .act("face à la caméra", EnemyScenario::faceCamera)
                .waitTicks(2)
                .shot("ennemis-repos")
                // Anticipation : départs décalés pour que les quatre alertes soient visibles ensemble.
                .act("arcaniste : glyphe", () -> enemy(2, e -> e.beginAt(ArcanistEntity.GLYPH, null, at(15.5), floorY + 1, z(9.5))))
                .waitTicks(4)
                .act("tireur et colosse : visée, coup au sol", () -> {
                    enemy(1, e -> e.beginAt(MarksmanEntity.SHOT, null, at(11.5), floorY + 1, z(4)));
                    enemy(3, e -> e.beginAt(ColossusEntity.STOMP, null, at(20.5), floorY + 1, z(11)));
                })
                .waitTicks(10)
                .act("soldat : estoc", () -> enemy(0, e -> e.beginAt(SoldierEntity.STRIKE, null, at(7.5), floorY + 1, z(9))))
                .waitTicks(8)
                .check("alertes au sol présentes", () -> count(HazardEntity.class) >= 4 ? null
                        : "zones : " + count(HazardEntity.class))
                .check("effets des ennemis suivis par le client", () -> EnemyFx.tracked() >= 8 ? null
                        : "suivis : " + EnemyFx.tracked())
                .shot("ennemis-anticipation")
                .waitTicks(50)
                // Coups : colosse, soldat et tireur frappent au même instant.
                .act("colosse : coup au sol", () -> enemy(3, e -> e.beginAt(ColossusEntity.STOMP, null, at(20.5), floorY + 1, z(11))))
                .waitTicks(1)
                .act("tireur : tir", () -> enemy(1, e -> e.beginAt(MarksmanEntity.SHOT, null, at(11.5), floorY + 1, z(4))))
                .waitTicks(9)
                .act("soldat : moulinet", () -> enemy(0, e -> e.beginAt(SoldierEntity.SWEEP, null, at(7.5), floorY + 1, z(9))))
                .waitTicks(14)
                .shot("ennemis-coup")
                .waitTicks(40)
                .act("face à la caméra", EnemyScenario::faceCamera)
                .act("le soldat s'effondre", () -> enemy(0, Entity::kill))
                .waitTicks(9)
                .shot("ennemis-mort")
                .act("ennemis retirés, boss posé", () -> server(level -> {
                    clear(level);
                    regent = spawn(level, ModEnemies.REGENT.get(), 14, 16).getUUID();
                    return null;
                }))
                .then(x -> camera(x, 14.5, 2.2, 9.0, 14.5, 1.9, 16))
                .shot("boss-repos")
                .act("fracas", () -> boss(r -> r.beginAt(RegentEntity.SLAM, null, at(14.5), floorY + 1, z(13))))
                .waitTicks(20)
                .shot("boss-fracas")
                .waitTicks(40)
                .act("charge", () -> boss(r -> r.beginAt(RegentEntity.CHARGE, null, at(4), floorY + 1, z(12))))
                .waitTicks(22)
                .shot("boss-charge")
                .waitTicks(70)
                .act("retour au centre", () -> boss(r -> r.moveTo(at(14.5), floorY + 1, z(16.5), 180, 0)))
                .waitTicks(4)
                .act("salve", () -> boss(r -> r.beginAt(RegentEntity.VOLLEY, null, at(14.5), floorY + 1, z(4))))
                .waitTicks(27)
                .shot("boss-salve")
                .waitTicks(30)
                .act("appel", () -> boss(r -> r.beginAt(RegentEntity.SUMMON, null, at(14.5), floorY + 1, z(10))))
                .waitTicks(30)
                .shot("boss-appel")
                .waitTicks(30)
                .act("phase 2 : renforts retirés, arène embrasée", () -> {
                    server(level -> {
                        for (EnemyEntity e : level.getEntitiesOfClass(EnemyEntity.class, area())) {
                            if (!(e instanceof RegentEntity)) {
                                e.discard();
                            }
                        }
                        return null;
                    });
                    boss(r -> {
                        r.enterPhaseTwo();
                        r.eruptNow();
                    });
                })
                .act("nuit tombée sur l'arène", () -> Scenarios.cmd("time set 18000"))
                .waitTicks(45)
                .check("phase 2 vue par le client", () -> {
                    for (Entity e : Scenarios.mc().level.entitiesForRendering()) {
                        if (e.getUUID().equals(regent)) {
                            return e instanceof RegentEntity r && r.inPhaseTwo() ? null : "régent client sans phase 2";
                        }
                    }
                    return "régent absent du client";
                })
                .shot("boss-phase2")
                .act("retour : scène vidée, paisible, créatif, interface", () -> {
                    var o = Scenarios.mc().options;
                    o.hideGui = false;
                    o.fov().set((int) Math.round(fovBefore));
                    Scenarios.cmd("time set 6000");
                    server(level -> {
                        clear(level);
                        level.getServer().setDifficulty(Difficulty.PEACEFUL, true);
                        return null;
                    });
                    onPlayer(p -> {
                        p.setGameMode(GameType.CREATIVE);
                        BlockPos spawn = p.serverLevel().getSharedSpawnPos();
                        p.teleportTo(p.serverLevel(), spawn.getX() + 0.5, spawn.getY() + 1, spawn.getZ() + 0.5, 0, 0);
                    });
                }).always();
        return s;
    }

    // ---------------------------------------------------------------- scène

    private static double at(double x) {
        return X + x;
    }

    private static double z(double z) {
        return Z + z;
    }

    private static AABB area() {
        return new AABB(X - 8, floorY - 4, Z - 8, X + SIZE + 8, floorY + 16, Z + SIZE + 8);
    }

    /** Dalle d'encre (ardoise des abîmes) à filets de cuivre, lanternes aux coins. */
    private static void stage(ServerLevel level) {
        floorY = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, X, Z) - 1;
        for (int x = -2; x < SIZE + 2; x++) {
            for (int z = -2; z < SIZE + 2; z++) {
                boolean edge = x < 0 || z < 0 || x >= SIZE || z >= SIZE;
                boolean line = x % 7 == 0 || z % 7 == 0;
                var block = edge ? Blocks.OXIDIZED_CUT_COPPER : line ? Blocks.WAXED_CUT_COPPER
                        : (x + z) % 2 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.DEEPSLATE_TILES;
                level.setBlock(new BlockPos(X + x, floorY, Z + z), block.defaultBlockState(), 2);
                for (int y = 1; y < 8; y++) {
                    level.setBlock(new BlockPos(X + x, floorY + y, Z + z), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        int h = SIZE / 2;
        int[][] corners = {{-2, -2}, {SIZE + 1, -2}, {-2, SIZE + 1}, {SIZE + 1, SIZE + 1}, {-2, h}, {SIZE + 1, h},
                {h, SIZE + 1}, {h - 6, SIZE + 1}, {h + 6, SIZE + 1}};
        for (int[] c : corners) {
            level.setBlock(new BlockPos(X + c[0], floorY + 1, Z + c[1]), Blocks.COPPER_BULB.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.CopperBulbBlock.LIT, true), 2);
        }
    }

    private static <T extends EnemyEntity> T spawn(ServerLevel level, EntityType<T> type, double x, double z) {
        T enemy = type.create(level);
        if (enemy == null) {
            throw new IllegalStateException("ennemi non créé : " + type);
        }
        BlockPos at = BlockPos.containing(at(x), floorY + 1, z(z));
        enemy.moveTo(at(x) + 0.5, floorY + 1, z(z) + 0.5, 180, 0);
        enemy.setYHeadRot(180);
        enemy.yBodyRot = 180;
        enemy.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.COMMAND, null);
        enemy.setPersistenceRequired();
        if (!level.addFreshEntity(enemy)) {
            throw new IllegalStateException("apparition refusée : " + type);
        }
        return enemy;
    }

    private static void clear(ServerLevel level) {
        for (Entity e : level.getEntitiesOfClass(Entity.class, area())) {
            if (e instanceof EnemyEntity || e instanceof HazardEntity
                    || e instanceof com.arcadia.dungeon.entity.enemy.BoltEntity) {
                e.discard();
            }
        }
    }

    private static void camera(Scenario s, double x, double y, double z, double tx, double ty, double tz) {
        s.act("caméra placée", () -> onPlayer(p -> {
                    double dx = at(tx) - at(x);
                    double dz = z(tz) - z(z);
                    double eye = floorY + 1 + y + 1.62;
                    float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
                    float pitch = (float) Math.toDegrees(-Math.atan2(floorY + 1 + ty - eye, Math.sqrt(dx * dx + dz * dz)));
                    p.teleportTo(p.serverLevel(), at(x), floorY + 1 + y, z(z), yaw, pitch);
                }))
                .until("caméra arrivée", 200, () -> Scenarios.mc().player.distanceToSqr(at(x), floorY + 1 + y, z(z)) < 0.25)
                .act("aucun écran ouvert", () -> Scenarios.mc().setScreen(null))
                .waitTicks(30);
    }

    private static void faceCamera() {
        for (int i = 0; i < LINEUP.size(); i++) {
            enemy(i, e -> {
                e.setYRot(180);
                e.setYHeadRot(180);
                e.yBodyRot = 180;
            });
        }
    }

    private static String rendered() {
        var level = Scenarios.mc().level;
        int seen = 0;
        for (Entity e : level.entitiesForRendering()) {
            if (e instanceof EnemyEntity) {
                if (!(Scenarios.mc().getEntityRenderDispatcher().getRenderer(e) instanceof EnemyRenderer<?>)) {
                    return "rendu vanilla pour " + e.getType();
                }
                seen++;
            }
        }
        return seen >= 4 ? null : "ennemis vus par le client : " + seen;
    }

    private static int count(Class<? extends Entity> type) {
        return server(level -> level.getEntitiesOfClass(type, area()).size());
    }

    private static void enemy(int index, Consumer<EnemyEntity> action) {
        UUID id = LINEUP.get(index);
        server(level -> {
            if (level.getEntity(id) instanceof EnemyEntity e && e.isAlive()) {
                action.accept(e);
            }
            return null;
        });
    }

    private static void boss(Consumer<RegentEntity> action) {
        server(level -> {
            if (level.getEntity(regent) instanceof RegentEntity r && r.isAlive()) {
                action.accept(r);
            }
            return null;
        });
    }

    private static <T> T server(java.util.function.Function<ServerLevel, T> f) {
        return Scenarios.server(srv -> f.apply(srv.overworld()));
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
