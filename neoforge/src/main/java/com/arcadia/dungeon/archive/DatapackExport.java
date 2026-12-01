package com.arcadia.dungeon.archive;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.admin.AdminStore;
import com.arcadia.dungeon.core.admin.ContentOverrides;
import com.arcadia.dungeon.core.admin.WorldOverrides;
import com.arcadia.dungeon.core.archive.ArchiveNames;
import com.arcadia.dungeon.core.archive.PackRemovals;
import com.arcadia.dungeon.core.creator.CreatedDungeon;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonWriter;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import com.arcadia.dungeon.core.gear.ChestTableOverrides;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestWriter;
import com.arcadia.dungeon.creator.CreatorSetup;
import com.arcadia.dungeon.editor.KitPack;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.SharedConstants;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Export des réglages du monde en datapack : surcouches (quêtes, retraits, répliques, butin des coffres, ennemis,
 * donjons), donjons créés, kits modifiés par l'éditeur, au format des dossiers que le mod lit. Le contenu est préparé
 * sur le thread serveur ({@link #collect}, rapide : quelques centaines de petits JSON), puis écrit ailleurs
 * ({@link #write}) : dossier {@code <monde>/datapacks/<nom>} et archive {@code arcadia_dungeon_exports/<nom>.zip}.
 * Rechargé seul, surcouches vidées, le pack redonne le même contenu.
 */
public final class DatapackExport {

    /** Fichier à la racine d'un pack exporté : reconnaît un export (réécrit, importable). */
    public static final String MARKER = "arcadia_dungeon_export.json";
    public static final String EXPORTS = "arcadia_dungeon_exports";
    public static final String DEFAULT_NAMESPACE = ArcadiaDungeon.MOD_ID;
    private static final Gson PRETTY = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

    /** Ce qui est exporté ; l'ordre suit {@code ArchiveAction.category}. */
    public enum Category {
        ALL("tout"), LOOT("butin"), ENEMIES("ennemis"), DUNGEONS("donjons"), QUESTS("quetes"), CREATED("crees"),
        KITS("kits");

        public final String id;

        Category(String id) {
            this.id = id;
        }

        boolean has(Category part) {
            return this == ALL || this == part;
        }

        /** Mot de la commande : avec ou sans accents. */
        public static Category byWord(String word) {
            String plain = word.toLowerCase(Locale.ROOT).replace('ê', 'e').replace('é', 'e');
            for (Category c : values()) {
                if (c.id.equals(plain)) {
                    return c;
                }
            }
            return null;
        }
    }

    /**
     * Ce qui sera écrit : fichiers (chemin dans le pack → contenu), copies (fichiers des kits), notes sur ce qui n'a
     * pas pu être exporté, compte par genre.
     */
    public record Plan(String name, String namespace, Category category, Map<String, byte[]> files,
                       Map<String, Path> copies, List<String> notes, Map<String, Integer> counts) {

        public int size() {
            return files.size() + copies.size();
        }

        public String summary() {
            StringBuilder text = new StringBuilder();
            counts.forEach((kind, count) -> {
                if (count > 0) {
                    text.append(text.isEmpty() ? "" : ", ").append(kind).append(' ').append(count);
                }
            });
            return text.isEmpty() ? "aucune modification" : text.toString();
        }
    }

    /** Où le pack a été écrit. */
    public record Written(Path folder, Path zip, int files) {}

    private DatapackExport() {}

    /** Dossiers imposés par les GameTests (jamais le vrai dossier datapacks du monde de test) ; null : les vrais. */
    private static volatile Path testDatapacks;
    private static volatile Path testExports;

    public static void useFolders(Path datapacks, Path exports) {
        testDatapacks = datapacks;
        testExports = exports;
    }

    public static Path datapacks(MinecraftServer server) {
        Path test = testDatapacks;
        return test != null ? test : server.getWorldPath(LevelResource.DATAPACK_DIR);
    }

    public static Path exports(MinecraftServer server) {
        Path test = testExports;
        return test != null ? test : server.getServerDirectory().resolve(EXPORTS);
    }

    // ---------------------------------------------------------------- préparation (thread serveur)

    public static Plan collect(MinecraftServer server, String name, String namespace, Category category, String by) {
        boolean custom = !namespace.equals(DEFAULT_NAMESPACE);
        Map<String, byte[]> files = new TreeMap<>();
        Map<String, Path> copies = new TreeMap<>();
        List<String> notes = new ArrayList<>();
        Map<String, Integer> counts = new LinkedHashMap<>();
        Set<String> removedQuests = new TreeSet<>();
        Set<String> removedLoot = new TreeSet<>();
        Map<String, String> renamedDungeons = new HashMap<>();

        if (category.has(Category.QUESTS)) {
            WorldOverrides world = ArcadiaDungeon.admin().store().current();
            int quests = 0;
            for (QuestDefinition quest : world.quests().values()) {
                if (world.setAside().contains(quest.id())
                        || ArcadiaDungeon.quests().definitions().get(quest.id()).isEmpty()) {
                    continue;
                }
                put(files, data(remap(quest.id(), namespace, custom), "dungeon_quest"), QuestWriter.json(quest));
                quests++;
            }
            counts.put("quêtes", quests);
            if (custom && !world.removed().isEmpty()) {
                notes.add("quêtes retirées non exportées sous un autre espace de noms");
            } else {
                removedQuests.addAll(world.removed());
            }
            if (!world.lines().isEmpty()) {
                if (custom) {
                    notes.add("répliques non exportées sous un autre espace de noms");
                } else {
                    counts.put("répliques", dialogues(server, world, files, notes));
                }
            }
        }
        if (category.has(Category.LOOT)) {
            ChestTableOverrides world = ArcadiaDungeon.lootAdmin().tables().current();
            int tables = 0;
            for (ChestTable table : world.tables().values()) {
                if (world.setAside().contains(table.id())) {
                    continue;
                }
                String id = remap(table.id(), namespace, custom);
                put(files, data(id, "dungeon_chest_loot"), ChestTableJson.tree(table));
                tables++;
            }
            counts.put("tables", tables);
            if (custom && !world.removed().isEmpty()) {
                notes.add("tables retirées non exportées sous un autre espace de noms");
            } else {
                removedLoot.addAll(world.removed());
            }
        }
        ContentOverrides content = ArcadiaDungeon.content().store().current();
        if (category.has(Category.ENEMIES)) {
            if (custom && !content.enemies().isEmpty()) {
                notes.add("ennemis non exportés sous un autre espace de noms (l'identifiant est celui de l'entité)");
                counts.put("ennemis", 0);
            } else {
                for (EnemyDefinition enemy : content.enemies().values()) {
                    put(files, data(enemy.id(), "dungeon_enemy"), EnemyWriter.json(enemy));
                }
                counts.put("ennemis", content.enemies().size());
            }
        }
        if (category.has(Category.DUNGEONS)) {
            for (DungeonDefinition dungeon : content.dungeons().values()) {
                String id = remap(dungeon.id(), namespace, custom);
                put(files, data(id, "dungeon"), DungeonWriter.json(dungeon));
                if (custom) {
                    renamedDungeons.put(dungeon.id(), id);
                    // Le butin du donjon suit sa copie sous le nouvel espace de noms.
                    JsonElement loot = source(server, dungeon.id(), "dungeon_loot");
                    if (loot != null) {
                        put(files, data(id, "dungeon_loot"), loot);
                    }
                }
            }
            counts.put("donjons", content.dungeons().size());
            if (custom) {
                // Les fragments de récit suivent la copie de leur donjon (sinon le pack d'origine les fournit déjà).
                int fragments = 0;
                for (var fragment : com.arcadia.dungeon.fragment.FragmentSetup.SERVICE.definitions().all()) {
                    String dungeon = renamedDungeons.get(fragment.dungeon());
                    if (dungeon == null) {
                        continue;
                    }
                    JsonObject json = new JsonObject();
                    json.addProperty("schema_version", 1);
                    json.addProperty("dungeon", dungeon);
                    json.addProperty("order", fragment.order());
                    json.addProperty("title", fragment.title());
                    json.addProperty("text", fragment.text());
                    json.addProperty("xp", fragment.xp());
                    put(files, data(remap(fragment.id(), namespace, true), "dungeon_fragment"), json);
                    fragments++;
                }
                counts.put("fragments", fragments);
            }
        }
        if (category.has(Category.CREATED) && CreatorSetup.service() != null) {
            int created = 0;
            for (CreatedDungeon dungeon : CreatorSetup.service().store().all().values()) {
                if (!dungeon.id().startsWith(CreatedDungeon.PREFIX)) {
                    continue;
                }
                String slug = dungeon.id().substring(CreatedDungeon.PREFIX.length());
                JsonObject json = dungeon.toJson();
                json.remove("id");
                String template = renamedDungeons.get(dungeon.template());
                if (template != null) {
                    json.addProperty("template", template);
                }
                put(files, "data/" + namespace + "/dungeon_created/" + slug + ".json", json);
                created++;
            }
            counts.put("donjons créés", created);
        }
        if (category.has(Category.KITS)) {
            Path kits = datapacks(server).resolve(KitPack.FOLDER).resolve("data");
            if (Files.isDirectory(kits)) {
                if (custom) {
                    notes.add("kits non exportés sous un autre espace de noms");
                } else {
                    counts.put("fichiers de kits", kitFiles(kits, copies, notes));
                }
            }
        }
        if (!removedQuests.isEmpty() || !removedLoot.isEmpty()) {
            files.put("data/" + namespace + "/dungeon_removed/" + name + ".json",
                    new PackRemovals(removedQuests, removedLoot).write().getBytes(StandardCharsets.UTF_8));
            counts.put("retraits", removedQuests.size() + removedLoot.size());
        }
        int format = SharedConstants.getCurrentVersion().getPackVersion(PackType.SERVER_DATA);
        JsonObject pack = new JsonObject();
        JsonObject meta = new JsonObject();
        meta.addProperty("pack_format", format);
        meta.addProperty("description", "Arcadia Dungeon : export " + name);
        pack.add("pack", meta);
        put(files, "pack.mcmeta", pack);
        JsonObject marker = new JsonObject();
        marker.addProperty("schema_version", 1);
        marker.addProperty("name", name);
        marker.addProperty("namespace", namespace);
        marker.addProperty("category", category.id);
        marker.addProperty("by", by);
        marker.addProperty("time", System.currentTimeMillis());
        put(files, MARKER, marker);
        return new Plan(name, namespace, category, files, copies, List.copyOf(notes), counts);
    }

    private static String remap(String id, String namespace, boolean custom) {
        ResourceLocation location = ResourceLocation.parse(id);
        return custom ? namespace + ":" + location.getPath() : id;
    }

    /** {@code data/<ns>/<dossier>/<chemin>.json} de l'identifiant. */
    static String data(String id, String folder) {
        ResourceLocation location = ResourceLocation.parse(id);
        return "data/" + location.getNamespace() + "/" + folder + "/" + location.getPath() + ".json";
    }

    private static void put(Map<String, byte[]> files, String path, JsonElement json) {
        files.put(path, (PRETTY.toJson(json) + "\n").getBytes(StandardCharsets.UTF_8));
    }

    /** JSON d'origine d'une définition (le fichier du pack le plus prioritaire), ou {@code null}. */
    static JsonElement source(MinecraftServer server, String id, String folder) {
        ResourceLocation location = ResourceLocation.parse(id);
        ResourceLocation file = ResourceLocation.fromNamespaceAndPath(location.getNamespace(),
                folder + "/" + location.getPath() + ".json");
        Resource resource = server.getResourceManager().getResource(file).orElse(null);
        if (resource == null) {
            return null;
        }
        try (Reader reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /**
     * Arbres de dialogue du datapack avec les répliques réécrites : clé {@link AdminStore#EDITED_LINE} et texte de
     * repli, comme la surcouche du monde. @return répliques écrites
     */
    private static int dialogues(MinecraftServer server, WorldOverrides world, Map<String, byte[]> files,
                                 List<String> notes) {
        Map<String, List<Map.Entry<WorldOverrides.LineRef, String>>> byTree = new TreeMap<>();
        world.lines().entrySet().forEach(e -> byTree.computeIfAbsent(e.getKey().tree(), k -> new ArrayList<>()).add(e));
        int written = 0;
        for (Map.Entry<String, List<Map.Entry<WorldOverrides.LineRef, String>>> tree : byTree.entrySet()) {
            JsonElement source = ArcadiaDungeon.dialogues().trees().base(tree.getKey()).isPresent()
                    ? source(server, tree.getKey(), "dungeon_dialogue") : null;
            if (source == null || !source.isJsonObject() || !source.getAsJsonObject().has("nodes")) {
                notes.add("dialogue " + tree.getKey() + " introuvable : répliques non exportées");
                continue;
            }
            JsonObject root = source.getAsJsonObject();
            for (Map.Entry<WorldOverrides.LineRef, String> line : tree.getValue()) {
                for (JsonElement node : root.getAsJsonArray("nodes")) {
                    JsonObject n = node.getAsJsonObject();
                    if (!n.has("id") || !n.get("id").getAsString().equals(line.getKey().node()) || !n.has("lines")) {
                        continue;
                    }
                    JsonArray lines = n.getAsJsonArray("lines");
                    int index = line.getKey().line();
                    if (index >= 0 && index < lines.size()) {
                        JsonObject l = lines.get(index).getAsJsonObject();
                        l.addProperty("text", AdminStore.EDITED_LINE);
                        l.addProperty("fallback", line.getValue());
                        written++;
                    }
                }
            }
            put(files, data(tree.getKey(), "dungeon_dialogue"), root);
        }
        return written;
    }

    /** Fichiers des kits de l'éditeur ({@code .json}, {@code .nbt}) : copiés tels quels. */
    private static int kitFiles(Path data, Map<String, Path> copies, List<String> notes) {
        try (Stream<Path> walk = Files.walk(data, 8)) {
            walk.filter(Files::isRegularFile).forEach(file -> {
                String relative = "data/" + data.relativize(file).toString().replace('\\', '/');
                String lower = relative.toLowerCase(Locale.ROOT);
                if ((lower.endsWith(".json") || lower.endsWith(".nbt")) && ArchiveNames.safeEntry(relative)) {
                    copies.put(relative, file);
                }
            });
        } catch (IOException e) {
            notes.add("kits illisibles : " + e.getMessage());
        }
        return copies.size();
    }

    // ---------------------------------------------------------------- écriture (hors du thread serveur)

    /**
     * Écrit le dossier du pack (à côté puis remplacé : jamais à moitié écrit) et l'archive. Un dossier existant qui
     * n'est pas un export du mod n'est jamais remplacé.
     */
    public static Written write(Plan plan, Path datapacks, Path exports, Path work) throws IOException {
        Path folder = ArchiveNames.inside(datapacks, plan.name());
        if (Files.exists(folder) && !Files.isRegularFile(folder.resolve(MARKER))) {
            throw new IOException("le dossier datapacks/" + plan.name() + " existe et n'est pas un export du mod");
        }
        Path temp = ArchiveNames.inside(work, plan.name());
        delete(temp);
        for (Map.Entry<String, byte[]> file : plan.files().entrySet()) {
            Path target = ArchiveNames.inside(temp, file.getKey());
            Files.createDirectories(target.getParent());
            Files.write(target, file.getValue());
        }
        for (Map.Entry<String, Path> copy : plan.copies().entrySet()) {
            Path target = ArchiveNames.inside(temp, copy.getKey());
            Files.createDirectories(target.getParent());
            Files.copy(copy.getValue(), target, StandardCopyOption.REPLACE_EXISTING);
        }
        Files.createDirectories(datapacks);
        delete(folder);
        move(temp, folder);
        Files.createDirectories(exports);
        Path zip = ArchiveNames.inside(exports, plan.name() + ".zip");
        Path zipTemp = ArchiveNames.inside(exports, plan.name() + ".zip.tmp");
        try (OutputStream out = Files.newOutputStream(zipTemp); ZipOutputStream zipOut = new ZipOutputStream(out)) {
            List<Path> all;
            try (Stream<Path> walk = Files.walk(folder)) {
                all = walk.filter(Files::isRegularFile).sorted().toList();
            }
            for (Path file : all) {
                zipOut.putNextEntry(new ZipEntry(folder.relativize(file).toString().replace('\\', '/')));
                Files.copy(file, zipOut);
                zipOut.closeEntry();
            }
        }
        move(zipTemp, zip);
        return new Written(folder, zip, plan.size());
    }

    private static void move(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /** Supprime un dossier préparé par l'export (liens non suivis). */
    static void delete(Path folder) throws IOException {
        if (!Files.exists(folder)) {
            return;
        }
        List<Path> all;
        try (Stream<Path> walk = Files.walk(folder)) {
            all = walk.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path path : all) {
            Files.delete(path);
        }
    }

    /** Packs du monde reconnus comme exports, et archives du dossier d'export. */
    public static List<String> importable(MinecraftServer server) {
        Set<String> names = new TreeSet<>();
        list(datapacks(server), path -> Files.isDirectory(path) && Files.isRegularFile(path.resolve(MARKER)),
                path -> path.getFileName().toString(), names);
        list(exports(server), path -> Files.isRegularFile(path) && path.getFileName().toString().endsWith(".zip"),
                path -> path.getFileName().toString().replaceFirst("\\.zip$", ""), names);
        names.removeIf(n -> ArchiveNames.packName(n) == null);
        return List.copyOf(names).subList(0, Math.min(names.size(), 64));
    }

    private static void list(Path dir, java.util.function.Predicate<Path> keep,
                             java.util.function.Function<Path, String> name, Set<String> out) {
        if (!Files.isDirectory(dir)) {
            return;
        }
        try (Stream<Path> files = Files.list(dir)) {
            files.filter(keep).map(name).forEach(out::add);
        } catch (IOException e) {
            ArcadiaDungeon.LOGGER.warn("export event=list_failed dir={} : {}", dir, e.getMessage());
        }
    }
}
