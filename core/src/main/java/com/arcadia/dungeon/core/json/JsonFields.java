package com.arcadia.dungeon.core.json;

import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Lecture stricte d'un objet JSON : tout champ demandé est obligatoire et typé, et un champ que
 * personne n'a lu est refusé. Toute erreur devient une {@link DataException} qui nomme le champ.
 */
public final class JsonFields {

    private final JsonObject json;
    private final String path;
    private final Set<String> read = new HashSet<>();

    private JsonFields(JsonObject json, String path) {
        this.json = json;
        this.path = path;
    }

    /**
     * Lit un document, vérifie son {@code schema_version}, applique {@code reader} et refuse les
     * champs inconnus.
     */
    public static <T> T document(String text, int schemaVersion, Function<JsonFields, T> reader) {
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (JsonParseException e) {
            throw new DataException(Problem.of("json_unreadable", e.getMessage()));
        }
        if (!root.isJsonObject()) {
            throw new DataException(Problem.of("json_unreadable_root"));
        }
        JsonFields fields = new JsonFields(root.getAsJsonObject(), "");
        int schema = fields.integer("schema_version");
        if (schema != schemaVersion) {
            throw new DataException(Problem.of("json_schema_unsupported", schema, schemaVersion));
        }
        T result = reader.apply(fields);
        fields.close();
        return result;
    }

    /** Vrai si le champ facultatif est présent (non nul) ; il reste à le lire. */
    public boolean has(String name) {
        JsonElement element = json.get(name);
        return element != null && !element.isJsonNull();
    }

    public String string(String name) {
        return asString(required(name), path + name);
    }

    public boolean bool(String name) {
        if (required(name) instanceof JsonPrimitive primitive && primitive.isBoolean()) {
            return primitive.getAsBoolean();
        }
        throw error(name, Problem.of("json_bool_expected"));
    }

    public int integer(String name) {
        BigDecimal value = decimal(name);
        try {
            return value.intValueExact();
        } catch (ArithmeticException e) {
            throw error(name, Problem.of("json_integer_expected", value));
        }
    }

    public double number(String name) {
        double value = decimal(name).doubleValue();
        if (!Double.isFinite(value)) {
            throw error(name, Problem.of("json_number_range"));
        }
        return value;
    }

    /** Lit un sous-objet avec {@code reader}, puis refuse ses champs inconnus. */
    public <T> T object(String name, Function<JsonFields, T> reader) {
        return nested(required(name), path + name, reader);
    }

    /** Lit un tableau d'objets. */
    public <T> List<T> objects(String name, Function<JsonFields, T> reader) {
        JsonArray array = array(name);
        List<T> result = new ArrayList<>(array.size());
        for (int i = 0; i < array.size(); i++) {
            result.add(nested(array.get(i), path + name + "[" + i + "]", reader));
        }
        return List.copyOf(result);
    }

    public List<String> strings(String name) {
        JsonArray array = array(name);
        List<String> result = new ArrayList<>(array.size());
        for (int i = 0; i < array.size(); i++) {
            result.add(asString(array.get(i), path + name + "[" + i + "]"));
        }
        return List.copyOf(result);
    }

    /** Lit un tableau de nombres finis. */
    public List<Double> numberList(String name) {
        JsonArray array = array(name);
        List<Double> result = new ArrayList<>(array.size());
        for (int i = 0; i < array.size(); i++) {
            if (!(array.get(i) instanceof JsonPrimitive primitive && primitive.isNumber())) {
                throw new DataException(path + name + "[" + i + "] : " + Problem.of("json_number_expected"));
            }
            double value;
            try {
                value = new BigDecimal(primitive.getAsString()).doubleValue();
            } catch (NumberFormatException e) {
                throw new DataException(path + name + "[" + i + "] : " + Problem.of("json_number_unreadable"));
            }
            if (!Double.isFinite(value)) {
                throw new DataException(path + name + "[" + i + "] : " + Problem.of("json_number_range"));
            }
            result.add(value);
        }
        return List.copyOf(result);
    }

    /** Lit un objet dont toutes les valeurs sont des nombres, aux noms libres. */
    public Map<String, Double> numbers(String name) {
        return object(name, fields -> {
            Map<String, Double> result = new LinkedHashMap<>();
            for (String key : fields.json.keySet()) {
                result.put(key, fields.number(key));
            }
            return result;
        });
    }

    /** Erreur portant sur un champ de cet objet. */
    public DataException error(String name, String problem) {
        return new DataException(path + name + " : " + problem);
    }

    private BigDecimal decimal(String name) {
        JsonElement element = required(name);
        if (element instanceof JsonPrimitive primitive && primitive.isNumber()) {
            try {
                return new BigDecimal(primitive.getAsString());
            } catch (NumberFormatException e) {
                throw error(name, Problem.of("json_number_unreadable"));
            }
        }
        throw error(name, Problem.of("json_number_expected"));
    }

    private JsonArray array(String name) {
        JsonElement element = required(name);
        if (!element.isJsonArray()) {
            throw error(name, Problem.of("json_array_expected"));
        }
        return element.getAsJsonArray();
    }

    private JsonElement required(String name) {
        JsonElement element = json.get(name);
        if (element == null || element.isJsonNull()) {
            throw new DataException(Problem.of("json_field_missing", path + name));
        }
        read.add(name);
        return element;
    }

    private void close() {
        for (String key : json.keySet()) {
            if (!read.contains(key)) {
                throw new DataException(Problem.of("json_field_unknown", path + key));
            }
        }
    }

    private static String asString(JsonElement element, String where) {
        if (element instanceof JsonPrimitive primitive && primitive.isString()) {
            return primitive.getAsString();
        }
        throw new DataException(where + " : " + Problem.of("json_text_expected"));
    }

    private static <T> T nested(JsonElement element, String where, Function<JsonFields, T> reader) {
        if (!element.isJsonObject()) {
            throw new DataException(where + " : " + Problem.of("json_object_expected"));
        }
        JsonFields fields = new JsonFields(element.getAsJsonObject(), where + ".");
        T result = reader.apply(fields);
        fields.close();
        return result;
    }
}
