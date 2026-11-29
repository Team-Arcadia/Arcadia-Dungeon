package com.arcadia.dungeon.core.clazz;

import java.util.Map;

/** Le passif d'une classe. */
public record PassiveDefinition(PassiveEffect effect, Map<String, Double> params) {

    public PassiveDefinition {
        params = Map.copyOf(params);
    }

    public double param(String name) {
        Double value = params.get(name);
        if (value == null) {
            throw new IllegalArgumentException("Paramètre inconnu pour " + effect.id() + " : " + name);
        }
        return value;
    }

    public String nameKey() {
        return "arcadia_dungeon.skill." + effect.id() + ".name";
    }

    public String descriptionKey() {
        return "arcadia_dungeon.skill." + effect.id() + ".description";
    }
}
