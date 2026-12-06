package com.arcadia.dungeon.client.model;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.entity.enemy.ModEnemies;
import com.arcadia.dungeon.net.ContentState;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Types d'ennemis qui portent un modèle, et os qui lui manquent pour leurs animations codées. Une seule vérité pour
 * l'Atelier, l'aide MCP et le menu admin : les hôtes réels lus dans la table de contenu reçue, sinon tous les ennemis.
 */
public final class ModelHosts {

    private ModelHosts() {}

    /**
     * Ennemis (identifiant de type, sans espace de noms) dont la définition reçue porte {@code model}. Vide si la
     * table de contenu n'a jamais été reçue (pas admin) ou si aucun ennemi ne le porte.
     */
    public static List<String> carriers(String model) {
        List<String> out = new ArrayList<>();
        ContentState state = ClientState.INSTANCE.content();
        if (state == null || model == null || model.isEmpty()) {
            return out;
        }
        for (ContentState.Entry entry : state.enemies()) {
            try {
                JsonElement json = JsonParser.parseString(entry.json());
                if (json.isJsonObject()) {
                    JsonObject o = json.getAsJsonObject();
                    if (o.has("model") && model.equals(o.get("model").getAsString())) {
                        out.add(entry.id().substring(entry.id().indexOf(':') + 1));
                    }
                }
            } catch (RuntimeException ignored) {
                // Entrée illisible : ignorée, le menu admin la signale déjà.
            }
        }
        return out;
    }

    /** Tous les types d'ennemis du mod (identifiant sans espace de noms). */
    public static List<String> allEnemies() {
        List<String> out = new ArrayList<>();
        for (var type : ModEnemies.enemies()) {
            out.add(BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath());
        }
        return out;
    }

    /**
     * Os manquants de {@code model} par hôte : les porteurs réels de {@code id} s'il y en a, sinon tous les ennemis
     * qui ont des os requis. Une liste vide veut dire « prêt » pour cet hôte.
     */
    public static Map<String, List<String>> missing(String id, ModelDefinition model) {
        List<String> hosts = carriers(id);
        if (hosts.isEmpty()) {
            hosts = allEnemies();
        }
        Map<String, List<String>> out = new LinkedHashMap<>();
        for (String host : hosts) {
            if (!ModelLibrary.requiredBones(host).isEmpty()) {
                out.put(host, ModelLibrary.missingBones(host, model));
            }
        }
        return out;
    }
}
