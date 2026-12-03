package com.arcadia.dungeon.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.net.AnimSync;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Clips d'animation publiés par le staff, gardés avec le monde à côté des modèles :
 * {@code <monde>/arcadia_dungeon/models/<id>/anim/<etat>.json}. La mémoire fait foi (thread serveur) ; les fichiers
 * sont écrits plus tard par {@link DeferredFiles}. La version remplacée ou retirée est rangée dans
 * {@code models/history/<id>/anim/<etat>/} (les {@value ModelStore#HISTORY_KEPT} dernières). Le dossier est relu hors
 * du thread serveur, en même temps que les modèles. Le serveur ne lit du clip que ce qu'il faut pour le valider
 * ({@link AnimJson#parse(byte[])}) ; il garde et renvoie les octets tels quels.
 */
public final class AnimStore {

    /** Sous-dossier des clips d'un modèle, dans le monde comme dans un export. */
    public static final String FOLDER = "anim";

    /** Un clip publié : octets gardés tels quels, une seule fois (les morceaux réseau sont découpés à l'envoi). */
    public record Entry(String model, String state, byte[] json, String by, SyncWire wire) {
        public Entry(String model, String state, byte[] json, String by) {
            this(model, state, json, by, SyncWire.clip(json).later());
        }

        /** Morceaux de l'envoi : ceux du flux compressé quand il existe. */
        public int chunkCount() {
            byte[] packed = wire.packed();
            return AnimSync.count(packed == null ? json : packed);
        }

        public String key() {
            return AnimStore.key(model, state);
        }
    }

    private static final Map<String, Entry> ENTRIES = new TreeMap<>();

    private AnimStore() {}

    public static String key(String model, String state) {
        return model + "/" + state;
    }

    public static Collection<Entry> all() {
        return List.copyOf(ENTRIES.values());
    }

    /** Clips publiés d'un modèle, par nom d'état. */
    public static List<Entry> of(String model) {
        List<Entry> out = new ArrayList<>();
        for (Entry entry : ENTRIES.values()) {
            if (entry.model().equals(model)) {
                out.add(entry);
            }
        }
        return out;
    }

    public static Entry get(String model, String state) {
        return ENTRIES.get(key(model, state));
    }

    public static int size() {
        return ENTRIES.size();
    }

    /** Octets gardés en mémoire pour tous les clips publiés. */
    public static long bytes() {
        long total = 0;
        for (Entry entry : ENTRIES.values()) {
            total += entry.json().length;
        }
        return total;
    }

    /**
     * Vérifie un clip sans rien changer : modèle connu, nom d'état sûr, taille, JSON au format et dans les bornes.
     * Rend le problème, ou une chaîne vide. Sans état : peut tourner hors du thread serveur.
     */
    public static String check(String model, String state, byte[] json) {
        if (!ModelLimits.usable(model)) {
            return Problem.of("model_unknown");
        }
        if (!AnimJson.validState(state)) {
            return Problem.of("state_invalid", AnimJson.MAX_STATE_NAME);
        }
        if (json == null || json.length == 0 || json.length > AnimJson.MAX_JSON_BYTES) {
            return Problem.of("clip_size", AnimJson.MAX_JSON_BYTES / 1024);
        }
        try {
            AnimJson.parse(json);
        } catch (DataException e) {
            return e.getMessage() == null ? Problem.of("clip_invalid")
                    : ModelStore.refusal(Problems.CLIP_INVALID, e.getMessage());
        }
        return "";
    }

    /** Vrai si ce modèle a déjà tous ses clips et que cet état n'en fait pas partie (thread serveur). */
    static boolean full(String model, String state) {
        return get(model, state) == null && of(model).size() >= AnimJson.MAX_STATES;
    }

    /** Garde un clip vérifié ; l'ancienne version part dans l'historique des fichiers. */
    static Entry put(String model, String state, byte[] json, String by) {
        Entry entry = new Entry(model, state, json, by);
        Entry old = ENTRIES.put(entry.key(), entry);
        Path dir = ModelStore.current();
        if (dir != null) {
            archive(dir, old);
            DeferredFiles.writeBytes(file(dir, model, state), json);
        }
        return entry;
    }

    /** Retire un clip publié ; l'entrée retirée, ou {@code null} s'il n'y en avait pas. */
    static Entry remove(String model, String state) {
        Entry old = ENTRIES.remove(key(model, state));
        Path dir = ModelStore.current();
        if (old != null && dir != null) {
            archive(dir, old);
            DeferredFiles.delete(file(dir, model, state));
            // Un état retiré laisse son historique : borné en nombre de dossiers par modèle.
            Path states = dir.resolve("history").resolve(model).resolve(FOLDER);
            java.util.Set<String> live = new java.util.HashSet<>();
            for (Entry entry : of(model)) {
                live.add(entry.state());
            }
            DeferredFiles.afterFlush(states, () -> ModelStore.pruneFolders(states, ModelStore.ORPHANS_KEPT,
                    live::contains));
        }
        return old;
    }

    static Path file(Path dir, String model, String state) {
        return dir.resolve(model).resolve(FOLDER).resolve(state + ".json");
    }

    private static void archive(Path dir, Entry old) {
        if (old == null) {
            return;
        }
        Path folder = dir.resolve("history").resolve(old.model()).resolve(FOLDER).resolve(old.state());
        DeferredFiles.writeBytes(folder.resolve(System.currentTimeMillis() + "-" + STAMPS.incrementAndGet() + ".json"),
                old.json());
        // Après le vidage : la version archivée à l'instant compte dans l'élagage.
        DeferredFiles.afterFlush(folder, () -> prune(folder));
    }

    private static final java.util.concurrent.atomic.AtomicInteger STAMPS = new java.util.concurrent.atomic.AtomicInteger();

    /** Ne garde que les dernières versions (hors du thread serveur). */
    private static void prune(Path folder) {
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (Stream<Path> list = Files.list(folder)) {
            List<Path> files = list.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed()).toList();
            for (int i = ModelStore.HISTORY_KEPT; i < files.size(); i++) {
                Files.deleteIfExists(files.get(i));
            }
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.warn("anims event=history_prune_failed folder={} : {}", folder, e.getMessage());
        }
    }

    /** Fichier lu et vérifié (hors du thread serveur). */
    record Loaded(String model, String state, byte[] json, SyncWire wire) {}

    /**
     * Lit les clips du dossier des modèles ; un fichier invalide est signalé et ignoré. Les clips d'un modèle
     * personnalisé absent ou refusé sont ignorés (ils ne vivent qu'avec lui), comme ceux qui feraient dépasser le
     * plafond global {@code maxPublishedModelBytes}, compté avec les fichiers de modèles du dossier.
     */
    static List<Loaded> read(Path directory) {
        List<Loaded> out = new ArrayList<>();
        if (!Files.isDirectory(directory)) {
            return out;
        }
        long budget = com.arcadia.dungeon.server.ServerSettings.maxPublishedModelBytes();
        long used = ModelStore.diskBytes(directory);
        for (String model : CustomModels.ids(directory)) {
            Path folder = directory.resolve(model).resolve(FOLDER);
            if (!Files.isDirectory(folder)) {
                continue;
            }
            if (ModelLimits.custom(model) && ModelStore.readOne(directory, model, false) == null) {
                ArcadiaDungeon.LOGGER.warn("anims event=folder_refused model={} : {}", model,
                        Problem.of("model_before_clips"));
                continue;
            }
            List<Path> files;
            try (Stream<Path> list = Files.list(folder)) {
                files = list.filter(p -> p.getFileName().toString().endsWith(".json"))
                        .sorted(Comparator.comparing((Path p) -> p.getFileName().toString())).toList();
            } catch (IOException e) {
                ArcadiaDungeon.LOGGER.warn("anims event=folder_unreadable model={} : {}", model, e.getMessage());
                continue;
            }
            int kept = 0;
            for (Path file : files) {
                String name = file.getFileName().toString();
                String state = name.substring(0, name.length() - ".json".length());
                try {
                    if (kept >= AnimJson.MAX_STATES) {
                        ArcadiaDungeon.LOGGER.warn("anims event=file_refused model={} state={} : plus de {} clips",
                                model, state, AnimJson.MAX_STATES);
                        continue;
                    }
                    if (!AnimJson.validState(state) || !Files.isRegularFile(file)
                            || Files.size(file) > AnimJson.MAX_JSON_BYTES) {
                        ArcadiaDungeon.LOGGER.warn("anims event=file_refused model={} file={} : nom invalide ou"
                                + " fichier trop gros", model, name.length() > 64 ? name.substring(0, 64) : name);
                        continue;
                    }
                    byte[] json = Files.readAllBytes(file);
                    String problem = check(model, state, json);
                    if (problem.isEmpty() && used + json.length > budget) {
                        problem = Problems.budget();
                    }
                    if (problem.isEmpty()) {
                        used += json.length;
                        out.add(new Loaded(model, state, json, SyncWire.clip(json).get()));
                        kept++;
                    } else {
                        ArcadiaDungeon.LOGGER.warn("anims event=file_refused model={} state={} : {}", model, state,
                                problem);
                    }
                } catch (IOException e) {
                    ArcadiaDungeon.LOGGER.warn("anims event=file_unreadable model={} state={} : {}", model, state,
                            e.getMessage());
                }
            }
        }
        return out;
    }

    /** Remplace tout par ce qui vient d'être lu (thread serveur) ; rend les clips qui ont disparu. */
    static List<Entry> replace(List<Loaded> loaded) {
        Map<String, Entry> gone = new TreeMap<>(ENTRIES);
        ENTRIES.clear();
        for (Loaded l : loaded) {
            Entry entry = new Entry(l.model(), l.state(), l.json(), "", l.wire());
            ENTRIES.put(entry.key(), entry);
            gone.remove(entry.key());
        }
        return List.copyOf(gone.values());
    }

    static void clear() {
        ENTRIES.clear();
    }
}
