package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.generation.GenerationSettings;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Side;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.model.Problem;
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

/**
 * Lit le manifeste JSON d'un kit. Toute erreur devient une {@link KitException} explicite.
 *
 * <p>Schéma 1 : {@code markers} est un objet de listes de points. Schéma 2 : ces points passent
 * dans {@code points} et {@code markers} devient une liste de marqueurs typés (docs/KITS.md).</p>
 */
public final class KitParser {

    /** Schéma écrit par les outils. */
    public static final int SCHEMA_VERSION = 2;
    /** Schéma le plus ancien encore lu. */
    private static final int OLDEST_SCHEMA = 1;

    private KitParser() {}

    public static Kit parse(String json) {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            int schema = required(root, "schema_version").getAsInt();
            if (schema < OLDEST_SCHEMA || schema > SCHEMA_VERSION) {
                throw new KitException(Problem.of("kit_schema_unsupported", schema,
                        OLDEST_SCHEMA, SCHEMA_VERSION));
            }
            List<PieceDefinition> pieces = new ArrayList<>();
            for (JsonElement element : required(root, "pieces").getAsJsonArray()) {
                pieces.add(piece(element.getAsJsonObject(), schema));
            }
            return new Kit(required(root, "version").getAsInt(), settings(root), pieces, acts(root));
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException
                 | NumberFormatException e) {
            throw new KitException(Problem.of("kit_manifest_unreadable", e.getMessage()));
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

    private static PieceDefinition piece(JsonObject o, int schema) {
        String id = required(o, "id").getAsString();
        List<Exit> exits = new ArrayList<>();
        for (JsonElement element : required(o, "exits").getAsJsonArray()) {
            JsonObject exit = element.getAsJsonObject();
            exits.add(new Exit(
                    constant(Side.class, required(exit, "side").getAsString(), id),
                    exit.has("cell") ? cell(exit.getAsJsonArray("cell"), id) : Cell.ZERO));
        }
        String pointsField = schema == 1 ? "markers" : "points";
        Map<String, List<BlockPoint>> points = new LinkedHashMap<>();
        if (o.has(pointsField)) {
            for (Map.Entry<String, JsonElement> entry : o.getAsJsonObject(pointsField).entrySet()) {
                List<BlockPoint> list = new ArrayList<>();
                for (JsonElement element : entry.getValue().getAsJsonArray()) {
                    Cell c = cell(element.getAsJsonArray(), id);
                    list.add(new BlockPoint(c.x(), c.y(), c.z()));
                }
                points.put(entry.getKey(), List.copyOf(list));
            }
        }
        if (schema == 1 && o.has("points")) {
            throw new KitException(id + " : " + Problem.of("kit_points_schema"));
        }
        List<Marker> markers = schema >= 2 && o.has("markers") ? MarkerParser.parse(o.get("markers"), id) : List.of();
        return new PieceDefinition(
                id,
                required(o, "structure").getAsString(),
                constant(PieceKind.class, required(o, "kind").getAsString(), id),
                o.has("role") ? constant(PieceRole.class, o.get("role").getAsString(), id) : PieceRole.COMBAT,
                integer(o, "weight", 10),
                integer(o, "max_count", 0),
                cell(required(o, "size").getAsJsonArray(), id),
                exits,
                points,
                markers,
                actInfo(o));
    }

    private static ActInfo actInfo(JsonObject o) {
        if (!o.has("act") && !o.has("slot")) {
            return ActInfo.NONE;
        }
        return new ActInfo(text(o, "act"), text(o, "slot"), text(o, "style"), text(o, "group"),
                o.has("directed") && o.get("directed").getAsBoolean());
    }

    /** Actes et raccords interdits (facultatifs) : docs/KITS.md, « Actes ». */
    private static ActRules acts(JsonObject root) {
        if (!root.has("acts")) {
            return ActRules.NONE;
        }
        List<ActDefinition> acts = new ArrayList<>();
        for (JsonElement element : root.getAsJsonArray("acts")) {
            JsonObject act = element.getAsJsonObject();
            List<ActDefinition.Step> sequence = new ArrayList<>();
            for (JsonElement stepElement : required(act, "sequence").getAsJsonArray()) {
                JsonObject step = stepElement.getAsJsonObject();
                JsonElement slot = required(step, "slot");
                List<String> slots = new ArrayList<>();
                if (slot.isJsonArray()) {
                    slot.getAsJsonArray().forEach(s -> slots.add(s.getAsString()));
                } else {
                    slots.add(slot.getAsString());
                }
                int min = 1;
                int max = 1;
                if (step.has("count")) {
                    JsonElement count = step.get("count");
                    if (count.isJsonArray()) {
                        min = count.getAsJsonArray().get(0).getAsInt();
                        max = count.getAsJsonArray().get(1).getAsInt();
                    } else {
                        min = count.getAsInt();
                        max = min;
                    }
                }
                sequence.add(new ActDefinition.Step(slots, min, max));
            }
            acts.add(new ActDefinition(required(act, "id").getAsString(), sequence));
        }
        List<List<String>> forbidden = new ArrayList<>();
        if (root.has("forbidden_links")) {
            for (JsonElement pair : root.getAsJsonArray("forbidden_links")) {
                List<String> styles = new ArrayList<>();
                pair.getAsJsonArray().forEach(s -> styles.add(s.getAsString()));
                forbidden.add(styles);
            }
        }
        return new ActRules(acts, forbidden);
    }

    private static String text(JsonObject o, String name) {
        return o.has(name) ? o.get(name).getAsString() : "";
    }

    private static Cell cell(JsonArray array, String context) {
        if (array.size() != 3) {
            throw new KitException(context + " : " + Problem.of("kit_coords_expected", array));
        }
        return new Cell(array.get(0).getAsInt(), array.get(1).getAsInt(), array.get(2).getAsInt());
    }

    private static <E extends Enum<E>> E constant(Class<E> type, String value, String context) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new KitException(context + " : " + Problem.of("kit_value_unknown", value));
        }
    }

    private static JsonElement required(JsonObject o, String name) {
        JsonElement element = o.get(name);
        if (element == null || element.isJsonNull()) {
            throw new KitException(Problem.of("kit_field_missing", name));
        }
        return element;
    }

    private static int integer(JsonObject o, String name, int fallback) {
        return o.has(name) ? o.get(name).getAsInt() : fallback;
    }
}
