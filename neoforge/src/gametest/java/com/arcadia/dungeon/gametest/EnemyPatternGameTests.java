package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.enemy.EnemyAttack;
import com.arcadia.dungeon.entity.enemy.ArcanistEntity;
import com.arcadia.dungeon.entity.enemy.BoltEntity;
import com.arcadia.dungeon.entity.enemy.ColossusEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import com.arcadia.dungeon.entity.enemy.MarksmanEntity;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.entity.enemy.RegentEntity;
import com.arcadia.dungeon.entity.enemy.RegentMoves;
import com.arcadia.dungeon.entity.enemy.SoldierEntity;
import com.arcadia.dungeon.gametest.EnemyGameTests.Bench;
import com.arcadia.dungeon.gametest.EnemyGameTests.Ref;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Patterns d'attaque des ennemis, un test par geste : déclenchement par l'IA (distance, état, recharge), télégraphe au
 * sol avant tout dégât, dégâts au bon moment, recharge ensuite. Espace {@code arcadia_dungeon_enemies}
 * ({@code -Pgametests=enemies}).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_enemies")
@PrefixGameTestTemplate(false)
public final class EnemyPatternGameTests {

    private EnemyPatternGameTests() {}

    private static int windup(EnemyEntity enemy, int slot) {
        return enemy.attack(slot).windupTicks();
    }

    private static long count(Bench b, int shape, int style) {
        return b.hazards().stream().filter(h -> h.shape() == shape && h.style() == style).count();
    }

    private static long bolts(Bench b, int style) {
        return b.level.getEntitiesOfClass(BoltEntity.class, b.area()).stream().filter(x -> x.style() == style).count();
    }

