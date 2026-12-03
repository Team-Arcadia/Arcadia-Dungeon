package com.arcadia.dungeon.core.mcp;

import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * File des actions à exécuter sur le thread du jeu. Les threads du serveur HTTP y déposent une tâche et attendent
 * son résultat (délai borné) ; le jeu vide la file à chaque tick, dans un budget de temps, sans jamais attendre.
 */
public final class McpQueue {

    /** Tâches en attente au plus ; au-delà l'appel est refusé tout de suite. */
    public static final int CAPACITY = 32;

    private final ConcurrentLinkedQueue<FutureTask<?>> tasks = new ConcurrentLinkedQueue<>();
    private final AtomicInteger pending = new AtomicInteger();
    private volatile boolean open = true;

    /** Exécute {@code task} sur le thread du jeu et rend son résultat ; {@link McpToolException} si c'est impossible. */
    public <T> T call(Callable<T> task, long timeoutMs) {
        if (!open) {
            throw new McpToolException("server is stopping");
        }
        if (pending.incrementAndGet() > CAPACITY) {
            pending.decrementAndGet();
            throw new McpToolException("busy: too many actions are waiting for the game thread, retry");
        }
        FutureTask<T> future = new FutureTask<>(task);
        tasks.add(future);
        // Arrêt survenu entre le test et le dépôt : close() a peut-être déjà vidé la file, personne ne lancerait
        // cette tâche et l'appelant attendrait tout le délai.
        if (!open) {
            forget(future);
            throw new McpToolException("server is stopping");
        }
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            // Pas encore commencée : elle ne s'exécutera pas ; commencée : elle finit, son résultat est perdu.
            future.cancel(false);
            forget(future);
            throw new McpToolException("timeout: the game thread did not run the action within " + timeoutMs + " ms");
        } catch (InterruptedException e) {
            future.cancel(false);
            forget(future);
            Thread.currentThread().interrupt();
            throw new McpToolException("interrupted");
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof McpToolException expected) {
                throw expected;
            }
            throw new McpToolException("action failed: " + cause);
        } catch (java.util.concurrent.CancellationException e) {
            throw new McpToolException("cancelled: the server stopped");
        }
    }

    /** Retire de la file une tâche abandonnée par son appelant : elle ne compte plus dans {@link #pending()}. */
    private void forget(FutureTask<?> future) {
        if (tasks.remove(future)) {
            pending.decrementAndGet();
        }
    }

    /** À appeler sur le thread du jeu : exécute les tâches en attente tant que le budget n'est pas dépassé. */
    public void drain(long budgetNanos) {
        long start = System.nanoTime();
        FutureTask<?> task;
        while ((task = tasks.poll()) != null) {
            pending.decrementAndGet();
            task.run();
            if (System.nanoTime() - start > budgetNanos) {
                return;
            }
        }
    }

    public int pending() {
        return pending.get();
    }

    /** Arrêt : plus rien n'est accepté, ce qui attendait est annulé. */
    public void close() {
        open = false;
        FutureTask<?> task;
        while ((task = tasks.poll()) != null) {
            pending.decrementAndGet();
            task.cancel(false);
        }
    }
}
