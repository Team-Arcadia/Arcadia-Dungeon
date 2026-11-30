package com.arcadia.dungeon.core.clazz;

import com.arcadia.dungeon.core.json.DataException;

import java.util.List;
import java.util.Optional;

/**
 * Une classe d'aventure : {@code data/<ns>/dungeon_class/<id>.json}.
 *
 * @param id     identifiant complet, par exemple {@code arcadia_dungeon:mage}
 * @param skills les deux compétences, dans l'ordre des emplacements 0 et 1
 * @param basicAttack attaque de base de l'arme (enchaînement de corps à corps ou missile), facultative
 */
public record ClassDefinition(String id, String nameKey, String descriptionKey, ClassStats stats,
                              List<KitEntry> kit, PassiveDefinition passive, List<SkillDefinition> skills, Optional<BasicAttack> basicAttack) {

    public static final int SKILL_SLOTS = 2;

    public ClassDefinition {
        kit = List.copyOf(kit);
        skills = List.copyOf(skills);
        basicAttack = basicAttack == null ? Optional.empty() : basicAttack;
        List<String> problems = new java.util.ArrayList<>(
                ClassValidator.problems(id, nameKey, descriptionKey, stats, kit, passive, skills));
        basicAttack.ifPresent(attack -> problems.addAll(ClassValidator.basicAttackProblems(attack)));
        if (!problems.isEmpty()) {
            throw new DataException(String.join(" ; ", problems));
        }
    }

    public SkillDefinition skill(int slot) {
        return skills.get(slot);
    }

    /** Énergie rendue par seconde, passif compris. */
    public double energyRegenPerSecond() {
        double regen = stats.energyRegen();
        if (passive.effect() == PassiveEffect.FOCUS) {
            regen *= passive.param(PassiveEffect.REGEN_MULTIPLIER);
        }
        return regen;
    }

    /** Recharge d'une compétence en ticks, passif compris. */
    public int cooldownTicks(int slot) {
        return cooldownTicks(skill(slot));
    }

    /** Recharge d'une compétence en ticks (de la classe ou débloquée par talent), passif compris. */
    public int cooldownTicks(SkillDefinition skill) {
        int cooldown = skill.cooldownTicks();
        if (passive.effect() == PassiveEffect.TINKER) {
            cooldown = (int) Math.round(cooldown * (1 - passive.param(PassiveEffect.COOLDOWN_REDUCTION)));
        }
        return cooldown;
    }
}
