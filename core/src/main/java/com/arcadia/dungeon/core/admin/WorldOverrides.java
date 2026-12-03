package com.arcadia.dungeon.core.admin;

import com.arcadia.dungeon.core.dialogue.DialogueTree;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.quest.QuestBoard;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestParser;
import com.arcadia.dungeon.core.quest.QuestWriter;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Réglages du menu d'administration gardés dans la configuration du monde, prioritaires sur le datapack : quêtes
 * écrites ou remplacées, quêtes du datapack retirées, répliques de dialogue réécrites, heure de renouvellement et
 * nombre de quêtes du jour, génération du tirage (un renouvellement forcé change la graine du jour).
 *
 * <pre>{@code
 * { "schema_version": 1,
 *   "settings": { "reset_hour": 6, "daily_count": 3, "generation": 0 },
 *   "quests": { "arcadia_dungeon:ma_quete": { ...format de dungeon_quest... } },
 *   "removed": [ "arcadia_dungeon:hunt_soldiers" ],
 *   "lines": [ { "tree": "arcadia_dungeon:merchant", "node": "menu", "line": 0, "text": "Bienvenue !" } ] }
 * }</pre>
 *
 * Lecture stricte : un champ inconnu ou une borne dépassée refuse le document ; une quête fausse est seulement
 * écartée, avec sa raison. Une quête écartée n'est pas appliquée mais reste dans le fichier, telle quelle, à
 * chaque réécriture ({@link #setAside}) : l'op peut la corriger à la main. La réécrire ou la supprimer depuis le
 * menu l'efface.
 */
public final class WorldOverrides {

    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_QUESTS = 128;
    public static final int MAX_REMOVED = 128;
    public static final int MAX_LINES = 256;
    public static final int MAX_GENERATION = 1_000_000;
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]{1,48}:[a-z0-9_./-]{1,64}");
    private static final Pattern NODE = Pattern.compile("[a-z0-9_]{1,48}");
    private static final Set<String> ROOT = Set.of("schema_version", "settings", "quests", "removed", "lines");
    private static final Set<String> SETTINGS = Set.of("reset_hour", "daily_count", "generation");
    private static final Set<String> LINE = Set.of("tree", "node", "line", "text");

    /** Une réplique réécrite : arbre, nœud, rang dans le nœud. */
    public record LineRef(String tree, String node, int line) implements Comparable<LineRef> {
        @Override
        public int compareTo(LineRef other) {
            int c = tree.compareTo(other.tree);
            if (c == 0) {
                c = node.compareTo(other.node);
            }
            return c != 0 ? c : Integer.compare(line, other.line);
        }
    }

    /** Document lu, avec les quêtes écartées. */
    public record Loaded(WorldOverrides overrides, List<String> problems) {}

    private int resetHour = -1;
    private int dailyCount = -1;
    private int generation;
    private final Map<String, QuestDefinition> quests = new TreeMap<>();
    private final Set<String> removed = new TreeSet<>();
    private final Map<LineRef, String> lines = new TreeMap<>();
    /** Quêtes écartées, gardées en JSON brut pour être réécrites telles quelles. */
    private final Map<String, JsonElement> setAside = new TreeMap<>();

    /** Heure de renouvellement choisie, -1 : celle du fichier de réglages serveur. */
    public int resetHour() {
        return resetHour;
    }

    public void resetHour(int hour) {
        if (hour < -1 || hour > 23) {
            throw new IllegalArgumentException("heure hors bornes : " + hour);
        }
        resetHour = hour;
    }

    /** Nombre de quêtes du jour choisi, -1 : celui du fichier de réglages serveur. */
    public int dailyCount() {
        return dailyCount;
    }

    public void dailyCount(int count) {
        if (count != -1 && (count < 1 || count > QuestBoard.MAX_DAILY)) {
            throw new IllegalArgumentException("nombre hors bornes : " + count);
        }
        dailyCount = count;
    }

    public int generation() {
        return generation;
    }

    /** Renouvellement forcé : nouvelle graine pour le tirage du jour. */
    public void nextGeneration() {
        generation = generation >= MAX_GENERATION ? 1 : generation + 1;
    }

    public Map<String, QuestDefinition> quests() {
        return Collections.unmodifiableMap(quests);
    }

    public Set<String> removed() {
        return Collections.unmodifiableSet(removed);
    }

    public Map<LineRef, String> lines() {
        return Collections.unmodifiableMap(lines);
    }

    /** Identifiants des quêtes écartées (non appliquées, gardées dans le fichier). */
    public Set<String> setAside() {
        return Collections.unmodifiableSet(setAside.keySet());
    }

    /** Écarte une quête lue mais refusée ensuite : elle n'est plus appliquée, mais reste écrite telle quelle. */
    public boolean setAside(String id) {
        QuestDefinition quest = quests.remove(id);
        if (quest == null) {
            return false;
        }
        setAside.put(id, QuestWriter.json(quest));
        return true;
    }

    /** Copie indépendante, quêtes écartées comprises. */
    public WorldOverrides copy() {
        WorldOverrides copy = parse(write()).overrides();
        setAside.forEach((id, json) -> {
            copy.quests.remove(id);
            copy.setAside.put(id, json.deepCopy());
        });
        return copy;
    }

    /** Écrit ou remplace une quête (elle n'est plus retirée) ; faux si la limite est atteinte. */
    public boolean putQuest(QuestDefinition quest) {
        boolean known = quests.containsKey(quest.id()) || setAside.containsKey(quest.id());
        if (!known && quests.size() + setAside.size() >= MAX_QUESTS) {
            return false;
        }
        setAside.remove(quest.id());
        quests.put(quest.id(), quest);
        removed.remove(quest.id());
        return true;
    }

    /**
     * Supprime une quête : celle du monde est oubliée ; celle du datapack ({@code fromDatapack}) est retirée.
     *
     * @return faux si rien n'a changé ou si la limite des retraits est atteinte
     */
    public boolean deleteQuest(String id, boolean fromDatapack) {
        boolean changed = quests.remove(id) != null | setAside.remove(id) != null;
        if (fromDatapack && !removed.contains(id)) {
            if (removed.size() >= MAX_REMOVED) {
                return false;
            }
            removed.add(id);
            changed = true;
        }
        return changed;
    }

    /** Rend la version du datapack : ni remplacement ni retrait. */
    public boolean restoreQuest(String id) {
        boolean changed = quests.remove(id) != null | setAside.remove(id) != null;
        return removed.remove(id) || changed;
    }

    /** Réécrit une réplique ; texte vide : rend celle du datapack. Faux si la limite est atteinte. */
    public boolean putLine(LineRef ref, String text) {
        if (text.isEmpty()) {
            return lines.remove(ref) != null;
        }
        if (!isLineText(text)) {
            throw new IllegalArgumentException("réplique invalide");
        }
        if (!lines.containsKey(ref) && lines.size() >= MAX_LINES) {
            return false;
        }
        lines.put(ref, text);
        return true;
    }

    public static boolean isLineText(String text) {
        return QuestParser.isText(text, DialogueTree.MAX_FALLBACK);
    }

    public static boolean isQuestId(String id) {
        return ID.matcher(id).matches() && id.length() <= 64;
    }

    public static boolean isNode(String node) {
        return NODE.matcher(node).matches();
    }

    // ---------------------------------------------------------------- JSON

    public String write() {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", SCHEMA_VERSION);
        JsonObject settings = new JsonObject();
        if (resetHour >= 0) {
            settings.addProperty("reset_hour", resetHour);
        }
        if (dailyCount >= 0) {
            settings.addProperty("daily_count", dailyCount);
        }
        settings.addProperty("generation", generation);
        root.add("settings", settings);
        JsonObject questObject = new JsonObject();
        quests.forEach((id, quest) -> questObject.add(id, QuestWriter.json(quest)));
        setAside.forEach((id, json) -> {
            if (!quests.containsKey(id)) {
                questObject.add(id, json.deepCopy());
            }
        });
        root.add("quests", questObject);
        JsonArray removedArray = new JsonArray();
        removed.forEach(removedArray::add);
        root.add("removed", removedArray);
        JsonArray lineArray = new JsonArray();
        lines.forEach((ref, text) -> {
            JsonObject line = new JsonObject();
            line.addProperty("tree", ref.tree());
            line.addProperty("node", ref.node());
            line.addProperty("line", ref.line());
            line.addProperty("text", text);
            lineArray.add(line);
        });
        root.add("lines", lineArray);
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root);
    }

    public static Loaded parse(String text) {
        JsonObject root;
        try {
            JsonElement element = JsonParser.parseString(text);
            if (!element.isJsonObject()) {
                throw new DataException(Problem.of("json_root_object"));
            }
            root = element.getAsJsonObject();
        } catch (JsonParseException e) {
            throw new DataException(Problem.of("json_unreadable", e.getMessage()));
        }
        known(root, ROOT, "");
        if (integer(root, "schema_version", 0, 1000) != SCHEMA_VERSION) {
            throw new DataException(Problem.of("world_schema_unsupported", SCHEMA_VERSION));
        }
        WorldOverrides overrides = new WorldOverrides();
        List<String> problems = new ArrayList<>();
        if (root.has("settings")) {
            JsonObject settings = object(root, "settings");
            known(settings, SETTINGS, "settings.");
            if (settings.has("reset_hour")) {
                overrides.resetHour = integer(settings, "reset_hour", 0, 23);
            }
            if (settings.has("daily_count")) {
                overrides.dailyCount = integer(settings, "daily_count", 1, QuestBoard.MAX_DAILY);
            }
            if (settings.has("generation")) {
                overrides.generation = integer(settings, "generation", 0, MAX_GENERATION);
            }
        }
        if (root.has("quests")) {
            JsonObject questObject = object(root, "quests");
            if (questObject.size() > MAX_QUESTS) {
                throw new DataException("quests : " + Problem.of("world_at_most", MAX_QUESTS));
            }
            for (Map.Entry<String, JsonElement> entry : questObject.entrySet()) {
                try {
                    if (!isQuestId(entry.getKey())) {
                        throw new DataException(Problem.of("world_id_invalid"));
                    }
                    overrides.quests.put(entry.getKey(), QuestParser.parse(entry.getKey(), entry.getValue().toString()));
                } catch (DataException e) {
                    overrides.setAside.put(entry.getKey(), entry.getValue().deepCopy());
                    problems.add(entry.getKey() + " : " + e.getMessage());
                }
            }
        }
        if (root.has("removed")) {
            JsonArray array = array(root, "removed", MAX_REMOVED);
            for (JsonElement element : array) {
                String id = string(element, "removed");
                if (!isQuestId(id)) {
                    throw new DataException("removed : " + Problem.of("world_id_invalid_value", id));
                }
                overrides.removed.add(id);
            }
        }
        if (root.has("lines")) {
            JsonArray array = array(root, "lines", MAX_LINES);
            for (JsonElement element : array) {
                if (!element.isJsonObject()) {
                    throw new DataException("lines : " + Problem.of("world_object_expected"));
                }
                JsonObject line = element.getAsJsonObject();
                known(line, LINE, "lines.");
                String tree = string(line.get("tree"), "lines.tree");
                String node = string(line.get("node"), "lines.node");
                int index = integer(line, "line", 0, DialogueTree.MAX_LINES - 1);
                String value = string(line.get("text"), "lines.text");
                if (!isQuestId(tree) || !isNode(node) || !isLineText(value)) {
                    throw new DataException("lines : " + Problem.of("world_line_invalid", tree, node, index));
                }
                overrides.lines.put(new LineRef(tree, node, index), value);
            }
        }
        return new Loaded(overrides, problems);
    }

    private static void known(JsonObject object, Set<String> names, String path) {
        for (String key : object.keySet()) {
            if (!names.contains(key)) {
                throw new DataException(path + key + " : " + Problem.of("world_field_unknown"));
            }
        }
    }

    private static JsonObject object(JsonObject parent, String name) {
        JsonElement element = parent.get(name);
        if (element == null || !element.isJsonObject()) {
            throw new DataException(name + " : " + Problem.of("world_object_expected"));
        }
        return element.getAsJsonObject();
    }

    private static JsonArray array(JsonObject parent, String name, int max) {
        JsonElement element = parent.get(name);
        if (element == null || !element.isJsonArray()) {
            throw new DataException(name + " : " + Problem.of("world_array_expected"));
        }
        if (element.getAsJsonArray().size() > max) {
            throw new DataException(name + " : " + Problem.of("world_at_most", max));
        }
        return element.getAsJsonArray();
    }

    private static String string(JsonElement element, String path) {
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new DataException(path + " : " + Problem.of("world_text_expected"));
        }
        return element.getAsString();
    }

    private static int integer(JsonObject parent, String name, int min, int max) {
        JsonElement element = parent.get(name);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isNumber()) {
            throw new DataException(name + " : " + Problem.of("world_integer_expected"));
        }
        double value = element.getAsDouble();
        if (value != Math.rint(value) || value < min || value > max) {
            throw new DataException(name + " : " + Problem.of("json_between", min, max));
        }
        return (int) value;
    }
}
