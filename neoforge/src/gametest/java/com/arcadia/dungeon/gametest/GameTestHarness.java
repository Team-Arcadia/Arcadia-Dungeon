package com.arcadia.dungeon.gametest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.world.BuildBudget;
import com.arcadia.dungeon.world.InstanceChunks;
import com.arcadia.dungeon.world.WorldWork;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.concurrent.locks.LockSupport;

/**
 * Cadre commun des GameTests : ce qui rend leur résultat indépendant de la vitesse de la machine.
 * <p>
 * Le serveur de tests enchaîne les ticks sans attendre (plusieurs milliers par seconde à vide), alors que le mod
 * compte son travail lourd en temps réel : budgets en millisecondes par tick, chunks chargés par d'autres threads. Un
 * délai de test compté en ticks ne mesurait donc rien de fixe (la même construction prenait 175 ticks ou 1130 selon la
 * charge de la machine). Trois réglages, sur le serveur de tests seulement et hors banc de charge :
 * <ul>
 * <li>tant qu'un travail sur le monde est en file ({@link WorldWork}), un tick dure au moins {@link #WORK_TICK_NANOS} :
 * un délai en ticks redevient un temps réel minimal, et les tâches de chunks du jeu passent pendant l'attente ;</li>
 * <li>le budget d'apparitions partagé entre toutes les parties d'un même tick (nombre et temps) est levé : les tests
 * d'un lot tournent en parallèle dans le même tick et se prenaient ce budget les uns aux autres ;</li>
 * <li>{@link #awaitEntities} : un banc d'essai attend que le jeu ait confirmé ses chunks avant d'y poser des
 * entités.</li>
 * </ul>
 */
@EventBusSubscriber(modid = ArcadiaDungeon.MOD_ID)
public final class GameTestHarness {

    /** Durée minimale d'un tick tant qu'un travail sur le monde attend (un vrai tick dure 50 ms). */
    private static final long WORK_TICK_NANOS = 5_000_000L;
    /** Au-delà, un chunk forcé jamais confirmé est une vraie panne : le test échoue avec ce message. */
    private static final long CHUNK_WAIT_NANOS = 30_000_000_000L;
    /** Banc de charge ({@code -Pgametests=bench}) : il mesure les vrais budgets et les vrais ticks. */
    private static final boolean BENCH = Boolean.getBoolean("arcadia_dungeon.probe");

    private static long tickStart;

    private GameTestHarness() {}

    private static boolean active(MinecraftServer server) {
        return server instanceof GameTestServer && !BENCH;
    }

    @SubscribeEvent
    public static void starting(ServerAboutToStartEvent event) {
        if (active(event.getServer())) {
            BuildBudget.mobsPerServerTick(256);
            BuildBudget.mobTickNanos(Long.MAX_VALUE);
            ArcadiaDungeon.LOGGER.info("GameTests : ticks liés au temps réel pendant le travail sur le monde,"
                    + " budget d'apparitions partagé levé");
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void tickStarts(ServerTickEvent.Pre event) {
        tickStart = System.nanoTime();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void tickEnds(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (!active(server) || WorldWork.idle()) {
            return;
        }
        long end = tickStart + WORK_TICK_NANOS;
        while (System.nanoTime() < end) {
            boolean ran = false;
            for (ServerLevel level : server.getAllLevels()) {
                ran |= level.getChunkSource().pollTask();
            }
            if (!ran) {
                LockSupport.parkNanos(100_000L);
            }
        }
    }

    /**
     * Attend que le jeu ait confirmé les chunks de cette boîte comme animés. Un chunk forcé est lisible tout de suite,
     * mais ses entités restent cachées (ajoutées, invisibles aux recherches) tant que ses voisins ne sont pas chargés
     * par les autres threads : un test qui compte des entités quelques ticks après les avoir posées dépendait de
     * cette course. Les tâches de chunks du jeu sont exécutées ici, comme pendant un chargement bloquant.
     */
    static void awaitEntities(ServerLevel level, BoundingBox box) {
        long end = System.nanoTime() + CHUNK_WAIT_NANOS;
        for (long chunk : InstanceChunks.chunksOf(box)) {
            ChunkPos pos = new ChunkPos(chunk);
            while (!level.isNaturalSpawningAllowed(pos)) {
                if (System.nanoTime() > end) {
                    throw new IllegalStateException("chunk " + pos + " toujours pas animé après 30 s");
                }
                if (!level.getChunkSource().pollTask()) {
                    LockSupport.parkNanos(100_000L);
                }
            }
        }
    }
}
