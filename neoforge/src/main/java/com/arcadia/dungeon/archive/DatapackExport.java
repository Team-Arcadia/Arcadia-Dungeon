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
import com.arcadia.dungeon.core.model.Problem;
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
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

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
        KITS("kits"), MODELS("modeles");

        public final String id;

        Category(String id) {
            this.id = id;
        }

        boolean has(Category part) {
            return this == ALL || this == part;
        }

        /** Mot de la commande : avec ou sans accents. */
        public static Category byWord(String word) {
            String plain = word.toLowerCase(Locale.ROOT).replace('ê', 'e').replace('é', 'e').replace('è', 'e');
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
                    text.append(text.isEmpty() ? "" : " ; ").append(Problem.of(kind, count));
                }
            });
            return text.isEmpty() ? Problem.of("export_no_change") : text.toString();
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
            counts.put("export_count_quests", quests);
            if (custom && !world.removed().isEmpty()) {
                notes.add(Problem.of("export_quests_removed_custom"));
            } else {
                removedQuests.addAll(world.removed());
            }
            if (!world.lines().isEmpty()) {
                if (custom) {
                    notes.add(Problem.of("export_lines_custom"));
                } else {
                    counts.put("export_count_lines", dialogues(server, world, files, notes));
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
            counts.put("export_count_tables", tables);
            if (custom && !world.removed().isEmpty()) {
                notes.add(Problem.of("export_tables_removed_custom"));
            } else {
                removedLoot.addAll(world.removed());
            }
        }
        ContentOverrides content = ArcadiaDungeon.content().store().current();
        if (category.has(Category.ENEMIES)) {
            if (custom && !content.enemies().isEmpty()) {
                notes.add(Problem.of("export_enemies_custom"));
                counts.put("export_count_enemies", 0);
            } else {
                for (EnemyDefinition enemy : content.enemies().values()) {
                    put(files, data(enemy.id(), "dungeon_enemy"), EnemyWriter.json(enemy));
                }
                counts.put("export_count_enemies", content.enemies().size());
            }
            // Ennemis génériques du monde : leur clé « custom:<id> » est citée par les donjons, l'id est gardé.
            if (custom && !content.customEnemies().isEmpty()) {
                notes.add(Problem.of("export_custom_enemies_custom"));
                counts.put("export_count_custom_enemies", 0);
            } else {
                boolean cites = false;
                for (com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition enemy
                        : content.customEnemies().values()) {
                    put(files, data(enemy.id(), "dungeon_custom_enemy"),
                            com.arcadia.dungeon.core.enemy.custom.CustomEnemyWriter.json(enemy));
                    cites |= dependencies(enemy, category, notes);
                }
                counts.put("export_count_custom_enemies", content.customEnemies().size());
                if (cites) {
                    // Génériques autonomes (audit M-7) : effets, actions composées et liaisons publiés les suivent,
                    // l'import les publie avant les génériques.
                    int fx = 0;
                    for (com.arcadia.dungeon.model.FxStore.Entry entry : com.arcadia.dungeon.model.FxStore.all()) {
                        files.put("data/" + namespace + "/" + FX_FOLDER + "/" + entry.id() + ".json", entry.json());
                        fx++;
                    }
                    counts.put("export_count_fx", fx);
                }
            }
        }
        if (category.has(Category.DUNGEONS)) {
            for (DungeonDefinition dungeon : content.dungeons().values()) {
                String id = remap(dungeon.id(), namespace, custom);
                if (custom && DungeonWriter.json(dungeon).toString().contains(
                        com.arcadia.dungeon.entity.enemy.EnemyKey.PREFIX)) {
                    // Espace remappé : les génériques ne suivent pas, le donjon qui les cite serait cassé (audit M-7).
                    notes.add(Problem.of("export_dungeon_cites_custom", dungeon.id()));
                }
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
            counts.put("export_count_dungeons", content.dungeons().size());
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
                counts.put("export_count_fragments", fragments);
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
            counts.put("export_count_created", created);
        }
        if (category.has(Category.KITS)) {
            Path kits = datapacks(server).resolve(KitPack.FOLDER).resolve("data");
            if (Files.isDirectory(kits)) {
                if (custom) {
                    notes.add(Problem.of("export_kits_custom"));
                } else {
                    counts.put("export_count_kits", kitFiles(kits, copies, notes));
                }
            }
        }
        if (category.has(Category.MODELS)) {
            // Modèles de l'atelier publiés sur ce monde : le JSON et sa texture, tels que gardés.
            int models = 0;
            for (com.arcadia.dungeon.model.ModelStore.Entry entry : com.arcadia.dungeon.model.ModelStore.all()) {
                files.put("data/" + namespace + "/" + com.arcadia.dungeon.model.ModelStore.FOLDER + "/" + entry.id()
                        + ".json", entry.json());
                files.put("data/" + namespace + "/" + com.arcadia.dungeon.model.ModelStore.FOLDER + "/" + entry.id()
                        + ".png", entry.png());
                models++;
            }
            if (models > 0) {
                counts.put("export_count_models", models);
            }
            // Clips d'animation publiés : à côté de leur modèle, tels que gardés.
            int clips = 0;
            for (com.arcadia.dungeon.model.AnimStore.Entry clip : com.arcadia.dungeon.model.AnimStore.all()) {
                files.put("data/" + namespace + "/" + com.arcadia.dungeon.model.ModelStore.FOLDER + "/" + clip.model()
                        + "/" + com.arcadia.dungeon.model.AnimStore.FOLDER + "/" + clip.state() + ".json", clip.json());
                clips++;
            }
            if (clips > 0) {
                counts.put("export_count_clips", clips);
            }
            // Allures des personnages réglées sur ce monde : elles nomment les modèles ci-dessus.
            int looks = 0;
            for (Map.Entry<String, com.arcadia.dungeon.core.sanctuary.NpcLook> look
                    : com.arcadia.dungeon.sanctuary.NpcLooks.all().entrySet()) {
                files.put("data/" + namespace + "/" + com.arcadia.dungeon.sanctuary.NpcLooks.FOLDER + "/"
                        + look.getKey() + ".json", PRETTY.toJson(look.getValue().toJson())
                        .getBytes(StandardCharsets.UTF_8));
                looks++;
            }
            if (looks > 0) {
                counts.put("export_count_looks", looks);
            }
        }
        if (!removedQuests.isEmpty() || !removedLoot.isEmpty()) {
            files.put("data/" + namespace + "/dungeon_removed/" + name + ".json",
                    new PackRemovals(removedQuests, removedLoot).write().getBytes(StandardCharsets.UTF_8));
            counts.put("export_count_removals", removedQuests.size() + removedLoot.size());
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
                notes.add(Problem.of("export_dialogue_missing", tree.getKey()));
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
    /**
     * Dépendances d'un ennemi générique qui ne voyagent pas avec cet export : modèle de l'Atelier (et ses clips) hors
     * catégorie Modèles, actions (gardées avec les effets du monde, jamais exportées ici).
     */
    /** Dossier des effets publiés dans un pack (effets, actions composées, liaisons). */
    public static final String FX_FOLDER = "dungeon_fx";

    /** Signale les dépendances non exportées ; vrai si le générique cite une action publiée sur ce monde. */
    private static boolean dependencies(com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition enemy,
                                        Category category, List<String> notes) {
        if (com.arcadia.dungeon.core.model.ModelLimits.custom(enemy.model()) && !category.has(Category.MODELS)) {
            notes.add(Problem.of("export_custom_enemy_model", enemy.id(), enemy.model()));
        }
        java.util.Set<String> actions = new java.util.TreeSet<>();
        for (com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition.Attack attack : enemy.attacks()) {
            if (attack.hasAction()) {
                actions.add(attack.action());
            }
        }
        boolean published = false;
        java.util.Set<String> missing = new java.util.TreeSet<>();
        for (String action : actions) {
            if (com.arcadia.dungeon.model.FxStore.get(com.arcadia.dungeon.core.fx.FxEffectLimits.action(action))
                    != null) {
                published = true;
            } else if (com.arcadia.dungeon.skill.Actions.get(action) == null) {
                missing.add(action);
            }
        }
        if (!missing.isEmpty()) {
            notes.add(Problem.of("export_custom_enemy_actions", enemy.id(), String.join(",", missing)));
        }
        return published;
    }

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
            notes.add(Problem.of("export_kits_unreadable", e.getMessage()));
        }
        return copies.size();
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
