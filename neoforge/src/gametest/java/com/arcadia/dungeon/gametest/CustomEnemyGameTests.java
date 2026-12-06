package com.arcadia.dungeon.gametest;

import static com.arcadia.dungeon.gametest.CombatSupport.*;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dungeon.DungeonParser;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyParser;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.entity.enemy.CustomEnemyEntity;
import com.arcadia.dungeon.entity.enemy.EnemyKey;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.SoldierEntity;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Ennemi générique en données ({@code custom_enemy}, lot L13) : apparition par sa clé {@code custom:<id>}, tirage
 * pondéré des attaques prêtes, tireur qui garde sa distance, seuils de phase propres, renforts bornés, et boss d'un
 * donjon de test dont la mort donne la victoire. Les définitions et le donjon d'essai sont des couches des registres,
 * actives le temps de ce lot seulement (batch à part : aucun autre test ne tourne en même temps).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_customenemies")
@PrefixGameTestTemplate(false)
public final class CustomEnemyGameTests {

    private static final String BRUTE = "arcadia_dungeon:gt_brute";
    private static final String ARCHER = "arcadia_dungeon:gt_archer";
    private static final String TITAN = "arcadia_dungeon:gt_titan";
    private static final String BOSS_DUNGEON = "arcadia_dungeon:gt_custom_boss";

    private static final String BRUTE_JSON = """
            { "schema_version": 1, "name": "Brute d'essai", "model": "sanctum_soldier",
              "health": 40, "damage": 4, "armor": 2, "speed": 0.25, "knockback_resistance": 0.2, "follow_range": 24,
              "attacks": [
                { "id": "heavy", "windup_ticks": 10, "recover_ticks": 10, "cooldown_ticks": 40, "range": [0, 8], "weight": 3 },
                { "id": "light", "windup_ticks": 6, "recover_ticks": 6, "cooldown_ticks": 20, "range": [0, 8], "weight": 1 },
                { "id": "far", "windup_ticks": 6, "recover_ticks": 6, "cooldown_ticks": 20, "range": [20, 30], "weight": 50 }
              ] }
            """;
    private static final String ARCHER_JSON = """
            { "schema_version": 1, "name": "Tireur d'essai", "model": "sanctum_marksman",
              "health": 30, "damage": 3, "armor": 0, "speed": 0.3, "knockback_resistance": 0, "follow_range": 32,
              "movement": { "style": "ranged", "keep": [6, 10], "strafe": false, "turn_speed": 30 },
              "attacks": [
                { "id": "shot", "windup_ticks": 10, "recover_ticks": 10, "cooldown_ticks": 40, "range": [14, 20] }
              ] }
            """;
    private static final String TITAN_JSON = """
            { "schema_version": 1, "name": "Titan d'essai", "model": "sanctum_regent",
              "health": 300, "damage": 6, "armor": 4, "speed": 0.2, "knockback_resistance": 1, "follow_range": 32,
              "movement": { "style": "melee", "keep": [0, 3], "turn_speed": 8 },
              "attacks": [
                { "id": "slam", "windup_ticks": 12, "recover_ticks": 10, "cooldown_ticks": 60, "range": [0, 5] },
                { "id": "fury", "windup_ticks": 8, "recover_ticks": 8, "cooldown_ticks": 30, "range": [0, 5], "phases": [3] }
              ],
              "boss": { "bar": "purple",
                "phases": [
                  { "at": 0.66, "clip": "roar", "clip_ticks": 20, "invulnerable_ticks": 10, "speed_factor": 1.5,
                    "reinforcements": [ { "entity": "arcadia_dungeon:sanctum_soldier", "count": 2 } ] },
                  { "at": 0.33, "reinforcements": [ { "entity": "arcadia_dungeon:sanctum_soldier", "count": 3 } ] }
                ] } }
            """;

    private static final AtomicBoolean LAYERS = new AtomicBoolean();
    private static final AtomicBoolean ACTIVE = new AtomicBoolean();
    /** Tests du lot en cours : les couches tombent quand le dernier finit (ils tournent ensemble). */
    private static final java.util.concurrent.atomic.AtomicInteger USERS = new java.util.concurrent.atomic.AtomicInteger();

    /** Couches des registres (posées une fois), actives tant que {@link #ACTIVE} est vrai. */
    private static void activate() {
        if (LAYERS.compareAndSet(false, true)) {
            ArcadiaDungeon.customEnemies().addLayer(map -> {
                if (ACTIVE.get()) {
                    put(map, BRUTE, BRUTE_JSON);
                    put(map, ARCHER, ARCHER_JSON);
                    put(map, TITAN, TITAN_JSON);
                }
                return map;
            });
            ArcadiaDungeon.dungeons().addLayer(map -> {
                if (ACTIVE.get()) {
                    JsonObject json = JsonParser.parseString(testDungeonJson()).getAsJsonObject();
                    json.getAsJsonObject("boss").addProperty("entity", EnemyKey.PREFIX + TITAN);
                    map.put(ResourceLocation.parse(BOSS_DUNGEON), DungeonParser.parse(BOSS_DUNGEON, json.toString()));
                }
                return map;
            });
        }
        USERS.incrementAndGet();
        if (ACTIVE.getAndSet(true)) {
            return;
        }
        ArcadiaDungeon.customEnemies().merge();
        ArcadiaDungeon.dungeons().merge();
    }

