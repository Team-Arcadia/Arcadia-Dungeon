package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.entity.TrapCoreEntity;
import com.arcadia.dungeon.entity.TurretEntity;
import com.arcadia.dungeon.entity.enemy.BoltEntity;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Relevé par tick du banc de charge : temps du tick entier (du premier écouteur Pre au dernier Post), temps et
 * allocations du mod par sous-système (sonde {@link Probe}), allocations du thread serveur. Les entités du mod sont
 * mesurées entre {@link EntityTickEvent.Pre} et {@link EntityTickEvent.Post} : leur tick entier, vanilla compris.
 */
final class PerfSampler {

    static final int PARTS = Probe.Part.values().length;
    private static final AtomicBoolean HOOKED = new AtomicBoolean();
    private static final Map<EntityType<?>, Probe.Site> SITES = new IdentityHashMap<>();
    /** Jetons de la sonde ouverts par entité (une entité ne se tique pas dans son propre tick). */
    private static final Map<Entity, Integer> OPEN = new IdentityHashMap<>();

    /** Un tick relevé. */
    record Tick(long wallNanos, long modNanos, long[] partNanos, long modBytes, long threadBytes, long blockNanos,
                Probe.Site blockSite, boolean gc, int unloads, int held, long gcMillis) {}

    /** Relevés d'un scénario. */
    static final class Recorder {
        final String name;
        final List<Tick> ticks = new ArrayList<>();
        long longestBlock;
        Probe.Site longestSite;
        Probe.Site longestOuter;
        final long[] siteNanos = new long[Probe.Site.values().length];
        final long[] siteCalls = new long[Probe.Site.values().length];
        final long[] siteMax = new long[Probe.Site.values().length];
        /** Constats du scénario (comptes du monde, fuites), recopiés dans le rapport. */
        final List<String> notes = new ArrayList<>();

        Recorder(String name) {
            this.name = name;
        }
    }

    private static Recorder current;
    private static long tickStart;
    private static long threadBytesStart;
    private static long gcStart;
    private static long gcTimeStart;
    /** Chunks déchargés par le jeu pendant le tick (fin d'un pic : chunks rendus, joueurs partis). */
    private static int unloads;
    private static final com.sun.management.ThreadMXBean MX =
            (com.sun.management.ThreadMXBean) java.lang.management.ManagementFactory.getThreadMXBean();

    private PerfSampler() {}

    static void hook() {
        if (!HOOKED.compareAndSet(false, true)) {
            return;
        }
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ServerTickEvent.Pre.class, event -> {
            // Thread serveur compté ; une pile restée ouverte par une exception est vidée à chaque tick.
            Probe.arm(Thread.currentThread());
            PerfStacks.start(Thread.currentThread());
            OPEN.clear();
            tickStart = System.nanoTime();
            threadBytesStart = MX.getCurrentThreadAllocatedBytes();
            gcStart = collections();
            gcTimeStart = collectionMillis();
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Unload event) -> {
            if (!event.getLevel().isClientSide()) {
                unloads++;
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerTickEvent.Post.class, event -> endTick());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, EntityTickEvent.Pre.class, event -> {
            Probe.Site site = siteOf(event.getEntity());
            if (site != null && !event.getEntity().level().isClientSide()) {
                OPEN.put(event.getEntity(), Probe.enter(site));
            }
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityTickEvent.Post.class, event -> {
            Integer token = OPEN.remove(event.getEntity());
            if (token != null) {
                Probe.exit(token);
            }
        });
    }

    static Probe.Site siteOf(Entity entity) {
        return SITES.computeIfAbsent(entity.getType(), type -> {
            if (!BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals(ArcadiaDungeon.MOD_ID)) {
                return null;
            }
            if (entity instanceof EnemyEntity) {
                return Probe.Site.ENTITY_ENEMY;
            }
            if (entity instanceof BoltEntity || entity instanceof HazardEntity) {
                return Probe.Site.ENTITY_PROJECTILE;
            }
            if (entity instanceof FamiliarEntity) {
                return Probe.Site.ENTITY_FAMILIAR;
            }
            if (entity instanceof TrapCoreEntity) {
                return Probe.Site.ENTITY_TRAP;
            }
            if (entity instanceof TurretEntity) {
                return Probe.Site.ENTITY_TURRET;
            }
            return entity instanceof SanctuaryNpc ? Probe.Site.ENTITY_NPC : Probe.Site.ENTITY_OTHER;
        });
    }

    private static void endTick() {
        long wall = System.nanoTime() - tickStart;
        long threadBytes = MX.getCurrentThreadAllocatedBytes() - threadBytesStart;
        long[] nanos = new long[PARTS];
        long[] bytes = new long[PARTS];
        Probe.Site blockSite = Probe.drainTick(nanos, bytes);
        boolean gc = collections() != gcStart;
        int unloaded = unloads;
        unloads = 0;
        Recorder recorder = current;
        if (recorder == null || tickStart == 0) {
            PerfStacks.endTick("", 0, 0, 0);
            return;
        }
        PerfStacks.endTick(recorder.name, recorder.ticks.size(), Probe.lastTickBlock() / 1e6, wall / 1e6);
        long mod = 0;
        long modBytes = 0;
        for (int i = 0; i < PARTS; i++) {
            mod += nanos[i];
            modBytes += bytes[i];
        }
        recorder.ticks.add(new Tick(wall, mod, nanos, modBytes, threadBytes, Probe.lastTickBlock(), blockSite, gc,
                unloaded, com.arcadia.dungeon.world.InstanceChunks.heldChunks(), collectionMillis() - gcTimeStart));
    }

    /** Collections du ramasse-miettes depuis le lancement (toutes générations). */
    private static long collections() {
        long count = 0;
        for (var bean : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) {
            count += Math.max(0, bean.getCollectionCount());
        }
        return count;
    }

    /** Temps passé par le ramasse-miettes depuis le lancement, en ms (toutes générations). */
    private static long collectionMillis() {
        long millis = 0;
        for (var bean : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) {
            millis += Math.max(0, bean.getCollectionTime());
        }
        return millis;
    }

    /** Commence un scénario : les relevés suivants lui reviennent. */
    static Recorder begin(String name) {
        Recorder recorder = new Recorder(name);
        Probe.resetSites();
        current = recorder;
        return recorder;
    }

    /** Termine le scénario en cours et y garde le détail par point d'entrée. */
    static Recorder end() {
        Recorder recorder = current;
        current = null;
        if (recorder != null) {
            recorder.longestBlock = Probe.longestBlock();
            recorder.longestSite = Probe.longestBlockSite();
            recorder.longestOuter = Probe.longestBlockOuter();
            for (Probe.Site site : Probe.Site.values()) {
                recorder.siteNanos[site.ordinal()] = Probe.siteNanos(site);
                recorder.siteCalls[site.ordinal()] = Probe.siteCalls(site);
                recorder.siteMax[site.ordinal()] = Probe.siteMax(site);
            }
        }
        return recorder;
    }

    /** Appel direct du banc à une opération du mod (commande d'un joueur ou d'un opérateur), compté au mod. */
    static <T> T command(Probe.Site site, java.util.function.Supplier<T> call) {
        int token = Probe.enter(site);
        try {
            return call.get();
        } finally {
            Probe.exit(token);
        }
    }
}
