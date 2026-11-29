package com.arcadia.dungeon.core.clazz;

import com.arcadia.dungeon.core.json.Ticks;

import java.util.Map;

/**
 * Attaque de base de l'arme d'une classe (bloc facultatif {@code basic_attack} : un champ optionnel, donc
 * {@code schema_version} inchangé). Validée avec la classe par {@link ClassValidator}.
 */
public record BasicAttack(AttackStyle style, Map<String, Double> params) {

    public BasicAttack {
        params = Map.copyOf(params);
    }

    public double param(String name) {
        Double value = params.get(name);
        if (value == null) {
            throw new IllegalArgumentException("Paramètre inconnu pour " + style.id() + " : " + name);
        }
        return value;
    }

    /** Un paramètre en secondes ({@code *_seconds}), converti en ticks. */
    public int ticks(String name) {
        return Ticks.fromSeconds(param(name), name);
    }

    /** Missile : dégâts au niveau de classe donné (1 à 10). */
    public double damageAt(int level) {
        return param("damage") + param("damage_per_level") * Math.max(0, level - 1);
    }

    /** Enchaînement : nombre de coups de la série. */
    public int hits() {
        return (int) Math.round(param("hits"));
    }
}
