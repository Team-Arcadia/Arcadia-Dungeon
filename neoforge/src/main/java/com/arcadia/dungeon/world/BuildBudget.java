package com.arcadia.dungeon.world;

import com.arcadia.dungeon.server.ServerSettings;

/**
 * Budgets du travail lourd sur le thread serveur (pose, nettoyage, apparitions, recherches de chemin). Les temps par
 * tick viennent des réglages serveur ({@code [performance]} : {@code buildBudgetMs}, {@code cleanBudgetMs}) ; les
 * autres valeurs sont internes. Les valeurs hors bornes sont ramenées dans les bornes.
 */
public final class BuildBudget {

    /** Budget imposé (tests, bancs) ; {@code -1} : réglage serveur. */
    private static volatile long tickNanosOverride = -1;
    private static volatile int checkEvery = 64;
    private static volatile int chunkWaitTicks = 20 * 60;
    private static volatile int maxBuildTicks = 20 * 180;
    private static volatile int mistWaitTicks = 180;
    private static volatile int mobsPerTick = 5;
    private static volatile int mobsPerServerTick = 6;
    private static volatile long mobTickNanos = 2_000_000L;
    private static volatile int repathTicks = 10;

    private BuildBudget() {}

    /** Temps de construction par tick, toutes constructions confondues (réglage {@code buildBudgetMs}, 3 ms). */
    public static long tickNanos() {
        long forced = tickNanosOverride;
        return forced > 0 ? forced : ServerSettings.buildBudgetMs() * 1_000_000L;
    }

    /** Temps de nettoyage par tick, tous nettoyages et rendus de chunks confondus (réglage {@code cleanBudgetMs}). */
    public static long cleanTickNanos() {
        long forced = tickNanosOverride;
        return forced > 0 ? forced : ServerSettings.cleanBudgetMs() * 1_000_000L;
    }

    /** Impose un budget (construction et nettoyage), borné ; {@link #useSettings()} revient aux réglages. */
    public static void tickMillis(double millis) {
        tickNanosOverride = (long) (Math.clamp(millis, 0.25, 50.0) * 1_000_000L);
    }

    public static void useSettings() {
        tickNanosOverride = -1;
    }

    /** Nombre d'opérations entre deux lectures de l'horloge. */
    public static int checkEvery() {
        return checkEvery;
    }

    public static void checkEvery(int operations) {
        checkEvery = Math.clamp(operations, 1, 4096);
    }

    /** Attente maximale du chargement des chunks avant d'abandonner une construction. */
    public static int chunkWaitTicks() {
        return chunkWaitTicks;
    }

    public static void chunkWaitTicks(int ticks) {
        chunkWaitTicks = Math.clamp(ticks, 20, 20 * 600);
    }

    /** Durée maximale d'une construction de donjon (chargement compris) avant échec. */
    public static int maxBuildTicks() {
        return maxBuildTicks;
    }

    public static void maxBuildTicks(int ticks) {
        maxBuildTicks = Math.clamp(ticks, 20 * 10, 20 * 1800);
    }

    /** Attente maximale de la salle de brume après la montée de la brume (la cinématique tient 200 ticks). */
    public static int mistWaitTicks() {
        return mistWaitTicks;
    }

    public static void mistWaitTicks(int ticks) {
        mistWaitTicks = Math.clamp(ticks, 0, 200);
    }

    /** Mobs d'une salle posés par tick. */
    public static int mobsPerTick() {
        return mobsPerTick;
    }

    public static void mobsPerTick(int mobs) {
        mobsPerTick = Math.clamp(mobs, 1, 64);
    }

    /**
     * Mobs posés par tick toutes parties confondues (salles découvertes, renforts du boss) : au-delà, ils attendent le
     * tick suivant dans la file de leur partie.
     */
    public static int mobsPerServerTick() {
        return mobsPerServerTick;
    }

    public static void mobsPerServerTick(int mobs) {
        mobsPerServerTick = Math.clamp(mobs, 1, 256);
    }

    /**
     * Temps d'apparitions par tick, toutes parties confondues, compté depuis la première du tick (2 ms) : au-delà,
     * les mobs suivants attendent le tick suivant.
     */
    public static long mobTickNanos() {
        return mobTickNanos;
    }

    /** Impose ce temps (tests : un temps sans limite rend les apparitions indépendantes de l'horloge). */
    public static void mobTickNanos(long nanos) {
        mobTickNanos = Math.max(100_000L, nanos);
    }

    /** Intervalle de recherche de chemin d'un ennemi (décalé par entité). */
    public static int repathTicks() {
        return repathTicks;
    }

    public static void repathTicks(int ticks) {
        repathTicks = Math.clamp(ticks, 2, 40);
    }
}
