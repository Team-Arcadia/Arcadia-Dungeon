package com.arcadia.dungeon.world;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.BiConsumer;
import java.util.function.Supplier;

/**
 * Calculs purs (plans de donjon, plan de la salle de brume), sans aucune lecture du monde, sur un fil à part de
 * faible priorité. Le résultat est rendu par {@code back}, appelé depuis ce fil : l'appelant repasse sur le thread
 * serveur (par exemple {@code server.execute}) avant de toucher au monde.
 */
public final class Planner {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Arcadia Dungeon planner");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    private Planner() {}

    /** @param back reçoit le résultat ou l'erreur, sur le fil du planificateur */
    public static <T> void compute(Supplier<T> work, BiConsumer<T, RuntimeException> back) {
        try {
            EXECUTOR.execute(() -> {
                T result;
                try {
                    result = work.get();
                } catch (RuntimeException e) {
                    back.accept(null, e);
                    return;
                }
                back.accept(result, null);
            });
        } catch (RejectedExecutionException e) {
            back.accept(null, e);
        }
    }
}
