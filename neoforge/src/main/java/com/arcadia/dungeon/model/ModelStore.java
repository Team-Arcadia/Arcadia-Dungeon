package com.arcadia.dungeon.model;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.archive.DeferredFiles;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelJson;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.net.ModelChunk;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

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
 * Modèles modifiés par le staff, gardés avec le monde : {@code <monde>/arcadia_dungeon/models/<id>.json} et
 * {@code <id>.png}. La mémoire fait foi (thread serveur) ; les fichiers sont écrits plus tard par
 * {@link DeferredFiles}. La version remplacée ou retirée est rangée dans {@code models/history/<id>/} (les
 * {@value #HISTORY_KEPT} dernières). Le dossier est relu hors du thread serveur au démarrage et par
 * {@code /arcadia_dungeon model reload}.
 */
public final class ModelStore {

    /** Dossier des modèles dans un export en datapack ({@code data/<espace>/arcadia_models/}). */
    public static final String FOLDER = "arcadia_models";
    public static final int HISTORY_KEPT = 10;

    /**
     * Un modèle publié : octets gardés tels quels, une seule fois (les morceaux réseau sont découpés à l'envoi).
     * {@code fingerprint} : empreinte de la version ({@link ModelLimits#fingerprint}).
     */
    public record Entry(String id, int revision, byte[] json, byte[] png, int bones, int cubes, String by,
                        long fingerprint, SyncWire wire) {
        /** Morceaux de l'envoi : ceux du flux compressé quand il existe. */
        public int chunkCount() {
            byte[] packed = wire.packed();
            return packed == null ? ModelChunk.count(json, png) : ModelChunk.count(packed.length);
        }
    }

    /** Résultat d'une vérification : {@code problem} vide si le modèle est bon. */
    public record Checked(String problem, ModelDefinition model, SyncWire wire) {
        public Checked(String problem, ModelDefinition model) {
            this(problem, model, null);
        }

        public boolean ok() {
            return problem.isEmpty();
        }
    }

    private static final Map<String, Entry> ENTRIES = new TreeMap<>();
    private static int revision;
    private static Path dir;

    private ModelStore() {}

    public static Path dir(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(ArcadiaDungeon.MOD_ID).resolve("models");
    }

    /** Dossier d'écriture en cours ({@code null} hors d'un serveur) : les clips d'animation s'y rangent aussi. */
    static Path current() {
        return dir;
    }

    /** Dossier d'écriture (monde du serveur, ou dossier de test). */
    static void use(Path directory) {
        dir = directory;
    }

    public static Collection<Entry> all() {
        return List.copyOf(ENTRIES.values());
    }

    public static Entry get(String id) {
        return ENTRIES.get(id);
    }

    public static int size() {
        return ENTRIES.size();
    }

    /** Octets gardés en mémoire pour tous les modèles publiés (JSON et PNG). */
    public static long bytes() {
        long total = 0;
        for (Entry entry : ENTRIES.values()) {
            total += entry.json().length + entry.png().length;
        }
        return total;
    }

    /** Empreinte de la version en place, 0 pour le modèle par défaut. */
    public static long fingerprint(String id) {
        Entry entry = ENTRIES.get(id);
        return entry == null ? 0 : entry.fingerprint();
    }

    /**
     * Vérifie un modèle sans rien changer : identifiant remplaçable, tailles, JSON au format et dans les bornes,
     * PNG entier lisible ({@link ModelLimits#pngSound} : décodage borné par les dimensions permises, rien n'est
     * gardé) et aux dimensions du modèle, os obligatoires d'un coffre. Sans état, et trop lourd pour un tick : à
     * lancer hors du thread serveur (réception, relecture du dossier, import).
     */
    public static Checked check(String id, byte[] json, byte[] png) {
        if (!ModelLimits.usable(id)) {
            return new Checked(Problem.of("id_invalid", ModelLimits.MAX_CUSTOM_ID), null);
        }
        if (json == null || json.length == 0 || json.length > ModelLimits.MAX_JSON_BYTES) {
            return new Checked(Problem.of("json_size", ModelLimits.MAX_JSON_BYTES / 1024), null);
        }
        if (png == null || png.length == 0 || png.length > ModelLimits.MAX_PNG_BYTES) {
            return new Checked(Problem.of("png_size", ModelLimits.MAX_PNG_BYTES / 1024), null);
        }
        ModelDefinition model;
        try {
            model = ModelJson.parse(json);
        } catch (DataException e) {
            return new Checked(refusal(Problems.MODEL_INVALID, e.getMessage()), null);
        }
        int[] size = ModelLimits.pngSize(png);
        if (size == null || !ModelLimits.pngSound(png)) {
            return new Checked(Problem.of("png_unreadable", ModelLimits.MAX_TEXTURE), null);
        }
        if (size[0] != model.textureWidth() || size[1] != model.textureHeight()) {
            return new Checked(Problem.of("texture_mismatch", size[0], size[1], model.textureWidth(),
                    model.textureHeight()), null);
        }
        if (!com.arcadia.dungeon.server.ServerSettings.allowFaceUvModels() && faceUv(model)) {
            return new Checked(Problem.of("face_uv"), null);
        }
        if (!drawable(model)) {
            return new Checked(Problem.of("no_visible_cube"), null);
        }
        String bone = chestBone(id, model);
        if (bone != null) {
            return new Checked(Problem.of("chest_bone", bone), null);
        }
        // Empreinte et flux compressé calculés ici, hors du thread serveur.
        return new Checked("", model, SyncWire.model(json, png).get());
    }

    /** Os que le rendu d'un coffre va chercher par leur nom : {@code root} en tête, les pièces volantes dessous. */
    private static final String[] CHEST_FLYERS = {"coin", "fly_gear"};

    /**
     * Premier os obligatoire qu'un modèle de coffre ({@code chest_*} du catalogue) n'a pas à sa place : {@code root}
     * sans parent, {@code coin} et {@code fly_gear} directement sous {@code root}. {@code null} : rien ne manque, ou
     * ce n'est pas un coffre.
     */
    static String chestBone(String id, ModelDefinition model) {
        if (!id.startsWith("chest_") || !ModelLimits.known(id)) {
            return null;
        }
        ModelDefinition.Bone root = model.bone("root");
        if (root == null || !root.parent().isEmpty()) {
            return "root";
        }
        for (String name : CHEST_FLYERS) {
            ModelDefinition.Bone bone = model.bone(name);
            if (bone == null || !"root".equals(bone.parent())) {
                return name;
            }
        }
        return null;
    }

    private static boolean faceUv(ModelDefinition model) {
        for (ModelDefinition.Bone bone : model.bones()) {
            for (ModelDefinition.Cube cube : bone.cubes()) {
                if (!cube.boxUv()) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Vrai si au moins un os visible porte un cube. */
    private static boolean drawable(ModelDefinition model) {
        for (ModelDefinition.Bone bone : model.bones()) {
            if (bone.visible() && !bone.cubes().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /** Garde un modèle vérifié ; l'ancienne version part dans l'historique des fichiers. */
    static Entry put(String id, byte[] json, byte[] png, ModelDefinition model, String by) {
        return put(id, json, png, model, by, null);
    }

    /** Comme {@link #put}, avec le fil d'envoi déjà calculé par {@link #check} ({@code null} : calculé à part). */
    static Entry put(String id, byte[] json, byte[] png, ModelDefinition model, String by, SyncWire wire) {
        Entry old = ENTRIES.get(id);
        Entry entry = entry(id, json, png, model, by, wire);
        ENTRIES.put(id, entry);
        if (dir != null) {
            archive(old);
            // Texture d'abord, géométrie ensuite, empreinte de la paire en dernier : un arrêt entre deux écritures
            // laisse une paire que la relecture reconnaît comme dépareillée.
            DeferredFiles.writeBytes(dir.resolve(id + ".png"), png);
            DeferredFiles.writeBytes(dir.resolve(id + ".json"), json);
            DeferredFiles.writeBytes(dir.resolve(id + ".sum"),
                    Long.toHexString(entry.fingerprint()).getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        }
        return entry;
    }

    private static Entry entry(String id, byte[] json, byte[] png, ModelDefinition model, String by,
                               SyncWire wire) {
        int next = ++revision;
        return new Entry(id, next, json, png, model.bones().size(), model.cubeCount(), by,
                ModelLimits.fingerprint(json, png), wire != null ? wire : SyncWire.model(json, png).later());
    }

    /** Retire un modèle (retour au défaut) ; la révision du retrait, ou -1 s'il n'était pas modifié. */
    static int remove(String id) {
        Entry old = ENTRIES.remove(id);
        if (old == null) {
            return -1;
        }
        if (dir != null) {
            archive(old);
            DeferredFiles.delete(dir.resolve(id + ".json"));
            DeferredFiles.delete(dir.resolve(id + ".png"));
            DeferredFiles.delete(dir.resolve(id + ".sum"));
            if (ModelLimits.custom(id)) {
                // Un identifiant personnalisé supprimé laisse son historique : borné en nombre de dossiers.
                Path history = dir.resolve("history");
                java.util.Set<String> live = new java.util.HashSet<>(ENTRIES.keySet());
                DeferredFiles.afterFlush(history, () -> pruneFolders(history, ORPHANS_KEPT,
                        name -> ModelLimits.known(name) || live.contains(name)));
            }
        }
        return ++revision;
    }

    /** Historiques gardés pour des modèles personnalisés supprimés (les plus récents ; les autres sont effacés). */
    static final int ORPHANS_KEPT = 16;

    /**
     * Ne garde, parmi les sous-dossiers de {@code parent} que {@code keep} ne protège pas, que les {@code max}
     * modifiés le plus récemment ; les autres sont effacés avec leur contenu. Hors du thread serveur. Borne le disque
     * quand des identifiants (modèles personnalisés, états de clip) sont créés puis supprimés sans fin.
     */
    static void pruneFolders(Path parent, int max, java.util.function.Predicate<String> keep) {
        if (!Files.isDirectory(parent)) {
            return;
        }
        try {
            List<Path> orphans;
            try (Stream<Path> list = Files.list(parent)) {
                orphans = new ArrayList<>(list.filter(p -> Files.isDirectory(p, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                        && !keep.test(p.getFileName().toString())).toList());
            }
            if (orphans.size() <= max) {
                return;
            }
            Map<Path, Long> age = new java.util.HashMap<>();
            for (Path folder : orphans) {
                age.put(folder, Files.getLastModifiedTime(folder).toMillis());
            }
            orphans.sort(Comparator.comparing((Path p) -> age.get(p)).reversed()
                    .thenComparing(p -> p.getFileName().toString()));
            for (int i = max; i < orphans.size(); i++) {
                deleteTree(orphans.get(i));
            }
        } catch (IOException | java.io.UncheckedIOException e) {
            ArcadiaDungeon.LOGGER.warn("models event=history_prune_failed folder={} : {}", parent, e.getMessage());
        }
    }

    /** Message d'un analyseur : un refus déjà codé part tel quel, le reste devient le détail de {@code code}. */
    static String refusal(String code, String message) {
        if (message != null) {
            int cut = message.indexOf(Problem.SEPARATOR);
            String head = cut < 0 ? message : message.substring(0, cut);
            if (Problem.validCode(head) && (cut >= 0 || head.indexOf('_') > 0)) {
                return message;
            }
        }
        return Problems.detailed(code, message);
    }

    private static void deleteTree(Path folder) throws IOException {
        List<Path> all;
        try (Stream<Path> walk = Files.walk(folder)) {
            all = walk.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path each : all) {
            Files.deleteIfExists(each);
        }
        ArcadiaDungeon.LOGGER.info("models event=history_pruned folder={}", folder.getFileName());
    }

    private static void archive(Entry old) {
        if (old == null) {
            return;
        }
        Path folder = dir.resolve("history").resolve(old.id());
        String stamp = Long.toString(System.currentTimeMillis()) + "-" + old.revision();
        DeferredFiles.writeBytes(folder.resolve(stamp + ".json"), old.json());
        DeferredFiles.writeBytes(folder.resolve(stamp + ".png"), old.png());
        // Après le vidage : la version archivée à l'instant compte dans l'élagage.
        DeferredFiles.afterFlush(folder, () -> prune(folder));
    }

    /** Versions gardées d'un modèle, les plus récentes d'abord (lecture de dossier : hors du thread serveur). */
    static List<String> history(String id) {
        Path base = dir;
        if (base == null) {
            return List.of();
        }
        // Une version archivée à l'instant attend peut-être encore son écriture différée : elle doit être listée.
        com.arcadia.dungeon.archive.DeferredFiles.flush();
        Path folder = base.resolve("history").resolve(id);
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> list = Files.list(folder)) {
            return list.map(p -> p.getFileName().toString()).filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5))
                    .filter(com.arcadia.dungeon.net.ModelHistoryAsk::validStamp)
                    .sorted(Comparator.reverseOrder()).limit(HISTORY_KEPT).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** JSON et PNG d'une version gardée, ou {@code null} (hors du thread serveur ; tailles bornées). */
    static byte[][] historyRead(String id, String stamp) {
        Path base = dir;
        if (base == null) {
            return null;
        }
        com.arcadia.dungeon.archive.DeferredFiles.flush();
        Path json = base.resolve("history").resolve(id).resolve(stamp + ".json");
        Path png = json.resolveSibling(stamp + ".png");
        try {
            if (!Files.isRegularFile(json) || !Files.isRegularFile(png)
                    || Files.size(json) > com.arcadia.dungeon.core.model.ModelLimits.MAX_JSON_BYTES
                    || Files.size(png) > com.arcadia.dungeon.core.model.ModelLimits.MAX_PNG_BYTES) {
                return null;
            }
            return new byte[][] {Files.readAllBytes(json), Files.readAllBytes(png)};
        } catch (IOException e) {
            return null;
        }
    }

    /** Ne garde que les dernières versions (hors du thread serveur). */
    private static void prune(Path folder) {
        if (!Files.isDirectory(folder)) {
            return;
        }
        try (Stream<Path> list = Files.list(folder)) {
            List<Path> files = new ArrayList<>(list.filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing((Path p) -> p.getFileName().toString()).reversed()).toList());
            for (int i = HISTORY_KEPT; i < files.size(); i++) {
                Path json = files.get(i);
                String name = json.getFileName().toString();
                Files.deleteIfExists(json);
                Files.deleteIfExists(json.resolveSibling(name.substring(0, name.length() - 5) + ".png"));
            }
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.warn("models event=history_prune_failed folder={} : {}", folder, e.getMessage());
        }
    }

    /** Fichiers lus et vérifiés (hors du thread serveur) : identifiant → modèle bon. */
    record Loaded(String id, byte[] json, byte[] png, ModelDefinition model, SyncWire wire) {}

    /**
     * Lit le dossier ; un fichier invalide est signalé et ignoré (le modèle par défaut reste). Le plafond global
     * {@code maxPublishedModelBytes} vaut aussi ici : les modèles qui le feraient dépasser sont signalés et ignorés
     * (fichiers posés à la main, plafond baissé depuis la publication).
     */
    static List<Loaded> read(Path directory) {
        List<Loaded> out = new ArrayList<>();
        if (!Files.isDirectory(directory)) {
            return out;
        }
        long budget = com.arcadia.dungeon.server.ServerSettings.maxPublishedModelBytes();
        long used = 0;
        for (String id : CustomModels.ids(directory)) {
            Loaded loaded = readOne(directory, id, true);
            if (loaded == null) {
                continue;
            }
            long size = (long) loaded.json().length + loaded.png().length;
            if (used + size > budget) {
                ArcadiaDungeon.LOGGER.warn("models event=file_refused id={} : {}", id, Problems.budget());
                continue;
            }
            used += size;
            out.add(loaded);
        }
        return out;
    }

    /**
     * Octets des fichiers de modèles posés dans le dossier (tailles lues, rien n'est ouvert) : la part du plafond
     * global déjà prise quand les clips sont relus. Hors du thread serveur.
     */
    static long diskBytes(Path directory) {
        long total = 0;
        for (String id : CustomModels.ids(directory)) {
            try {
                Path json = directory.resolve(id + ".json");
                Path png = directory.resolve(id + ".png");
                if (Files.isRegularFile(json) && Files.isRegularFile(png)) {
                    total += Files.size(json) + Files.size(png);
                }
            } catch (IOException e) {
                // Illisible : la relecture des modèles le signale.
            }
        }
        return total;
    }

    /** Lit et vérifie un modèle du dossier ; {@code null} s'il est absent ou refusé ({@code log} : le signaler). */
    static Loaded readOne(Path directory, String id, boolean log) {
        Path json = directory.resolve(id + ".json");
        Path png = directory.resolve(id + ".png");
        if (!Files.isRegularFile(json)) {
            return null;
        }
        try {
            if (!Files.isRegularFile(png) || Files.size(json) > ModelLimits.MAX_JSON_BYTES
                    || Files.size(png) > ModelLimits.MAX_PNG_BYTES) {
                if (log) {
                    ArcadiaDungeon.LOGGER.warn("models event=file_refused id={} : texture absente ou fichier trop gros",
                            id);
                }
                return null;
            }
            byte[] jsonBytes = Files.readAllBytes(json);
            byte[] pngBytes = Files.readAllBytes(png);
            Path sum = directory.resolve(id + ".sum");
            if (Files.isRegularFile(sum) && Files.size(sum) <= 32 && !Files.readString(sum).strip()
                    .equals(Long.toHexString(ModelLimits.fingerprint(jsonBytes, pngBytes)))) {
                if (log) {
                    ArcadiaDungeon.LOGGER.warn("models event=file_refused id={} : JSON et PNG dépareillés (écriture"
                            + " interrompue ?) ; restaurer une version de l'historique, ou supprimer {}.sum si les"
                            + " fichiers ont été posés à la main", id, id);
                }
                return null;
            }
            Checked checked = check(id, jsonBytes, pngBytes);
            if (checked.ok()) {
                return new Loaded(id, jsonBytes, pngBytes, checked.model(), checked.wire());
            }
            if (log) {
                ArcadiaDungeon.LOGGER.warn("models event=file_refused id={} : {}", id, checked.problem());
            }
        } catch (IOException e) {
            if (log) {
                ArcadiaDungeon.LOGGER.warn("models event=file_unreadable id={} : {}", id, e.getMessage());
            }
        }
        return null;
    }

    /** Remplace tout par ce qui vient d'être lu (thread serveur) ; rend les identifiants qui ont disparu. */
    static List<String> replace(List<Loaded> loaded) {
        List<String> gone = new ArrayList<>(ENTRIES.keySet());
        ENTRIES.clear();
        for (Loaded l : loaded) {
            ENTRIES.put(l.id(), entry(l.id(), l.json(), l.png(), l.model(), "", l.wire()));
            gone.remove(l.id());
        }
        return gone;
    }

    static int nextRevision() {
        return ++revision;
    }

    static void clear() {
        ENTRIES.clear();
        dir = null;
    }
}
