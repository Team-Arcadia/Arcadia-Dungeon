package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Fichiers locaux de l'Atelier : une seule file, hors du fil de rendu, dans l'ordre demandé (une écriture de
 * brouillon ne peut plus passer après sa suppression), et écriture atomique (fichier {@code .tmp} puis déplacement).
 * Les lectures et calculs lourds y passent aussi ; leur résultat est rendu sur le fil du client.
 */
final class AtelierIo {

    private static CompletableFuture<Void> queue = CompletableFuture.completedFuture(null);
    private static final AtomicInteger WAITING = new AtomicInteger();

    private AtelierIo() {}

    /** Ajoute une tâche à la file ; une tâche qui échoue n'arrête pas les suivantes. */
    static synchronized void later(Runnable task) {
        WAITING.incrementAndGet();
        queue = queue.handle((ok, error) -> (Void) null).thenRunAsync(() -> {
            try {
                task.run();
            } catch (RuntimeException | Error e) {
                // Error comprise (mémoire, pile) : la file continue et le compteur d'attente redescend.
                ArcadiaDungeon.LOGGER.warn("atelier event=io_failed : {}", e.toString());
            } finally {
                WAITING.decrementAndGet();
            }
        }, Util.ioPool());
    }

    /**
     * Travail hors du fil de rendu (lecture, analyse, calcul), puis {@code apply} sur le fil du client avec son
     * résultat ; {@code null} si le travail a échoué.
     */
    static <T> void ask(Supplier<T> work, Consumer<T> apply) {
        later(() -> {
            T result = null;
            try {
                result = work.get();
            } catch (RuntimeException | Error e) {
                // Error comprise (OutOfMemoryError, StackOverflowError) : le résultat nul est quand même rendu,
                // sinon le compteur de travaux de l'appelant resterait « en cours » sans fin.
                ArcadiaDungeon.LOGGER.warn("atelier event=job_failed : {}", e.toString());
            }
            T done = result;
            WAITING.incrementAndGet();
            Minecraft.getInstance().execute(() -> {
                try {
                    apply.accept(done);
                } finally {
                    WAITING.decrementAndGet();
                }
            });
        });
    }

    /** Vrai tant qu'une tâche attend ou tourne (résultat pas encore appliqué compris). */
    static boolean busy() {
        return WAITING.get() > 0;
    }

    /** Attend la fin des tâches en file (auto-test, fermeture) ; ne pas appeler à chaque image. */
    static void flush() {
        CompletableFuture<Void> pending;
        synchronized (AtelierIo.class) {
            pending = queue;
        }
        pending.handle((ok, error) -> (Void) null).join();
    }

    /** Écriture atomique : le fichier garde son ancien contenu ou reçoit le nouveau, jamais une moitié. */
    static void write(Path file, byte[] bytes) throws IOException {
        Files.createDirectories(file.getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, bytes);
        try {
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // Déplacement atomique refusé par ce disque (ou cible tenue ouverte) : remplacement simple.
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
