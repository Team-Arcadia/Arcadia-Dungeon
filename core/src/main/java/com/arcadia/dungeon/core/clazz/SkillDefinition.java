package com.arcadia.dungeon.core.clazz;

import com.arcadia.dungeon.core.json.Ticks;

import java.util.Map;

/**
 * Une compétence active.
 *
 * @param cost   énergie dépensée
 * @param params paramètres numériques exigés par l'effet
 */
public record SkillDefinition(SkillEffect effect, double cost, int cooldownTicks, Map<String, Double> params) {

    public SkillDefinition {
        params = Map.copyOf(params);
    }

    public double param(String name) {
        Double value = params.get(name);
        if (value == null) {
            throw new IllegalArgumentException("Paramètre inconnu pour " + effect.id() + " : " + name);
        }
        return value;
    }

    /** Un paramètre en secondes ({@code *_seconds}), converti en ticks. */
    public int ticks(String name) {
        return Ticks.fromSeconds(param(name), name);
    }

    /** La même compétence, paramètres, coût et recharge changés (talents). */
    public SkillDefinition with(Map<String, Double> newParams, double newCost, int newCooldownTicks) {
        return new SkillDefinition(effect, newCost, newCooldownTicks, newParams);
    }

    /** Règles d'une compétence hors d'une classe (talents) : paramètres permis, coût au plus {@code maxCost}. */
    public java.util.List<String> problems(double maxCost) {
        return ClassValidator.skillProblems(this, maxCost);
    }

    public String nameKey() {
        return "arcadia_dungeon.skill." + effect.id() + ".name";
    }

    public String descriptionKey() {
        return "arcadia_dungeon.skill." + effect.id() + ".description";
    }
}
