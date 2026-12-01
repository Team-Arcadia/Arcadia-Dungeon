package com.arcadia.dungeon.archive;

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
 * thread serveur ({@link #read}), bornés (nombre, taille, chemins sans {@code ..}), puis appliqués sur le thread
 * serveur ({@link #apply}). Les kits et structures ne sont pas des surcouches : ils restent dans le pack.
 */
public final class DatapackImport {

    public static final int MAX_FILES = 512;
    public static final int MAX_FILE = 64 * 1024;
    public static final int MAX_TOTAL = 4 * 1024 * 1024;
    private static final Set<String> FOLDERS = Set.of("dungeon_quest", "dungeon_removed", "dungeon_dialogue",
            "dungeon_chest_loot", "dungeon_enemy", "dungeon", "dungeon_created");

    /** Bilan d'un import. */
    public record Result(int applied, int refused, List<String> problems) {
        public String summary() {
            return applied + " appliqué(s), " + refused + " refusé(s)"
                    + (problems.isEmpty() ? "" : " : " + String.join(" ; ", problems.subList(0,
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
        throw new IOException("aucun export « " + name + " »");
    }

    /** Fichiers JSON des dossiers du mod, par chemin dans le pack ; refuse un chemin dangereux ou un pack trop gros. */
    public static Map<String, String> read(Path source) throws IOException {
        Map<String, String> files = new TreeMap<>();
        int[] total = {0};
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
                if (Files.size(file) > MAX_FILE) {
                    throw new IOException("fichier trop gros : " + relative);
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
                    throw new IOException("archive de plus de " + (MAX_FILES * 4) + " entrées");
                }
                String name = entry.getName();
                if (!ArchiveNames.safeEntry(name.endsWith("/") ? name.substring(0, name.length() - 1) : name)) {
                    throw new IOException("chemin refusé dans l'archive : " + clip(name));
                }
                if (entry.isDirectory() || !wanted(name)) {
                    continue;
                }
                byte[] bytes = zip.readNBytes(MAX_FILE + 1);
                if (bytes.length > MAX_FILE) {
                    throw new IOException("fichier trop gros : " + name);
                }
                add(files, name, bytes, total);
            }
        }
        return files;
    }

    private static boolean wanted(String path) {
        String[] parts = path.split("/");
        return parts.length >= 4 && parts[0].equals("data") && FOLDERS.contains(parts[2]) && path.endsWith(".json")
                && ArchiveNames.safeEntry(path);
    }

    private static void add(Map<String, String> files, String path, byte[] bytes, int[] total) throws IOException {
        total[0] += bytes.length;
        if (files.size() >= MAX_FILES || total[0] > MAX_TOTAL) {
            throw new IOException("pack trop gros (" + MAX_FILES + " fichiers, " + (MAX_TOTAL / 1024) + " Kio au plus)");
        }
        files.put(path, new String(bytes, StandardCharsets.UTF_8));
    }

    private static String clip(String text) {
        return text.length() > 80 ? text.substring(0, 80) + "…" : text;
    }

    // ---------------------------------------------------------------- application (thread serveur)

    private record File(String folder, String id, String path, String json) {}

    /** Fichiers appliqués par tick quand l'import est étalé ({@link #applySpread}). */
    public static final int PER_TICK = 32;

    /**
     * Applique tout le pack d'un coup (commande, tests) : un seul lot, donc une écriture par surcouche et une seule
     * entrée d'historique {@code import}.
     */
    public static Result apply(MinecraftServer server, Map<String, String> files, String by) {
        return apply(server, files, by, "import");
    }

    public static Result apply(MinecraftServer server, Map<String, String> files, String by, String name) {
        Job job = new Job(server, files, by, name);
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
     * écritures restent retenues jusqu'à la fin. {@code done} reçoit le bilan sur le thread serveur.
     */
    public static void applySpread(MinecraftServer server, Map<String, String> files, String by, String name,
                                   java.util.function.Consumer<Result> done) {
        Job job = new Job(server, files, by, name);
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
        private int next;

        Job(MinecraftServer server, Map<String, String> files, String by, String name) {
            this.server = server;
            this.by = by;
            this.name = name;
            List<File> parsed = new ArrayList<>();
            for (Map.Entry<String, String> entry : files.entrySet()) {
                String[] parts = entry.getKey().split("/", 4);
                String path = parts[3].substring(0, parts[3].length() - ".json".length());
                parsed.add(new File(parts[2], parts[1] + ":" + path, path, entry.getValue()));
            }
            // Donjons avant les donjons créés (leur modèle), retraits avant les écritures.
            for (String folder : List.of("dungeon_enemy", "dungeon", "dungeon_removed", "dungeon_quest",
                    "dungeon_dialogue", "dungeon_chest_loot", "dungeon_created")) {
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
                        problem = one(server, file, by, counts);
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
            case "dungeon" -> {
                return counted(ArcadiaDungeon.content().saveDungeon(server, file.id(), json, by), counts);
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
                        refused.add(quest + " (" + result.message() + ")");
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
                        refused.add(table + " (" + problem + ")");
                    }
                }
                return refused.isEmpty() ? null : "retraits refusés : " + String.join(", ", refused);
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
                return "dossier inconnu";
            }
        }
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
            return "dialogue inconnu du datapack";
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
                    refused.add(node.id() + " " + i + " (" + result.message() + ")");
                }
            }
        }
        return refused.isEmpty() ? null : "répliques refusées : " + String.join(", ", refused);
    }
}
