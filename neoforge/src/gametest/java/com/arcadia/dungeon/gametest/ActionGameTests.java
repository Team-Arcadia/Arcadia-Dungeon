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

    /**
     * Audit M-7 : l'export d'un générique qui cite une action publiée emporte l'action ; l'import dans un monde qui ne
     * l'a pas la publie avant le générique, qui est alors accepté.
     */
    @GameTest(template = "empty", batch = "actions_export", timeoutTicks = 200)
    public static void customEnemyExportCarriesItsActions(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String action = FxEffectLimits.action("t4_export");
        String generic = "arcadia_dungeon:gt_export_generic";
        String json = "{ \"schema_version\": 1, \"name\": \"Exporté\", \"model\": \"sanctum_soldier\", \"health\": 50,"
                + " \"damage\": 4, \"armor\": 2, \"speed\": 0.25, \"knockback_resistance\": 0.2, \"follow_range\": 24,"
                + " \"attacks\": [ { \"id\": \"hit\", \"action\": \"t4_export\", \"windup_ticks\": 10,"
                + " \"recover_ticks\": 10, \"cooldown_ticks\": 40, \"range\": [0, 3] } ] }";
        var content = ArcadiaDungeon.content();
        try {
            String hit = "{\"t\": 2, \"form\": \"cone\", \"range\": 5, \"angle\": 90, \"amount\": 4}";
            helper.assertTrue(fx.publish(server, "test", action, action(hit, "")).isEmpty(), "action refusée");
            helper.assertTrue(content.saveCustom(server, generic, json, "test").ok(), "générique refusé");
            var plan = com.arcadia.dungeon.archive.DatapackExport.collect(server, "gt_export_fx",
                    com.arcadia.dungeon.archive.DatapackExport.DEFAULT_NAMESPACE,
                    com.arcadia.dungeon.archive.DatapackExport.Category.ENEMIES, "test");
            String fxPath = "data/" + com.arcadia.dungeon.archive.DatapackExport.DEFAULT_NAMESPACE + "/"
                    + com.arcadia.dungeon.archive.DatapackExport.FX_FOLDER + "/" + action + ".json";
            String customPath = "data/arcadia_dungeon/dungeon_custom_enemy/gt_export_generic.json";
            helper.assertTrue(plan.files().containsKey(fxPath), "action absente de l'export : " + plan.files().keySet());
            helper.assertTrue(plan.files().containsKey(customPath), "générique absent de l'export");
            java.util.Map<String, String> pack = new java.util.LinkedHashMap<>();
            pack.put(customPath, new String(plan.files().get(customPath), java.nio.charset.StandardCharsets.UTF_8));
            pack.put(fxPath, new String(plan.files().get(fxPath), java.nio.charset.StandardCharsets.UTF_8));
            content.restore(server, com.arcadia.dungeon.core.admin.ContentOverrides.Kind.CUSTOM_ENEMY, generic, "test");
            fx.reset(server, "test", action);
            helper.assertTrue(Actions.get("t4_export") == null, "action encore là avant l'import");
            var result = com.arcadia.dungeon.archive.DatapackImport.apply(server, pack, "test");
            helper.assertTrue(result.refused() == 0, "import refusé : " + result.summary());
            helper.assertTrue(Actions.get("t4_export") != null, "action non publiée par l'import");
            helper.assertTrue(ArcadiaDungeon.customEnemies().get(generic).isPresent(), "générique non importé");
        } finally {
            content.restore(server, com.arcadia.dungeon.core.admin.ContentOverrides.Kind.CUSTOM_ENEMY, generic, "test");
            fx.reset(server, "test", action);
        }
        helper.succeed();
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
     * Problème #7 : le cue d'un projectile tiré par un ennemi porte le point visé, en hauteur vers une cible
     * surélevée (avant le vol et pendant), pour que l'image suive le vrai tir.
     */
    @GameTest(template = "empty", batch = "actions_aim", timeoutTicks = 200)
    public static void enemyProjectileCueCarriesTarget(GameTestHelper helper) {
        EnemyGameTests.Bench bench = new EnemyGameTests.Bench(helper);
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String id = FxEffectLimits.action("t5_aim");
        List<com.arcadia.dungeon.net.SkillFx> seen = new ArrayList<>();
        EnemyGameTests.Ref<Zombie> shooter = new EnemyGameTests.Ref<>();
        bench.ready().thenExecute(() -> {
            helper.assertTrue(fx.publish(server, "test", id, bytes("{\"schema_version\": 1, \"length\": 10,"
                    + " \"effects\": [{\"t\": 0, \"fx\": \"rune_burst\", \"hit\": 0},"
                    + " {\"t\": 3, \"fx\": \"rune_burst\", \"hit\": 0}],"
                    + " \"hits\": [{\"t\": 1, \"form\": \"projectile\", \"range\": 12, \"width\": 0.5,"
                    + " \"speed\": 1, \"amount\": 1}]}")).isEmpty(), "action refusée");
            shooter.set(zombie(bench, 6.5, 2.5));
            Zombie high = zombie(bench, 6.5, 8.5);
            high.setNoGravity(true);
            high.moveTo(high.getX(), high.getY() + 5, high.getZ(), 0, 0);
            shooter.get().setTarget(high);
            FxService.playProbe = seen::add;
            helper.assertTrue(Actions.play(shooter.get(), null, "t5_aim").isEmpty(), "tir refusé");
        }).thenIdle(6).thenExecute(() -> {
            FxService.playProbe = null;
            helper.assertTrue(seen.size() == 2, "cues reçus : " + seen.size());
            double eye = shooter.get().getEyeY();
            for (com.arcadia.dungeon.net.SkillFx cue : seen) {
                helper.assertTrue(cue.hasTarget(), "cue sans cible");
                helper.assertTrue(cue.ty() > eye + 1, "cue pas tourné vers le haut : " + cue.ty() + " / " + eye);
                helper.assertTrue(cue.tz() > shooter.get().getZ() + 2, "cue pas tourné vers la cible");
            }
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

    /**
     * Problème #9 : liée en remplacement à la frappe du régent, l'attaque codée ne pose aucune zone pendant
     * l'anticipation ; retirée, les zones codées reviennent.
     */
    @GameTest(template = "empty", batch = "actions_enemy_zones", timeoutTicks = 600)
    public static void enemyReplaceSilencesCodedWindup(GameTestHelper helper) {
        EnemyGameTests.Bench bench = new EnemyGameTests.Bench(helper);
        MinecraftServer server = helper.getLevel().getServer();
        FxService fx = service();
        String id = FxEffectLimits.action("t7_slam");
        String hook = "enemy:" + BuiltInRegistries.ENTITY_TYPE.getKey(ModEnemies.REGENT.get()) + "@slam";
        int windup = com.arcadia.dungeon.entity.enemy.RegentEntity.DEFAULTS.attack("slam").orElseThrow().windupTicks();
        EnemyGameTests.Ref<com.arcadia.dungeon.entity.enemy.RegentEntity> regent = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<MarkerGameTests.Victim> victim = new EnemyGameTests.Ref<>();
        bench.ready().thenExecute(() -> {
            helper.assertTrue(fx.publish(server, "test", id, action("{\"t\": 1, \"form\": \"circle\", \"range\": 2,"
                    + " \"amount\": 0.5}", "{\"hook\": \"" + hook + "\", \"mode\": \"replace\"}")).isEmpty(),
                    "action refusée");
            regent.set(bench.spawn(ModEnemies.REGENT.get(), 12, 12));
            victim.set(bench.victim(12, 14));
            regent.get().begin(com.arcadia.dungeon.entity.enemy.RegentEntity.SLAM, victim.get());
            helper.assertTrue(bench.hazards().isEmpty(), "zone codée au tick 0 : " + bench.hazards().size());
        }).thenIdle(windup / 2).thenExecute(() ->
                helper.assertTrue(bench.hazards().isEmpty(), "zone codée pendant l'anticipation : "
                        + bench.hazards().size()))
                .thenIdle(windup / 2 + 4)
                .thenExecute(() -> {
                    helper.assertTrue(bench.hazards().isEmpty(), "zone codée après le coup : " + bench.hazards().size());
                    helper.assertTrue(fx.reset(server, "test", id), "retrait refusé");
                })
                .thenWaitUntil(() -> helper.assertTrue(!regent.get().busy(), "attaque sans fin"))
                .thenIdle(2)
                .thenExecute(() -> {
                    regent.get().begin(com.arcadia.dungeon.entity.enemy.RegentEntity.SLAM, victim.get());
                    helper.assertTrue(!bench.hazards().isEmpty(), "zones codées absentes sans liaison");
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
