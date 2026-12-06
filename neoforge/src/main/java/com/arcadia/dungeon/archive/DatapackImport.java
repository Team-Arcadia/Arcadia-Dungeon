package com.arcadia.dungeon.archive;

import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.model.ModelStore;
import java.util.Base64;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.admin.AdminStore;
import com.arcadia.dungeon.core.archive.ArchiveNames;
import com.arcadia.dungeon.core.archive.PackRemovals;
import com.arcadia.dungeon.core.creator.CreatedDungeon;
import com.arcadia.dungeon.core.dialogue.DialogueLine;
import com.arcadia.dungeon.core.dialogue.DialogueNode;
import com.arcadia.dungeon.core.dialogue.DialogueTree;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.creator.CreatorSetup;
import com.google.gson.JsonParser;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Import d'un pack exporté comme surcouche du monde : chaque élément passe par le service habituel (mêmes contrôles
 * que le menu), est écrit dans la configuration du monde et gardé dans l'historique. Les fichiers sont lus hors du
 * thread serveur ({@link #read}), bornés (nombre, taille, chemins sans {@code ..}), leurs modèles et clips vérifiés
 * hors du thread serveur aussi ({@link ImportChecks}), puis appliqués sur le thread serveur ({@link #applySpread}).
 * Les kits et structures ne sont pas des surcouches : ils restent dans le pack.
 */
public final class DatapackImport {

    public static final int MAX_FILES = 512;
    public static final int MAX_FILE = 64 * 1024;
    public static final int MAX_TOTAL = 4 * 1024 * 1024;
    /** Octets de modèles (JSON et textures) dans un pack au plus. */
    public static final int MAX_MODEL_TOTAL = 16 * 1024 * 1024;
    private static final Set<String> FOLDERS = Set.of("dungeon_quest", "dungeon_removed", "dungeon_dialogue",
            "dungeon_chest_loot", "dungeon_enemy", "dungeon_custom_enemy", "dungeon", "dungeon_created",
            com.arcadia.dungeon.sanctuary.NpcLooks.FOLDER, DatapackExport.FX_FOLDER);

    /** Bilan d'un import. */
    public record Result(int applied, int refused, List<String> problems) {
        public String summary() {
            return Problem.of("import_summary", applied, refused)
                    + (problems.isEmpty() ? "" : " ; " + String.join(" ; ", problems.subList(0,
                    Math.min(3, problems.size()))));
        }
    }

    private DatapackImport() {}

    /** Le pack {@code datapacks/<nom>} s'il est un export, sinon l'archive {@code arcadia_dungeon_exports/<nom>.zip}. */
    public static Path locate(MinecraftServer server, String name) throws IOException {
        Path folder = ArchiveNames.inside(DatapackExport.datapacks(server), name);
        if (Files.isRegularFile(folder.resolve(DatapackExport.MARKER))) {
            return folder;
        }
        Path zip = ArchiveNames.inside(DatapackExport.exports(server), name + ".zip");
        if (Files.isRegularFile(zip)) {
            return zip;
        }
        throw new IOException(Problem.of("import_not_found", name));
    }

    /** Fichiers JSON des dossiers du mod, par chemin dans le pack ; refuse un chemin dangereux ou un pack trop gros. */
    public static Map<String, String> read(Path source) throws IOException {
        Map<String, String> files = new TreeMap<>();
        // Octets lus : fichiers du mod, puis modèles (budgets séparés).
        int[] total = {0, 0};
        if (Files.isDirectory(source)) {
            List<Path> all;
            try (Stream<Path> walk = Files.walk(source, 8)) {
                all = walk.filter(Files::isRegularFile).toList();
            }
            for (Path file : all) {
                String relative = source.relativize(file).toString().replace('\\', '/');
                if (!wanted(relative)) {
                    continue;
                }
                if (Files.size(file) > limit(relative)) {
                    throw new IOException(Problem.of("import_file_too_big", relative));
                }
                add(files, relative, Files.readAllBytes(file), total);
            }
            return files;
        }
        try (InputStream in = Files.newInputStream(source); ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry entry;
            int entries = 0;
            while ((entry = zip.getNextEntry()) != null) {
                if (++entries > MAX_FILES * 4) {
                    throw new IOException(Problem.of("import_too_many_entries", MAX_FILES * 4));
                }
                String name = entry.getName();
                if (!ArchiveNames.safeEntry(name.endsWith("/") ? name.substring(0, name.length() - 1) : name)) {
                    throw new IOException(Problem.of("import_path_refused", clip(name)));
                }
                if (entry.isDirectory() || !wanted(name)) {
                    continue;
                }
                byte[] bytes = zip.readNBytes(limit(name) + 1);
                if (bytes.length > limit(name)) {
                    throw new IOException(Problem.of("import_file_too_big", name));
                }
                add(files, name, bytes, total);
            }
        }
        return files;
    }

    /** Modèles de l'atelier : {@code data/<espace>/arcadia_models/<id>.json} et {@code .png}. */
    private static boolean model(String path) {
        String[] parts = path.split("/");
        return parts.length == 4 && parts[0].equals("data") && parts[2].equals(ModelStore.FOLDER)
                && (path.endsWith(".json") || path.endsWith(".png")) && ArchiveNames.safeEntry(path);
    }

    /** Clips d'animation de l'atelier : {@code data/<espace>/arcadia_models/<id>/anim/<etat>.json}. */
    private static boolean clipFile(String path) {
        String[] parts = path.split("/");
        return parts.length == 6 && parts[0].equals("data") && parts[2].equals(ModelStore.FOLDER)
                && parts[4].equals(com.arcadia.dungeon.model.AnimStore.FOLDER) && path.endsWith(".json")
                && ArchiveNames.safeEntry(path);
    }

    /** Taille permise d'un fichier du pack : les modèles, leurs textures et les clips ont leurs propres plafonds. */
    private static int limit(String path) {
        if (path.split("/").length == 4 && path.split("/")[2].equals(DatapackExport.FX_FOLDER)) {
            return com.arcadia.dungeon.core.fx.FxEffectLimits.MAX_JSON_BYTES;
        }
        if (clipFile(path)) {
            return com.arcadia.dungeon.core.anim.AnimJson.MAX_JSON_BYTES;
        }
        if (!model(path)) {
            return MAX_FILE;
        }
        return path.endsWith(".png") ? ModelLimits.MAX_PNG_BYTES : ModelLimits.MAX_JSON_BYTES;
    }

    private static boolean wanted(String path) {
        if (model(path) || clipFile(path)) {
            return true;
        }
        String[] parts = path.split("/");
        return parts.length >= 4 && parts[0].equals("data") && FOLDERS.contains(parts[2]) && path.endsWith(".json")
                && ArchiveNames.safeEntry(path);
    }

    private static void add(Map<String, String> files, String path, byte[] bytes, int[] total) throws IOException {
        if (model(path) || clipFile(path)) {
            // Budget à part pour les modèles ; une texture voyage en base64 dans la table des fichiers.
            modelBytes(total, bytes.length);
            if (files.size() >= MAX_FILES) {
                throw new IOException(Problem.of("import_pack_too_many", MAX_FILES));
            }
            files.put(path, path.endsWith(".png") ? Base64.getEncoder().encodeToString(bytes)
                    : new String(bytes, StandardCharsets.UTF_8));
            return;
        }
        total[0] += bytes.length;
        if (files.size() >= MAX_FILES || total[0] > MAX_TOTAL) {
            throw new IOException(Problem.of("import_pack_too_big", MAX_FILES, MAX_TOTAL / 1024));
        }
        files.put(path, new String(bytes, StandardCharsets.UTF_8));
    }

    private static void modelBytes(int[] total, int length) throws IOException {
        total[1] += length;
        if (total[1] > MAX_MODEL_TOTAL) {
            throw new IOException(Problem.of("import_models_too_big", MAX_MODEL_TOTAL / 1024 / 1024));
        }
    }

    private static String clip(String text) {
        return text.length() > 80 ? text.substring(0, 80) + "…" : text;
    }

    // ---------------------------------------------------------------- application (thread serveur)

    private record File(String folder, String id, String path, String json) {}

    /** Fichiers appliqués par tick quand l'import est étalé ({@link #applySpread}). */
    public static final int PER_TICK = 32;

    /**
     * Applique tout le pack d'un coup (tests) : un seul lot, donc une écriture par surcouche et une seule entrée
     * d'historique {@code import}. Modèles et clips sont vérifiés sur le thread appelant.
     */
    public static Result apply(MinecraftServer server, Map<String, String> files, String by) {
        return apply(server, files, by, "import");
    }

    public static Result apply(MinecraftServer server, Map<String, String> files, String by, String name) {
        Job job = new Job(server, files, ImportChecks.of(files), by, name);
        DeferredFiles.hold();
        try {
            while (!job.step(Integer.MAX_VALUE)) {
                // tout en une fois
            }
        } finally {
            DeferredFiles.release();
        }
        return job.result();
    }

    /**
     * Applique le pack étalé sur plusieurs ticks ({@value #PER_TICK} fichiers par tick), sur le thread serveur ; les
     * écritures restent retenues jusqu'à la fin. Les modèles et les clips sont d'abord vérifiés hors du thread
     * serveur ; {@code done} reçoit le bilan sur le thread serveur, à la fin.
     */
    public static void applySpread(MinecraftServer server, Map<String, String> files, String by, String name,
                                   java.util.function.Consumer<Result> done) {
        java.util.concurrent.CompletableFuture.supplyAsync(() -> ImportChecks.of(files),
                net.minecraft.Util.backgroundExecutor()).whenCompleteAsync((checks, error) -> {
                    try {
                        if (error != null) {
                            throw new IllegalStateException(error);
                        }
                        spread(server, new Job(server, files, checks, by, name), done);
                    } catch (RuntimeException e) {
                        ArcadiaDungeon.LOGGER.error("import event=failed name={}", name, e);
                        done.accept(new Result(0, files.size(), List.of(String.valueOf(e.getMessage()))));
                    }
                }, server);
    }

    private static void spread(MinecraftServer server, Job job, java.util.function.Consumer<Result> done) {
        DeferredFiles.hold();
        Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            boolean finished;
            try {
                finished = job.step(PER_TICK);
            } catch (RuntimeException e) {
                DeferredFiles.release();
                throw e;
            }
            if (finished) {
                DeferredFiles.release();
                done.accept(job.result());
            } else {
                server.tell(new net.minecraft.server.TickTask(server.getTickCount() + 1, tick[0]));
            }
        };
        tick[0].run();
    }

    /** Un import en cours : fichiers dans l'ordre d'application, avancée, bilan. */
    private static final class Job {
        private final MinecraftServer server;
        private final String by;
        private final String name;
        private final List<File> ordered = new ArrayList<>();
        private final List<String> problems = new ArrayList<>();
        private final int[] counts = {0, 0};
        /** Modèles et clips déjà vérifiés. */
        private final ImportChecks checks;
        private int next;

        Job(MinecraftServer server, Map<String, String> files, ImportChecks checks, String by, String name) {
            this.server = server;
            this.checks = checks;
            this.by = by;
            this.name = name;
            List<File> parsed = new ArrayList<>();
            for (Map.Entry<String, String> entry : files.entrySet()) {
                String[] parts = entry.getKey().split("/", 4);
                if (parts[2].equals(ModelStore.FOLDER) && parts[3].endsWith(".png")) {
                    continue;
                }
                String path = parts[3].substring(0, parts[3].length() - ".json".length());
                parsed.add(new File(parts[2], parts[1] + ":" + path, path, entry.getValue()));
            }
            // Modèles d'abord (un ennemi peut les nommer), ennemis génériques avant les donjons (boss « custom:<id> »),
            // donjons avant les donjons créés (leur modèle), retraits avant les écritures.
            // Effets publiés avant les génériques qui citent leurs actions : effets, puis actions, puis liaisons.
            for (int rank = 0; rank < 3; rank++) {
                for (File file : parsed) {
                    if (file.folder().equals(DatapackExport.FX_FOLDER) && fxRank(file.path()) == rank) {
                        ordered.add(file);
                    }
                }
            }
            for (String folder : List.of(ModelStore.FOLDER, "dungeon_enemy", "dungeon_custom_enemy", "dungeon",
                    "dungeon_removed", "dungeon_quest", "dungeon_dialogue", "dungeon_chest_loot", "dungeon_created",
                    com.arcadia.dungeon.sanctuary.NpcLooks.FOLDER)) {
                for (File file : parsed) {
                    if (file.folder().equals(folder)) {
                        ordered.add(file);
                    }
                }
            }
        }

        /** Applique au plus {@code max} fichiers ; vrai quand tout est fait (l'entrée d'historique est alors gardée). */
        boolean step(int max) {
            ChangeLog.batch(ChangeLog.IMPORT, () -> {
                for (int n = 0; n < max && next < ordered.size(); n++) {
                    File file = ordered.get(next++);
                    String problem;
                    try {
                        problem = !file.folder().equals(ModelStore.FOLDER) ? one(server, file, by, counts)
                                : file.path().indexOf('/') >= 0 ? clip(file) : model(file);
                    } catch (DataException | IllegalStateException | IllegalArgumentException e) {
                        problem = e.getMessage();
                    }
                    if (problem != null) {
                        counts[1]++;
                        problems.add(file.id() + " : " + problem);
                    }
                }
                return null;
            });
            if (next < ordered.size()) {
                return false;
            }
            ChangeLog.note(ChangeLog.IMPORT, name, ChangeLog.IMPORT, by, "", result().summary());
            return true;
        }

        /** Modèle de l'atelier : publié comme le ferait le staff (mêmes vérifications), avec sa texture. */
        private String model(File file) {
            ImportChecks.Model model = checks.model(file.path());
            if (model == null) {
                return Problem.of("import_texture_missing");
            }
            String problem = com.arcadia.dungeon.model.ModelSetup.service().publish(server, by, file.path(),
                    model.json(), model.png(), model.checked());
            if (problem.isEmpty()) {
                counts[0]++;
                return null;
            }
            return problem;
        }

        /** Clip d'animation ({@code <id>/anim/<etat>}) : publié comme le ferait le staff, mêmes vérifications. */
        private String clip(File file) {
            ImportChecks.Clip clip = checks.clip(file.path());
            if (clip == null) {
                return Problem.of("import_clip_path");
            }
            String problem = com.arcadia.dungeon.model.ModelSetup.service().anims().publish(server, by, clip.model(),
                    clip.state(), clip.json(), clip.problem());
            if (problem.isEmpty()) {
                counts[0]++;
                return null;
            }
            return problem;
        }

        Result result() {
            return new Result(counts[0], counts[1], List.copyOf(problems));
        }
    }

    private static String compact(String json) {
        return JsonParser.parseString(json).toString();
    }

    /** {@code null} si appliqué, sinon la raison. */
    private static String one(MinecraftServer server, File file, String by, int[] counts) {
        AdminService admin = ArcadiaDungeon.admin();
        String json = compact(file.json());
        switch (file.folder()) {
            case "dungeon_quest" -> {
                return counted(admin.saveQuest(server, file.id(), json, by), counts);
            }
            case "dungeon_enemy" -> {
                return counted(ArcadiaDungeon.content().saveEnemy(server, file.id(), json, by), counts);
            }
            case DatapackExport.FX_FOLDER -> {
                String problem = com.arcadia.dungeon.model.ModelSetup.service().fx().publish(server, by, file.path(),
                        file.json().getBytes(StandardCharsets.UTF_8));
                return counted(problem.isEmpty() ? null : problem, counts);
            }
            case "dungeon_custom_enemy" -> {
                if (!ArcadiaDungeon.content().mayEditCustom(server, by)) {
                    return Problem.of("content_custom_denied");
                }
                return counted(ArcadiaDungeon.content().saveCustom(server, file.id(), json, by), counts);
            }
            case "dungeon" -> {
                return counted(ArcadiaDungeon.content().saveDungeon(server, file.id(), json, by), counts);
            }
            case com.arcadia.dungeon.sanctuary.NpcLooks.FOLDER -> {
                // Après les modèles (ordre du lot) : l'allure peut nommer un modèle du même pack.
                String problem = com.arcadia.dungeon.sanctuary.NpcLooks.save(file.path(), json, by);
                if (problem.isEmpty()) {
                    counts[0]++;
                    return null;
                }
                return problem;
            }
            case "dungeon_chest_loot" -> {
                return counted(ArcadiaDungeon.lootAdmin().setTable(server, file.id(), json, false, by), counts);
            }
            case "dungeon_removed" -> {
                PackRemovals removals = PackRemovals.parse(file.id(), json);
                List<String> refused = new ArrayList<>();
                for (String quest : removals.quests()) {
                    if (admin.store().current().removed().contains(quest)) {
                        continue;
                    }
                    AdminService.Result result = admin.deleteQuest(server, quest, by);
                    if (result.ok()) {
                        counts[0]++;
                    } else {
                        refused.add(quest + " : " + result.message());
                    }
                }
                for (String table : removals.chestLoot()) {
                    if (ArcadiaDungeon.lootAdmin().tables().current().removed().contains(table)) {
                        continue;
                    }
                    String problem = ArcadiaDungeon.lootAdmin().setTable(server, table, null, true, by);
                    if (problem == null) {
                        counts[0]++;
                    } else {
                        refused.add(table + " : " + problem);
                    }
                }
                return refused.isEmpty() ? null : Problem.of("import_removals_refused") + " ; " + String.join(" ; ", refused);
            }
            case "dungeon_dialogue" -> {
                return lines(server, file, json, by, counts);
            }
            case "dungeon_created" -> {
                CreatedDungeon read = CreatorSetup.parseCreated(file.id(), json);
                String slug = file.path();
                CreatedDungeon local = new CreatedDungeon(CreatedDungeon.PREFIX + slug, read.name(), read.template(),
                        read.spec());
                String problem = CreatorSetup.service().setCreated(server, local.id(), local, by, ChangeLog.IMPORT);
                if (problem == null) {
                    counts[0]++;
                }
                return problem;
            }
            default -> {
                return Problem.of("import_folder_unknown");
            }
        }
    }

    private static int fxRank(String id) {
        return com.arcadia.dungeon.core.fx.FxEffectLimits.BINDINGS.equals(id) ? 2
                : com.arcadia.dungeon.core.fx.FxEffectLimits.isAction(id) ? 1 : 0;
    }

    private static String counted(AdminService.Result result, int[] counts) {
        if (result.ok()) {
            counts[0]++;
            return null;
        }
        return result.message();
    }

    private static String counted(String problem, int[] counts) {
        if (problem == null) {
            counts[0]++;
        }
        return problem;
    }

    /** Répliques réécrites d'un arbre du datapack (clé {@link AdminStore#EDITED_LINE}) ; le reste est ignoré. */
    private static String lines(MinecraftServer server, File file, String json, String by, int[] counts) {
        DialogueTree base = ArcadiaDungeon.dialogues().trees().base(file.id()).orElse(null);
        if (base == null) {
            return Problem.of("import_dialogue_unknown");
        }
        DialogueTree read = ArcadiaDungeon.dialogues().trees().parse(file.id(), json);
        List<String> refused = new ArrayList<>();
        for (DialogueNode node : read.nodes().values()) {
            DialogueNode original = base.node(node.id());
            for (int i = 0; i < node.lines().size(); i++) {
                DialogueLine line = node.lines().get(i);
                if (original == null || i >= original.lines().size() || !AdminStore.EDITED_LINE.equals(line.text())) {
                    continue;
                }
                AdminService.Result result = ArcadiaDungeon.admin().setLine(server, file.id(), node.id(), i,
                        line.fallback(), by);
                if (result.ok()) {
                    counts[0]++;
                } else {
                    refused.add(node.id() + " " + i + " : " + result.message());
                }
            }
        }
        return refused.isEmpty() ? null : Problem.of("import_lines_refused") + " ; " + String.join(" ; ", refused);
    }
}
