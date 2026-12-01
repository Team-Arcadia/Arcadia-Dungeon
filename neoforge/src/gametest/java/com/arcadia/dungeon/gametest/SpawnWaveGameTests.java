package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.marker.MarkerContext;
import com.arcadia.dungeon.marker.MarkerRuntime;
import com.arcadia.dungeon.marker.SpawnCatalog;
import com.arcadia.dungeon.marker.SpawnPreviews;
import com.arcadia.dungeon.marker.WaveTrigger;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

/**
 * Apparition des ennemis configurée depuis l'éditeur ({@code wave_trigger} enrichi) : ancien marqueur inchangé, vagues
 * au pourcentage de morts et au délai, flux continu (cadence, plafond, total), déclencheurs salle, levier et ennemis
 * morts, enchaînement de vagues, mise à l'échelle, zone au sol, essai de l'éditeur sans dégâts et nettoyé.
 * Espace {@code arcadia_dungeon_spawnwaves} : {@code -Pgametests=spawnwaves}.
 */
@GameTestHolder(ArcadiaDungeon.MOD_ID + "_spawnwaves")
@PrefixGameTestTemplate(false)
public final class SpawnWaveGameTests {

    private SpawnWaveGameTests() {}

    /** Puits de test : de vrais zombies sans IA, suivis ; l'ancien chemin est seulement noté. */
    static final class Sink implements MarkerContext.WaveSink {
        final ServerLevel level;
        final List<Mob> mobs = new ArrayList<>();
        final List<String> calls = new ArrayList<>();
        int players = 1;

        Sink(ServerLevel level) {
            this.level = level;
        }

        @Override
        public int spawn(int room, String entity, List<BlockPos> at, int count) {
            calls.add("legacy " + entity + " x" + count + " " + at);
            return count;
        }

        @Override
        public Mob spawnOne(int room, String entity, BlockPos at, int level, boolean depth) {
            calls.add(entity + "@" + level + (depth ? " depth" : ""));
            Zombie zombie = EntityType.ZOMBIE.create(this.level);
            zombie.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            zombie.setNoAi(true);
            zombie.setPersistenceRequired();
            this.level.addFreshEntity(zombie);
            mobs.add(zombie);
            return zombie;
        }

        @Override
        public int players() {
            return players;
        }

        long living() {
            return mobs.stream().filter(m -> m.isAlive() && !m.isRemoved()).count();
        }

        void killAll() {
            mobs.forEach(m -> {
                if (m.isAlive()) {
                    m.kill();
                }
            });
        }

        void release() {
            mobs.forEach(Entity::discard);
        }
    }

    private static Sink bench(MarkerBench bench) {
        Sink sink = new Sink(bench.level);
        bench.waves = sink;
        AABB room = bench.area();
        bench.rooms = new MarkerContext.Rooms() {
            @Override
            public AABB box(int index) {
                return room;
            }

            @Override
            public double damage(int index) {
                return 1;
            }
        };
        return sink;
    }

    private static void end(GameTestHelper helper, MarkerBench bench, Sink sink) {
        sink.release();
        bench.release();
        helper.succeed();
    }

