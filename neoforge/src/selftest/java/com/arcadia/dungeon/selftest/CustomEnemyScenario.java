package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.client.entity.enemy.CustomEnemyRenderer;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyParser;
import com.arcadia.dungeon.core.model.BodyShape;
import com.arcadia.dungeon.entity.enemy.CustomEnemyEntity;
import com.arcadia.dungeon.entity.enemy.EnemyKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Rendu de l'ennemi générique en données ({@code CustomEnemyRenderer}) : repos, marche, attaque (clip synchronisé
 * {@code attack_slam}), passage de phase avec {@code roar}, mort, puis un géant d'échelle 3 vu de loin. Les clips sont
 * des brouillons locaux vides : seul le choix de l'état est vérifié. Filtre : {@code -Pselftest=customenemy}.
 */
final class CustomEnemyScenario {

    private static final String ID = "arcadia_dungeon:st_colossus";
    private static final String MODEL = "sanctum_regent";
    private static final String JSON = """
            { "schema_version": 1, "name": "Colosse d'essai", "model": "sanctum_regent",
              "health": 300, "damage": 4, "armor": 2, "speed": 0.25, "knockback_resistance": 1, "follow_range": 32,
              "attacks": [ { "id": "slam", "windup_ticks": 20, "recover_ticks": 20, "cooldown_ticks": 60, "range": [0, 6] } ],
              "boss": { "bar": "purple",
                "phases": [ { "at": 0.5, "clip": "roar", "clip_ticks": 40, "invulnerable_ticks": 10 } ] } }
            """;
    private static final String[] STATES = {"idle", "walk", "death", "attack_slam", "roar"};

    private static final AtomicBoolean LAYER = new AtomicBoolean();
    private static final AtomicBoolean ACTIVE = new AtomicBoolean();
    private static int enemyId = -1;
    private static int giantId = -1;

    private CustomEnemyScenario() {}

    static Scenario build() {
        Scenario s = new Scenario("customenemy");
        s.act("définition d'essai et clips en brouillon", () -> {
                    Scenarios.server(server -> {
                        if (LAYER.compareAndSet(false, true)) {
                            ArcadiaDungeon.customEnemies().addLayer(map -> {
                                if (ACTIVE.get()) {
                                    map.put(ResourceLocation.parse(ID), CustomEnemyParser.parse(ID, JSON));
                                }
                                return map;
                            });
                        }
                        ACTIVE.set(true);
                        ArcadiaDungeon.customEnemies().merge();
                        return null;
                    });
                    for (String state : STATES) {
                        String end = state.equals("idle") || state.equals("walk") ? "loop" : "hold";
                        String clip = "{ \"schema_version\": 1, \"length\": 40, \"end\": \"" + end + "\", \"layers\": [] }";
                        try {
                            ClipLibrary.draft(MODEL, state, AnimJson.parse(clip.getBytes(StandardCharsets.UTF_8)));
                        } catch (Exception e) {
                            throw new IllegalStateException("clip " + state + " refusé : " + e.getMessage());
                        }
                    }
                })
                .act("colosse posé devant le joueur, immobile", () -> enemyId = spawn(6, 1, true))
                .until("repos : idle", 100, () -> "idle".equals(state(enemyId)))
                .shot("generique-repos")
                .act("marche vers un point", () -> onEnemy(enemyId, e -> {
                    e.setNoAi(false);
                    Vec3 to = e.position().add(6, 0, 0);
                    e.getNavigation().moveTo(to.x, to.y, to.z, 1.0);
                }))
                .until("marche : walk", 100, () -> "walk".equals(state(enemyId)))
                .act("attaque slam", () -> onEnemy(enemyId, e -> {
                    e.setNoAi(true);
                    e.previewMove(1);
                }))
                .until("attaque : attack_slam (MOVE_CLIP)", 60, () -> "attack_slam".equals(state(enemyId)))
                .shot("generique-attaque")
                .waitTicks(50)
                .act("phase 2", () -> onEnemy(enemyId, e -> e.enterPhase(2)))
                .until("phase : roar", 60, () -> "roar".equals(state(enemyId)))
                .shot("generique-roar")
                .waitTicks(45)
                .act("mort", () -> onEnemy(enemyId, Entity::kill))
                .until("mort : death", 40, () -> "death".equals(state(enemyId)))
                .act("géant d'échelle 3 posé à 80 blocs", () -> giantId = spawn(80, 3, true))
                .until("géant reçu par le client, échelle 3", 200, () -> {
                    Entity e = Scenarios.mc().level.getEntity(giantId);
                    return e instanceof CustomEnemyEntity c && Math.abs(c.getScale() - 3F) < 0.01F;
                })
                .check("géant dessiné de loin (distance de rendu >= 128)", () -> {
                    Entity e = Scenarios.mc().level.getEntity(giantId);
                    double d = e.distanceToSqr(Scenarios.mc().player);
                    return e.shouldRenderAtSqrDistance(d) && e.shouldRenderAtSqrDistance(120 * 120)
                            ? null : "distance " + Math.sqrt(d) + " refusée";
                })
                .waitTicks(20)
                .shot("generique-geant-loin")
                .act("nettoyage", () -> {
                    for (String state : STATES) {
                        ClipLibrary.draft(MODEL, state, null);
                    }
                    Scenarios.server(server -> {
                        for (int id : new int[] {enemyId, giantId}) {
                            Entity e = server.overworld().getEntity(id);
                            if (e != null) {
                                e.discard();
                            }
                        }
                        ACTIVE.set(false);
                        ArcadiaDungeon.customEnemies().merge();
                        return null;
                    });
                }).always();
        return s;
    }

    /** Pose un colosse à {@code ahead} blocs devant le joueur ; renvoie son identifiant réseau. */
    private static int spawn(double ahead, double scale, boolean still) {
        Vec3 look = Scenarios.mc().player.getLookAngle().multiply(1, 0, 1).normalize();
        Vec3 at = Scenarios.mc().player.position().add(look.scale(ahead));
        return Scenarios.server(server -> {
            ServerLevel level = server.overworld();
            Entity entity = EnemyKey.create(level, EnemyKey.PREFIX + ID);
            if (!(entity instanceof CustomEnemyEntity enemy)) {
                throw new IllegalStateException("custom:" + ID + " ne crée pas d'ennemi générique");
            }
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                    (int) Math.floor(at.x), (int) Math.floor(at.z));
            enemy.moveTo(at.x, y, at.z, 180, 0);
            enemy.finalizeSpawn(level, level.getCurrentDifficultyAt(enemy.blockPosition()), MobSpawnType.EVENT, null);
            enemy.setPersistenceRequired();
            enemy.setNoAi(still);
            if (scale != 1) {
                enemy.shape(new BodyShape(scale, 0, 0));
            }
            level.addFreshEntity(enemy);
            return enemy.getId();
        });
    }

    private static void onEnemy(int id, java.util.function.Consumer<CustomEnemyEntity> action) {
        Scenarios.server(server -> {
            if (server.overworld().getEntity(id) instanceof CustomEnemyEntity e) {
                action.accept(e);
            }
            return null;
        });
    }

    /** État joué à la dernière image par le rendu générique (vide : repos balancé ou rien de dessiné). */
    private static String state(int id) {
        Entity e = Scenarios.mc().level.getEntity(id);
        if (!(e instanceof CustomEnemyEntity c)
                || !(Scenarios.mc().getEntityRenderDispatcher().getRenderer(c) instanceof CustomEnemyRenderer r)) {
            return "";
        }
        return r.getModel().lastState;
    }
}
