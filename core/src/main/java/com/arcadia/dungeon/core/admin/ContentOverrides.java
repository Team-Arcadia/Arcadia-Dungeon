package com.arcadia.dungeon.core.admin;

import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonParser;
import com.arcadia.dungeon.core.dungeon.DungeonWriter;
import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.EnemyParser;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyDefinition;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyParser;
import com.arcadia.dungeon.core.enemy.custom.CustomEnemyWriter;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Réglages des ennemis et des donjons faits en jeu (menu d'administration), gardés avec le monde et prioritaires sur le
 * datapack : chaque élément réglé est écrit en entier, au format de son dossier de datapack, et relu par la même
 * lecture stricte. Un élément faux est écarté (non appliqué) mais gardé tel quel à chaque réécriture.
 *
 * Les ennemis génériques ({@code custom_enemies}, format {@code dungeon_custom_enemy}) peuvent aussi être créés
 * de zéro : leur id n'a pas besoin d'exister dans le datapack.
 *
 * <pre>{ "schema_version": 1, "enemies": { "ns:entité": {...} }, "dungeons": { "ns:donjon": {...} },
 *   "custom_enemies": { "ns:ennemi": {...} } }</pre>
 */
public final class ContentOverrides {

    public enum Kind {
        ENEMY("enemies"), DUNGEON("dungeons"), CUSTOM_ENEMY("custom_enemies");

        final String field;

        Kind(String field) {
            this.field = field;
        }
    }

    public static final int SCHEMA_VERSION = 1;
    /** Éléments réglés au plus, par genre. */
    public static final int MAX_ENTRIES = 64;

    /** Lecture d'un fichier : réglages et éléments écartés, avec leur raison. */
    public record Loaded(ContentOverrides overrides, List<String> problems) {}

    private final Map<String, EnemyDefinition> enemies = new TreeMap<>();
    private final Map<String, DungeonDefinition> dungeons = new TreeMap<>();
    private final Map<String, CustomEnemyDefinition> customEnemies = new TreeMap<>();
    /** Texte de chaque élément, écartés compris : c'est lui qu'on réécrit. */
    private final Map<Kind, Map<String, JsonObject>> raw = new TreeMap<>();

    public ContentOverrides() {
        raw.put(Kind.ENEMY, new TreeMap<>());
        raw.put(Kind.DUNGEON, new TreeMap<>());
        raw.put(Kind.CUSTOM_ENEMY, new TreeMap<>());
    }

    private Map<String, ?> applied(Kind kind) {
        return switch (kind) {
            case ENEMY -> enemies;
            case DUNGEON -> dungeons;
            case CUSTOM_ENEMY -> customEnemies;
        };
    }

    /** Ennemis génériques réglés ou créés dans le monde (appliqués). */
    public Map<String, CustomEnemyDefinition> customEnemies() {
        return Collections.unmodifiableMap(customEnemies);
    }

    /** Texte réglé d'un élément (appliqué ou écarté), {@code null} s'il n'y en a pas. */
    public JsonObject raw(Kind kind, String id) {
        JsonObject json = raw.get(kind).get(id);
        return json == null ? null : json.deepCopy();
    }

    /** Ids réglés de ce genre, écartés compris. */
    public java.util.Set<String> ids(Kind kind) {
        return Collections.unmodifiableSet(raw.get(kind).keySet());
    }

    public Map<String, EnemyDefinition> enemies() {
        return Collections.unmodifiableMap(enemies);
    }

    public Map<String, DungeonDefinition> dungeons() {
        return Collections.unmodifiableMap(dungeons);
    }

    /** Vrai si l'élément est réglé dans le monde (appliqué ou écarté). */
    public boolean has(Kind kind, String id) {
        return raw.get(kind).containsKey(id);
    }

    /** Nombre d'éléments réglés de ce genre, écartés compris. */
    public int count(Kind kind) {
        return raw.get(kind).size();
    }

    /** @return faux si la limite est atteinte (rien ne change) */
    public boolean put(EnemyDefinition enemy) {
        if (!has(Kind.ENEMY, enemy.id()) && count(Kind.ENEMY) >= MAX_ENTRIES) {
            return false;
        }
        enemies.put(enemy.id(), enemy);
        raw.get(Kind.ENEMY).put(enemy.id(), EnemyWriter.json(enemy));
        return true;
    }

    /** @return faux si la limite est atteinte (rien ne change) */
    public boolean put(DungeonDefinition dungeon) {
        if (!has(Kind.DUNGEON, dungeon.id()) && count(Kind.DUNGEON) >= MAX_ENTRIES) {
            return false;
        }
        dungeons.put(dungeon.id(), dungeon);
        raw.get(Kind.DUNGEON).put(dungeon.id(), DungeonWriter.json(dungeon));
        return true;
    }

    /** @return faux si la limite est atteinte (rien ne change) */
    public boolean put(CustomEnemyDefinition enemy) {
        if (!has(Kind.CUSTOM_ENEMY, enemy.id()) && count(Kind.CUSTOM_ENEMY) >= MAX_ENTRIES) {
            return false;
        }
        customEnemies.put(enemy.id(), enemy);
        raw.get(Kind.CUSTOM_ENEMY).put(enemy.id(), CustomEnemyWriter.json(enemy));
        return true;
    }

    /** Oublie le réglage : la définition du datapack revient. @return faux s'il n'y en avait pas */
    public boolean restore(Kind kind, String id) {
        applied(kind).remove(id);
        return raw.get(kind).remove(id) != null;
    }

    /** Écarte un élément refusé par le serveur : non appliqué, gardé dans le fichier. */
    public void setAside(Kind kind, String id) {
        applied(kind).remove(id);
    }

    public ContentOverrides copy() {
        ContentOverrides copy = new ContentOverrides();
        copy.enemies.putAll(enemies);
        copy.dungeons.putAll(dungeons);
        copy.customEnemies.putAll(customEnemies);
        raw.forEach((kind, entries) -> entries.forEach((id, json) -> copy.raw.get(kind).put(id, json.deepCopy())));
        return copy;
    }

    // ---------------------------------------------------------------- fichier

    public String write() {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", SCHEMA_VERSION);
        for (Kind kind : Kind.values()) {
            JsonObject entries = new JsonObject();
            raw.get(kind).forEach(entries::add);
            root.add(kind.field, entries);
        }
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    /**
     * Lit le fichier. Racine illisible : {@link DataException}. Élément faux : écarté avec sa raison, gardé tel quel.
     */
    public static Loaded parse(String text) {
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (JsonParseException e) {
            throw new DataException(Problem.of("json_unreadable", e.getMessage()));
        }
        if (!root.isJsonObject()) {
            throw new DataException(Problem.of("json_root_object"));
        }
        JsonObject object = root.getAsJsonObject();
        JsonElement schema = object.get("schema_version");
        if (schema == null || !schema.isJsonPrimitive() || schema.getAsJsonPrimitive().isString()
                || schema.getAsInt() != SCHEMA_VERSION) {
            throw new DataException(Problem.of("json_schema_expected", SCHEMA_VERSION));
        }
        ContentOverrides overrides = new ContentOverrides();
        List<String> problems = new ArrayList<>();
        for (String key : object.keySet()) {
            if (!key.equals("schema_version") && !key.equals("enemies") && !key.equals("dungeons")
                    && !key.equals("custom_enemies")) {
                throw new DataException(Problem.of("json_field_unknown", key));
            }
        }
        for (Kind kind : Kind.values()) {
            JsonElement entries = object.get(kind.field);
            if (entries == null || entries.isJsonNull()) {
                continue;
            }
            if (!entries.isJsonObject()) {
                throw new DataException(kind.field + " : " + Problem.of("json_object_expected"));
            }
            for (Map.Entry<String, JsonElement> entry : entries.getAsJsonObject().entrySet()) {
                String id = entry.getKey();
                if (!entry.getValue().isJsonObject() || !Identifiers.isNamespaced(id)
                        || overrides.count(kind) >= MAX_ENTRIES) {
                    problems.add(kind.field + " " + id + " : " + Problem.of("ovr_entry_ignored"));
                    continue;
                }
                JsonObject json = entry.getValue().getAsJsonObject();
                overrides.raw.get(kind).put(id, json);
                try {
                    if (kind == Kind.ENEMY) {
                        overrides.enemies.put(id, EnemyParser.parse(id, json.toString()));
                    } else if (kind == Kind.CUSTOM_ENEMY) {
                        overrides.customEnemies.put(id, CustomEnemyParser.parse(id, json.toString()));
                    } else {
                        overrides.dungeons.put(id, DungeonParser.parse(id, json.toString()));
                    }
                } catch (DataException e) {
                    problems.add(kind.field + " " + id + " : " + e.getMessage());
                }
            }
        }
        return new Loaded(overrides, problems);
    }
}