    private static void deactivate() {
        if (USERS.decrementAndGet() > 0) {
            return;
        }
        ACTIVE.set(false);
        ArcadiaDungeon.customEnemies().merge();
        ArcadiaDungeon.dungeons().merge();
    }

    private static void put(java.util.Map<ResourceLocation, CustomEnemyDefinition> map, String id, String json) {
        map.put(ResourceLocation.parse(id), CustomEnemyParser.parse(id, json));
    }

    private static CustomEnemyEntity spawn(EnemyGameTests.Bench b, String id, int x, int z) {
        Entity entity = EnemyKey.create(b.level, EnemyKey.PREFIX + id);
        b.helper.assertTrue(entity instanceof CustomEnemyEntity, "custom:" + id + " ne crée pas d'ennemi générique");
        CustomEnemyEntity enemy = (CustomEnemyEntity) entity;
        BlockPos at = b.at(x, 1, z);
        enemy.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        enemy.finalizeSpawn(b.level, b.level.getCurrentDifficultyAt(at), MobSpawnType.EVENT, null);
        enemy.setPersistenceRequired();
        b.helper.assertTrue(b.level.addFreshEntity(enemy), "apparition refusée");
        b.spawned.add(enemy);
        return enemy;
    }

    // ---------------------------------------------------------------- apparition

    /** {@code custom:<id>} crée le type générique avec sa définition ; sans définition valide, il s'efface. */
    @GameTest(template = "empty", batch = "customenemies", timeoutTicks = 200)
    public static void spawnsByCustomKey(GameTestHelper helper) {
        activate();
        EnemyGameTests.Bench b = new EnemyGameTests.Bench(helper);
        EnemyGameTests.Ref<CustomEnemyEntity> brute = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<CustomEnemyEntity> orphan = new EnemyGameTests.Ref<>();
        b.ready()
                .thenExecute(() -> {
                    helper.assertTrue(EnemyKey.exists(EnemyKey.PREFIX + BRUTE), "clé générique inconnue");
                    helper.assertTrue(!EnemyKey.exists(EnemyKey.PREFIX + "arcadia_dungeon:gt_nothing"),
                            "clé générique absente acceptée");
                    brute.set(spawn(b, BRUTE, 6, 6));
                    CustomEnemyEntity e = brute.get();
                    helper.assertTrue(e.getType() == ModEnemies.CUSTOM.get(), "mauvais type");
                    helper.assertTrue(EnemyKey.of(e).equals(EnemyKey.PREFIX + BRUTE), "clé " + EnemyKey.of(e));
                    helper.assertTrue(Math.abs(e.getMaxHealth() - 40) < 0.01, "vie " + e.getMaxHealth());
                    helper.assertTrue("sanctum_soldier".equals(e.modelId()), "modèle " + e.modelId());
                    helper.assertTrue(e.moveCount() == 3 && "far".equals(e.attackName(3)), "attaques à rangs");
                    helper.assertTrue(!e.bossRole(), "ennemi ordinaire pris pour un boss");
                    // Sans définition : retiré à son premier tick.
                    CustomEnemyEntity none = ModEnemies.CUSTOM.get().create(b.level);
                    BlockPos at = b.at(10, 1, 10);
                    none.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                    none.define("arcadia_dungeon:gt_nothing");
                    helper.assertTrue(b.level.addFreshEntity(none), "orphelin refusé");
                    b.spawned.add(none);
                    orphan.set(none);
                })
                .thenWaitUntil(() -> helper.assertTrue(orphan.get().isRemoved(), "générique sans définition resté"))
                .thenExecute(() -> helper.assertTrue(brute.get().isAlive(), "générique valide retiré"))
                .thenExecute(b::close)
                .thenExecute(CustomEnemyGameTests::deactivate)
                .thenSucceed();
    }

    // ---------------------------------------------------------------- IA

