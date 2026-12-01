package com.arcadia.dungeon.world;

/**
 * Budgets du travail lourd sur le thread serveur (pose, nettoyage, apparitions, recherches de chemin). Modifiables à
 * chaud (fichier de configuration serveur) ; les valeurs hors bornes sont ramenées dans les bornes.
 */
public final class BuildBudget {

    private static volatile long tickNanos = 2_000_000L;
    private static volatile int checkEvery = 64;
    private static volatile int chunkWaitTicks = 20 * 60;
    private static volatile int maxBuildTicks = 20 * 180;
    private static volatile int mistWaitTicks = 180;
    private static volatile int mobsPerTick = 5;
    private static volatile int maxRoomMobs = 48;
    private static volatile int repathTicks = 10;

    private BuildBudget() {}

    /** Temps de pose et de nettoyage par tick, toutes constructions confondues (2 ms par défaut). */
    public static long tickNanos() {
        return tickNanos;
    }

    public static void tickMillis(double millis) {
        tickNanos = (long) (Math.clamp(millis, 0.25, 50.0) * 1_000_000L);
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

    /** Plafond de mobs à l'entrée d'une salle. */
    public static int maxRoomMobs() {
        return maxRoomMobs;
    }

    public static void maxRoomMobs(int mobs) {
        maxRoomMobs = Math.clamp(mobs, 1, 256);
    }

    /** Intervalle de recherche de chemin d'un ennemi (décalé par entité). */
    public static int repathTicks() {
        return repathTicks;
    }

    public static void repathTicks(int ticks) {
        repathTicks = Math.clamp(ticks, 2, 40);
    }
}
