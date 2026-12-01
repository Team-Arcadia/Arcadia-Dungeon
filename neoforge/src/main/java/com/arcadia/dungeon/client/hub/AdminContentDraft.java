package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.net.ContentState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Fiche d'un ennemi ou d'un donjon en cours de réglage : la définition reçue du serveur (JSON du datapack) et les
 * champs saisis, par chemin ({@code health}, {@code attacks.2.windup_ticks}, {@code players.min}). À l'envoi, chaque
 * saisie reprend le type du champ d'origine ; un nombre mal tapé part tel quel en texte et le serveur le refuse avec
 * sa raison (lecture stricte).
 */
public final class AdminContentDraft {

    public final String id;
    public final int source;
    private final JsonObject json;
    private final Map<String, String> values = new LinkedHashMap<>();

    private AdminContentDraft(String id, int source, JsonObject json) {
        this.id = id;
        this.source = source;
        this.json = json;
    }

    /** {@code null} si le JSON reçu est illisible. */
    static AdminContentDraft of(ContentState.Entry entry) {
        try {
            JsonElement root = JsonParser.parseString(entry.json());
            return root.isJsonObject() ? new AdminContentDraft(entry.id(), entry.source(), root.getAsJsonObject())
                    : null;
        } catch (JsonParseException e) {
            return null;
        }
    }

    /** Définition reçue, non modifiée. */
    JsonObject original() {
        return json;
    }

    /** Valeur montrée : la saisie, sinon celle de la définition reçue (vide si absente). */
    public String get(String path) {
        String value = values.get(path);
        if (value != null) {
            return value;
        }
        JsonElement element = find(json, path);
        if (element == null || !element.isJsonPrimitive()) {
            return "";
        }
        JsonPrimitive primitive = element.getAsJsonPrimitive();
        return primitive.isNumber() ? number(primitive.getAsBigDecimal()) : primitive.getAsString();
    }

    /** Vrai si le champ a été saisi. */
    public boolean has(String path) {
        return values.containsKey(path);
    }

    public void set(String path, String value) {
        values.put(path, value);
    }

    public boolean bool(String path) {
        return Boolean.parseBoolean(get(path));
    }

    public void toggle(String path) {
        set(path, Boolean.toString(!bool(path)));
    }

    /** Vrai si un champ a été saisi. */
    public boolean edited() {
        return !values.isEmpty();
    }

    /** Définition reçue, les saisies appliquées. */
    JsonObject result() {
        JsonObject copy = json.deepCopy();
        values.forEach((path, value) -> put(copy, path, value));
        return copy;
    }

    private static void put(JsonObject root, String path, String value) {
        String[] parts = path.split("\\.");
        JsonElement parent = root;
        for (int i = 0; i < parts.length - 1; i++) {
            JsonElement next = child(parent, parts[i]);
            if (next == null && parent instanceof JsonObject object) {
                next = new JsonObject();
                object.add(parts[i], next);
            }
            if (next == null) {
                return;
            }
            parent = next;
        }
        String last = parts[parts.length - 1];
        JsonElement previous = child(parent, last);
        JsonElement typed = typed(previous, value.strip());
        if (parent instanceof JsonObject object) {
            object.add(last, typed);
        } else if (parent instanceof JsonArray array && index(last) >= 0 && index(last) < array.size()) {
            array.set(index(last), typed);
        }
    }

    /** Même type que le champ d'origine ; nombre attendu mais illisible : texte, refusé par le serveur. */
    private static JsonElement typed(JsonElement previous, String value) {
        boolean wasText = previous != null && previous.isJsonPrimitive() && previous.getAsJsonPrimitive().isString();
        boolean wasBool = previous != null && previous.isJsonPrimitive() && previous.getAsJsonPrimitive().isBoolean();
        if (wasText) {
            return new JsonPrimitive(value);
        }
        if (wasBool && (value.equals("true") || value.equals("false"))) {
            return new JsonPrimitive(Boolean.parseBoolean(value));
        }
        try {
            return new JsonPrimitive(new BigDecimal(value.replace(',', '.')));
        } catch (NumberFormatException e) {
            return new JsonPrimitive(value);
        }
    }

    static JsonElement find(JsonObject root, String path) {
        JsonElement current = root;
        for (String part : path.split("\\.")) {
            current = current == null ? null : child(current, part);
        }
        return current;
    }

    private static JsonElement child(JsonElement parent, String part) {
        if (parent instanceof JsonObject object) {
            return object.get(part);
        }
        if (parent instanceof JsonArray array) {
            int index = index(part);
            return index >= 0 && index < array.size() ? array.get(index) : null;
        }
        return null;
    }

    private static int index(String part) {
        try {
            return Integer.parseInt(part);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    static String number(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() <= 0 ? stripped.toBigInteger().toString() : stripped.toPlainString();
    }
}