    /**
     * Tirage pondéré, déterministe à graine fixe : même graine, même suite ; poids 3 contre 1 respectés ; une
     * attaque hors portée n'est jamais tirée, même lourde.
     */
    @GameTest(template = "empty", batch = "customenemies", timeoutTicks = 200)
    public static void weightedChoiceIsDeterministic(GameTestHelper helper) {
        activate();
        EnemyGameTests.Bench b = new EnemyGameTests.Bench(helper);
        b.ready()
                .thenExecute(() -> {
                    CustomEnemyEntity brute = spawn(b, BRUTE, 12, 8);
                    brute.setNoAi(true);
                    MarkerGameTests.Victim target = b.victim(12, 12);
                    List<Integer> first = draws(brute, target, 400);
                    List<Integer> second = draws(brute, target, 400);
                    helper.assertTrue(first.equals(second), "même graine, autre suite");
                    long heavy = first.stream().filter(s -> s == 1).count();
                    long light = first.stream().filter(s -> s == 2).count();
                    long far = first.stream().filter(s -> s == 3).count();
                    helper.assertTrue(far == 0, "attaque hors portée tirée " + far + " fois");
                    helper.assertTrue(heavy + light == 400, "tirages vides : " + (400 - heavy - light));
                    helper.assertTrue(heavy >= 250 && heavy <= 350, "poids 3/4 non respecté : " + heavy + "/400");
                    // En recharge : plus tirée.
                    brute.cooldown(1, 100);
                    helper.assertTrue(brute.decide(target) == 2, "attaque en recharge tirée");
                    brute.cooldown(2, 100);
                    helper.assertTrue(brute.decide(target) == 0, "rien de prêt mais une attaque tirée");
                })
                .thenExecute(b::close)
                .thenExecute(CustomEnemyGameTests::deactivate)
                .thenSucceed();
    }

