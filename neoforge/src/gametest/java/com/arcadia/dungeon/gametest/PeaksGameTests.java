package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.PeaksBulwarkEntity;
import com.arcadia.dungeon.entity.enemy.PeaksCaptainEntity;
import com.arcadia.dungeon.entity.enemy.PeaksGolemEntity;
import com.arcadia.dungeon.entity.enemy.PeaksHoundEntity;
import com.arcadia.dungeon.entity.enemy.PeaksPikemanEntity;
import com.arcadia.dungeon.entity.enemy.PeaksRockEntity;
import com.arcadia.dungeon.entity.enemy.PeaksSquireEntity;
import com.arcadia.dungeon.gametest.EnemyGameTests.Bench;
import com.arcadia.dungeon.gametest.EnemyGameTests.Ref;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Ennemis des Cimes et leur mini-boss, un test par pattern : données, choix de l'IA, alerte au sol avant tout dégât,
 * coup au bon moment, recharge, rôles (pavois, rempart, repli, bond, rochers), bannière (plantée, galvanise, abattue,
 * retirée avec son capitaine). Le boss est dans {@link PeaksBossGameTests}. Espace {@code arcadia_dungeon_peaks}
 * ({@code -Pgametests=peaks}).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_peaks")
@PrefixGameTestTemplate(false)
public final class PeaksGameTests {

    private PeaksGameTests() {}

    static long hazards(Bench b, int shape, int style) {
        return b.hazards().stream().filter(h -> h.shape() == shape && h.style() == style).count();
    }

    static int rocks(Bench b) {
        return b.level.getEntitiesOfClass(PeaksRockEntity.class, b.area()).size();
    }

