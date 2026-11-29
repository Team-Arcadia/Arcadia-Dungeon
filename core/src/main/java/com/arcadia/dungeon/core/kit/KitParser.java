package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.generation.GenerationSettings;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Side;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Lit le manifeste JSON d'un kit. Toute erreur devient une {@link KitException} explicite. */
public final class KitParser {

    private static final int SCHEMA_VERSION = 1;

    private KitParser() {}

    public static Kit parse(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            int schema = required(root, "schema_version").getAsInt();
            if (schema != SCHEMA_VERSION) {
                throw new KitException("schema_version " + schema + " non pris en charge (attendu "
                        + SCHEMA_VERSION + ")");
            }
            List<PieceDefinition> pieces = new ArrayList<>();
            for (JsonElement element : required(root, "pieces").getAsJsonArray()) {
                pieces.add(piece(element.getAsJsonObject()));
            }
            return new Kit(required(root, "version").getAsInt(), settings(root), pieces);
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException
                 | NumberFormatException e) {
            throw new KitException("manifeste illisible : " + e.getMessage());
        }
    }

    private static GenerationSettings settings(JsonObject root) {
        GenerationSettings defaults = GenerationSettings.DEFAULTS;
        if (!root.has("generation")) {
            return defaults;
        }
        JsonObject o = root.getAsJsonObject("generation");
        return new GenerationSettings(
                integer(o, "min_pieces", defaults.minPieces()),
                integer(o, "max_pieces", defaults.maxPieces()),
                integer(o, "min_boss_depth", defaults.minBossDepth()),
                integer(o, "min_level", defaults.minLevel()),
                integer(o, "max_level", defaults.maxLevel()),
                integer(o, "max_radius", defaults.maxRadius()));
    }

    private static PieceDefinition piece(JsonObject o) {
        String id = required(o, "id").getAsString();
        List<Exit> exits = new ArrayList<>();
        for (JsonElement element : required(o, "exits").getAsJsonArray()) {
            JsonObject exit = element.getAsJsonObject();
            exits.add(new Exit(
                    constant(Side.class, required(exit, "side").getAsString(), id),
                    exit.has("cell") ? cell(exit.getAsJsonArray("cell"), id) : Cell.ZERO));
        }
        Map<String, List<BlockPoint>> markers = new LinkedHashMap<>();
        if (o.has("markers")) {
            for (Map.Entry<String, JsonElement> entry : o.getAsJsonObject("markers").entrySet()) {
                List<BlockPoint> points = new ArrayList<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) {
                    Cell c = cell(element.getAsJsonArray(), id);
                    points.add(new BlockPoint(c.x(), c.y(), c.z()));
                }
                markers.put(entry.getKey(), List.copyOf(points));
            }
        }
        return new PieceDefinition(
                id,
                required(o, "structure").getAsString(),
                constant(PieceKind.class, required(o, "kind").getAsString(), id),
                o.has("role") ? constant(PieceRole.class, o.get("role").getAsString(), id) : PieceRole.COMBAT,
                integer(o, "weight", 10),
                integer(o, "max_count", 0),
                cell(required(o, "size").getAsJsonArray(), id),
                exits,
                markers);
    }

    private static Cell cell(JsonArray array, String context) {
        if (array.size() != 3) {
            throw new KitException(context + " : trois coordonnées attendues, reçu " + array);
        }
        return new Cell(array.get(0).getAsInt(), array.get(1).getAsInt(), array.get(2).getAsInt());
    }

    private static <E extends Enum<E>> E constant(Class<E> type, String value, String context) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new KitException(context + " : valeur inconnue « " + value + " »");
        }
    }

    private static JsonElement required(JsonObject o, String name) {
        JsonElement element = o.get(name);
        if (element == null || element.isJsonNull()) {
            throw new KitException("champ obligatoire manquant : " + name);
        }
        return element;
    }

    private static int integer(JsonObject o, String name, int fallback) {
        return o.has(name) ? o.get(name).getAsInt() : fallback;
    }
}