    /** L'IA choisit le geste selon la distance, l'état et les recharges. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 200)
    public static void aiPicksPatternsByRangeAndState(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<SoldierEntity> soldier = new Ref<>();
        Ref<MarkerGameTests.Victim> close = new Ref<>();
        b.ready()
                .thenExecute(() -> {
                    soldier.set(b.spawn(ModEnemies.SOLDIER.get(), 2, 2));
                    MarkerGameTests.Victim far = b.victim(2, 7);
                    close.set(b.victim(2, 4));
                    helper.assertTrue(soldier.get().decide(far) == SoldierEntity.BASH, "soldat : pas de charge à 5 blocs");
                    helper.assertTrue(soldier.get().decide(close.get()) == SoldierEntity.STRIKE, "soldat : pas d'estoc");
                    soldier.get().hurt(b.level.damageSources().playerAttack(close.get()), 1);
                    helper.assertTrue(soldier.get().decide(close.get()) == SoldierEntity.PARRY,
                            "soldat : pas de parade après un coup");

                    MarksmanEntity marksman = b.spawn(ModEnemies.MARKSMAN.get(), 8, 2);
                    helper.assertTrue(marksman.decide(b.victim(8, 4)) == MarksmanEntity.RETREAT, "tireur : pas de recul");
                    MarkerGameTests.Victim aim = b.victim(8, 14);
                    helper.assertTrue(marksman.decide(aim) == MarksmanEntity.SHOT, "tireur : pas de tir visé");
                    helper.assertTrue(marksman.decide(aim) == MarksmanEntity.FAN, "tireur : pas de salve ensuite");

                    ArcanistEntity arcanist = b.spawn(ModEnemies.ARCANIST.get(), 14, 8);
                    helper.assertTrue(arcanist.decide(b.victim(14, 10)) == ArcanistEntity.BLINK, "arcaniste : pas de saut");
                    arcanist.cooldown(ArcanistEntity.GLYPH, 200);
                    helper.assertTrue(arcanist.decide(b.victim(14, 19)) == ArcanistEntity.SEEKER, "arcaniste : pas d'orbe");

                    ColossusEntity colossus = b.spawn(ModEnemies.COLOSSUS.get(), 20, 2);
                    MarkerGameTests.Victim near = b.victim(20, 4);
                    helper.assertTrue(colossus.decide(near) == ColossusEntity.STOMP, "colosse : pas de coup au sol");
                    colossus.cooldown(ColossusEntity.STOMP, 200);
                    helper.assertTrue(colossus.decide(near) == ColossusEntity.GRAB, "colosse : pas de saisie");
                    MarkerGameTests.Victim away = b.victim(20, 11);
                    helper.assertTrue(colossus.decide(away) == ColossusEntity.CHARGE, "colosse : pas de charge");
                    colossus.cooldown(ColossusEntity.CHARGE, 200);
                    helper.assertTrue(colossus.decide(away) == ColossusEntity.WAVE, "colosse : pas d'onde");
                    soldier.get().begin(SoldierEntity.STRIKE, close.get());
                })
                .thenWaitUntil(() -> helper.assertTrue(!soldier.get().busy(), "estoc sans fin"))
                .thenExecute(() -> {
                    soldier.get().cooldown(SoldierEntity.PARRY, 200);
                    helper.assertTrue(soldier.get().decide(close.get()) == SoldierEntity.COMBO,
                            "soldat : pas d'enchaînement après un estoc");
                })
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Enchaînement : trois coups, chacun annoncé par sa propre bande avant de tomber, puis recharge. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 200)
    public static void soldierComboTelegraphsEachHit(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<SoldierEntity> soldier = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        float[] seen = new float[1];
        int windup = SoldierEntity.DEFAULTS.attack("combo").orElseThrow().windupTicks();
        int step = SoldierEntity.COMBO_STEP;
        b.ready()
                .thenExecute(() -> {
                    soldier.set(b.spawn(ModEnemies.SOLDIER.get(), 8, 8));
                    v.set(b.victim(8, 10));
                    soldier.get().begin(SoldierEntity.COMBO, v.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken == 0, "premier coup avant son alerte");
                    helper.assertTrue(count(b, HazardEntity.LINE, HazardEntity.DANGER) >= 1, "premier coup sans alerte");
                    helper.assertTrue(soldier.get().move() == SoldierEntity.COMBO, "enchaînement non porté au client");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken > 0, "premier coup absent");
                    seen[0] = v.get().taken;
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken == seen[0], "deuxième coup avant son alerte");
                    helper.assertTrue(count(b, HazardEntity.LINE, HazardEntity.DANGER) >= 1, "deuxième coup sans alerte");
                })
                .thenIdle(step - 4)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken > seen[0], "deuxième coup absent");
                    seen[0] = v.get().taken;
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken == seen[0], "troisième coup avant son alerte");
                    helper.assertTrue(count(b, HazardEntity.LINE, HazardEntity.DANGER) >= 1, "troisième coup sans alerte");
                })
                .thenIdle(step - 4)
                .thenExecute(() -> helper.assertTrue(v.get().taken > seen[0], "troisième coup absent"))
                .thenWaitUntil(() -> helper.assertTrue(!soldier.get().busy(), "enchaînement sans fin"))
                .thenExecute(() -> helper.assertTrue(soldier.get().cooldownLeft(SoldierEntity.COMBO) > 0,
                        "enchaînement sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Charge au bouclier : ligne tracée, aucun dégât pendant l'anticipation, course, joueur touché, recharge. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 200)
    public static void soldierShieldBashRunsTheLine(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<SoldierEntity> soldier = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        double[] start = new double[1];
        int windup = SoldierEntity.DEFAULTS.attack("bash").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    soldier.set(b.spawn(ModEnemies.SOLDIER.get(), 8, 4));
                    v.set(b.victim(8, 10));
                    start[0] = soldier.get().getZ();
                    soldier.get().begin(SoldierEntity.BASH, v.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(v.get().taken == 0, "charge avant l'alerte");
                    helper.assertTrue(count(b, HazardEntity.LINE, HazardEntity.DANGER) >= 1, "ligne de charge absente");
                    helper.assertTrue(Math.abs(soldier.get().getZ() - start[0]) < 0.2, "course pendant l'anticipation");
                })
                .thenWaitUntil(() -> helper.assertTrue(v.get().taken > 0, "charge sans coup"))
                .thenExecute(() -> helper.assertTrue(soldier.get().getZ() - start[0] > 2, "le soldat n'a pas couru"))
                .thenWaitUntil(() -> helper.assertTrue(!soldier.get().busy(), "charge sans fin"))
                .thenExecute(() -> helper.assertTrue(soldier.get().cooldownLeft(SoldierEntity.BASH) > 0, "sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Parade : coup de face amorti pendant la garde, riposte annoncée puis plus forte. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 200)
    public static void soldierParryBluntsAndRipostes(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<SoldierEntity> soldier = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        EnemyAttack parry = SoldierEntity.DEFAULTS.attack("parry").orElseThrow();
        b.ready()
                .thenExecute(() -> {
                    soldier.set(b.spawn(ModEnemies.SOLDIER.get(), 8, 8));
                    v.set(b.victim(8, 10));
                    soldier.get().begin(SoldierEntity.PARRY, v.get());
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    SoldierEntity s = soldier.get();
                    helper.assertTrue(s.guarding(), "pas de garde");
                    float before = s.getHealth();
                    s.hurt(b.level.damageSources().playerAttack(v.get()), 10);
                    helper.assertTrue(before - s.getHealth() <= 10 * SoldierEntity.PARRY_KEEP + 0.01F, "coup non amorti");
                    helper.assertTrue(s.parried(), "parade non retenue");
                    helper.assertTrue(count(b, HazardEntity.LINE, HazardEntity.DANGER) >= 1, "riposte sans alerte");
                })
                .thenIdle(parry.windupTicks() - 5)
                .thenExecute(() -> helper.assertTrue(v.get().taken == 0, "riposte avant l'alerte"))
                .thenIdle(4)
                .thenExecute(() -> helper.assertTrue(v.get().taken >= 5 * parry.damage() * 1.4F,
                        "riposte trop faible : " + v.get().taken))
                .thenWaitUntil(() -> helper.assertTrue(!soldier.get().busy(), "parade sans fin"))
                .thenExecute(() -> helper.assertTrue(soldier.get().cooldownLeft(SoldierEntity.PARRY) > 0, "sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Salve : trois lignes de visée, aucun carreau avant leur fin, puis trois carreaux ; la cible est touchée. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 200)
    public static void marksmanFanVolley(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<MarksmanEntity> marksman = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        int windup = MarksmanEntity.DEFAULTS.attack("fan").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    marksman.set(b.spawn(ModEnemies.MARKSMAN.get(), 12, 3));
                    v.set(b.victim(12, 13));
                    marksman.get().begin(MarksmanEntity.FAN, v.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(count(b, HazardEntity.LINE, HazardEntity.AIM) == MarksmanEntity.FAN_BOLTS,
                            "lignes de visée : " + count(b, HazardEntity.LINE, HazardEntity.AIM));
                    helper.assertTrue(bolts(b, BoltEntity.COPPER) == 0 && v.get().taken == 0, "tir avant l'alerte");
                })
                .thenIdle(3)
                .thenExecute(() -> helper.assertTrue(bolts(b, BoltEntity.COPPER) == MarksmanEntity.FAN_BOLTS,
                        "carreaux : " + bolts(b, BoltEntity.COPPER)))
                .thenWaitUntil(() -> helper.assertTrue(v.get().taken > 0, "salve sans coup"))
                .thenWaitUntil(() -> helper.assertTrue(!marksman.get().busy(), "salve sans fin"))
                .thenExecute(() -> helper.assertTrue(marksman.get().cooldownLeft(MarksmanEntity.FAN) > 0, "sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Recul : piège annoncé sous lui, bond en arrière, le piège claque plus tard sur qui y est resté. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 200)
    public static void marksmanRetreatsAndLeavesTrap(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<MarksmanEntity> marksman = new Ref<>();
        Ref<MarkerGameTests.Victim> trapped = new Ref<>();
        double[] start = new double[2];
        EnemyAttack retreat = MarksmanEntity.DEFAULTS.attack("retreat").orElseThrow();
        b.ready()
                .thenExecute(() -> {
                    marksman.set(b.spawn(ModEnemies.MARKSMAN.get(), 12, 12));
                    MarkerGameTests.Victim chaser = b.victim(12, 14);
                    trapped.set(b.victim(11, 12));
                    start[0] = marksman.get().getX();
                    start[1] = marksman.get().getZ();
                    marksman.get().begin(MarksmanEntity.RETREAT, chaser);
                    helper.assertTrue(b.hazards().stream().anyMatch(h -> h.harmful() && h.shape() == HazardEntity.CIRCLE),
                            "piège sans alerte");
                })
                .thenIdle(retreat.windupTicks() + 6)
                .thenExecute(() -> {
                    double dx = marksman.get().getX() - start[0];
                    double dz = marksman.get().getZ() - start[1];
                    helper.assertTrue(dx * dx + dz * dz > 1.5 * 1.5, "pas de bond en arrière");
                    helper.assertTrue(trapped.get().taken == 0, "piège avant la fin de son alerte");
                })
                .thenWaitUntil(() -> helper.assertTrue(trapped.get().taken > 0, "piège sans effet"))
                .thenWaitUntil(() -> helper.assertTrue(!marksman.get().busy(), "recul sans fin"))
                .thenExecute(() -> helper.assertTrue(marksman.get().cooldownLeft(MarksmanEntity.RETREAT) > 0,
                        "sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Orbe guidé : ligne annoncée, orbe lent qui suit la cible même quand elle s'écarte de la ligne. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 240)
    public static void arcanistSeekerFollowsTarget(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<ArcanistEntity> arcanist = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        int windup = ArcanistEntity.DEFAULTS.attack("seeker").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    arcanist.set(b.spawn(ModEnemies.ARCANIST.get(), 4, 3));
                    arcanist.get().cooldown(ArcanistEntity.GLYPH, 400);
                    v.set(b.victim(4, 15));
                    arcanist.get().begin(ArcanistEntity.SEEKER, v.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(count(b, HazardEntity.LINE, HazardEntity.ARCANE) >= 1, "orbe sans alerte");
                    helper.assertTrue(bolts(b, BoltEntity.ARCANE) == 0 && v.get().taken == 0, "orbe avant l'alerte");
                })
                .thenIdle(3)
                .thenExecute(() -> {
                    helper.assertTrue(bolts(b, BoltEntity.ARCANE) == 1, "orbe absent");
                    BlockPos away = b.at(9, 1, 15);
                    v.get().moveTo(away.getX() + 0.5, away.getY(), away.getZ() + 0.5);
                })
                .thenWaitUntil(() -> helper.assertTrue(v.get().taken > 0, "l'orbe n'a pas suivi sa cible"))
                .thenExecute(() -> helper.assertTrue(v.get().last.getDirectEntity() instanceof BoltEntity,
                        "touché par autre chose que l'orbe"))
                .thenExecute(() -> helper.assertTrue(arcanist.get().cooldownLeft(ArcanistEntity.SEEKER) > 0,
                        "sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Saut de phase : décharge annoncée sous lui et marque d'arrivée, puis il est ailleurs et la décharge frappe. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 200)
    public static void arcanistBlinksAway(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<ArcanistEntity> arcanist = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        Ref<Vec3> start = new Ref<>();
        int windup = ArcanistEntity.DEFAULTS.attack("blink").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    arcanist.set(b.spawn(ModEnemies.ARCANIST.get(), 12, 12));
                    v.set(b.victim(12, 14));
                    start.set(arcanist.get().position());
                    arcanist.get().begin(ArcanistEntity.BLINK, v.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(arcanist.get().blinkTarget() != null, "aucun point d'arrivée");
                    helper.assertTrue(count(b, HazardEntity.CIRCLE, HazardEntity.ARCANE) >= 1, "décharge sans alerte");
                    helper.assertTrue(count(b, HazardEntity.CIRCLE, HazardEntity.MEND) >= 1, "arrivée non marquée");
                    helper.assertTrue(v.get().taken == 0, "décharge avant l'alerte");
                    helper.assertTrue(arcanist.get().position().distanceTo(start.get()) < 0.5, "saut avant l'alerte");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(arcanist.get().position().distanceTo(start.get()) > 4, "pas de saut");
                    helper.assertTrue(v.get().taken > 0, "décharge sans coup");
                })
                .thenWaitUntil(() -> helper.assertTrue(!arcanist.get().busy(), "saut sans fin"))
                .thenExecute(() -> helper.assertTrue(arcanist.get().cooldownLeft(ArcanistEntity.BLINK) > 0, "sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Onde : file de cercles annoncés, qui éclatent l'un après l'autre ; le plus loin frappe en dernier. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 200)
    public static void colossusWaveRipplesOutward(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<ColossusEntity> colossus = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        Ref<MarkerGameTests.Victim> behind = new Ref<>();
        int windup = ColossusEntity.DEFAULTS.attack("wave").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    colossus.set(b.spawn(ModEnemies.COLOSSUS.get(), 12, 4));
                    v.set(b.victim(12, 11));
                    behind.set(b.victim(12, 1));
                    colossus.get().begin(ColossusEntity.WAVE, v.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(count(b, HazardEntity.CIRCLE, HazardEntity.DANGER) == ColossusEntity.WAVE_RINGS,
                            "cercles : " + count(b, HazardEntity.CIRCLE, HazardEntity.DANGER));
                    helper.assertTrue(v.get().taken == 0, "onde avant l'alerte");
                })
                // La cible, à 7 blocs, est dans le 3e cercle : il éclate 2 × délai après le premier.
                .thenIdle(2 + ColossusEntity.WAVE_DELAY)
                .thenExecute(() -> helper.assertTrue(v.get().taken == 0, "cercle lointain trop tôt"))
                .thenWaitUntil(() -> helper.assertTrue(v.get().taken > 0, "onde sans coup"))
                .thenExecute(() -> helper.assertTrue(behind.get().taken == 0, "onde dans le dos"))
                .thenWaitUntil(() -> helper.assertTrue(!colossus.get().busy(), "onde sans fin"))
                .thenExecute(() -> helper.assertTrue(colossus.get().cooldownLeft(ColossusEntity.WAVE) > 0, "sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Saisie : bande annoncée, la cible est prise, serrée, puis projetée (second coup) ; recharge. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 200)
    public static void colossusGrabsThenThrows(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<ColossusEntity> colossus = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        float[] squeeze = new float[1];
        int windup = ColossusEntity.DEFAULTS.attack("grab").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    colossus.set(b.spawn(ModEnemies.COLOSSUS.get(), 12, 8));
                    v.set(b.victim(12, 10));
                    colossus.get().begin(ColossusEntity.GRAB, v.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(count(b, HazardEntity.LINE, HazardEntity.DANGER) >= 1, "saisie sans alerte");
                    helper.assertTrue(v.get().taken == 0 && colossus.get().held() == null, "saisie avant l'alerte");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(colossus.get().held() == v.get(), "cible non saisie");
                    squeeze[0] = v.get().taken;
                    helper.assertTrue(squeeze[0] > 0, "prise sans dégâts");
                })
                .thenWaitUntil(() -> helper.assertTrue(colossus.get().held() == null && v.get().taken > squeeze[0],
                        "pas de projection"))
                .thenWaitUntil(() -> helper.assertTrue(!colossus.get().busy(), "saisie sans fin"))
                .thenExecute(() -> helper.assertTrue(colossus.get().cooldownLeft(ColossusEntity.GRAB) > 0, "sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Bond (phase 2 seulement) : cercle d'atterrissage annoncé, saut en cloche, frappe à l'arrivée. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 240)
    public static void regentLeapsOntoMarkInPhaseTwo(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<RegentEntity> regent = new Ref<>();
        Ref<MarkerGameTests.Victim> v = new Ref<>();
        double[] startY = new double[1];
        int windup = RegentEntity.DEFAULTS.attack("leap").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    regent.set(b.spawn(ModEnemies.REGENT.get(), 12, 3));
                    v.set(b.victim(12, 15));
                    helper.assertTrue(regent.get().decide(v.get()) != RegentEntity.LEAP, "bond en phase 1");
                    regent.get().enterPhaseTwo();
                    regent.get().cooldown(RegentEntity.SUMMON, 400);
                    helper.assertTrue(regent.get().decide(v.get()) == RegentEntity.LEAP, "pas de bond en phase 2");
                    startY[0] = regent.get().getY();
                    regent.get().begin(RegentEntity.LEAP, v.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(count(b, HazardEntity.CIRCLE, HazardEntity.FLAME) >= 1, "atterrissage non annoncé");
                    helper.assertTrue(v.get().taken == 0, "coup avant l'alerte");
                })
                .thenIdle(2 + RegentMoves.LEAP_AIR / 2)
                .thenExecute(() -> {
                    helper.assertTrue(regent.get().getY() > startY[0] + 1, "pas en vol");
                    helper.assertTrue(v.get().taken == 0, "coup en plein vol");
                })
                .thenWaitUntil(() -> helper.assertTrue(v.get().taken > 0, "atterrissage sans coup"))
                .thenExecute(() -> helper.assertTrue(regent.get().distanceTo(v.get()) < 3, "atterri loin du cercle"))
                .thenWaitUntil(() -> helper.assertTrue(!regent.get().busy(), "bond sans fin"))
                .thenExecute(() -> helper.assertTrue(regent.get().cooldownLeft(RegentEntity.LEAP) > 0, "sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }

    /** Croix des rouages : la croix droite frappe d'abord, la diagonale ensuite ; chacune annoncée avant. */
    @GameTest(template = "empty", batch = "enemy_patterns", timeoutTicks = 200)
    public static void regentCrossStrikesTwice(GameTestHelper helper) {
        Bench b = new Bench(helper);
        Ref<RegentEntity> regent = new Ref<>();
        Ref<MarkerGameTests.Victim> axis = new Ref<>();
        Ref<MarkerGameTests.Victim> diagonal = new Ref<>();
        int windup = RegentEntity.DEFAULTS.attack("cross").orElseThrow().windupTicks();
        b.ready()
                .thenExecute(() -> {
                    regent.set(b.spawn(ModEnemies.REGENT.get(), 12, 12));
                    regent.get().enterPhaseTwo();
                    axis.set(b.victim(12, 15));
                    diagonal.set(b.victim(14, 14));
                    regent.get().cooldown(RegentEntity.SUMMON, 400);
                    helper.assertTrue(regent.get().decide(b.victim(12, 18)) == RegentEntity.CROSS, "pas de croix");
                    regent.get().begin(RegentEntity.CROSS, axis.get());
                })
                .thenIdle(windup - 2)
                .thenExecute(() -> {
                    helper.assertTrue(count(b, HazardEntity.LINE, HazardEntity.FLAME) == 4, "croix non annoncée");
                    helper.assertTrue(axis.get().taken == 0 && diagonal.get().taken == 0, "croix avant l'alerte");
                })
                .thenIdle(4)
                .thenExecute(() -> {
                    helper.assertTrue(axis.get().taken > 0, "croix droite sans coup");
                    helper.assertTrue(diagonal.get().taken == 0, "diagonale trop tôt");
                    helper.assertTrue(count(b, HazardEntity.LINE, HazardEntity.FLAME) >= 4, "diagonale non annoncée");
                })
                .thenWaitUntil(() -> helper.assertTrue(diagonal.get().taken > 0, "diagonale sans coup"))
                .thenWaitUntil(() -> helper.assertTrue(!regent.get().busy(), "croix sans fin"))
                .thenExecute(() -> helper.assertTrue(regent.get().cooldownLeft(RegentEntity.CROSS) > 0, "sans recharge"))
                .thenExecute(b::close)
                .thenSucceed();
    }
}
