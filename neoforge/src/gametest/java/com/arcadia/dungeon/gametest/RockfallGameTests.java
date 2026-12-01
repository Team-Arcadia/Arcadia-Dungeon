package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.block.ModBlocks;
import com.arcadia.dungeon.core.generation.TrapDraw;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.entity.RubbleEntity;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.entity.enemy.PeaksRockEntity;
import com.arcadia.dungeon.marker.ArcaneTrap;
import com.arcadia.dungeon.marker.CollapseEvent;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.marker.RockVolley;
import com.arcadia.dungeon.world.WorldWork;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Éboulements des Cimes (docs/CIMES.md, « Éboulements ») : piège {@code rockfall} et événement {@code collapse}.
 * Télégraphe (ombres, rochers annoncés) avant tout dégât, dégâts bornés, gravats posés seulement dans l'air et jamais
 * sur un joueur, dégagés par les coups, cédant seuls après {@code clear_seconds}, retirés en fin de partie, passage
 * redevenu libre, tirage {@code chance} déterministe. Espace {@code arcadia_dungeon_peaks} ({@code -Pgametests=peaks}).
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_peaks")
@PrefixGameTestTemplate(false)
public final class RockfallGameTests {

    private RockfallGameTests() {}

    private static String collapse(String params) {
        return "[{ \"id\": \"fall\", \"type\": \"collapse\", \"box\": { \"min\": [4, 5, 4], \"max\": [8, 7, 8] },"
                + " \"params\": { " + params + " } }]";
    }

    private static CollapseEvent event(MarkerRuntime runtime) {
        return runtime.mechanism(0, "fall", CollapseEvent.class).orElseThrow();
    }

    private static int rocks(MarkerBench bench) {
        return bench.level.getEntitiesOfClass(PeaksRockEntity.class, bench.area().inflate(2, 20, 2)).size();
    }

    /** Toutes les cases prévues sont redevenues de l'air (ou ce qu'elles étaient : jamais de gravats). */
    private static void assertPassable(GameTestHelper helper, MarkerBench bench, CollapseEvent fall) {
        for (int i = 0; i < fall.plannedRubble(); i++) {
            BlockPos pos = BlockPos.of(fall.rubbleCell(i));
            helper.assertTrue(!bench.level.getBlockState(pos).is(ModBlocks.RUBBLE.get()), "gravats restés en " + pos);
        }
        helper.assertTrue(fall.rubble() == 0, "gravats comptés après le dégagement : " + fall.rubble());
    }

    /** Victime déplacée sous le premier impact de la salve. */
    private static void under(MarkerGameTests.Victim victim, RockVolley volley) {
        victim.moveTo(volley.impactX(0), volley.impactY(0), volley.impactZ(0), 0, 0);
    }