    /** Chaque entité des Cimes apparaît avec les caractéristiques de ses données, attaques comprises. */
    @GameTest(template = "empty", batch = "peaks")
    public static void enemiesSpawnWithTheirData(GameTestHelper helper) {
        Bench b = new Bench(helper);
        b.ready()
                .thenExecute(() -> {
                    int x = 2;
                    for (EntityType<? extends EnemyEntity> type : ModEnemies.enemies()) {
                        String id = EntityType.getKey(type).toString();
                        if (!id.contains(":peaks_")) {
                            continue;
                        }
                        EnemyEntity enemy = b.spawn(type, x, 4);
                        x += 3;
                        var data = ArcadiaDungeon.enemies().get(EntityType.getKey(type)).orElse(null);
                        helper.assertTrue(data != null, "données absentes : " + id);
                        helper.assertTrue(Math.abs(enemy.getMaxHealth() - data.health()) < 0.01, "vie : " + id);
                        helper.assertTrue(enemy.getHealth() == enemy.getMaxHealth(), "vie pleine : " + id);
                        helper.assertTrue(enemy.definition().equals(enemy.definition()), "définition : " + id);
                        for (int slot = 1; slot <= data.attacks().size(); slot++) {
                            helper.assertTrue(enemy.attack(slot).windupTicks() >= 6, "anticipation trop courte : " + id);
                        }
                    }
                    helper.assertTrue(x == 2 + 3 * 8, "huit entités des Cimes attendues");
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** L'IA choisit le geste selon la distance et l'état : rôles complémentaires. */
    @GameTest(template = "empty", batch = "peaks")
    public static void aiPicksMovesByRole(GameTestHelper helper) {
        Bench b = new Bench(helper);
        b.ready()
                .thenExecute(() -> {
                    PeaksSquireEntity squire = b.spawn(ModEnemies.PEAKS_SQUIRE.get(), 2, 2);
                    helper.assertTrue(squire.decide(b.victim(2, 7)) == PeaksSquireEntity.LUNGE, "écuyer : pas de fente");
                    helper.assertTrue(squire.decide(b.victim(2, 4)) == PeaksSquireEntity.SLASH, "écuyer : pas de taille");

                    PeaksPikemanEntity pikeman = b.spawn(ModEnemies.PEAKS_PIKEMAN.get(), 6, 2);
                    MarkerGameTests.Victim touching = b.victim(6, 4);
                    helper.assertTrue(pikeman.decide(touching) == PeaksPikemanEntity.BACKSTEP, "piquier : pas de repli");
                    pikeman.cooldown(PeaksPikemanEntity.BACKSTEP, 200);
                    helper.assertTrue(pikeman.decide(touching) == PeaksPikemanEntity.SWEEP, "piquier : pas de balayage");
                    helper.assertTrue(pikeman.decide(b.victim(6, 7)) == PeaksPikemanEntity.THRUST, "piquier : pas d'estoc");

                    PeaksHoundEntity hound = b.spawn(ModEnemies.PEAKS_HOUND.get(), 10, 2);
                    helper.assertTrue(hound.decide(b.victim(10, 8)) == PeaksHoundEntity.POUNCE, "molosse : pas de bond");
                    helper.assertTrue(hound.decide(b.victim(10, 4)) == PeaksHoundEntity.BITE, "molosse : pas de morsure");

                    PeaksGolemEntity golem = b.spawn(ModEnemies.PEAKS_GOLEM.get(), 16, 2);
                    helper.assertTrue(golem.decide(b.victim(16, 5)) == PeaksGolemEntity.QUAKE, "golem : pas de séisme");
                    MarkerGameTests.Victim far = b.victim(16, 14);
                    helper.assertTrue(golem.decide(far) == PeaksGolemEntity.BARRAGE, "golem : pas de pluie");
                    golem.cooldown(PeaksGolemEntity.BARRAGE, 200);
                    helper.assertTrue(golem.decide(far) == PeaksGolemEntity.HURL, "golem : pas de lancer");

                    PeaksBulwarkEntity bulwark = b.spawn(ModEnemies.PEAKS_BULWARK.get(), 21, 2);
                    helper.assertTrue(bulwark.decide(b.victim(21, 9)) == PeaksBulwarkEntity.WARD, "pavois : pas de rempart");
                    bulwark.cooldown(PeaksBulwarkEntity.WARD, 200);
                    helper.assertTrue(bulwark.decide(b.victim(21, 4)) == PeaksBulwarkEntity.SHOVE, "pavois : pas de poussée");

                    PeaksCaptainEntity captain = b.spawn(ModEnemies.PEAKS_CAPTAIN.get(), 12, 18);
                    helper.assertTrue(captain.decide(b.victim(12, 20)) == PeaksCaptainEntity.PLANT,
                            "capitaine : ne plante pas sa bannière d'abord");
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Taille de l'écuyer : bande au sol avant le coup, coup à la fin de l'anticipation, recharge ensuite. */
    @GameTest(template = "empty", batch = "peaks")
    public static void squireTelegraphsThenStrikes(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksSquireEntity> squire = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        Ref<MarkerGameTests.Victim> behind = new Ref<>();
        int windup = PeaksSquireEntity.DEFAULTS.attack("slash").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    squire.set(b.spawn(ModEnemies.PEAKS_SQUIRE.get(), 8, 8));
                    v.set(b.victim(8, 10));
                    behind.set(b.victim(8, 6));
                    squire.get().begin(PeaksSquireEntity.SLASH, v.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken == 0, "coup avant la fin de l'alerte");
                    helper.assertTrue(hazards(b, HazardEntity.LINE, HazardEntity.DANGER) == 1, "taille sans alerte");
                    helper.assertTrue(squire.get().move() == PeaksSquireEntity.SLASH, "geste non porté au client");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken > 0, "coup absent");
                    helper.assertTrue(behind.get().taken == 0, "coup dans le dos");
                    helper.assertTrue(squire.get().cooldownLeft(PeaksSquireEntity.SLASH) > 0, "pas de recharge");
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Pavois : les coups de face sont amortis, ceux de dos et ceux reçus pendant sa reprise passent en entier. */
    @GameTest(template = "empty", batch = "peaks")
    public static void bulwarkShieldGuardsItsFront(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksBulwarkEntity> front = new Ref<>();
        Ref<PeaksBulwarkEntity> back = new Ref<>();
        Ref<PeaksBulwarkEntity> open = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        int windup = PeaksBulwarkEntity.DEFAULTS.attack("shove").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    front.set(b.spawn(ModEnemies.PEAKS_BULWARK.get(), 4, 8));
                    back.set(b.spawn(ModEnemies.PEAKS_BULWARK.get(), 10, 12));
                    open.set(b.spawn(ModEnemies.PEAKS_BULWARK.get(), 16, 8));
                    for (PeaksBulwarkEntity e : java.util.List.of(front.get(), back.get(), open.get())) {
                        e.setNoAi(false);
                    }
                    v.set(b.victim(4, 10));
                    helper.assertTrue(front.get().shielded(), "pavois baissé au repos");
                    front.get().hurt(b.level.damageSources().playerAttack(v.get()), 12);
                    v.get().moveTo(back.get().getX(), back.get().getY(), back.get().getZ() - 2, 0, 0);
                    back.get().hurt(b.level.damageSources().playerAttack(v.get()), 12);
                    float lostFront = front.get().getMaxHealth() - front.get().getHealth();
                    float lostBack = back.get().getMaxHealth() - back.get().getHealth();
                    helper.assertTrue(lostFront > 0 && lostFront < lostBack * 0.6F,
                            "pavois sans effet : " + lostFront + " de face, " + lostBack + " de dos");
                    open.get().begin(PeaksBulwarkEntity.SHOVE, null);
                })
                .thenIdle(windup + 3)
                .thenExecute(() -> {
                    helper.assertTrue(!open.get().shielded(), "pavois levé pendant la reprise");
                    v.get().moveTo(open.get().getX(), open.get().getY(), open.get().getZ() + 2, 0, 0);
                    open.get().hurt(b.level.damageSources().playerAttack(v.get()), 12);
                    float lostOpen = open.get().getMaxHealth() - open.get().getHealth();
                    float lostBack = back.get().getMaxHealth() - back.get().getHealth();
                    helper.assertTrue(Math.abs(lostOpen - lostBack) < 0.01F, "reprise encore protégée : " + lostOpen);
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Rempart : cercle ambré annoncé, puis les alliés du cercle (pas ceux du dehors) reçoivent la résistance. */
    @GameTest(template = "empty", batch = "peaks")
    public static void bulwarkWardProtectsAlliesInside(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksBulwarkEntity> bulwark = new Ref<>();
        Ref<PeaksSquireEntity> near = new Ref<>();
        Ref<PeaksSquireEntity> far = new Ref<>();
        int windup = PeaksBulwarkEntity.DEFAULTS.attack("ward").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    bulwark.set(b.spawn(ModEnemies.PEAKS_BULWARK.get(), 8, 8));
                    near.set(b.spawn(ModEnemies.PEAKS_SQUIRE.get(), 10, 9));
                    far.set(b.spawn(ModEnemies.PEAKS_SQUIRE.get(), 20, 20));
                    bulwark.get().begin(PeaksBulwarkEntity.WARD, null);
                })
                .thenIdle(windup - 3)
                .thenExecute(() -> {
                    helper.assertTrue(hazards(b, HazardEntity.CIRCLE, HazardEntity.WARD) == 1, "rempart sans cercle");
                    helper.assertTrue(!near.get().hasEffect(MobEffects.DAMAGE_RESISTANCE), "protégé avant le geste");
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(near.get().hasEffect(MobEffects.DAMAGE_RESISTANCE), "allié proche non protégé");
                    helper.assertTrue(bulwark.get().hasEffect(MobEffects.DAMAGE_RESISTANCE), "porte-pavois non protégé");
                    helper.assertTrue(!far.get().hasEffect(MobEffects.DAMAGE_RESISTANCE), "allié lointain protégé");
                    helper.assertTrue(bulwark.get().cooldownLeft(PeaksBulwarkEntity.WARD) > 100, "pas de recharge");
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Repli du piquier : il s'éloigne sans frapper, puis sa riposte est annoncée par sa propre bande avant de tomber. */
    @GameTest(template = "empty", batch = "peaks")
    public static void pikemanBackstepsThenReplies(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksPikemanEntity> pikeman = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        int windup = PeaksPikemanEntity.DEFAULTS.attack("backstep").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    pikeman.set(b.spawn(ModEnemies.PEAKS_PIKEMAN.get(), 8, 12));
                    v.set(b.victim(8, 14));
                    pikeman.get().begin(PeaksPikemanEntity.BACKSTEP, v.get());
                })
                .thenIdle(windup + 2)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken == 0, "riposte avant son alerte");
                    helper.assertTrue(pikeman.get().distanceTo(v.get()) > 3, "pas de recul : "
                            + pikeman.get().distanceTo(v.get()));
                    helper.assertTrue(hazards(b, HazardEntity.LINE, HazardEntity.DANGER) == 1, "riposte sans alerte");
                })
                .thenIdle(PeaksPikemanEntity.REPLY_WARN + 2)
                .thenExecute(() -> helper.assertTrue(v.get().taken > 0, "riposte absente"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Bond du molosse : cercle d'atterrissage annoncé, aucun dégât en vol, coup à l'atterrissage sur le cercle. */
    @GameTest(template = "empty", batch = "peaks")
    public static void houndPounceLandsOnTheMark(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksHoundEntity> hound = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        int windup = PeaksHoundEntity.DEFAULTS.attack("pounce").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    hound.set(b.spawn(ModEnemies.PEAKS_HOUND.get(), 8, 4));
                    v.set(b.victim(8, 10));
                    hound.get().begin(PeaksHoundEntity.POUNCE, v.get());
                })
                .thenIdle(windup + 3)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken == 0, "dégât en vol");
                    helper.assertTrue(hazards(b, HazardEntity.CIRCLE, HazardEntity.DANGER) == 1, "bond sans cercle");
                })
                .thenIdle(PeaksHoundEntity.POUNCE_AIR)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken > 0, "atterrissage sans coup");
                    helper.assertTrue(hound.get().distanceTo(v.get()) < 1.5, "retombé loin du cercle");
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Lancer du golem : disque de rocher annoncé, rocher en vol à la fin de l'anticipation, dégât à l'impact seul. */
    @GameTest(template = "empty", batch = "peaks")
    public static void golemHurlsATelegraphedRock(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksGolemEntity> golem = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        int windup = PeaksGolemEntity.DEFAULTS.attack("hurl").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    golem.set(b.spawn(ModEnemies.PEAKS_GOLEM.get(), 8, 3));
                    v.set(b.victim(8, 14));
                    golem.get().begin(PeaksGolemEntity.HURL, v.get());
                })
                .thenIdle(windup - 3)
                .thenExecute(() -> {
                    helper.assertTrue(hazards(b, HazardEntity.CIRCLE, HazardEntity.ROCK) == 1, "lancer sans disque");
                    helper.assertTrue(rocks(b) == 0, "rocher parti avant la fin de l'anticipation");
                })
                .thenIdle(PeaksGolemEntity.FLIGHT)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken == 0, "dégât avant l'impact");
                    helper.assertTrue(rocks(b) == 1, "rocher absent en vol");
                })
                .thenIdle(6)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken > 0, "impact sans dégât");
                    helper.assertTrue(golem.get().cooldownLeft(PeaksGolemEntity.HURL) > 0, "pas de recharge");
                })
                .thenWaitUntil(() -> helper.assertTrue(rocks(b) == 0 && b.hazards().isEmpty(), "rocher ou disque resté"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Pluie de rochers : trois disques annoncés d'emblée, des gravats qui gardent la zone, puis tout disparaît. */
    @GameTest(template = "empty", batch = "peaks", timeoutTicks = 300)
    public static void golemBarrageLeavesRubbleThenClears(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        float[] first = new float[1];
        int windup = PeaksGolemEntity.DEFAULTS.attack("barrage").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    PeaksGolemEntity golem = b.spawn(ModEnemies.PEAKS_GOLEM.get(), 8, 3);
                    v.set(b.victim(8, 14));
                    golem.begin(PeaksGolemEntity.BARRAGE, v.get());
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(hazards(b, HazardEntity.CIRCLE, HazardEntity.ROCK) == PeaksGolemEntity.BARRAGE_ROCKS,
                            "trois disques attendus");
                    helper.assertTrue(v.get().taken == 0, "dégât sans délai");
                })
                .thenIdle(windup + PeaksGolemEntity.FLIGHT)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken > 0, "premier rocher sans dégât");
                    first[0] = v.get().taken;
                })
                .thenIdle(HazardEntity.PULSE * 2 + 2)
                .thenExecute(() -> helper.assertTrue(v.get().taken > first[0], "gravats sans danger"))
                .thenWaitUntil(() -> helper.assertTrue(rocks(b) == 0 && b.hazards().isEmpty(), "gravats restés"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Bannière : annoncée, plantée, elle galvanise les alliés ; abattue, ils perdent l'élan et le capitaine chancelle. */
    @GameTest(template = "empty", batch = "peaks", timeoutTicks = 300)
    public static void captainBannerRalliesUntilCutDown(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<PeaksCaptainEntity> captain = new Ref<>();
        Ref<PeaksSquireEntity> ally = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        int windup = PeaksCaptainEntity.DEFAULTS.attack("plant").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    captain.set(b.spawn(ModEnemies.PEAKS_CAPTAIN.get(), 8, 8));
                    ally.set(b.spawn(ModEnemies.PEAKS_SQUIRE.get(), 11, 9));
                    ally.get().setNoAi(true); // il reste dans le rayon de la bannière
                    v.set(b.victim(20, 20));
                    captain.get().begin(PeaksCaptainEntity.PLANT, null);
                })
                .thenIdle(windup - 3)
                .thenExecute(() -> {
                    helper.assertTrue(captain.get().banner() == null && !captain.get().bannerUp(), "plantée trop tôt");
                    helper.assertTrue(hazards(b, HazardEntity.CIRCLE, HazardEntity.WARD) == 1, "bannière sans annonce");
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertTrue(captain.get().banner() != null && captain.get().bannerUp(), "bannière absente");
                    helper.assertTrue(captain.get().decide(v.get()) != PeaksCaptainEntity.PLANT, "deux bannières");
                })
                .thenWaitUntil(() -> helper.assertTrue(captain.get().banner().pulses() >= 2
                        && ally.get().hasEffect(MobEffects.DAMAGE_BOOST)
                        && ally.get().hasEffect(MobEffects.DAMAGE_RESISTANCE)
                        && captain.get().hasEffect(MobEffects.DAMAGE_BOOST), "alliés non galvanisés"))
                .thenExecute(() -> {
                    var banner = captain.get().banner();
                    helper.assertTrue(!banner.hurt(b.level.damageSources().mobAttack(ally.get()), 100),
                            "bannière entamée par un ennemi");
                    banner.hurt(b.level.damageSources().playerAttack(v.get()), 500);
                    helper.assertTrue(banner.isDeadOrDying(), "bannière encore debout");
                    helper.assertTrue(!captain.get().bannerUp() && captain.get().banner() == null, "bannière encore comptée");
                    helper.assertTrue(captain.get().staggered(), "capitaine sans chancellement");
                    helper.assertTrue(!ally.get().hasEffect(MobEffects.DAMAGE_BOOST), "allié encore galvanisé");
                    helper.assertTrue(captain.get().cooldownLeft(PeaksCaptainEntity.PLANT) > 200, "replantée aussitôt");
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** La bannière ne survit pas à son capitaine : retiré (fin de combat, nettoyage), elle tombe avec lui. */
    @GameTest(template = "empty", batch = "peaks")
    public static void bannerFallsWithItsCaptain(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<Entity> banner = new Ref<>();
        int windup = PeaksCaptainEntity.DEFAULTS.attack("plant").orElseThrow().windupTicks();
        Ref<PeaksCaptainEntity> captain = new Ref<>();
        b.ready()
                .thenExecute(() -> {
                    captain.set(b.spawn(ModEnemies.PEAKS_CAPTAIN.get(), 8, 8));
                    captain.get().begin(PeaksCaptainEntity.PLANT, null);
                })
                .thenIdle(windup + 2)
                .thenExecute(() -> {
                    banner.set(captain.get().banner());
                    helper.assertTrue(banner.get() != null, "bannière absente");
                    captain.get().discard();
                })
                .thenWaitUntil(() -> helper.assertTrue(banner.get().isRemoved(), "bannière restée sans capitaine"))
                .thenExecute(b::close)
                .thenSucceed();
    }
}
