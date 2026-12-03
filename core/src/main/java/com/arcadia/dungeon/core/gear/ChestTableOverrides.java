package com.arcadia.dungeon.core.gear;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.model.Problem;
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

/**
 * Tables de butin de coffre réglées dans le monde ({@code serverconfig/arcadia_dungeon-loot.json}), prioritaires sur
 * le datapack : tables écrites (ajoutées ou à la place de celles du pack) et tables du pack retirées. Une table fausse
 * du fichier est écartée (raison dans {@link Loaded#problems()}) mais gardée telle quelle à la réécriture.
 *
 * <pre>
 * { "schema_version": 1, "tables": { "arcadia_dungeon:riche": { "schema_version": 1, ... } }, "removed": [ ] }
 * </pre>
 */
public final class ChestTableOverrides {

    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_TABLES = 64;
    public static final int MAX_REMOVED = 64;

    private final Map<String, ChestTable> tables = new TreeMap<>();
    private final Set<String> removed = new TreeSet<>();
    /** Tables illisibles du fichier, réécrites à l'identique. */
    private final Map<String, JsonElement> setAside = new TreeMap<>();

    public record Loaded(ChestTableOverrides overrides, List<String> problems) {}

    public Map<String, ChestTable> tables() {
        return Collections.unmodifiableMap(tables);
    }

    public Set<String> removed() {
        return Collections.unmodifiableSet(removed);
    }

    public Set<String> setAside() {
        return Collections.unmodifiableSet(setAside.keySet());
    }

    public ChestTableOverrides copy() {
        ChestTableOverrides copy = new ChestTableOverrides();
        copy.tables.putAll(tables);
        copy.removed.addAll(removed);
        copy.setAside.putAll(setAside);
        return copy;
    }

    /** Écrit une table (ajout ou remplacement) ; refus si la limite est atteinte. */
    public void put(ChestTable table) {
        if (!tables.containsKey(table.id()) && tables.size() >= MAX_TABLES) {
            throw new DataException(Problem.of("chest_tables_written_max", MAX_TABLES));
        }
        tables.put(table.id(), table);
        removed.remove(table.id());
        setAside.remove(table.id());
    }

    /** Supprime la table du monde ; {@code fromPack} : retire aussi celle du datapack. */
    public void remove(String id, boolean fromPack) {
        tables.remove(id);
        setAside.remove(id);
        if (fromPack) {
            if (removed.size() >= MAX_REMOVED && !removed.contains(id)) {
                throw new DataException(Problem.of("chest_removals_max", MAX_REMOVED));
            }
            removed.add(id);
        }
    }

    /** Rend la table du datapack : ni écrite ni retirée dans le monde. */
    public void restore(String id) {
        tables.remove(id);
        removed.remove(id);
        setAside.remove(id);
    }

    public static Loaded parse(String text) {
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (JsonParseException e) {
            throw new DataException(Problem.of("chest_json_unreadable", e.getMessage()));
        }
        if (!root.isJsonObject()) {
            throw new DataException(Problem.of("chest_root_object"));
        }
        JsonObject o = root.getAsJsonObject();
        for (String key : o.keySet()) {
            if (!key.equals("schema_version") && !key.equals("tables") && !key.equals("removed")) {
                throw new DataException(Problem.of("chest_field_unknown", key));
            }
        }
        if (!o.has("schema_version") || !o.get("schema_version").isJsonPrimitive()
                || o.get("schema_version").getAsInt() != SCHEMA_VERSION) {
            throw new DataException(Problem.of("chest_schema_expected", SCHEMA_VERSION));
        }
        ChestTableOverrides overrides = new ChestTableOverrides();
        List<String> problems = new ArrayList<>();
        if (o.has("tables")) {
            if (!o.get("tables").isJsonObject()) {
                throw new DataException("tables : " + Problem.of("chest_object_expected"));
            }
            for (Map.Entry<String, JsonElement> entry : o.getAsJsonObject("tables").entrySet()) {
                String id = entry.getKey();
                try {
                    if (!Identifiers.isNamespaced(id)) {
                        throw new DataException(Problem.of("chest_full_id"));
                    }
                    if (overrides.tables.size() >= MAX_TABLES) {
                        throw new DataException(Problem.of("chest_tables_max", MAX_TABLES));
                    }
                    overrides.tables.put(id, ChestTableJson.parse(id, entry.getValue().toString()));
                } catch (DataException e) {
                    problems.add(id + " : " + e.getMessage());
                    overrides.setAside.put(id, entry.getValue());
                }
            }
        }
        if (o.has("removed")) {
            if (!o.get("removed").isJsonArray()) {
                throw new DataException("removed : " + Problem.of("chest_array_expected"));
            }
            for (JsonElement element : o.getAsJsonArray("removed")) {
                String id = element.isJsonPrimitive() ? element.getAsString() : "";
                if (!Identifiers.isNamespaced(id) || overrides.removed.size() >= MAX_REMOVED) {
                    problems.add("removed : " + Problem.of("chest_removed_dropped", element));
                    continue;
                }
                overrides.removed.add(id);
            }
        }
        return new Loaded(overrides, problems);
    }

    public String write() {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", SCHEMA_VERSION);
        JsonObject written = new JsonObject();
        Map<String, JsonElement> all = new TreeMap<>(setAside);
        tables.forEach((id, table) -> all.put(id, ChestTableJson.tree(table)));
        all.forEach(written::add);
        root.add("tables", written);
        JsonArray gone = new JsonArray();
        removed.forEach(gone::add);
        root.add("removed", gone);
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(root);
    }

    /** Applique la surcouche aux tables du datapack (copie modifiable). */
    public Map<String, ChestTable> apply(Map<String, ChestTable> pack) {
        removed.forEach(pack::remove);
        pack.putAll(tables);
        return pack;
    }
}
