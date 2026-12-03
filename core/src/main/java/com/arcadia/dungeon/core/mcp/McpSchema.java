package com.arcadia.dungeon.core.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * Petits schémas JSON des outils et leur validation. Sous-ensemble volontairement réduit : objets fermés
 * ({@code additionalProperties: false}), chaînes bornées (longueur, motif, énumération), nombres bornés, tableaux
 * bornés. Tout argument inconnu ou hors bornes est refusé avant d'atteindre le jeu.
 */
public final class McpSchema {

    private final JsonObject json = new JsonObject();

    private McpSchema(String type) {
        json.addProperty("type", type);
    }

    public static McpSchema object() {
        McpSchema out = new McpSchema("object");
        out.json.add("properties", new JsonObject());
        out.json.addProperty("additionalProperties", false);
        return out;
    }

    public static McpSchema string(String description, int maxLength) {
        return new McpSchema("string").describe(description).with("maxLength", maxLength);
    }

    public static McpSchema pattern(String description, int maxLength, String regex) {
        McpSchema out = string(description, maxLength);
        out.json.addProperty("pattern", regex);
        return out;
    }

    public static McpSchema choice(String description, String... values) {
        McpSchema out = new McpSchema("string").describe(description);
        JsonArray list = new JsonArray();
        for (String value : values) {
            list.add(value);
        }
        out.json.add("enum", list);
        return out;
    }

    public static McpSchema integer(String description, long min, long max) {
        return new McpSchema("integer").describe(description).with("minimum", min).with("maximum", max);
    }

    public static McpSchema number(String description, double min, double max) {
        return new McpSchema("number").describe(description).with("minimum", min).with("maximum", max);
    }

    public static McpSchema bool(String description) {
        return new McpSchema("boolean").describe(description);
    }

    public static McpSchema array(String description, McpSchema items, int min, int max) {
        McpSchema out = new McpSchema("array").describe(description).with("minItems", min).with("maxItems", max);
        out.json.add("items", items.json);
        return out;
    }

    /** Trois nombres bornés (position, taille, angles). */
    public static McpSchema vec3(String description, double min, double max) {
        return array(description, number("", min, max), 3, 3);
    }

    private McpSchema describe(String description) {
        if (!description.isEmpty()) {
            json.addProperty("description", description);
        }
        return this;
    }

    private McpSchema with(String key, Number value) {
        json.addProperty(key, value);
        return this;
    }

    /** Propriété facultative d'un objet. */
    public McpSchema opt(String name, McpSchema schema) {
        json.getAsJsonObject("properties").add(name, schema.json);
        return this;
    }

    /** Propriété obligatoire d'un objet. */
    public McpSchema req(String name, McpSchema schema) {
        opt(name, schema);
        if (!json.has("required")) {
            json.add("required", new JsonArray());
        }
        json.getAsJsonArray("required").add(name);
        return this;
    }

    public JsonObject build() {
        return json;
    }

    // ---------------------------------------------------------------- validation

    /** Premier problème de {@code value} face à {@code schema}, ou {@code null} si tout est conforme. */
    public static String problem(JsonObject schema, JsonElement value, String path) {
        String type = schema.get("type").getAsString();
        switch (type) {
            case "object" -> {
                if (value == null || !value.isJsonObject()) {
                    return path + ": object expected";
                }
                JsonObject object = value.getAsJsonObject();
                JsonObject properties = schema.getAsJsonObject("properties");
                for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                    if (!properties.has(entry.getKey())) {
                        return path + ": unknown property '" + clip(entry.getKey()) + "'";
                    }
                    String inner = problem(properties.getAsJsonObject(entry.getKey()), entry.getValue(),
                            path + "." + entry.getKey());
                    if (inner != null) {
                        return inner;
                    }
                }
                if (schema.has("required")) {
                    for (JsonElement name : schema.getAsJsonArray("required")) {
                        if (!object.has(name.getAsString())) {
                            return path + ": missing property '" + name.getAsString() + "'";
                        }
                    }
                }
                return null;
            }
            case "array" -> {
                if (value == null || !value.isJsonArray()) {
                    return path + ": array expected";
                }
                JsonArray array = value.getAsJsonArray();
                int min = schema.get("minItems").getAsInt();
                int max = schema.get("maxItems").getAsInt();
                if (array.size() < min || array.size() > max) {
                    return path + ": " + min + " to " + max + " items expected";
                }
                JsonObject items = schema.getAsJsonObject("items");
                for (int i = 0; i < array.size(); i++) {
                    String inner = problem(items, array.get(i), path + "[" + i + "]");
                    if (inner != null) {
                        return inner;
                    }
                }
                return null;
            }
            case "string" -> {
                if (!primitive(value) || !value.getAsJsonPrimitive().isString()) {
                    return path + ": string expected";
                }
                String text = value.getAsString();
                if (schema.has("enum")) {
                    return schema.getAsJsonArray("enum").contains(new JsonPrimitive(text)) ? null
                            : path + ": one of " + schema.getAsJsonArray("enum") + " expected";
                }
                if (text.length() > schema.get("maxLength").getAsInt()) {
                    return path + ": at most " + schema.get("maxLength").getAsInt() + " characters";
                }
                if (schema.has("pattern") && !Pattern.matches(schema.get("pattern").getAsString(), text)) {
                    return path + ": must match " + schema.get("pattern").getAsString();
                }
                return null;
            }
            case "boolean" -> {
                return primitive(value) && value.getAsJsonPrimitive().isBoolean() ? null : path + ": boolean expected";
            }
            default -> {
                if (!primitive(value) || !value.getAsJsonPrimitive().isNumber()) {
                    return path + ": " + type + " expected";
                }
                double number;
                try {
                    number = value.getAsDouble();
                } catch (NumberFormatException e) {
                    return path + ": " + type + " expected";
                }
                if (!Double.isFinite(number)) {
                    return path + ": " + type + " expected";
                }
                if (type.equals("integer")) {
                    // Jugé sur la valeur exacte, pas sur son arrondi en double : 1.9999999999999999999 vaut 2.0 en
                    // double mais getAsInt le lit 1 ; un entier s'écrit sans partie fractionnaire, dans les bornes.
                    java.math.BigDecimal exact;
                    try {
                        exact = value.getAsBigDecimal();
                    } catch (NumberFormatException e) {
                        return path + ": integer expected";
                    }
                    if (exact.stripTrailingZeros().scale() > 0) {
                        return path + ": integer expected";
                    }
                    if (exact.compareTo(java.math.BigDecimal.valueOf(schema.get("minimum").getAsLong())) < 0
                            || exact.compareTo(java.math.BigDecimal.valueOf(schema.get("maximum").getAsLong())) > 0) {
                        return path + ": must be between " + schema.get("minimum") + " and " + schema.get("maximum");
                    }
                    return null;
                }
                if (number < schema.get("minimum").getAsDouble() || number > schema.get("maximum").getAsDouble()) {
                    return path + ": must be between " + schema.get("minimum") + " and " + schema.get("maximum");
                }
                return null;
            }
        }
    }

    private static boolean primitive(JsonElement value) {
        return value != null && value.isJsonPrimitive();
    }

    private static String clip(String text) {
        return text.length() > 40 ? text.substring(0, 40) + "…" : text;
    }
}
