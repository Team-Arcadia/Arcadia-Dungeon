package com.arcadia.dungeon.core.kit.marker;

import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Un paramètre typé d'un type de marqueur : son nom, son type, ses bornes et sa valeur par défaut.
 * Les durées s'écrivent en secondes dans le manifeste et sont gardées en ticks.
 *
 * @param fallback valeur par défaut, {@code null} pour un paramètre facultatif sans défaut
 */
public record ParamSpec(String name, Kind kind, double min, double max, Object fallback, List<String> choices) {

    public enum Kind { INTEGER, NUMBER, SECONDS, BOOLEAN, ID, CHOICE, ITEMS, SPAWNS }

    /** Un objet donné par un coffre. */
    public record ItemSpec(String item, int count) {}

    /** Une entrée d'apparition d'une vague : type d'ennemi, nombre par vague, niveau (vie et dégâts). */
    public record SpawnEntry(String entity, int count, int level) {}

    /** Au-delà, une durée de marqueur est une erreur de saisie. */
    static final double MAX_SECONDS = 3600;
    static final int MAX_ITEMS = 27;
    /** Entrées d'apparition d'un marqueur, nombre par entrée et niveau. */
    public static final int MAX_SPAWN_ENTRIES = 8;
    public static final int MAX_SPAWN_COUNT = 20;
    public static final int MAX_LEVEL = 5;

    public ParamSpec {
        choices = List.copyOf(choices);
    }

    static ParamSpec integer(String name, int min, int max, int fallback) {
        return new ParamSpec(name, Kind.INTEGER, min, max, fallback, List.of());
    }

    static ParamSpec number(String name, double min, double max, double fallback) {
        return new ParamSpec(name, Kind.NUMBER, min, max, fallback, List.of());
    }

    static ParamSpec seconds(String name, double min, double max, double fallback) {
        return new ParamSpec(name, Kind.SECONDS, min, max, toTicks(fallback), List.of());
    }

    static ParamSpec bool(String name, boolean fallback) {
        return new ParamSpec(name, Kind.BOOLEAN, 0, 0, fallback, List.of());
    }

    static ParamSpec id(String name) {
        return new ParamSpec(name, Kind.ID, 0, 0, null, List.of());
    }

    static ParamSpec choice(String name, String fallback, String... choices) {
        return new ParamSpec(name, Kind.CHOICE, 0, 0, fallback, List.of(choices));
    }

    static ParamSpec items(String name) {
        return new ParamSpec(name, Kind.ITEMS, 0, 0, null, List.of());
    }

    static ParamSpec spawns(String name) {
        return new ParamSpec(name, Kind.SPAWNS, 0, 0, null, List.of());
    }

    /**
     * Lit la valeur du manifeste.
     *
     * @return un {@link Integer} (entier, durée en ticks), un {@link Double}, un {@link Boolean}, un
     *         {@link String} ou une liste d'{@link ItemSpec}
     * @throws IllegalArgumentException avec la raison, sans le contexte
     */
    Object read(JsonElement element) {
        return switch (kind) {
            case INTEGER -> {
                double value = number(element);
                if (value != Math.rint(value)) {
                    throw new IllegalArgumentException(Problem.of("marker_param_integer", element));
                }
                yield (int) bounded(value);
            }
            case NUMBER -> bounded(number(element));
            case SECONDS -> toTicks(bounded(number(element)));
            case BOOLEAN -> {
                if (element instanceof JsonPrimitive p && p.isBoolean()) {
                    yield p.getAsBoolean();
                }
                throw new IllegalArgumentException(Problem.of("marker_param_boolean"));
            }
            case ID -> {
                String value = text(element);
                if (!Identifiers.isNamespaced(value)) {
                    throw new IllegalArgumentException(Problem.of("marker_param_full_id", value));
                }
                yield value;
            }
            case CHOICE -> {
                String value = text(element).toLowerCase(Locale.ROOT);
                if (!choices.contains(value)) {
                    throw new IllegalArgumentException(Problem.of("marker_param_choice", value, choices));
                }
                yield value;
            }
            case ITEMS -> items(element);
            case SPAWNS -> spawns(element);
        };
    }

