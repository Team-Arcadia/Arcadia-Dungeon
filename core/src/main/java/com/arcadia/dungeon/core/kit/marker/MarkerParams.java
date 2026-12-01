package com.arcadia.dungeon.core.kit.marker;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Paramètres lus d'un marqueur, défauts compris. Les durées sont en ticks.
 *
 * @param explicit noms écrits dans le manifeste (les autres viennent des défauts)
 */
public record MarkerParams(Map<String, Object> values, Set<String> explicit) {

    public static final MarkerParams NONE = new MarkerParams(Map.of(), Set.of());

    public MarkerParams {
        values = Map.copyOf(values);
        explicit = Set.copyOf(explicit);
    }

    public boolean has(String name) {
        return values.containsKey(name);
    }

    public boolean isExplicit(String name) {
        return explicit.contains(name);
    }

    public int integer(String name) {
        return (Integer) require(name);
    }

    /** Durée, en ticks. */
    public int ticks(String name) {
        return (Integer) require(name);
    }

    public double number(String name) {
        return (Double) require(name);
    }

    public boolean bool(String name) {
        return (Boolean) require(name);
    }

    /** Texte ou identifiant ; {@code null} si absent. */
    public String text(String name) {
        return (String) values.get(name);
    }

    @SuppressWarnings("unchecked")
    public List<ParamSpec.ItemSpec> items(String name) {
        Object value = values.get(name);
        return value == null ? List.of() : (List<ParamSpec.ItemSpec>) value;
    }

    /** Entrées d'apparition ; vide si absentes. */
    @SuppressWarnings("unchecked")
    public List<ParamSpec.SpawnEntry> spawns(String name) {
        Object value = values.get(name);
        return value == null ? List.of() : (List<ParamSpec.SpawnEntry>) value;
    }

    private Object require(String name) {
        Object value = values.get(name);
        if (value == null) {
            throw new IllegalArgumentException("paramètre absent : " + name);
        }
        return value;
    }
}
