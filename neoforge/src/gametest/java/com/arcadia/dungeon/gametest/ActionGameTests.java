package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.SoldierEntity;
import com.arcadia.dungeon.model.FxService;
import com.arcadia.dungeon.model.FxStore;
import com.arcadia.dungeon.model.ModelSetup;
import com.arcadia.dungeon.net.FxResult;
import com.arcadia.dungeon.net.FxUpload;
import com.arcadia.dungeon.skill.ActionRunner;
import com.arcadia.dungeon.skill.Actions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static com.arcadia.dungeon.gametest.AnimTestKit.bytes;
import static com.arcadia.dungeon.gametest.AnimTestKit.count;
import static com.arcadia.dungeon.gametest.AnimTestKit.last;
import static com.arcadia.dungeon.gametest.AnimTestKit.player;

/**
 * Actions composées côté serveur (lot FX3) : publication comme un effet (permission, bornes, effets connus, crochet
 * libre, historique), exécution autoritaire (cibles hostiles seulement, aucun allié, aucun bloc), projectile arrêté
 * par la première cible et par les murs, liaison à une attaque d'ennemi avec retour au coup codé, coût borné par tick.
 * Espace {@code -Pgametests=actions}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_actions")
@PrefixGameTestTemplate(false)
public final class ActionGameTests {

    private ActionGameTests() {}

    private static FxService service() {
        AnimTestKit.service();
        return ModelSetup.service().fx();
    }

    private static byte[] action(String hits, String binds) {
        return bytes("{\"schema_version\": 1, \"length\": 10, \"effects\": [{\"t\": 0, \"fx\": \"rune_burst\"}],"
                + " \"hits\": [" + hits + "]" + (binds.isEmpty() ? "" : ", \"binds\": [" + binds + "]") + "}");
    }

    /** Publiée par les paquets d'effet, refusée hors bornes, avec un effet inconnu, un crochet pris ou sans droit. */
    @GameTest(template = "empty", batch = "actions_publish", timeoutTicks = 200)
    public static void actionsPublishLikeEffects(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String a = FxEffectLimits.action("t4_one");
        String b = FxEffectLimits.action("t4_two");
        fx.reset(server, "test", a);
        fx.reset(server, "test", b);
        ServerPlayer editor = player(helper, true);
        ServerPlayer stranger = player(helper, false);
        String hit = "{\"t\": 2, \"form\": \"cone\", \"range\": 5, \"angle\": 90, \"amount\": 4}";
        String bind = "{\"hook\": \"enemy:arcadia_dungeon:soldier@sweep\", \"mode\": \"add\"}";
        for (FxUpload chunk : FxUpload.split(b, action(hit, ""))) {
            fx.onUpload(stranger, chunk);
        }
        for (FxUpload chunk : FxUpload.split(a, action(hit, bind))) {
            fx.onUpload(editor, chunk);
        }
        helper.succeedWhen(() -> {
            FxResult result = last(editor, FxResult.class);
            helper.assertTrue(result != null && result.ok() && result.id().equals(a), "réponse : " + result);
            helper.assertTrue(FxStore.get(b) == null, "publiée sans permission");
            helper.assertTrue(!FxStore.known(a), "une action passe pour un effet jouable");
            helper.assertTrue(Actions.get("t4_one") != null, "action non indexée");
            String[] refused = {
                fx.publish(server, "test", b, action(hit.replace("\"range\": 5", "\"range\": 99"), "")),
                fx.publish(server, "test", b, action(hit.replace("\"amount\": 4", "\"amount\": 1e400"), "")),
                fx.publish(server, "test", b, bytes("{\"schema_version\": 1, \"length\": 5, \"effects\":"
                        + " [{\"t\": 0, \"fx\": \"no_such_effect\"}]}")),
                fx.publish(server, "test", b, action(hit, bind)),
                fx.publish(server, "test", "action.../evil", action(hit, "")),
            };
            for (String problem : refused) {
                helper.assertTrue(!problem.isEmpty(), "refus attendu");
            }
            helper.assertTrue(refused[3].contains("fx_action_hook_taken"), "crochet pris : " + refused[3]);
            helper.assertTrue(fx.publish(server, "test", a, action(hit, "")).isEmpty(), "republication refusée");
            DeferredFiles.flush();
            try {
                helper.assertTrue(count(FxStore.dir(server).resolve("history").resolve(a)) >= 1, "pas d'historique");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            helper.assertTrue(fx.reset(server, "test", a), "retrait refusé");
            helper.assertTrue(Actions.get("t4_one") == null, "action restée après retrait");
            DeferredFiles.flush();
        });
    }

    private static Zombie zombie(EnemyGameTests.Bench bench, double x, double z) {
        Zombie zombie = EntityType.ZOMBIE.create(bench.level);
        BlockPos at = bench.at(0, 1, 0);
        zombie.moveTo(at.getX() + x, at.getY(), at.getZ() + z, 0, 0);
        zombie.setNoAi(true);
        zombie.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.FIRE_RESISTANCE, 20 * 600));
        bench.level.addFreshEntity(zombie);
        bench.spawned.add(zombie);
        return zombie;
    }

    private static MarkerGameTests.Victim caster(EnemyGameTests.Bench bench, double x, double z) {
        MarkerGameTests.Victim player = bench.victim(0, 0);
        BlockPos at = bench.at(0, 1, 0);
        player.moveTo(at.getX() + x, at.getY(), at.getZ() + z, 0, 0);
        player.setYRot(0);
        player.setXRot(0);
        player.setYHeadRot(0);
        return player;
    }

    private static boolean hurt(Mob mob) {
        return mob.getHealth() < mob.getMaxHealth();
    }

    /** Cône devant le joueur : le monstre devant est frappé ; derrière, le villageois et l'autre joueur, jamais. */
    @GameTest(template = "empty", batch = "actions_run", timeoutTicks = 400)
    public static void actionHitsOnlyHostiles(GameTestHelper helper) {
        EnemyGameTests.Bench bench = new EnemyGameTests.Bench(helper);
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String id = FxEffectLimits.action("t4_cone");
        EnemyGameTests.Ref<Zombie> front = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<Zombie> back = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<Villager> villager = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<MarkerGameTests.Victim> ally = new EnemyGameTests.Ref<>();
        bench.ready().thenExecute(() -> {
            helper.assertTrue(fx.publish(server, "test", id, action("{\"t\": 2, \"form\": \"cone\", \"range\": 5,"
                    + " \"angle\": 90, \"amount\": 5, \"knock\": 0.5}", "")).isEmpty(), "action refusée");
            MarkerGameTests.Victim caster = caster(bench, 12.5, 6.5);
            front.set(zombie(bench, 12.5, 10.5));
            back.set(zombie(bench, 12.5, 3.5));
            Villager v = EntityType.VILLAGER.create(bench.level);
            BlockPos at = bench.at(11, 1, 9);
            v.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            v.setNoAi(true);
            bench.level.addFreshEntity(v);
            bench.spawned.add(v);
            villager.set(v);
            MarkerGameTests.Victim other = bench.victim(13, 9);
            ally.set(other);
            helper.assertTrue(Actions.play(caster, null, "t4_cone").isEmpty(), "lancement refusé");
            helper.assertTrue(!Actions.play(caster, null, "t4_cone").isEmpty(), "deux actions sur un lanceur");
        }).thenIdle(6).thenExecute(() -> {
            helper.assertTrue(hurt(front.get()), "le monstre devant n'est pas frappé");
            helper.assertTrue(!hurt(back.get()), "le monstre derrière est frappé");
            helper.assertTrue(!hurt(villager.get()), "le villageois est frappé");
            helper.assertTrue(ally.get().taken == 0, "l'autre joueur est frappé");
            for (int x = 0; x < 24; x++) {
                for (int z = 0; z < 24; z++) {
                    helper.assertTrue(bench.level.getBlockState(bench.at(x, 0, z)).is(Blocks.STONE), "bloc touché");
                }
            }
            fx.reset(server, "test", id);
        }).thenExecute(bench::close).thenSucceed();
    }

    /** Projectile : seule la première cible est frappée ; un mur l'arrête. */
    @GameTest(template = "empty", batch = "actions_run", timeoutTicks = 400)
    public static void projectileStopsAtFirstTargetAndWalls(GameTestHelper helper) {
        EnemyGameTests.Bench bench = new EnemyGameTests.Bench(helper);
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String id = FxEffectLimits.action("t4_shot");
        EnemyGameTests.Ref<Zombie> first = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<Zombie> second = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<Zombie> walled = new EnemyGameTests.Ref<>();
        bench.ready().thenExecute(() -> {
            helper.assertTrue(fx.publish(server, "test", id, action("{\"t\": 0, \"form\": \"projectile\", \"range\": 12,"
                    + " \"width\": 0.5, \"speed\": 1.5, \"amount\": 5}", "")).isEmpty(), "action refusée");
            MarkerGameTests.Victim shooter = caster(bench, 6.5, 2.5);
            first.set(zombie(bench, 6.5, 6.5));
            second.set(zombie(bench, 6.5, 9.5));
            MarkerGameTests.Victim blocked = caster(bench, 16.5, 2.5);
            for (int y = 1; y <= 3; y++) {
                for (int x = 15; x <= 17; x++) {
                    bench.level.setBlock(bench.at(x, y, 5), Blocks.STONE.defaultBlockState(), 2);
                }
            }
            walled.set(zombie(bench, 16.5, 8.5));
            helper.assertTrue(Actions.play(shooter, null, "t4_shot").isEmpty(), "tir refusé");
            helper.assertTrue(Actions.play(blocked, null, "t4_shot").isEmpty(), "tir refusé");
        }).thenIdle(14).thenExecute(() -> {
            helper.assertTrue(hurt(first.get()), "la première cible n'est pas frappée");
            helper.assertTrue(!hurt(second.get()), "le projectile traverse");
            helper.assertTrue(!hurt(walled.get()), "le projectile traverse le mur");
            helper.assertTrue(bench.level.getBlockState(bench.at(16, 2, 5)).is(Blocks.STONE), "mur abîmé");
            fx.reset(server, "test", id);
        }).thenExecute(bench::close).thenSucceed();
    }

    /**
     * Liée à l'estoc du soldat en remplacement : seul le coup de l'action (1,5) touche ; retirée, le coup codé
     * revient.
     */
    @GameTest(template = "empty", batch = "actions_enemy", timeoutTicks = 600)
    public static void enemyBindingReplacesThenFallsBack(GameTestHelper helper) {
        EnemyGameTests.Bench bench = new EnemyGameTests.Bench(helper);
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String id = FxEffectLimits.action("t4_strike");
        String hook = "enemy:" + BuiltInRegistries.ENTITY_TYPE.getKey(ModEnemies.SOLDIER.get()) + "@strike";
        int windup = SoldierEntity.DEFAULTS.attack("strike").orElseThrow().windupTicks();
        EnemyGameTests.Ref<SoldierEntity> soldier = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<MarkerGameTests.Victim> victim = new EnemyGameTests.Ref<>();
        List<Float> taken = new ArrayList<>();
        bench.ready().thenExecute(() -> {
            helper.assertTrue(fx.publish(server, "test", id, action("{\"t\": 1, \"form\": \"circle\", \"range\": 4,"
                    + " \"amount\": 1.5}", "{\"hook\": \"" + hook + "\", \"mode\": \"replace\"}")).isEmpty(),
                    "action refusée");
            soldier.set(bench.spawn(ModEnemies.SOLDIER.get(), 8, 8));
            victim.set(bench.victim(8, 10));
            soldier.get().begin(SoldierEntity.STRIKE, victim.get());
        }).thenIdle(windup + 6).thenExecute(() -> {
            taken.add(victim.get().taken);
            helper.assertTrue(Math.abs(victim.get().taken - 1.5f) < 0.01, "coup remplacé : " + victim.get().taken);
            helper.assertTrue(fx.reset(server, "test", id), "retrait refusé");
        }).thenWaitUntil(() -> helper.assertTrue(!soldier.get().busy(), "attaque sans fin"))
                .thenIdle(2)
                .thenExecute(() -> soldier.get().begin(SoldierEntity.STRIKE, victim.get()))
                .thenIdle(windup + 4)
                .thenExecute(() -> {
                    float coded = victim.get().taken - taken.get(0);
                    helper.assertTrue(coded > 0 && Math.abs(coded - 1.5f) > 0.01, "coup codé absent : " + coded);
                })
                .thenExecute(bench::close).thenSucceed();
    }

    /** Coût borné : 40 actions de deux coups chacune ne font jamais plus de recherches par tick que permis. */
    @GameTest(template = "empty", batch = "actions_budget", timeoutTicks = 400)
    public static void costIsBoundedPerTick(GameTestHelper helper) {
        EnemyGameTests.Bench bench = new EnemyGameTests.Bench(helper);
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String id = FxEffectLimits.action("t4_budget");
        int[] peak = {0};
        bench.ready().thenExecute(() -> {
            helper.assertTrue(fx.publish(server, "test", id, action("{\"t\": 0, \"form\": \"circle\", \"range\": 2},"
                    + " {\"t\": 0, \"form\": \"line\", \"range\": 6}", "")).isEmpty(), "action refusée");
            for (int i = 0; i < 40; i++) {
                Zombie caster = zombie(bench, 1.5 + (i % 20), 1.5 + 3 * (i / 20));
                helper.assertTrue(Actions.play(caster, null, "t4_budget").isEmpty(), "lancement refusé " + i);
            }
        }).thenWaitUntil(() -> {
            peak[0] = Math.max(peak[0], ActionRunner.lastQueries());
            helper.assertTrue(ActionRunner.lastQueries() <= ActionRunner.MAX_QUERIES, "budget dépassé");
            helper.assertTrue(ActionRunner.live() == 0, "actions encore en cours");
        }).thenExecute(() -> {
            helper.assertTrue(peak[0] == ActionRunner.MAX_QUERIES, "budget jamais atteint : " + peak[0]);
            fx.reset(server, "test", id);
        }).thenExecute(bench::close).thenSucceed();
    }
}