    private static List<Integer> draws(CustomEnemyEntity enemy, MarkerGameTests.Victim target, int count) {
        enemy.getRandom().setSeed(1234L);
        List<Integer> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            out.add(enemy.decide(target));
        }
        return out;
    }

    /** Un tireur ({@code ranged}, garde [6, 10]) trop près de sa cible recule au-delà de 5 blocs. */
    @GameTest(template = "empty", batch = "customenemies", timeoutTicks = 400)
    public static void rangedKeepsItsDistance(GameTestHelper helper) {
        activate();
        EnemyGameTests.Bench b = new EnemyGameTests.Bench(helper);
        EnemyGameTests.Ref<CustomEnemyEntity> archer = new EnemyGameTests.Ref<>();
        EnemyGameTests.Ref<MarkerGameTests.Victim> target = new EnemyGameTests.Ref<>();
        b.ready()
                .thenExecute(() -> {
                    archer.set(spawn(b, ARCHER, 12, 12));
                    target.set(b.victim(12, 15));
                    target.get().setInvulnerable(true);
                    archer.get().setTarget(target.get());
                })
                .thenWaitUntil(() -> {
                    double distance = Math.sqrt(archer.get().distanceToSqr(target.get()));
                    helper.assertTrue(distance > 5, "tireur resté à " + String.format("%.1f", distance) + " blocs");
                })
                .thenExecute(() -> helper.assertTrue(!archer.get().busy(), "tir hors de sa portée"))
                .thenExecute(b::close)
                .thenExecute(CustomEnemyGameTests::deactivate)
                .thenSucceed();
    }

    // ---------------------------------------------------------------- phases

    /**
     * Hors partie, ses propres seuils (0,66 puis 0,33) : phase 2 sous 66 %, avec clip et invulnérabilité courte, ses
     * renforts (2) une seule fois ; phase 3 sous 33 % et ses renforts (3). Une phase en trop est ignorée.
     */
    @GameTest(template = "empty", batch = "customenemies", timeoutTicks = 400)
    public static void phaseThresholdsAndBoundedReinforcements(GameTestHelper helper) {
        activate();
        EnemyGameTests.Bench b = new EnemyGameTests.Bench(helper);
        EnemyGameTests.Ref<CustomEnemyEntity> titan = new EnemyGameTests.Ref<>();
        b.ready()
                .thenExecute(() -> {
                    titan.set(spawn(b, TITAN, 12, 12));
                    CustomEnemyEntity t = titan.get();
                    helper.assertTrue(t.phaseCount() == 3 && t.bossRole(), "boss à 3 phases attendu");
                    helper.assertTrue(Math.abs(t.threshold(2) - 0.66) < 1e-6 && Math.abs(t.threshold(3) - 0.33) < 1e-6,
                            "seuils lus");
                    t.setHealth(t.getMaxHealth() * 0.7F);
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(titan.get().phase() == 1, "phase 2 avant 66 %");
                    titan.get().setHealth(titan.get().getMaxHealth() * 0.6F);
                })
                .thenWaitUntil(() -> helper.assertTrue(titan.get().phase() == 2, "phase 2 non atteinte sous 66 %"))
                .thenExecute(() -> {
                    CustomEnemyEntity t = titan.get();
                    helper.assertTrue("roar".equals(t.clipState()), "clip de phase non joué : " + t.clipState());
                    float before = t.getHealth();
                    t.hurt(b.level.damageSources().generic(), 5);
                    helper.assertTrue(t.getHealth() == before, "pas d'invulnérabilité au passage");
                    helper.assertTrue(t.liveAdds() == 2 && soldiers(b) == 2, "renforts de phase 2 : " + soldiers(b));
                    t.enterPhase(2);
                    t.enterPhase(4);
                    helper.assertTrue(t.liveAdds() == 2 && t.phase() == 2, "phase rejouée ou hors bornes");
                    t.setHealth(t.getMaxHealth() * 0.3F);
                })
                .thenWaitUntil(() -> helper.assertTrue(titan.get().phase() == 3, "phase 3 non atteinte sous 33 %"))
                .thenExecute(() -> {
                    helper.assertTrue(titan.get().liveAdds() == 5 && soldiers(b) == 5, "renforts de phase 3 : " + soldiers(b));
                    // Une phase de plus de 8 renforts est refusée dès la lecture.
                    boolean refused = false;
                    try {
                        CustomEnemyParser.parse("arcadia_dungeon:gt_swarm", TITAN_JSON.replace("\"count\": 3", "\"count\": 9"));
                    } catch (DataException e) {
                        refused = true;
                    }
                    helper.assertTrue(refused, "renforts au-delà de 8 par phase acceptés");
                })
                .thenWaitUntil(() -> helper.assertTrue("".equals(titan.get().clipState()), "clip de phase sans fin"))
                .thenExecute(() -> {
                    // Audit M-2 : renforts hors partie marqués de leur boss, non persistants, retirés avec lui.
                    List<SoldierEntity> adds = b.level.getEntitiesOfClass(SoldierEntity.class, b.area());
                    helper.assertTrue(adds.stream().allMatch(s -> !s.isPersistenceRequired()
                            && s.getPersistentData().hasUUID(com.arcadia.dungeon.entity.enemy.EnemyBook.ADD_OF_TAG)),
                            "renfort persistant ou sans boss");
                    titan.get().discard();
                    helper.assertTrue(soldiers(b) == 0, "renforts restés après le boss : " + soldiers(b));
                })
                .thenExecute(b::close)
                .thenExecute(CustomEnemyGameTests::deactivate)
                .thenSucceed();
    }

    private static int soldiers(EnemyGameTests.Bench b) {
        return b.level.getEntitiesOfClass(SoldierEntity.class, b.area()).size();
    }

    // ---------------------------------------------------------------- en partie

    /**
     * Boss d'un donjon de test donné par sa clé {@code custom:<id>} : il apparaît, ses seuils remplacent celui du
     * donjon (phase 2 à 60 %, phase 3 à 30 %), et sa mort donne la victoire.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "customenemies")
    public static void dungeonBossVictoryOnDeath(GameTestHelper helper) {
        activate();
        hook();
        var runs = runs(helper);
        var player = player(helper, runs);
        helper.assertTrue(runs.create(player, BOSS_DUNGEON, 42).ok(), "création refusée");
        helper.assertTrue(runs.start(player).ok(), "lancement refusé");
        Fixture f = new Fixture(runs, ArcadiaDungeon.combat(), player, new AtomicReference<>());
        AtomicReference<CustomEnemyEntity> boss = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> enterBoss(f))
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    Mob mob = f.combat.boss(f.run()).orElseThrow();
                    helper.assertTrue(mob instanceof CustomEnemyEntity, "boss non générique : " + mob.getType());
                    boss.set((CustomEnemyEntity) mob);
                    helper.assertTrue(EnemyKey.of(mob).equals(EnemyKey.PREFIX + TITAN), "clé du boss " + EnemyKey.of(mob));
                    // Le seuil du donjon (50 %) ne vaut plus : 60 % suffit pour la phase 2 du titan (66 %).
                    mob.setHealth(mob.getMaxHealth() * 0.6F);
                })
                .thenWaitUntil(() -> helper.assertTrue(f.run().run().bossInPhaseTwo() && boss.get().phase() == 2,
                        "phase 2 du titan non atteinte en partie"))
                .thenExecute(() -> boss.get().setHealth(boss.get().getMaxHealth() * 0.3F))
                .thenWaitUntil(() -> helper.assertTrue(boss.get().phase() == 3, "phase 3 du titan non atteinte en partie"))
                .thenExecute(() -> boss.get().kill())
                .thenWaitUntil(() -> helper.assertTrue(f.runs.runOf(f.player.getUUID()).isEmpty(), "partie non finie"))
                .thenExecute(() -> helper.assertTrue(
                        f.instance.get().run().result().orElseThrow().outcome() == Outcome.VICTORY,
                        "pas de victoire à la mort du boss générique"))
                .thenExecute(CustomEnemyGameTests::deactivate)
                .thenSucceed();
    }
}
