package com.arcadia.dungeon.world;

import com.arcadia.dungeon.ArcadiaDungeon;

import java.util.ArrayList;
import java.util.List;

/**
 * File commune du travail lourd sur le monde (pose de donjon, salle de brume, lieu central, atelier, nettoyage). Deux
 * budgets en temps par tick, chacun partagé à tour de rôle entre ses tâches : la construction
 * ({@link BuildBudget#tickNanos()}, réglage {@code buildBudgetMs}) et le nettoyage avec le rendu des chunks
 * ({@link BuildBudget#cleanTickNanos()}, réglage {@code cleanBudgetMs}) : cinq constructions simultanées se partagent
 * le budget au lieu de l'additionner, et un nettoyage n'attend pas la fin des constructions. Thread serveur seulement.
 */
public final class WorldWork {

    /** Une tâche découpable : elle avance tant que {@link Budget#more()} le permet. */
    public interface Task {
        /** @return vrai quand la tâche est finie (elle est alors retirée) */
        boolean step(Budget budget);

        /** Exception pendant {@link #step} : la tâche est retirée après cet appel. */
        default void failed(RuntimeException error) {}

        /** Arrêt du serveur : la tâche est abandonnée. */
        default void dropped() {}

        /** Vrai pour un nettoyage ou un rendu de chunks (budget {@link BuildBudget#cleanTickNanos()}). */
        default boolean cleaning() {
            return false;
        }
    }

    /** Part de temps d'une tâche pendant un tick ; l'horloge est lue toutes les {@link BuildBudget#checkEvery()} fois. */
    public static final class Budget {
        private long deadline;
        private int count;
        private int every;
        private boolean spent;

        /** Sans limite : pour un travail court qui doit finir dans l'appel (atelier). */
        public static Budget unlimited() {
            Budget budget = new Budget();
            budget.reset(Long.MAX_VALUE);
            return budget;
        }

        /** Épuisé : pour une simple question (« prêt ? ») qui ne doit rien exécuter. */
        public static Budget none() {
            Budget budget = new Budget();
            budget.reset(Long.MIN_VALUE);
            budget.spent = true;
            return budget;
        }

        private void reset(long deadline) {
            this.deadline = deadline;
            this.count = 0;
            this.every = BuildBudget.checkEvery();
            this.spent = false;
        }

        /** Vrai s'il reste du temps pour une opération de plus. */
        public boolean more() {
            if (spent) {
                return false;
            }
            if (count++ % every == 0 && System.nanoTime() >= deadline) {
                spent = true;
            }
            return !spent;
        }

        /** Une opération coûteuse (une pièce entière, un chunk) : l'horloge est relue tout de suite. */
        public boolean moreNow() {
            if (!spent && System.nanoTime() >= deadline) {
                spent = true;
            }
            return !spent;
        }
    }

    /** Au-delà, un pas est signalé dans le journal (une opération seule a dépassé le budget). */
    private static final long SLOW_STEP = 20_000_000L;
    private static final Pool BUILD = new Pool();
    private static final Pool CLEAN = new Pool();
    private static final Budget BUDGET = new Budget();
    private static long lastTickNanos;
    private static long maxTickNanos;

    /** Tâches d'un même budget, servies à tour de rôle. */
    private static final class Pool {
        final List<Task> tasks = new ArrayList<>();
        int cursor;
    }

    private WorldWork() {}

    public static void submit(Task task) {
        (task.cleaning() ? CLEAN : BUILD).tasks.add(task);
    }

    public static boolean contains(Task task) {
        return BUILD.tasks.contains(task) || CLEAN.tasks.contains(task);
    }

    public static int pending() {
        return BUILD.tasks.size() + CLEAN.tasks.size();
    }

    public static boolean idle() {
        return BUILD.tasks.isEmpty() && CLEAN.tasks.isEmpty();
    }

    /** Durée du dernier tick de travail (diagnostic, tests). */
    public static long lastTickNanos() {
        return lastTickNanos;
    }

    /** Plus long tick de travail depuis {@link #resetStats()}. */
    public static long maxTickNanos() {
        return maxTickNanos;
    }

    public static void resetStats() {
        maxTickNanos = 0;
    }

    public static void tick() {
        if (idle()) {
            return;
        }
        long start = System.nanoTime();
        run(BUILD, BuildBudget.tickNanos());
        run(CLEAN, BuildBudget.cleanTickNanos());
        lastTickNanos = System.nanoTime() - start;
        maxTickNanos = Math.max(maxTickNanos, lastTickNanos);
    }

    private static void run(Pool pool, long budgetNanos) {
        List<Task> tasks = pool.tasks;
        if (tasks.isEmpty()) {
            return;
        }
        long end = System.nanoTime() + budgetNanos;
        int turns = tasks.size();
        for (int k = 0; k < turns && !tasks.isEmpty(); k++) {
            long now = System.nanoTime();
            if (now >= end) {
                break;
            }
            int index = Math.floorMod(pool.cursor, tasks.size());
            Task task = tasks.get(index);
            BUDGET.reset(now + (end - now) / (turns - k));
            boolean done;
            try {
                done = task.step(BUDGET);
            } catch (RuntimeException e) {
                tasks.remove(index);
                pool.cursor = index;
                ArcadiaDungeon.LOGGER.error("Travail sur le monde interrompu : {}", task, e);
                try {
                    task.failed(e);
                } catch (RuntimeException again) {
                    ArcadiaDungeon.LOGGER.error("Échec du rattrapage : {}", task, again);
                }
                continue;
            }
            long spent = System.nanoTime() - now;
            if (spent > SLOW_STEP) {
                ArcadiaDungeon.LOGGER.warn("Pas de travail sur le monde trop long : {} ms ({})", spent / 1_000_000, task);
            }
            if (done) {
                tasks.remove(index);
                pool.cursor = index;
            } else {
                pool.cursor = index + 1;
            }
        }
    }

    /**
     * Tests : fait avancer sans budget les tâches dont les chunks sont déjà chargés, jusqu'à ce qu'elles finissent
     * (quelques tours au plus : une tâche qui attend ses chunks reste en file).
     */
    public static void finishNowForTest() {
        InstanceChunks.syncForTest = true;
        try {
            finishNow();
        } finally {
            InstanceChunks.syncForTest = false;
        }
    }

    private static void finishNow() {
        for (int round = 0; round < 4 && !idle(); round++) {
            for (Pool pool : List.of(BUILD, CLEAN)) {
                for (Task task : new ArrayList<>(pool.tasks)) {
                    try {
                        if (task.step(Budget.unlimited())) {
                            pool.tasks.remove(task);
                        }
                    } catch (RuntimeException e) {
                        pool.tasks.remove(task);
                        task.failed(e);
                    }
                }
            }
        }
    }

    /** Arrêt du serveur : tout est abandonné ; chaque tâche relâche ce qu'elle tient. */
    public static void clear() {
        List<Task> dropped = new ArrayList<>(BUILD.tasks);
        dropped.addAll(CLEAN.tasks);
        BUILD.tasks.clear();
        CLEAN.tasks.clear();
        BUILD.cursor = 0;
        CLEAN.cursor = 0;
        for (Task task : dropped) {
            try {
                task.dropped();
            } catch (RuntimeException e) {
                ArcadiaDungeon.LOGGER.error("Abandon du travail : {}", task, e);
            }
        }
    }
}
