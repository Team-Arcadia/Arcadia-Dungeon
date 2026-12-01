package com.arcadia.dungeon.archive;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.archive.HistoryLog;
import net.minecraft.Util;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Écritures différées des fichiers de configuration du monde et de l'historique : le thread serveur ne fait que noter
 * le contenu voulu ; l'écriture (fichier temporaire puis renommage atomique) se fait sur le pool d'entrées-sorties,
 * {@value #DELAY_MS} ms plus tard, groupée par fichier (la dernière version gagne, la chaîne n'est produite qu'une
 * fois). {@link #hold()} retient tout pendant un lot (import) ; {@link #flush()} vide tout, au plus tard à l'arrêt.
 * Le contenu fourni ne doit plus changer une fois donné (les surcouches sont copiées avant chaque modification).
 */
public final class DeferredFiles {

    public static final long DELAY_MS = 500;

    private static final Object LOCK = new Object();
    /** Un seul vidage à la fois, dans l'ordre. */
    private static final Object IO = new Object();
    private static final Map<Path, Supplier<String>> FILES = new LinkedHashMap<>();
    private static final Set<HistoryLog> LOGS = new LinkedHashSet<>();
    private static boolean scheduled;
    private static int held;
    private static volatile int writes;
    private static final Executor LATER = CompletableFuture.delayedExecutor(DELAY_MS, TimeUnit.MILLISECONDS,
            Util.ioPool());

    private DeferredFiles() {}

    /** Écrit {@code content} dans {@code file} plus tard ; remplace une écriture en attente du même fichier. */
    public static void write(Path file, Supplier<String> content) {
        synchronized (LOCK) {
            FILES.put(file, content);
            schedule();
        }
    }

    /** Vide l'historique {@code log} plus tard. */
    public static void flushLater(HistoryLog log) {
        synchronized (LOCK) {
            LOGS.add(log);
            schedule();
        }
    }

    /** Retient les écritures (début d'un lot) ; chaque {@code hold} appelle un {@link #release()}. */
    public static void hold() {
        synchronized (LOCK) {
            held++;
        }
    }

    public static void release() {
        synchronized (LOCK) {
            held = Math.max(0, held - 1);
            schedule();
        }
    }

    /** Nombre de fichiers de configuration écrits depuis le démarrage (tests). */
    public static int writes() {
        return writes;
    }

    /** Vrai si un fichier ou un historique attend son écriture. */
    public static boolean pending() {
        synchronized (LOCK) {
            return !FILES.isEmpty() || !LOGS.isEmpty();
        }
    }

    private static void schedule() {
        if (!scheduled && held == 0 && (!FILES.isEmpty() || !LOGS.isEmpty())) {
            scheduled = true;
            LATER.execute(DeferredFiles::drain);
        }
    }

    private static void drain() {
        synchronized (LOCK) {
            scheduled = false;
            if (held > 0) {
                return;
            }
        }
        flush();
    }

    /** Écrit tout ce qui attend, tout de suite, sur le thread appelant (arrêt du serveur, tests). */
    public static void flush() {
        synchronized (IO) {
            Map<Path, Supplier<String>> files;
            List<HistoryLog> logs;
            synchronized (LOCK) {
                files = new LinkedHashMap<>(FILES);
                logs = new ArrayList<>(LOGS);
                FILES.clear();
                LOGS.clear();
            }
            files.forEach((file, content) -> {
                try {
                    atomic(file, content.get());
                    writes++;
                } catch (IOException | RuntimeException e) {
                    ArcadiaDungeon.LOGGER.error("config event=write_failed file={} : {}", file, e.getMessage());
                }
            });
            for (HistoryLog log : logs) {
                try {
                    log.flush();
                } catch (IOException e) {
                    ArcadiaDungeon.LOGGER.error("history event=write_failed file={} : {}", log.live(), e.getMessage());
                }
            }
        }
    }

    /** Fichier temporaire puis renommage atomique (ou simple remplacement si le système ne le permet pas). */
    public static void atomic(Path file, String content) throws IOException {
        Files.createDirectories(file.getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