    private double bounded(double value) {
        if (!(value >= min && value <= max)) {
            throw new IllegalArgumentException(Problem.of("marker_param_bounds", format(min), format(max),
                    format(value)));
        }
        return value;
    }

    private static List<ItemSpec> items(JsonElement element) {
        if (!element.isJsonArray() || element.getAsJsonArray().isEmpty()) {
            throw new IllegalArgumentException(Problem.of("marker_param_items_list"));
        }
        if (element.getAsJsonArray().size() > MAX_ITEMS) {
            throw new IllegalArgumentException(Problem.of("marker_param_items_max", MAX_ITEMS));
        }
        List<ItemSpec> result = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            if (!entry.isJsonObject()) {
                throw new IllegalArgumentException(Problem.of("marker_param_item_format"));
            }
            JsonObject o = entry.getAsJsonObject();
            for (String key : o.keySet()) {
                if (!key.equals("item") && !key.equals("count")) {
                    throw new IllegalArgumentException(Problem.of("marker_param_item_field", key));
                }
            }
            String item = o.has("item") ? text(o.get("item")) : null;
            if (!Identifiers.isNamespaced(item)) {
                throw new IllegalArgumentException(Problem.of("marker_param_item_id", item));
            }
            double count = o.has("count") ? number(o.get("count")) : 1;
            if (count != Math.rint(count) || count < 1 || count > 64) {
                throw new IllegalArgumentException(Problem.of("marker_param_item_count", item));
            }
            result.add(new ItemSpec(item, (int) count));
        }
        return List.copyOf(result);
    }

    /** {@code [{ "entity", "count", "level" }]} : 1 à {@value #MAX_SPAWN_ENTRIES} entrées, bornes vérifiées. */
    private static List<SpawnEntry> spawns(JsonElement element) {
        if (!element.isJsonArray() || element.getAsJsonArray().isEmpty()) {
            throw new IllegalArgumentException(Problem.of("marker_param_entries_list"));
        }
        if (element.getAsJsonArray().size() > MAX_SPAWN_ENTRIES) {
            throw new IllegalArgumentException(Problem.of("marker_param_entries_max", MAX_SPAWN_ENTRIES));
        }
        List<SpawnEntry> result = new ArrayList<>();
        for (JsonElement entry : element.getAsJsonArray()) {
            if (!entry.isJsonObject()) {
                throw new IllegalArgumentException(Problem.of("marker_param_entry_format"));
            }
            JsonObject o = entry.getAsJsonObject();
            for (String key : o.keySet()) {
                if (!key.equals("entity") && !key.equals("count") && !key.equals("level")) {
                    throw new IllegalArgumentException(Problem.of("marker_param_entry_field", key));
                }
            }
            String entity = o.has("entity") ? text(o.get("entity")) : null;
            if (!Identifiers.isNamespaced(entity)) {
                throw new IllegalArgumentException(Problem.of("marker_param_entity_id", entity));
            }
            result.add(new SpawnEntry(entity, whole(o, "count", entity, MAX_SPAWN_COUNT),
                    whole(o, "level", entity, MAX_LEVEL)));
        }
        return List.copyOf(result);
    }

    private static int whole(JsonObject o, String key, String entity, int max) {
        double value = o.has(key) ? number(o.get(key)) : 1;
        if (value != Math.rint(value) || value < 1 || value > max) {
            throw new IllegalArgumentException(Problem.of("marker_param_entry_number", key, entity, max));
        }
        return (int) value;
    }

    private static double number(JsonElement element) {
        if (element instanceof JsonPrimitive p && p.isNumber()) {
            double value = p.getAsDouble();
            if (Double.isFinite(value)) {
                return value;
            }
        }
        throw new IllegalArgumentException(Problem.of("marker_param_number", element));
    }

    private static String text(JsonElement element) {
        if (element instanceof JsonPrimitive p && p.isString()) {
            return p.getAsString();
        }
        throw new IllegalArgumentException(Problem.of("marker_param_text", element));
    }

    static int toTicks(double seconds) {
        return (int) Math.round(seconds * 20);
    }

    private static String format(double value) {
        return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
    }
}
