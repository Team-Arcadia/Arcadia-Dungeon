package com.arcadia.dungeon.gametest;

import static com.arcadia.dungeon.gametest.CombatSupport.*;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.combat.CombatTracker;
import com.arcadia.dungeon.core.dungeon.MobGroup;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.run.RunInstance;
import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Salles, vagues, boss ; les règles de « Fiabilité » et la partie complète sont dans {@link CombatReliabilityGameTests}. */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CombatGameTests {

    // ---------------------------------------------------------------- F5 : salles et vagues

    /** La vague apparaît à la première entrée, aux marqueurs, en nombre attendu, une seule fois. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void waveSpawnsOnFirstEntry(GameTestHelper helper) {
        Fixture f = start(helper);
        AtomicInteger room = new AtomicInteger();
        AtomicInteger first = new AtomicInteger();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> {
                    room.set(f.combat.combatRooms(f.run()).getFirst());
                    enter(f, room.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(f.run().run().isRoomDiscovered(room.get()), "salle non découverte"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    PlacedPiece piece = piece(run, room.get());
                    MobGroup group = run.definition().mobGroup(run.run().seed(), room.get());
                    int expected = run.definition().mobCount(group.count(), 1, piece.depth());
                    List<Mob> mobs = f.combat.mobs(run);
                    helper.assertTrue(mobs.size() == expected, "vague de " + mobs.size() + " au lieu de " + expected);
                    BoundingBox box = run.dungeon().orElseThrow().pieceBounds(run.origin().orElseThrow(), room.get());
                    for (Mob mob : mobs) {
                        helper.assertTrue(EntityType.getKey(mob.getType()).toString().equals(group.entity()), "mauvais type");
                        helper.assertTrue(box.isInside(mob.blockPosition()), "mob hors de la salle");
                    }
                    first.set(mobs.size());
                    leaveAndEnter(f, room.get());
                })
                .thenIdle(CombatTracker.INTERVAL * 2)
                .thenExecute(() -> helper.assertTrue(f.combat.mobs(f.run()).size() == first.get(),
                        "seconde vague à la seconde entrée"))
                .thenExecute(() -> f.runs.stop(f.player.getUUID()))
                .thenSucceed();
    }

    // ---------------------------------------------------------------- F6 : boss

    private static final java.util.concurrent.atomic.AtomicBoolean SCALED_BOSS = new java.util.concurrent.atomic.AtomicBoolean();
    private static final java.util.concurrent.atomic.AtomicBoolean SCALE_LAYERS = new java.util.concurrent.atomic.AtomicBoolean();

    /** Remet les couches à zéro même si le test échoue : le drapeau ne doit pas fausser les autres combats. */
    @net.minecraft.gametest.framework.AfterBatch(batch = "combat_scale")
    public static void afterScaleBatch(net.minecraft.server.level.ServerLevel level) {
        SCALED_BOSS.set(false);
        ArcadiaDungeon.enemies().merge();
        ArcadiaDungeon.dungeons().merge();
    }

    /**
     * L'échelle du réglage de l'ennemi (3) se multiplie à celle du donjon (1,8) au lancement de la partie : 5,4, et la
     * boîte (1 × 2 blocs) suit. Couches des registres actives le temps du test seulement.
     */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat_scale")
    public static void bossScaleMultipliesTuningScale(GameTestHelper helper) {
        String soldier = "arcadia_dungeon:sanctum_soldier";
        if (SCALE_LAYERS.compareAndSet(false, true)) {
            ArcadiaDungeon.enemies().addLayer(map -> {
                if (SCALED_BOSS.get()) {
                    var id = net.minecraft.resources.ResourceLocation.parse(soldier);
                    var base = map.get(id);
                    if (base != null) {
                        map.put(id, new com.arcadia.dungeon.core.enemy.EnemyDefinition(base.id(), base.health(),
                                base.damage(), base.armor(), base.speed(), base.knockback(), base.followRange(),
                                base.attacks(), base.xp(), base.lootChance(), "scaletest",
                                new com.arcadia.dungeon.core.model.BodyShape(3, 1, 2)));
                    }
                }
                return map;
            });
            ArcadiaDungeon.dungeons().addLayer(map -> {
                if (SCALED_BOSS.get()) {
                    var json = com.google.gson.JsonParser.parseString(testDungeonJson()).getAsJsonObject();
                    json.getAsJsonObject("boss").addProperty("entity", soldier);
                    map.put(net.minecraft.resources.ResourceLocation.parse(DUNGEON),
                            com.arcadia.dungeon.core.dungeon.DungeonParser.parse(DUNGEON, json.toString()));
                }
                return map;
            });
        }
        SCALED_BOSS.set(true);
        ArcadiaDungeon.enemies().merge();
        ArcadiaDungeon.dungeons().merge();
        Fixture f = start(helper);
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> enterBoss(f))
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    Mob mob = f.combat.boss(f.run()).orElseThrow();
                    double scale = mob.getAttributeValue(Attributes.SCALE);
                    helper.assertTrue(Math.abs(scale - 5.4) < 0.001, "échelle " + scale + " au lieu de 5,4");
                    helper.assertTrue(Math.abs(mob.getBbHeight() - 10.8) < 0.01 && Math.abs(mob.getBbWidth() - 5.4) < 0.01,
                            "boîte " + mob.getBbWidth() + " x " + mob.getBbHeight() + " au lieu de 5,4 x 10,8");
                    f.runs.stop(f.player.getUUID());
                })
                .thenExecute(() -> {
                    SCALED_BOSS.set(false);
                    ArcadiaDungeon.enemies().merge();
                    ArcadiaDungeon.dungeons().merge();
                })
                .thenSucceed();
    }

    /** Le boss apparaît au marqueur, avec ses PV, sa taille, son nom et sa barre ; phase 2 ; victoire à sa mort. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void bossHasTwoPhasesAndBar(GameTestHelper helper) {
        Fixture f = start(helper);
        AtomicReference<Mob> boss = new AtomicReference<>();
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> enterBoss(f))
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    Mob mob = f.combat.boss(run).orElseThrow();
                    boss.set(mob);
                    helper.assertTrue(Math.abs(mob.getMaxHealth() - run.definition().bossHealth(1)) < 0.01, "PV du boss");
                    helper.assertTrue(Math.abs(mob.getAttributeValue(Attributes.SCALE) - run.definition().boss().scale()) < 0.01,
                            "taille du boss");
                    helper.assertTrue(mob.getCustomName() != null, "boss sans nom");
                    helper.assertTrue(mob.blockPosition().closerThan(f.combat.bossRoom(run).spawn(), 2), "boss hors du marqueur");
                    BossEvent bar = f.combat.bossBar(run).orElseThrow();
                    helper.assertTrue(f.combat.bossBar(run).orElseThrow().getPlayers().contains(f.player), "barre non montrée");
                    helper.assertTrue(bar.getColor() == BossEvent.BossBarColor.RED, "couleur de phase 1");
                    helper.assertTrue(bossFx(run).equals(List.of(BossTimelines.SPAWN))
                            || bossFx(run).equals(List.of(BossTimelines.SPAWN, BossTimelines.TELEGRAPH)),
                            "apparition du boss non annoncée : " + bossFx(run));
                    helper.assertTrue(mob.isNoAi(), "boss actif pendant la grâce d'intro");
                    mob.setHealth(mob.getMaxHealth() * 0.4f);
                })
                .thenWaitUntil(() -> helper.assertTrue(f.run().run().bossInPhaseTwo(), "phase 2 non atteinte"))
                .thenWaitUntil(() -> helper.assertTrue(!boss.get().isNoAi(), "boss resté figé après la grâce"))
                .thenExecute(() -> {
                    RunInstance run = f.run();
                    Mob mob = boss.get();
                    helper.assertTrue(mob.hasEffect(MobEffects.MOVEMENT_SPEED) && mob.hasEffect(MobEffects.DAMAGE_BOOST),
                            "effets de phase 2 absents");
                    helper.assertTrue(f.combat.bossBar(run).orElseThrow().getColor() == BossEvent.BossBarColor.PURPLE,
                            "barre inchangée en phase 2");
                    helper.assertTrue(Math.abs(f.combat.bossBar(run).orElseThrow().getProgress() - 0.4f) < 0.01,
                            "barre de vie fausse");
                    helper.assertTrue(f.combat.mobs(run).size() == run.definition().mobCount(2, 1, 0), "renforts absents");
                    helper.assertTrue(bossFx(run).stream().filter(BossTimelines.PHASE_TWO::equals).count() == 1,
                            "phase 2 non annoncée une fois : " + bossFx(run));
                    helper.assertTrue(!bossFx(run).contains(BossTimelines.DEATH), "mort annoncée trop tôt");
                    mob.kill();
                })
                .thenWaitUntil(() -> helper.assertTrue(f.runs.runOf(f.player.getUUID()).isEmpty(), "partie non finie"))
                .thenExecute(() -> {
                    helper.assertTrue(f.instance.get().run().result().orElseThrow().outcome() == Outcome.VICTORY,
                            "pas de victoire à la mort du boss");
                    helper.assertTrue(f.combat.bossBar(f.instance.get()).isEmpty(), "barre restée");
                    List<String> fx = bossFx(f.instance.get());
                    helper.assertTrue(fx.get(fx.size() - 1).equals(BossTimelines.DEATH)
                            && fx.stream().filter(BossTimelines.SPAWN::equals).count() == 1,
                            "mort du boss non annoncée : " + fx);
                })
                .thenSucceed();
    }

    /** Alerte au sol avant un coup lourd : la cible est à portée ; jamais avant l'entrée dans la salle du boss. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void bossTelegraphsHeavyHits(GameTestHelper helper) {
        Fixture f = start(helper);
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> helper.assertTrue(bossFx(f.run()).isEmpty(), "effet de boss avant le boss"))
                .thenExecute(() -> enterBoss(f))
                .thenWaitUntil(() -> helper.assertTrue(f.combat.boss(f.run()).isPresent(), "boss absent"))
                .thenExecute(() -> {
                    Mob mob = f.combat.boss(f.run()).orElseThrow();
                    f.runs.teleport(f.player, f.run().level().orElseThrow(), mob.getX() + 1, mob.getY(), mob.getZ(), 0, 0);
                    mob.setTarget(f.player);
                })
                .thenWaitUntil(() -> {
                    f.combat.boss(f.run()).ifPresent(mob -> mob.setTarget(f.player));
                    helper.assertTrue(bossFx(f.run()).contains(BossTimelines.TELEGRAPH), "aucune alerte de coup lourd");
                })
                .thenExecute(() -> f.runs.stop(f.player.getUUID()))
                .thenSucceed();
    }

    // ---------------------------------------------------------------- mobs ne visant que la partie

    /** Un mob de partie ne vise ni un joueur étranger, ni un joueur à terre ; il vise un membre. */
    @GameTest(template = "empty", timeoutTicks = TIMEOUT, batch = "combat")
    public static void mobsTargetOnlyTheirRun(GameTestHelper helper) {
        Fixture f = start(helper);
        ServerPlayer outsider = FakePlayerFactory.get(helper.getLevel(),
                new GameProfile(UUID.randomUUID(), "ad_out_" + NAMES.incrementAndGet()));
        helper.startSequence()
                .thenWaitUntil(() -> assertInside(helper, f))
                .thenExecute(() -> enter(f, f.combat.combatRooms(f.run()).getFirst()))
                .thenWaitUntil(() -> helper.assertTrue(!f.combat.mobs(f.run()).isEmpty(), "aucun mob"))
                .thenExecute(() -> {
                    Mob mob = f.combat.mobs(f.run()).getFirst();
                    mob.setTarget(outsider);
                    helper.assertTrue(mob.getTarget() == null, "cible hors de la partie acceptée");
                    mob.setTarget(f.player);
                    helper.assertTrue(mob.getTarget() == f.player, "membre refusé comme cible");
                    mob.setTarget(null);
                    f.player.setGameMode(GameType.SPECTATOR);
                    mob.setTarget(f.player);
                    helper.assertTrue(mob.getTarget() == null, "joueur à terre visé");
                    f.player.setGameMode(GameType.ADVENTURE);
                    f.runs.stop(f.player.getUUID());
                })
                .thenSucceed();
    }

}