    /** Ancien marqueur, ancien kit : une vague par l'ancien chemin, aux points liés, une seule fois. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "spawnwaves")
    public static void oldWaveTriggerIsUnchanged(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 60);
        Sink sink = bench(bench);
        bench.player(2, 5, 2);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "zone", "type": "trigger_zone", "box": { "min": [1, 5, 1], "max": [3, 6, 3] },
                   "params": { "once": false, "cooldown_seconds": 0.25 }, "links": ["wave"] },
                 { "id": "a", "type": "mob_spawn", "pos": [10, 5, 10] },
                 { "id": "wave", "type": "wave_trigger", "pos": [11, 5, 12],
                   "params": { "group": "minecraft:skeleton", "count": 4 }, "links": ["a"] }]""");
        WaveTrigger wave = runtime.mechanism(0, "wave", WaveTrigger.class).orElseThrow();
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN * 6, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(wave.plan().legacy(), "plan nouveau pour un ancien marqueur");
                    String expected = "legacy minecraft:skeleton x4 " + List.of(bench.at(10, 5, 10));
                    helper.assertTrue(sink.calls.equals(List.of(expected)), "appels : " + sink.calls);
                    helper.assertTrue(wave.state() == WaveTrigger.DONE && wave.spawned() == 4, "vague non finie");
                    end(helper, bench, sink);
                })
                .thenSucceed();
    }

    /** Vagues : la suivante quand 100 % de la précédente est morte ; à la fin, la vague liée part (mort d'un groupe). */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "spawnwaves")
    public static void wavesFollowKillsThenChain(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 61);
        Sink sink = bench(bench);
        bench.player(8, 5, 8);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "w", "type": "wave_trigger", "pos": [4, 5, 4], "links": ["after"],
                   "params": { "trigger": "room", "mode": "waves", "waves": 3,
                               "entries": [{ "entity": "minecraft:zombie", "count": 2, "level": 2 }] } },
                 { "id": "after", "type": "wave_trigger", "pos": [12, 5, 12],
                   "params": { "trigger": "cleared", "entries": [{ "entity": "minecraft:husk", "count": 1 }] } }]""");
        WaveTrigger wave = runtime.mechanism(0, "w", WaveTrigger.class).orElseThrow();
        WaveTrigger after = runtime.mechanism(0, "after", WaveTrigger.class).orElseThrow();
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN + 1, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(wave.wave() == 1 && sink.living() == 2, "vague 1 : " + wave.wave() + " / " + sink.living());
                    helper.assertTrue(sink.calls.getFirst().equals("minecraft:zombie@2"), "niveau : " + sink.calls);
                    helper.assertTrue(after.state() == WaveTrigger.IDLE, "la vague liée attend");
                })
                .thenExecuteFor(MarkerRuntime.SCAN * 4, runtime::tick)
                .thenExecute(() -> helper.assertTrue(wave.wave() == 1, "vague 2 sans mort"))
                .thenExecute(sink::killAll)
                .thenExecuteFor(MarkerRuntime.SCAN + 1, runtime::tick)
                .thenExecute(() -> helper.assertTrue(wave.wave() == 2, "vague 2 attendue, " + wave.wave()))
                .thenExecute(sink::killAll)
                .thenExecuteFor(MarkerRuntime.SCAN + 1, runtime::tick)
                .thenExecute(() -> helper.assertTrue(wave.wave() == 3 && wave.spawned() == 6, "vague 3 attendue"))
                .thenExecute(sink::killAll)
                .thenExecuteFor(MarkerRuntime.SCAN * 2 + 1, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(wave.state() == WaveTrigger.DONE, "vagues non finies");
                    helper.assertTrue(after.hasFired() && sink.calls.contains("minecraft:husk@1"), "vague liée : " + sink.calls);
                    end(helper, bench, sink);
                })
                .thenSucceed();
    }

    /** Vagues au délai : la suivante part au bout de wave_delay_seconds, même sans mort. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "spawnwaves")
    public static void wavesFollowTheDelay(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 62);
        Sink sink = bench(bench);
        bench.player(8, 5, 8);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "w", "type": "wave_trigger", "pos": [4, 5, 4],
                   "params": { "trigger": "room", "mode": "waves", "waves": 2, "next_at_percent": 0,
                               "wave_delay_seconds": 1, "count": 2 } }]""");
        WaveTrigger wave = runtime.mechanism(0, "w", WaveTrigger.class).orElseThrow();
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN + 1, runtime::tick)
                .thenExecute(() -> helper.assertTrue(wave.wave() == 1, "vague 1"))
                .thenExecuteFor(24, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(wave.wave() == 2 && sink.living() == 4, "vague 2 au délai : " + wave.wave());
                    end(helper, bench, sink);
                })
                .thenSucceed();
    }

    /** Flux continu : un mob à la cadence, jamais plus que le plafond vivant, arrêt au total. */
    @GameTest(template = "empty", timeoutTicks = 400, batch = "spawnwaves")
    public static void continuousKeepsCadenceCapAndTotal(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 63);
        Sink sink = bench(bench);
        bench.player(8, 5, 8);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "w", "type": "wave_trigger", "pos": [4, 5, 4],
                   "params": { "trigger": "room", "mode": "continuous", "interval_seconds": 0.5, "max_alive": 3,
                               "total": 5, "entries": [{ "entity": "minecraft:zombie" }, { "entity": "minecraft:husk" }] } }]""");
        WaveTrigger wave = runtime.mechanism(0, "w", WaveTrigger.class).orElseThrow();
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN, runtime::tick)
                .thenExecute(() -> helper.assertTrue(wave.spawned() == 1, "premier mob tout de suite : " + wave.spawned()))
                .thenExecuteFor(12, runtime::tick)
                .thenExecute(() -> helper.assertTrue(wave.spawned() == 2, "cadence : " + wave.spawned()))
                .thenExecuteFor(60, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(wave.spawned() == 3 && sink.living() == 3, "plafond : " + wave.spawned());
                    helper.assertTrue(sink.calls.subList(0, 2).equals(List.of("minecraft:zombie@1", "minecraft:husk@1")),
                            "rotation : " + sink.calls);
                })
                .thenExecute(sink::killAll)
                .thenExecuteFor(40, runtime::tick)
                .thenExecute(() -> helper.assertTrue(wave.spawned() == 5, "total : " + wave.spawned()))
                .thenExecuteFor(40, runtime::tick)
                .thenExecute(() -> helper.assertTrue(wave.spawned() == 5, "au-delà du total"))
                .thenExecute(sink::killAll)
                .thenExecuteFor(MarkerRuntime.SCAN * 2, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(wave.state() == WaveTrigger.DONE, "flux non fini");
                    end(helper, bench, sink);
                })
                .thenSucceed();
    }

    /** Déclencheurs : levier lié (trigger: lever) et ennemis de la salle tous morts (trigger: cleared). */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "spawnwaves")
    public static void leverAndClearedTriggers(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 64);
        Sink sink = bench(bench);
        bench.player(1, 5, 1);
        Zombie guard = EntityType.ZOMBIE.create(bench.level);
        BlockPos g = bench.at(12, 5, 4);
        guard.moveTo(g.getX() + 0.5, g.getY(), g.getZ() + 0.5, 0, 0);
        guard.setNoAi(true);
        guard.setPersistenceRequired();
        bench.level.addFreshEntity(guard);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "lever", "type": "lever", "pos": [2, 5, 2], "facing": "up", "links": ["by_lever"] },
                 { "id": "by_lever", "type": "wave_trigger", "pos": [6, 5, 6], "params": { "trigger": "lever", "count": 1 } },
                 { "id": "by_clear", "type": "wave_trigger", "pos": [10, 5, 10], "params": { "trigger": "cleared", "count": 2 } }]""");
        WaveTrigger lever = runtime.mechanism(0, "by_lever", WaveTrigger.class).orElseThrow();
        WaveTrigger cleared = runtime.mechanism(0, "by_clear", WaveTrigger.class).orElseThrow();
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN * 6, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(!lever.hasFired() && !cleared.hasFired(), "parti trop tôt");
                    bench.set(2, 5, 2, bench.state(2, 5, 2).setValue(LeverBlock.POWERED, true));
                })
                .thenExecuteFor(MarkerRuntime.SCAN * 2, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(lever.hasFired() && sink.living() == 1, "le levier n'a rien lancé");
                    helper.assertTrue(!cleared.hasFired(), "salle pas encore vidée");
                    // Tous les ennemis de la salle meurent : le garde et le mob du levier.
                    guard.kill();
                    sink.killAll();
                })
                .thenExecuteFor(MarkerRuntime.SCAN * 6, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(cleared.hasFired(), "la salle vidée n'a rien lancé");
                    guard.discard();
                    end(helper, bench, sink);
                })
                .thenSucceed();
    }

    /** Échelle : nombre par joueur en plus, profondeur transmise ; zone au sol, jamais dans un bloc plein. */
    @GameTest(template = "empty", timeoutTicks = 200, batch = "spawnwaves")
    public static void scalingAndGroundZone(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 65);
        Sink sink = bench(bench);
        sink.players = 3;
        bench.player(8, 5, 8);
        for (int x = 3; x <= 6; x++) {
            bench.set(x, 5, 3, Blocks.STONE.defaultBlockState());
            bench.set(x, 6, 3, Blocks.STONE.defaultBlockState());
        }
        MarkerRuntime runtime = bench.build("""
                [{ "id": "w", "type": "wave_trigger", "box": { "min": [3, 5, 3], "max": [6, 5, 6] },
                   "params": { "trigger": "room", "count": 2, "per_player": 0.5, "depth_scaling": true } }]""");
        helper.startSequence()
                .thenExecuteFor(MarkerRuntime.SCAN + 1, runtime::tick)
                .thenExecute(() -> {
                    helper.assertTrue(sink.mobs.size() == 4, "2 x (1 + 0,5 x 2) = 4, reçu " + sink.mobs.size());
                    helper.assertTrue(sink.calls.stream().allMatch(c -> c.endsWith(" depth")), "profondeur : " + sink.calls);
                    for (Mob mob : sink.mobs) {
                        BlockPos at = mob.blockPosition();
                        BlockPos local = at.subtract(bench.origin);
                        helper.assertTrue(local.getX() >= 3 && local.getX() <= 6 && local.getZ() >= 4 && local.getZ() <= 6,
                                "hors zone ou dans le mur : " + local);
                        helper.assertTrue(local.getY() == 5, "pas au sol : " + local);
                    }
                    end(helper, bench, sink);
                })
                .thenSucceed();
    }

    /** Le serveur n'accepte que les monstres du mod ou de Minecraft, hors boss. */
    @GameTest(template = "empty", timeoutTicks = 20, batch = "spawnwaves")
    public static void onlyAllowedEnemies(GameTestHelper helper) {
        helper.assertTrue(SpawnCatalog.allowed("minecraft:zombie"), "zombie");
        helper.assertTrue(SpawnCatalog.allowed(ArcadiaDungeon.MOD_ID + ":sanctum_soldier"), "soldat du mod");
        helper.assertFalse(SpawnCatalog.allowed("minecraft:wither"), "boss vanilla");
        helper.assertFalse(SpawnCatalog.allowed(ArcadiaDungeon.MOD_ID + ":sanctum_regent"), "boss du mod");
        helper.assertFalse(SpawnCatalog.allowed("minecraft:pig"), "pas un monstre");
        helper.assertFalse(SpawnCatalog.allowed("minecraft:not_there"), "inconnu");
        helper.assertTrue(SpawnCatalog.ids().contains("minecraft:skeleton"), "liste");
        helper.succeed();
    }

    /** Essai de l'éditeur : vagues jouées, mobs inoffensifs, tout retiré à l'arrêt comme à la fin. */
    @GameTest(template = "empty", timeoutTicks = 300, batch = "spawnwaves")
    public static void editorTestIsHarmlessAndCleaned(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 66);
        MarkerGameTests.Victim victim = bench.player(8, 5, 8);
        List<Marker> markers = MarkerParser.parse(JsonParser.parseString("""
                [{ "id": "w", "type": "wave_trigger", "box": { "min": [3, 5, 3], "max": [12, 5, 12] },
                   "params": { "trigger": "room", "mode": "waves", "waves": 2,
                               "entries": [{ "entity": "minecraft:zombie", "count": 3 }] } }]"""), "banc");
        BlockPoint offset = new BlockPoint(bench.origin.getX(), bench.origin.getY(), bench.origin.getZ());
        List<InstanceMarkers.Placed> placed = markers.stream()
                .map(m -> InstanceMarkers.Placed.of(0, m.translate(offset))).toList();
        helper.assertTrue(SpawnPreviews.start(victim, bench.level, placed, "w"), "essai refusé");
        List<Mob> seen = new ArrayList<>();
        helper.startSequence()
                .thenExecute(() -> {
                    helper.assertTrue(SpawnPreviews.mobs(victim.getUUID()) == 3, "3 mobs : " + SpawnPreviews.mobs(victim.getUUID()));
                    seen.addAll(SpawnPreviews.mobList(victim.getUUID()));
                    helper.assertTrue(seen.stream().allMatch(SpawnPreviews::marked), "mob d'essai sans marque");
                    Mob mob = seen.getFirst();
                    // Le coup d'un mob d'essai est annulé par l'événement de dégâts.
                    LivingIncomingDamageEvent hit = NeoForge.EVENT_BUS.post(new LivingIncomingDamageEvent(victim,
                            new DamageContainer(bench.level.damageSources().mobAttack(mob), 6)));
                    helper.assertTrue(hit.isCanceled(), "le coup d'un mob d'essai passe");
                    seen.forEach(Mob::kill);
                })
                .thenExecuteFor(MarkerRuntime.SCAN * 3, () -> { })
                .thenExecute(() -> {
                    List<WaveTrigger> waves = SpawnPreviews.waves(victim.getUUID());
                    helper.assertTrue(!waves.isEmpty() && waves.getFirst().wave() == 2, "vague 2 de l'essai");
                })
                .thenExecute(() -> {
                    seen.clear();
                    seen.addAll(SpawnPreviews.mobList(victim.getUUID()));
                    helper.assertTrue(seen.size() == 6, "deux vagues de 3 : " + seen.size());
                    SpawnPreviews.stop(victim.getUUID());
                })
                .thenExecute(() -> {
                    long left = seen.stream().filter(m -> !m.isRemoved()).count();
                    helper.assertTrue(left == 0, "mobs d'essai restés : " + left);
                    helper.assertTrue(SpawnPreviews.active() == 0, "essai encore actif");
                    bench.release();
                })
                .thenSucceed();
    }

    /** Vague en attente de son déclencheur, joueurs présents : le tick n'alloue pas. */
    @GameTest(template = "empty", timeoutTicks = 100, batch = "spawnwaves")
    public static void idleWaveTickDoesNotAllocate(GameTestHelper helper) {
        MarkerBench bench = new MarkerBench(helper, 67);
        Sink sink = bench(bench);
        bench.player(8, 5, 8);
        MarkerRuntime runtime = bench.build("""
                [{ "id": "lever", "type": "lever", "pos": [2, 5, 2], "facing": "up", "links": ["w"] },
                 { "id": "w", "type": "wave_trigger", "box": { "min": [3, 5, 3], "max": [6, 5, 6] },
                   "params": { "trigger": "lever", "mode": "continuous", "max_alive": 2 } }]""");
        com.sun.management.ThreadMXBean bean = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
        for (int i = 0; i < 200; i++) {
            runtime.tick();
        }
        long thread = Thread.currentThread().threadId();
        long before = bean.getThreadAllocatedBytes(thread);
        for (int i = 0; i < 1000; i++) {
            runtime.tick();
        }
        long allocated = bean.getThreadAllocatedBytes(thread) - before;
        helper.assertTrue(allocated < 32 * 1024, "le tick des vagues a alloué " + allocated + " octets");
        end(helper, bench, sink);
    }
}
