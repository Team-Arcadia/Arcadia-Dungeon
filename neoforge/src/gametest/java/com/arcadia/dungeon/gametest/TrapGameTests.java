package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.kit.marker.MarkerValidator;
import com.arcadia.dungeon.core.kit.marker.MarkerWriter;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.marker.ArcaneTrap;
import com.arcadia.dungeon.marker.ArrowTrap;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.marker.SpikeTrap;
import com.arcadia.dungeon.marker.TrapPreviews;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Pièges {@code trap} (docs/PIEGES.md) : chaque déclencheur, télégraphe avant tout dégât, recharge et coup unique,
 * liens et chaînage, désarmement, plafond de dégâts, sauvegarde et relecture, ancien format, essais de l'éditeur,
 * nettoyage des noyaux.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TrapGameTests {

    private TrapGameTests() {}

    private static String trap(String id, String shape, String facing, String params, String links) {
        return "{ \"id\": \"" + id + "\", \"type\": \"trap\", " + shape
                + (facing == null ? "" : ", \"facing\": \"" + facing + "\"")
                + ", \"params\": { " + params + " }" + (links == null ? "" : ", \"links\": [" + links + "]") + " }";
    }

    private static ArcaneTrap get(MarkerRuntime runtime, String id) {
        return runtime.mechanism(0, id, ArcaneTrap.class).orElseThrow();
    }

    private static void finish(GameTestHelper helper, MarkerBench bench) {
        bench.runtime.get().close();
        List<TrapCoreEntity> cores = bench.level.getEntitiesOfClass(TrapCoreEntity.class, bench.area().inflate(4));
        helper.assertTrue(cores.isEmpty(), "noyaux restés après la fin : " + cores.size());
        bench.release();
    }

    /** Plaque : le télégraphe dure tout son temps avant le moindre dégât, puis les chaînes immobilisent. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "traps")
    public static void plateTelegraphsBeforeChainsHold(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 20);
        MarkerGameTests.Victim victim = bench.player(5, 5, 5);
        MarkerRuntime runtime = bench.build("[" + trap("snare", "\"box\": { \"min\": [4, 5, 4], \"max\": [6, 5, 6] }", null,
                "\"kind\": \"chain_snare\", \"trigger\": \"plate\"", null) + "]");
        ArcaneTrap snare = get(runtime, "snare");
        helper.assertTrue(snare.core() != null && !snare.core().isRemoved(), "noyau absent");
        helper.startSequence()
                .thenExecuteFor(5 + TrapKind.CHAIN_SNARE.minTelegraph() - 1, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(snare.state() == TrapCoreEntity.TELEGRAPH, "pas de télégraphe : " + snare.state());
                    helper.assertTrue(victim.taken == 0, "dégâts pendant le télégraphe");
                    helper.assertTrue(snare.core().state() == TrapCoreEntity.TELEGRAPH, "état du noyau non synchronisé");
                })
                .thenExecuteFor(12, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(victim.taken > 0, "les chaînes n'ont pas frappé");
                    helper.assertTrue(snare.strike().held() == 1, "victime non immobilisée");
                })
                .thenExecuteFor(60, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(snare.strike().held() == 0, "immobilisation restée après le coup");
                    finish(helper, bench);
                })
                .thenSucceed();
    }

    /** Rayon arcanique : le couper arme l'arc entre les bobines, qui frappe qui reste sur la ligne. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "traps")
    public static void beamArmsTheArc(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 21);
        MarkerRuntime runtime = bench.build("[" + trap("arc", "\"pos\": [2, 5, 8]", "east",
                "\"kind\": \"tesla_coils\", \"trigger\": \"beam\", \"length\": 6", null) + "]");
        ArcaneTrap arc = get(runtime, "arc");
        helper.startSequence()
                .thenExecuteFor(20, runtime::tick)
                .thenExecute(() -> helper.assertTrue(arc.state() == TrapCoreEntity.IDLE, "parti sans personne"))
                .thenExecute(() -> bench.player(5, 5, 8))
                .thenExecuteFor(5 + TrapKind.TESLA_COILS.minTelegraph() + 20, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(arc.fired() == 1, "arc non déclenché : " + arc.fired());
                    helper.assertTrue(((MarkerGameTests.Victim) bench.players.getFirst()).taken > 0, "arc sans dégâts");
                    finish(helper, bench);
                })
                .thenSucceed();
    }

    /** Proximité et tourelle : la visée est verrouillée avant le tir ; qui s'écarte à temps n'est pas touché. */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "traps")
    public static void turretAimsBeforeShootingAndCanBeDodged(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 22);
        MarkerGameTests.Victim victim = bench.player(8, 5, 4);
        MarkerRuntime runtime = bench.build("[" + trap("turret", "\"pos\": [8, 5, 9]", null,
                "\"kind\": \"crystal_turret\", \"trigger\": \"proximity\", \"radius\": 8", null) + "]");
        ArcaneTrap turret = get(runtime, "turret");
        int lock = 5 + TrapKind.CRYSTAL_TURRET.minTelegraph() + TrapKind.TURRET_PERIOD - 10;
        helper.startSequence()
                .thenExecuteFor(lock + 2, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(turret.state() == TrapCoreEntity.ACTIVE, "tourelle pas en tir : " + turret.state());
                    // Visée verrouillée : on s'écarte de trois blocs avant le tir.
                    victim.moveTo(victim.getX() + 3, victim.getY(), victim.getZ());
                })
                .thenExecuteFor(10, runtime::tick)
                .thenExecute(() -> helper.assertTrue(victim.taken == 0, "touché malgré l'écart"))
                .thenExecuteFor(50, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(victim.taken > 0, "les tirs suivants n'ont pas touché");
                    finish(helper, bench);
                })
                .thenSucceed();
    }

    /** Cyclique avec décalage : rien avant le décalage, puis des coups réguliers. */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "traps")
    public static void cyclicTrapKeepsItsRhythm(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 23);
        MarkerRuntime runtime = bench.build("[" + trap("blade", "\"pos\": [2, 5, 8]", "east",
                "\"kind\": \"pendulum\", \"trigger\": \"cyclic\", \"cooldown_seconds\": 1, \"offset_seconds\": 1", null) + "]");
        ArcaneTrap blade = get(runtime, "blade");
        helper.startSequence()
                .thenExecuteFor(19, runtime::tick)
                .thenExecute(() -> helper.assertTrue(blade.state() == TrapCoreEntity.ARMING, "décalage ignoré"))
                .thenExecuteFor(200, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(blade.fired() >= 2, "coups : " + blade.fired());
                    finish(helper, bench);
                })
                .thenSucceed();
    }

    /** Recharge et coup unique : le piège unique s'épuise, l'autre repart après sa recharge. */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "traps")
    public static void cooldownAndOnce(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 24);
        bench.player(4, 5, 4);
        bench.player(11, 5, 4);
        MarkerRuntime runtime = bench.build("[" + trap("once", "\"box\": { \"min\": [3, 5, 3], \"max\": [5, 5, 5] }", null,
                "\"kind\": \"gear_grinder\", \"trigger\": \"plate\", \"once\": true", null) + ", "
                + trap("again", "\"box\": { \"min\": [10, 5, 3], \"max\": [12, 5, 5] }", null,
                "\"kind\": \"gear_grinder\", \"trigger\": \"plate\", \"cooldown_seconds\": 1", null) + "]");
        ArcaneTrap once = get(runtime, "once");
        ArcaneTrap again = get(runtime, "again");
        int cycle = 5 + TrapKind.GEAR_GRINDER.minTelegraph() + TrapKind.GEAR_GRINDER.activeTicks(1);
        helper.startSequence()
                .thenExecuteFor(cycle + 2, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(once.state() == TrapCoreEntity.SPENT, "piège unique pas épuisé : " + once.state());
                    helper.assertTrue(again.state() == TrapCoreEntity.COOLDOWN, "pas de recharge : " + again.state());
                })
                .thenExecuteFor(cycle + 30, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(once.fired() == 1, "piège unique reparti");
                    helper.assertTrue(again.fired() >= 2, "pas reparti après la recharge : " + again.fired());
                    finish(helper, bench);
                })
                .thenSucceed();
    }

    /** Liens : une zone déclenche un piège, qui déclenche le suivant après son délai ; un levier en déclenche un autre. */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "traps")
    public static void linksChainTrapsAndLevers(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 25);
        bench.player(8, 5, 2);
        bench.set(14, 5, 14, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
        MarkerRuntime runtime = bench.build("["
                + "{ \"id\": \"zone\", \"type\": \"trigger_zone\", \"box\": { \"min\": [7, 5, 1], \"max\": [9, 5, 3] }, \"links\": [\"first\"] }, "
                + trap("first", "\"pos\": [1, 5, 6]", "east",
                "\"kind\": \"piston_wall\", \"trigger\": \"linked\", \"chain_seconds\": 1", "\"second\"") + ", "
                + trap("second", "\"pos\": [1, 5, 10]", "east", "\"kind\": \"saw_rail\", \"trigger\": \"linked\"", null) + ", "
                + trap("switched", "\"pos\": [12, 5, 12]", "north", "\"kind\": \"steam_vents\", \"trigger\": \"lever\"", null)
                + ", { \"id\": \"lever\", \"type\": \"lever\", \"pos\": [14, 5, 14], \"links\": [\"switched\"] }]");
        ArcaneTrap first = get(runtime, "first");
        ArcaneTrap second = get(runtime, "second");
        ArcaneTrap switched = get(runtime, "switched");
        helper.startSequence()
                .thenExecuteFor(6, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(first.state() == TrapCoreEntity.TELEGRAPH, "la zone n'a pas armé le premier");
                    helper.assertTrue(second.state() == TrapCoreEntity.IDLE, "le second est parti sans délai");
                })
                .thenExecuteFor(22, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(second.state() == TrapCoreEntity.TELEGRAPH || second.fired() > 0,
                            "chaînage absent : " + second.state());
                    helper.assertTrue(switched.state() == TrapCoreEntity.IDLE, "levier pas encore basculé");
                    BlockPos at = bench.at(14, 5, 14);
                    bench.level.setBlock(at, bench.level.getBlockState(at).setValue(LeverBlock.POWERED, true), 2);
                })
                .thenExecuteFor(6, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(switched.state() == TrapCoreEntity.TELEGRAPH, "le levier n'a pas déclenché");
                    finish(helper, bench);
                })
                .thenSucceed();
    }

    /** Désarmement : trois coups sur le noyau, et le piège ne frappe plus. */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "traps")
    public static void hittingTheCoreDisarms(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 26);
        MarkerGameTests.Victim victim = bench.player(5, 5, 5);
        MarkerRuntime runtime = bench.build("[" + trap("rain", "\"box\": { \"min\": [4, 5, 4], \"max\": [6, 5, 6] }", null,
                "\"kind\": \"bolt_rain\", \"trigger\": \"cyclic\", \"cooldown_seconds\": 1", null) + ", "
                + trap("sealed", "\"box\": { \"min\": [10, 5, 10], \"max\": [12, 5, 12] }", null,
                "\"kind\": \"bolt_rain\", \"trigger\": \"plate\", \"disarmable\": false", null) + "]");
        ArcaneTrap rain = get(runtime, "rain");
        ArcaneTrap sealed = get(runtime, "sealed");
        Runnable hit = () -> {
            rain.core().hurt(bench.level.damageSources().playerAttack(victim), 1);
            sealed.core().hurt(bench.level.damageSources().playerAttack(victim), 1);
        };
        helper.startSequence()
                .thenExecute(hit)
                .thenExecuteAfter(ArcaneTrap.DISARM_HITS * 3, hit)
                .thenExecute(() -> helper.assertTrue(rain.state() != TrapCoreEntity.DISARMED, "désarmé trop tôt"))
                .thenExecuteAfter(ArcaneTrap.DISARM_HITS * 3, hit)
                .thenExecute(() -> {
                    helper.assertTrue(rain.state() == TrapCoreEntity.DISARMED, "pas désarmé : " + rain.state());
                    helper.assertTrue(rain.core().state() == TrapCoreEntity.DISARMED, "noyau pas éteint");
                    helper.assertTrue(sealed.state() != TrapCoreEntity.DISARMED, "piège non désarmable désarmé");
                })
                .thenExecuteFor(150, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(rain.fired() == 0 && victim.taken == 0, "un piège désarmé a frappé");
                    finish(helper, bench);
                })
                .thenSucceed();
    }

    /** Groupe d'ennemis vaincu : le piège part quand les ennemis vus autour de lui sont tous morts. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "traps")
    public static void clearedTriggerWaitsForTheGroup(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 27);
        bench.player(2, 5, 2);
        Zombie zombie = EntityType.ZOMBIE.create(bench.level);
        BlockPos at = bench.at(10, 5, 10);
        zombie.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        zombie.setNoAi(true);
        // Sinon disparaît dès qu'un joueur factice d'un autre test est le plus proche : le groupe n'est jamais vu.
        zombie.setPersistenceRequired();
        helper.assertTrue(bench.level.addFreshEntity(zombie), "zombie refusé");
        MarkerRuntime runtime = bench.build("[" + trap("reward", "\"pos\": [8, 5, 8]", null,
                "\"kind\": \"crystal_turret\", \"trigger\": \"cleared\", \"radius\": 6", null) + "]");
        ArcaneTrap trap = get(runtime, "reward");
        helper.startSequence()
                .thenExecuteFor(45, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(trap.state() == TrapCoreEntity.IDLE, "parti avant la mort du groupe");
                    zombie.discard();
                })
                .thenExecuteFor(25, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(trap.state() == TrapCoreEntity.TELEGRAPH, "groupe vaincu ignoré : " + trap.state());
                    finish(helper, bench);
                })
                .thenSucceed();
    }

    /** Entrée de salle : un joueur dans les bornes de la salle arme le piège ; dégâts selon la profondeur, plafonnés. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "traps")
    public static void roomEntryAndDamageCap(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 28);
        AABB room = new AABB(bench.at(0, 0, 0)).expandTowards(15, 15, 7);
        bench.rooms = new MarkerContext.Rooms() {
            @Override
            public AABB box(int index) {
                return room;
            }

            @Override
            public double damage(int index) {
                return 3;
            }
        };
        MarkerGameTests.Victim victim = bench.player(8, 5, 12);
        MarkerRuntime runtime = bench.build("[" + trap("push", "\"pos\": [4, 5, 4]", "east",
                "\"kind\": \"piston_wall\", \"trigger\": \"room\", \"power\": 4, \"once\": true", null) + "]");
        ArcaneTrap push = get(runtime, "push");
        helper.startSequence()
                .thenExecuteFor(10, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(push.state() == TrapCoreEntity.IDLE, "parti hors de la salle");
                    victim.moveTo(bench.at(6, 5, 4).getX() + 0.5, bench.at(6, 5, 4).getY(), bench.at(6, 5, 4).getZ() + 0.5);
                })
                .thenExecuteFor(5 + TrapKind.PISTON_WALL.minTelegraph() + 8, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(push.fired() == 1, "entrée de salle ignorée");
                    helper.assertTrue(victim.taken > 0, "piston sans dégâts");
                    double cap = victim.getMaxHealth() * TrapKind.MAX_HIT_SHARE + 1e-3;
                    helper.assertTrue(victim.taken <= cap, "coup au-delà du plafond : " + victim.taken);
                    finish(helper, bench);
                })
                .thenSucceed();
    }

    /** Sauvegarde et relecture : un piège écrit puis relu garde type, déclencheur, réglages et liens. */
    @GameTest(template = "empty", batch = "traps")
    public static void trapMarkersRoundTrip(GameTestHelper helper) {
        String json = "[" + trap("a", "\"box\": { \"min\": [1, 4, 1], \"max\": [3, 4, 3] }", "south",
                "\"kind\": \"collapse_rift\", \"trigger\": \"proximity\", \"telegraph_seconds\": 2.5, \"power\": 1.5,"
                        + " \"radius\": 5, \"once\": true, \"disarmable\": false", "\"b\"") + ", "
                + trap("b", "\"pos\": [6, 4, 6]", "west", "\"kind\": \"saw_rail\", \"trigger\": \"linked\", \"length\": 7", null)
                + "]";
        List<Marker> read = MarkerParser.parse(JsonParser.parseString(json), "essai");
        List<Marker> again = MarkerParser.parse(MarkerWriter.write(read), "essai");
        helper.assertTrue(read.equals(again), "relecture différente : " + MarkerWriter.write(again));
        Marker a = again.getFirst();
        helper.assertTrue(a.type() == MarkerType.TRAP && "collapse_rift".equals(a.params().text("kind"))
                && a.params().ticks("telegraph_seconds") == 50 && !a.params().bool("disarmable")
                && a.links().equals(List.of("b")), "réglages perdus");
        helper.assertTrue(MarkerValidator.problems("essai", again, 16, 16, 16).isEmpty(), "piège valide refusé");
        List<Marker> bad = MarkerParser.parse(JsonParser.parseString("[" + trap("c", "\"pos\": [1, 4, 1]", null,
                "\"kind\": \"pendulum\"", "\"m\"") + ", { \"id\": \"m\", \"type\": \"mob_spawn\", \"pos\": [2, 4, 2] }]"), "essai");
        helper.assertTrue(!MarkerValidator.problems("essai", bad, 16, 16, 16).isEmpty(), "lien vers un mob accepté");
        boolean refused;
        try {
            MarkerParser.parse(JsonParser.parseString("[" + trap("d", "\"pos\": [1, 4, 1]", null,
                    "\"kind\": \"dragon\"", null) + "]"), "essai");
            refused = false;
        } catch (RuntimeException e) {
            refused = true;
        }
        helper.assertTrue(refused, "type de piège inconnu accepté");
        helper.succeed();
    }

    /** Ancien format : flèches et piques d'avant tournent avec les nouveaux pièges, liés à la même zone. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "traps")
    public static void oldTrapsStillWork(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 29);
        MarkerGameTests.Victim victim = bench.player(8, 5, 8);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "arrows", "type": "arrow_trap", "pos": [1, 6, 2], "facing": "east",
                   "params": { "trigger": "linked", "damage": 2 } },
                 { "id": "spikes", "type": "spike_trap", "box": { "min": [7, 5, 7], "max": [9, 5, 9] }, "params": { "trigger": "linked" } },
                 { "id": "zone", "type": "trigger_zone", "box": { "min": [7, 5, 7], "max": [9, 5, 9] },
                   "links": ["arrows", "spikes", "vents"] },
                 { "id": "vents", "type": "trap", "pos": [8, 5, 12], "facing": "north",
                   "params": { "kind": "steam_vents", "trigger": "linked" } }]""");
        helper.assertTrue(runtime.mechanism(0, "arrows", ArrowTrap.class).isPresent(), "flèches non construites");
        SpikeTrap spikes = runtime.mechanism(0, "spikes", SpikeTrap.class).orElseThrow();
        ArcaneTrap vents = get(runtime, "vents");
        helper.startSequence()
                .thenExecuteFor(60, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(spikes.fired() >= 1, "piques d'avant muettes");
                    helper.assertTrue(vents.fired() == 1, "nouveau piège non déclenché");
                    helper.assertTrue(victim.taken > 0, "aucun dégât");
                    finish(helper, bench);
                })
                .thenSucceed();
    }

    /** Essai de l'éditeur : le piège se montre, personne n'est blessé, tout est retiré à la fin. */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "traps")
    public static void editorPreviewHurtsNobodyAndCleansUp(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 30);
        MarkerGameTests.Victim victim = bench.player(5, 5, 5);
        List<Marker> markers = MarkerParser.parse(JsonParser.parseString("[" + trap("grind",
                "\"box\": { \"min\": [4, 5, 4], \"max\": [6, 5, 6] }", null, "\"kind\": \"gear_grinder\", \"trigger\": \"plate\"", null) + "]"), "essai");
        List<InstanceMarkers.Placed> placed = markers.stream()
                .map(m -> InstanceMarkers.Placed.of(0, m.translate(new com.arcadia.dungeon.core.grid.BlockPoint(
                        bench.origin.getX(), bench.origin.getY(), bench.origin.getZ()))))
                .toList();
        helper.assertTrue(TrapPreviews.start(victim, bench.level, placed, "grind"), "essai refusé");
        helper.assertTrue(!TrapPreviews.start(victim, bench.level, placed, "absent"), "piège absent accepté");
        helper.assertTrue(TrapPreviews.start(victim, bench.level, placed, "grind"), "essai relancé refusé");
        helper.startSequence()
                .thenExecuteFor(TrapKind.GEAR_GRINDER.minTelegraph() + 30, TrapPreviews::tick)
                .thenExecute(() -> {
                    List<com.arcadia.dungeon.marker.ArcaneTrap> traps = TrapPreviews.traps(victim.getUUID());
                    helper.assertTrue(!traps.isEmpty() && traps.getFirst().strike().hitsDealt() > 0,
                            "l'essai n'a rien montré");
                    helper.assertTrue(victim.taken == 0, "l'essai a blessé");
                })
                .thenExecuteFor(200, TrapPreviews::tick)
                .thenExecute(() -> {
                    helper.assertTrue(TrapPreviews.traps(victim.getUUID()).isEmpty(), "essai jamais fini");
                    helper.assertTrue(bench.level.getEntitiesOfClass(TrapCoreEntity.class, bench.area().inflate(4)).isEmpty(),
                            "noyau d'essai resté");
                    bench.release();
                })
                .thenSucceed();
    }
}
