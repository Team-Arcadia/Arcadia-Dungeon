package com.arcadia.dungeon.core.archive;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.Set;
import java.util.TreeSet;

/**
 * Retraits portés par un datapack ({@code dungeon_removed/<nom>.json}) : quêtes et tables de butin des coffres des
 * autres packs ôtées, comme le fait le menu d'administration. Sert à l'export : un pack exporté rechargé seul redonne
 * les retraits du monde.
 */
public record PackRemovals(Set<String> quests, Set<String> chestLoot) {

    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_IDS = 256;

    public PackRemovals {
        quests = Set.copyOf(quests);
        chestLoot = Set.copyOf(chestLoot);
    }

    public static PackRemovals parse(String id, String text) {
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (JsonParseException e) {
            throw new DataException(Problem.of("json_unreadable", e.getMessage()));
        }
        if (!root.isJsonObject()) {
            throw new DataException(Problem.of("json_root_object"));
        }
        JsonObject o = root.getAsJsonObject();
        for (String key : o.keySet()) {
            if (!key.equals("schema_version") && !key.equals("quests") && !key.equals("chest_loot")) {
                throw new DataException(Problem.of("json_field_unknown", key));
            }
        }
        JsonElement schema = o.get("schema_version");
        if (schema == null || !schema.isJsonPrimitive() || schema.getAsJsonPrimitive().isString()
                || schema.getAsInt() != SCHEMA_VERSION) {
            throw new DataException(Problem.of("json_schema_expected", SCHEMA_VERSION));
        }
        return new PackRemovals(ids(o, "quests"), ids(o, "chest_loot"));
    }

    private static Set<String> ids(JsonObject o, String key) {
        Set<String> ids = new TreeSet<>();
        JsonElement list = o.get(key);
        if (list == null) {
            return ids;
        }
        if (!list.isJsonArray() || list.getAsJsonArray().size() > MAX_IDS) {
            throw new DataException(key + " : " + Problem.of("removal_list_expected", MAX_IDS));
        }
        for (JsonElement element : list.getAsJsonArray()) {
            String id = element.isJsonPrimitive() ? element.getAsString() : "";
            if (!Identifiers.isNamespaced(id)) {
                throw new DataException(key + " : " + Problem.of("world_id_invalid_value", id));
            }
            ids.add(id);
        }
        return ids;
    }

    public String write() {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", SCHEMA_VERSION);
        root.add("quests", array(quests));
        root.add("chest_loot", array(chestLoot));
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    private static JsonArray array(Set<String> ids) {
        JsonArray array = new JsonArray();
        new TreeSet<>(ids).forEach(array::add);
        return array;
    }

    public boolean isEmpty() {
        return quests.isEmpty() && chestLoot.isEmpty();
    }
}