    /** Piège : ombres et rochers annoncés dès le télégraphe, aucun dégât avant, puis un coup borné à l'impact. */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "peaks")
    public static void rockfallTrapTelegraphsThenHitsOnceBounded(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 90);
        MarkerGameTests.Victim victim = bench.player(6, 5, 6);
        MarkerRuntime runtime = bench.build("[{ \"id\": \"rocks\", \"type\": \"trap\", \"box\": { \"min\": [4, 5, 4],"
                + " \"max\": [8, 5, 8] }, \"params\": { \"kind\": \"rockfall\", \"trigger\": \"proximity\","
                + " \"radius\": 6, \"once\": true } }]");
        ArcaneTrap trap = runtime.mechanism(0, "rocks", ArcaneTrap.class).orElseThrow();
        helper.startSequence()
                .thenExecuteFor(6, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(trap.state() == TrapCoreEntity.TELEGRAPH, "pas de télégraphe : " + trap.state());
                    RockVolley volley = trap.strike().volley();
                    helper.assertTrue(volley.count() >= 2, "trop peu d'impacts : " + volley.count());
                    helper.assertTrue(rocks(bench) == volley.count(), "rochers annoncés : " + rocks(bench));
                    under(victim, volley);
                })
                .thenExecuteFor(TrapKind.ROCKFALL.minTelegraph() - 6, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(trap.state() == TrapCoreEntity.TELEGRAPH, "télégraphe trop court");
                    helper.assertTrue(victim.taken == 0, "dégâts pendant le télégraphe");
                })
                .thenExecuteFor(TrapKind.ROCKFALL.activeTicks(1) + 4, runtime::tick)
                .thenExecute(() -> {
                    double cap = victim.getMaxHealth() * TrapKind.MAX_HIT_SHARE + 1e-3;
                    helper.assertTrue(victim.taken > 0, "le rocher n'a pas touché");
                    helper.assertTrue(victim.taken <= cap, "dégâts au-delà de la borne : " + victim.taken);
                    helper.assertTrue(trap.strike().hitsDealt() == 1, "plus d'un coup par salve : "
                            + trap.strike().hitsDealt());
                    runtime.close();
                    bench.release();
                })
                .thenSucceed();
    }

    /**
     * Événement : télégraphe sans dégât, rochers, puis gravats seulement dans l'air (un bloc du décor reste, la case du
     * joueur reste libre) ; un joueur pris dans le tas en fait sauter la case.
     */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "peaks")
    public static void collapseRubbleOnlyInAirNeverOnPlayers(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 91);
        bench.set(5, 5, 5, Blocks.TUFF.defaultBlockState());
        MarkerGameTests.Victim victim = bench.player(6, 5, 6);
        MarkerRuntime runtime = bench.build(collapse("\"trigger\": \"proximity\", \"radius\": 3, \"height\": 3,"
                + " \"hits\": 3, \"clear_seconds\": 60"));
        CollapseEvent fall = event(runtime);
        helper.startSequence()
                .thenExecuteFor(6, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(fall.state() == CollapseEvent.TELEGRAPH, "pas de télégraphe : " + fall.state());
                    helper.assertTrue(fall.telegraphTicks() >= CollapseEvent.MIN_TELEGRAPH, "télégraphe trop court");
                    helper.assertTrue(rocks(bench) == fall.volley().count(), "ombres absentes : " + rocks(bench));
                    under(victim, fall.volley());
                })
                .thenExecuteFor(fall.telegraphTicks() - 7, runtime::tick)
                .thenExecute(() -> helper.assertTrue(victim.taken == 0, "dégâts pendant le télégraphe"))
                .thenExecuteFor(CollapseEvent.MIN_TELEGRAPH, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(fall.hitsDealt() == 1 && victim.taken > 0, "rochers sans dégât : " + fall.hitsDealt());
                    helper.assertTrue(victim.taken <= victim.getMaxHealth() * TrapKind.MAX_HIT_SHARE + 1e-3,
                            "dégâts au-delà de la borne");
                    helper.assertTrue(fall.state() == CollapseEvent.BLOCKED, "pas de gravats : " + fall.state());
                    WorldWork.finishNowForTest();
                    helper.assertTrue(bench.state(5, 5, 5).is(Blocks.TUFF), "bloc du décor remplacé");
                    helper.assertTrue(fall.rubble() > 6, "trop peu de gravats : " + fall.rubble());
                    BlockPos feet = victim.blockPosition();
                    helper.assertTrue(!bench.level.getBlockState(feet).is(ModBlocks.RUBBLE.get())
                            && !bench.level.getBlockState(feet.above()).is(ModBlocks.RUBBLE.get()), "gravats sur le joueur");
                    // Un joueur qui se retrouve dans le tas : la case saute à l'examen suivant.
                    BlockPos inside = null;
                    for (int i = 0; i < fall.plannedRubble() && inside == null; i++) {
                        BlockPos pos = BlockPos.of(fall.rubbleCell(i));
                        if (bench.level.getBlockState(pos).is(ModBlocks.RUBBLE.get())) {
                            inside = pos;
                        }
                    }
                    helper.assertTrue(inside != null, "aucun bloc de gravats");
                    victim.moveTo(inside.getX() + 0.5, inside.getY(), inside.getZ() + 0.5, 0, 0);
                    TRAPPED.set(inside);
                })
                .thenExecuteFor(MarkerRuntime.SCAN + 1, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(!bench.level.getBlockState(TRAPPED.get()).is(ModBlocks.RUBBLE.get()),
                            "joueur enfermé dans les gravats");
                    runtime.close();
                    assertPassable(helper, bench, fall);
                    bench.release();
                })
                .thenSucceed();
    }

    private static final java.util.concurrent.atomic.AtomicReference<BlockPos> TRAPPED =
            new java.util.concurrent.atomic.AtomicReference<>();

    /** Dégagement : {@code hits} coups comptés (écart minimal entre deux), puis les couches cèdent ; passage libre. */
    @GameTest(template = "empty", timeoutTicks = 500, batch = "peaks")
    public static void collapseClearedByHits(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 92);
        MarkerGameTests.Victim victim = bench.player(6, 5, 1);
        MarkerRuntime runtime = bench.build("[{ \"id\": \"fall\", \"type\": \"collapse\", \"box\": { \"min\": [4, 5, 4],"
                + " \"max\": [8, 7, 8] }, \"params\": { \"trigger\": \"linked\", \"height\": 3, \"hits\": 3,"
                + " \"clear_seconds\": 120 } }, { \"id\": \"zone\", \"type\": \"trigger_zone\", \"box\": { \"min\": [5, 5, 1],"
                + " \"max\": [7, 6, 2] }, \"links\": [\"fall\"] }]");
        CollapseEvent fall = event(runtime);
        helper.startSequence()
                .thenExecuteFor(fall.telegraphTicks() + 40, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(fall.state() == CollapseEvent.BLOCKED, "zone liée non déclenchée : " + fall.state());
                    WorldWork.finishNowForTest();
                    helper.assertTrue(fall.rubble() > 0, "pas de gravats");
                    helper.assertTrue(fall.needed() == 3, "coups demandés pour un joueur : " + fall.needed());
                    RubbleEntity grip = fall.grip();
                    helper.assertTrue(grip != null && !grip.isRemoved() && grip.isPickable(), "prise absente");
                    grip.hurt(bench.level.damageSources().playerAttack(victim), 1);
                    grip.hurt(bench.level.damageSources().playerAttack(victim), 1);
                    helper.assertTrue(fall.hits() == 1, "deux coups trop rapprochés comptés : " + fall.hits());
                })
                .thenExecuteFor(6, runtime::tick)
                .thenExecute(() -> {
                    // Vrai chemin d'attaque d'un joueur en mode aventure (écouteurs de combat compris).
                    victim.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
                    victim.attack(fall.grip());
                    helper.assertTrue(fall.hits() == 2, "coup en aventure non compté : " + fall.hits());
                })
                .thenExecuteFor(6, runtime::tick)
                .thenExecute(() -> {
                    fall.grip().hurt(bench.level.damageSources().playerAttack(victim), 1);
                    helper.assertTrue(fall.state() == CollapseEvent.CLEARING, "pas dégagé après 3 coups : " + fall.hits());
                })
                .thenExecuteFor(3 * CollapseEvent.LAYER_TICKS + 12, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(fall.state() == CollapseEvent.DONE, "dégagement inachevé : " + fall.state());
                    helper.assertTrue(fall.grip() == null, "prise restée");
                    assertPassable(helper, bench, fall);
                    runtime.close();
                    bench.release();
                })
                .thenSucceed();
    }

    /** Sans un seul coup, les gravats cèdent seuls après {@code clear_seconds} (minuteur du serveur). */
    @GameTest(template = "empty", timeoutTicks = 500, batch = "peaks")
    public static void collapseClearsAloneAfterClearSeconds(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 93);
        bench.player(6, 5, 2);
        MarkerRuntime runtime = bench.build(collapse("\"trigger\": \"proximity\", \"radius\": 4, \"height\": 2,"
                + " \"clear_seconds\": 5"));
        CollapseEvent fall = event(runtime);
        helper.startSequence()
                .thenExecuteFor(fall.telegraphTicks() + 40, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(fall.state() == CollapseEvent.BLOCKED, "pas de gravats : " + fall.state());
                    WorldWork.finishNowForTest();
                    helper.assertTrue(fall.rubble() > 0, "pas de gravats posés");
                })
                .thenExecuteFor(100 + 2 * CollapseEvent.LAYER_TICKS + 12, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(fall.state() == CollapseEvent.DONE, "gravats toujours là : " + fall.state());
                    assertPassable(helper, bench, fall);
                    runtime.close();
                    bench.release();
                })
                .thenSucceed();
    }

    /** Fin de partie pendant que les gravats bloquent : tout est retiré tout de suite, prise comprise. */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "peaks")
    public static void collapseRubbleRemovedAtEndOfRun(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 94);
        bench.player(6, 5, 2);
        MarkerRuntime runtime = bench.build(collapse("\"trigger\": \"proximity\", \"radius\": 4, \"height\": 3,"
                + " \"clear_seconds\": 120"));
        CollapseEvent fall = event(runtime);
        helper.startSequence()
                .thenExecuteFor(fall.telegraphTicks() + 40, runtime::tick)
                .thenExecute(() -> {
                    WorldWork.finishNowForTest();
                    helper.assertTrue(fall.rubble() > 0, "pas de gravats posés");
                    runtime.close();
                    assertPassable(helper, bench, fall);
                    List<RubbleEntity> grips = bench.level.getEntitiesOfClass(RubbleEntity.class, bench.area());
                    helper.assertTrue(grips.isEmpty(), "prise restée après la fin");
                    bench.release();
                })
                .thenSucceed();
    }

    /** {@code chance} sous 1 : même seed, même résultat ; la part gardée suit la chance. */
    @GameTest(template = "empty", batch = "peaks")
    public static void collapseChanceIsDeterministic(GameTestHelper helper) {
        List<Marker> markers = MarkerParser.parse(JsonParser.parseString(collapse("\"chance\": 0.4")), "banc");
        int kept = 0;
        for (long seed = 0; seed < 500; seed++) {
            boolean a = TrapDraw.draw(markers, seed, 2, 0, false).stream().anyMatch(m -> m.type() == MarkerType.COLLAPSE);
            boolean b = TrapDraw.draw(markers, seed, 2, 0, false).stream().anyMatch(m -> m.type() == MarkerType.COLLAPSE);
            helper.assertTrue(a == b, "tirage instable à la seed " + seed);
            kept += a ? 1 : 0;
        }
        helper.assertTrue(kept > 150 && kept < 250, "part gardée hors de la chance : " + kept);
        helper.succeed();
    }
}
