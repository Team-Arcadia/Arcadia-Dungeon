package com.arcadia.dungeon.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.fx.FxEffectJson;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.sync.SyncManifest;
import com.arcadia.dungeon.net.AnimSync;
import net.minecraft.server.MinecraftServer;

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
 * Effets en données publiés par le staff, gardés avec le monde : {@code <monde>/arcadia_dungeon/effects/<id>.json}.
 * La mémoire fait foi (thread serveur) ; les fichiers sont écrits plus tard par {@link DeferredFiles}. La version
 * remplacée ou retirée est rangée dans {@code effects/history/<id>/} (les {@value ModelStore#HISTORY_KEPT}
 * dernières). Le serveur ne lit de l'effet que ce qu'il faut pour le valider ({@link FxEffectJson}) ; il garde et
 * renvoie les octets tels quels.
 */
public final class FxStore {

    /** Un effet publié : octets gardés une seule fois (les morceaux réseau sont découpés à l'envoi). */
    public record Entry(String id, byte[] json, String by, SyncWire wire) {
        public Entry(String id, byte[] json, String by) {
            this(id, json, by, SyncWire.clip(json).later());
        }

        public int chunkCount() {
            byte[] packed = wire.packed();
            return AnimSync.count(packed == null ? json : packed);
        }
    }

    private static final Map<String, Entry> ENTRIES = new TreeMap<>();
    /** Compteur de changements (publication, retrait, relecture) : les index qui en dépendent se refont à la demande. */
    private static int version;

    private FxStore() {}

    public static Path dir(MinecraftServer server) {
        return ModelStore.dir(server).resolveSibling("effects");
    }

    /** Dossier d'écriture en cours, à côté de celui des modèles ({@code null} hors d'un serveur). */
    static Path current() {
        Path models = ModelStore.current();
        return models == null ? null : models.resolveSibling("effects");
    }

    public static Collection<Entry> all() {
        return List.copyOf(ENTRIES.values());
    }

    public static int version() {
        return version;
    }

    public static Entry get(String id) {
        return ENTRIES.get(id);
    }

    public static int size() {
        return ENTRIES.size();
    }

    public static long bytes() {
        long total = 0;
        for (Entry entry : ENTRIES.values()) {
            total += entry.json().length;
        }
        return total;
    }

    /** Vrai si l'effet existe : publié, ou livré avec le mod (la table des liaisons n'en est pas un). */
    public static boolean known(String id) {
        return FxEffectLimits.validId(id) && ENTRIES.containsKey(id) || FxEffectLimits.BUILTIN.contains(id);
    }

    /** Ajoute au manifeste une entrée par effet publié (clé {@code fx/<id>}). */
    static void manifest(List<SyncManifest.Item> items) {
        for (Entry entry : ENTRIES.values()) {
            items.add(new SyncManifest.Item(FxEffectLimits.key(entry.id()), entry.wire().sha(), entry.wire().size()));
        }
    }

    /** Refus d'un effet (identifiant, taille, format, bornes, budget), ou chaîne vide. Hors du thread serveur. */
    public static String check(String id, byte[] json) {
        if (!FxEffectLimits.validEntry(id)) {
            return Problem.of("fx_id", FxEffectLimits.MAX_ID);
        }
        if (json == null || json.length == 0 || json.length > FxEffectLimits.MAX_JSON_BYTES) {
            return Problem.of("fx_size", FxEffectLimits.MAX_JSON_BYTES / 1024);
        }
        // La table des liaisons voyage et se garde comme un effet ; elle a son propre format.
        String problem = FxEffectLimits.BINDINGS.equals(id) ? com.arcadia.dungeon.core.fx.FxBindings.check(json)
                : FxEffectLimits.isAction(id) ? com.arcadia.dungeon.core.fx.FxActionJson.check(json)
                : FxEffectJson.check(json);
        return problem.isEmpty() ? "" : ModelStore.refusal(Problems.FX_INVALID, problem);
    }

    /** Résumé de composition d'un effet publié, gardé tant que ses octets ne changent pas. */
    private record Summary(byte[] json, com.arcadia.dungeon.core.fx.FxCompose.Node node) {}

    private static final Map<String, Summary> SUMMARIES = new java.util.HashMap<>();
    private static final Map<String, java.util.Optional<com.arcadia.dungeon.core.fx.FxCompose.Node>> BUILTIN_NODES =
            new java.util.HashMap<>();

    /**
     * Effets composés (lot FX3) : refus si publier {@code json} sous {@code id} ferait un cycle, dépasserait la
     * profondeur ou le budget de l'arbre, lancerait un effet inconnu, ou casserait un effet publié qui le lance
     * ({@link com.arcadia.dungeon.core.fx.FxCompose}). Thread serveur ; chaîne vide si c'est bon.
     */
    static String composition(String id, byte[] json) {
        if (FxEffectLimits.BINDINGS.equals(id) || FxEffectLimits.isAction(id)) {
            return "";
        }
        Map<String, com.arcadia.dungeon.core.fx.FxCompose.Node> library = new java.util.HashMap<>();
        for (String builtin : FxEffectLimits.BUILTIN) {
            builtinNode(builtin).ifPresent(node -> library.put(builtin, node));
        }
        for (Entry entry : ENTRIES.values()) {
            com.arcadia.dungeon.core.fx.FxCompose.Node node = node(entry);
            if (node != null) {
                library.put(entry.id(), node);
            }
        }
        try {
            library.put(id, com.arcadia.dungeon.core.fx.FxCompose.node(FxEffectJson.parse(json)));
        } catch (com.arcadia.dungeon.core.json.DataException e) {
            return ModelStore.refusal(Problems.FX_INVALID, e.getMessage());
        }
        String problem = com.arcadia.dungeon.core.fx.FxCompose.checkLibrary(library, id);
        return problem.isEmpty() ? "" : ModelStore.refusal(Problems.FX_INVALID, problem);
    }

    private static com.arcadia.dungeon.core.fx.FxCompose.Node node(Entry entry) {
        if (FxEffectLimits.BINDINGS.equals(entry.id()) || FxEffectLimits.isAction(entry.id())) {
            return null;
        }
        Summary known = SUMMARIES.get(entry.id());
        if (known != null && known.json() == entry.json()) {
            return known.node();
        }
        com.arcadia.dungeon.core.fx.FxCompose.Node node;
        try {
            node = com.arcadia.dungeon.core.fx.FxCompose.node(FxEffectJson.parse(entry.json()));
        } catch (com.arcadia.dungeon.core.json.DataException e) {
            return null;
        }
        SUMMARIES.put(entry.id(), new Summary(entry.json(), node));
        return node;
    }

    /** Effet livré lu dans les ressources du mod (une fois) ; vide s'il est illisible. */
    private static java.util.Optional<com.arcadia.dungeon.core.fx.FxCompose.Node> builtinNode(String id) {
        return BUILTIN_NODES.computeIfAbsent(id, key -> {
            try (var in = FxStore.class.getResourceAsStream("/assets/arcadia_dungeon/arcadia_fx/" + key + ".json")) {
                return in == null ? java.util.Optional.empty() : java.util.Optional.of(
                        com.arcadia.dungeon.core.fx.FxCompose.node(FxEffectJson.parse(in.readAllBytes())));
            } catch (IOException | com.arcadia.dungeon.core.json.DataException e) {
                return java.util.Optional.empty();
            }
        });
    }

    static Entry put(String id, byte[] json, String by) {
        Entry entry = new Entry(id, json, by);
        Entry old = ENTRIES.put(id, entry);
        version++;
        Path dir = current();
        if (dir != null) {
            archive(dir, old);
            DeferredFiles.writeBytes(dir.resolve(id + ".json"), json);
        }
        return entry;
    }

    static Entry remove(String id) {
        Entry old = ENTRIES.remove(id);
        SUMMARIES.remove(id);
        version++;
        Path dir = current();
        if (old != null && dir != null) {
            archive(dir, old);
            DeferredFiles.delete(dir.resolve(id + ".json"));
            Path history = dir.resolve("history");
            DeferredFiles.afterFlush(history, () -> ModelStore.pruneFolders(history, ModelStore.ORPHANS_KEPT,
                    ENTRIES::containsKey));
        }
        return old;
    }

    private static final java.util.concurrent.atomic.AtomicInteger STAMPS = new java.util.concurrent.atomic.AtomicInteger();

    private static void archive(Path dir, Entry old) {
        if (old == null) {
            return;
        }
        Path folder = dir.resolve("history").resolve(old.id());
        DeferredFiles.writeBytes(folder.resolve(System.currentTimeMillis() + "-" + STAMPS.incrementAndGet() + ".json"),
                old.json());
        DeferredFiles.afterFlush(folder, () -> prune(folder));
    }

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
            ArcadiaDungeon.LOGGER.warn("fx event=history_prune_failed folder={} : {}", folder, e.getMessage());
        }
    }

    /** Versions archivées d'un effet, la plus récente d'abord (hors du thread serveur). */
    public static List<Path> history(Path dir, String id) {
        Path folder = dir.resolve("history").resolve(id);
        if (!FxEffectLimits.validEntry(id) || !Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> list = Files.list(folder)) {
            return list.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed()).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    record Loaded(String id, byte[] json, SyncWire wire) {}

    /** Lit les effets du dossier ; un fichier invalide est signalé et ignoré, au-delà du plafond aussi. */
    static List<Loaded> read(Path directory) {
        List<Loaded> out = new ArrayList<>();
        if (!Files.isDirectory(directory)) {
            return out;
        }
        List<Path> files;
        try (Stream<Path> list = Files.list(directory)) {
            files = list.filter(p -> p.getFileName().toString().endsWith(".json") && Files.isRegularFile(p))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString())).toList();
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.warn("fx event=folder_unreadable : {}", e.getMessage());
            return out;
        }
        for (Path file : files) {
            String name = file.getFileName().toString();
            String id = name.substring(0, name.length() - ".json".length());
            try {
                if (out.size() >= FxEffectLimits.MAX_PUBLISHED || !FxEffectLimits.validEntry(id)
                        || Files.size(file) > FxEffectLimits.MAX_JSON_BYTES) {
                    ArcadiaDungeon.LOGGER.warn("fx event=file_refused file={} : nom invalide, fichier trop gros ou"
                            + " plafond atteint", name.length() > 64 ? name.substring(0, 64) : name);
                    continue;
                }
                byte[] json = Files.readAllBytes(file);
                String problem = check(id, json);
                if (problem.isEmpty()) {
                    out.add(new Loaded(id, json, SyncWire.clip(json).get()));
                } else {
                    ArcadiaDungeon.LOGGER.warn("fx event=file_refused id={} : {}", id, problem);
                }
            } catch (IOException e) {
                ArcadiaDungeon.LOGGER.warn("fx event=file_unreadable id={} : {}", id, e.getMessage());
            }
        }
        return out;
    }

    /** Remplace tout par ce qui vient d'être lu (thread serveur) ; rend les identifiants disparus. */
    static List<String> replace(List<Loaded> loaded) {
        Map<String, Entry> gone = new TreeMap<>(ENTRIES);
        ENTRIES.clear();
        version++;
        SUMMARIES.clear();
        for (Loaded l : loaded) {
            ENTRIES.put(l.id(), new Entry(l.id(), l.json(), "", l.wire()));
            gone.remove(l.id());
        }
        return List.copyOf(gone.keySet());
    }

    static void clear() {
        version++;
        ENTRIES.clear();
        SUMMARIES.clear();
    }
}
