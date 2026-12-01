package com.arcadia.dungeon.core.archive;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;

/**
 * Journal persistant des modifications : une ligne JSON par modification dans {@code <base>.jsonl}, ajoutée à la fin.
 * Rotation : quand le fichier courant atteint {@code maxPerFile} lignes, il devient {@code <base>.1.jsonl} (l'ancien
 * est oublié) et un nouveau commence. En mémoire : les deux fichiers, soit {@code 2 × maxPerFile} entrées au plus.
 * Un état plus long que {@link #MAX_STATE} est tronqué et l'entrée n'est plus annulable.
 */
public final class HistoryLog {

    public static final int MAX_STATE = 8192;
    public static final int MAX_TEXT = 128;

    /** Une page de résultats, la plus récente d'abord. */
    public record Page(List<HistoryEntry> entries, int page, int pages, int total) {}

    private final Path live;
    private final Path old;
    private final int maxPerFile;
    private final List<HistoryEntry> entries = new ArrayList<>();
    private int liveCount;
    private long nextId = 1;
    /** Écritures en attente, dans l'ordre : lignes à ajouter, ou {@link #ROTATE}. */
    private final List<String> pending = new ArrayList<>();
    private final Object io = new Object();
    private static final String ROTATE = new String("rotate");

    public HistoryLog(Path dir, String base, int maxPerFile) {
        this.live = dir.resolve(base + ".jsonl");
        this.old = dir.resolve(base + ".1.jsonl");
        this.maxPerFile = Math.max(1, maxPerFile);
    }

    public Path live() {
        return live;
    }

    public Path old() {
        return old;
    }

    /** Relit les deux fichiers ; une ligne illisible est écartée. @return nombre de lignes écartées */
    public synchronized int load() throws IOException {
        entries.clear();
        liveCount = 0;
        nextId = 1;
        int bad = read(old, false);
        bad += read(live, true);
        return bad;
    }

    private int read(Path file, boolean current) throws IOException {
        if (!Files.isRegularFile(file)) {
            return 0;
        }
        int bad = 0;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            if (line.isBlank()) {
                continue;
            }
            HistoryEntry entry = HistoryEntry.fromLine(line);
            if (entry == null) {
                bad++;
                continue;
            }
            entries.add(entry);
            nextId = Math.max(nextId, entry.id() + 1);
            if (current) {
                liveCount++;
            }
        }
        return bad;
    }

    /**
     * Ajoute une modification : en mémoire tout de suite, sur disque au prochain {@link #flush()} (appelé hors du
     * thread serveur, et à l'arrêt).
     */
    public synchronized HistoryEntry append(long time, String author, String kind, String target, String action,
                                            String before, String after, boolean undoable, long undoOf)
            throws IOException {
        boolean fits = length(before) <= MAX_STATE && length(after) <= MAX_STATE;
        HistoryEntry entry = new HistoryEntry(nextId, time, clip(author, MAX_TEXT), clip(kind, 32),
                clip(target, MAX_TEXT), clip(action, 32), clip(before, MAX_STATE), clip(after, MAX_STATE),
                undoable && fits, undoOf);
        if (liveCount >= maxPerFile) {
            rotate();
        }
        pending.add(entry.toLine());
        entries.add(entry);
        liveCount++;
        nextId++;
        return entry;
    }

    private void rotate() {
        pending.add(ROTATE);
        // Les entrées de l'ancien fichier .1 sont oubliées.
        int forget = entries.size() - liveCount;
        if (forget > 0) {
            entries.subList(0, forget).clear();
        }
        liveCount = 0;
    }

    /** Vrai si des écritures attendent {@link #flush()}. */
    public synchronized boolean dirty() {
        return !pending.isEmpty();
    }

    /**
     * Écrit les ajouts en attente, groupés (un seul ajout au fichier entre deux rotations). Sûr depuis n'importe quel
     * thread ; deux vidages ne se croisent pas. En cas d'échec, ce qui n'est pas écrit reste en attente.
     */
    public void flush() throws IOException {
        synchronized (io) {
            List<String> batch;
            synchronized (this) {
                if (pending.isEmpty()) {
                    return;
                }
                batch = new ArrayList<>(pending);
                pending.clear();
            }
            int committed = 0;
            try {
                Files.createDirectories(live.getParent());
                StringBuilder lines = new StringBuilder();
                for (int i = 0; i < batch.size(); i++) {
                    String op = batch.get(i);
                    if (op == ROTATE) {
                        append(lines);
                        if (Files.exists(live)) {
                            Files.move(live, old, StandardCopyOption.REPLACE_EXISTING);
                        }
                        committed = i + 1;
                    } else {
                        lines.append(op).append('\n');
                    }
                }
                append(lines);
            } catch (IOException e) {
                synchronized (this) {
                    pending.addAll(0, batch.subList(committed, batch.size()));
                }
                throw e;
            }
        }
    }

    private void append(StringBuilder lines) throws IOException {
        if (lines.isEmpty()) {
            return;
        }
        Files.writeString(live, lines, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        lines.setLength(0);
    }

    public synchronized Optional<HistoryEntry> find(long id) {
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (entries.get(i).id() == id) {
                return Optional.of(entries.get(i));
            }
        }
        return Optional.empty();
    }

    public synchronized int size() {
        return entries.size();
    }

    /** Toutes les entrées, de la plus ancienne à la plus récente. */
    public synchronized List<HistoryEntry> all() {
        return List.copyOf(entries);
    }

    /**
     * Page {@code page} (0 : la plus récente) des entrées du genre et de l'auteur donnés (vides : tous).
     */
    public synchronized Page page(String kind, String author, int page, int perPage) {
        List<HistoryEntry> matching = new ArrayList<>();
        for (int i = entries.size() - 1; i >= 0; i--) {
            HistoryEntry e = entries.get(i);
            if ((kind == null || kind.isEmpty() || e.kind().equals(kind))
                    && (author == null || author.isEmpty() || e.author().equals(author))) {
                matching.add(e);
            }
        }
        int size = Math.max(1, perPage);
        int pages = Math.max(1, (matching.size() + size - 1) / size);
        int shown = Math.max(0, Math.min(page, pages - 1));
        int from = shown * size;
        List<HistoryEntry> slice = from >= matching.size() ? List.of()
                : List.copyOf(matching.subList(from, Math.min(matching.size(), from + size)));
        return new Page(slice, shown, pages, matching.size());
    }

    public synchronized List<String> kinds() {
        TreeSet<String> kinds = new TreeSet<>();
        entries.forEach(e -> kinds.add(e.kind()));
        return List.copyOf(kinds);
    }

    public synchronized List<String> authors() {
        TreeSet<String> authors = new TreeSet<>();
        entries.forEach(e -> authors.add(e.author()));
        return List.copyOf(authors);
    }

    /** Oublie la mémoire (arrêt du serveur) ; les fichiers restent. */
    public synchronized void clear() {
        pending.clear();
        entries.clear();
        liveCount = 0;
        nextId = 1;
    }

    private static int length(String text) {
        return text == null ? 0 : text.length();
    }

    private static String clip(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}
