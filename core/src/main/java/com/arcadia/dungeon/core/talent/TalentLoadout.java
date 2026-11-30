package com.arcadia.dungeon.core.talent;

import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.SkillDefinition;

import java.util.List;

/**
 * Ce que les talents donnent en donjon, calculé à l'entrée : bonus de statistiques et les deux compétences actives,
 * déjà modifiées (paramètres, coût, recharge avant passif et équipement).
 *
 * @param health   points de vie en plus
 * @param energy   énergie maximale en plus
 * @param regen    énergie rendue plus vite, pour cent
 * @param damage   dégâts en plus, pour cent
 * @param crit     chance de coup critique, pour cent
 * @param skills   compétences des emplacements 0 et 1
 * @param familiar bonus du familier, pour cent : points de vie, dégâts, délai de retour réduit
 */
public record TalentLoadout(int health, int energy, int regen, int damage, int crit, List<SkillDefinition> skills,
                            Familiar familiar) {

    /** Bonus du familier (Chasseur), pour cent. */
    public record Familiar(int health, int damage, int respawn) {
        public static final Familiar NONE = new Familiar(0, 0, 0);
        /** Plafond de la réduction du délai de retour. */
        public static final int MAX_RESPAWN_REDUCTION = 60;

        public double healthFactor() {
            return 1 + health / 100.0;
        }

        public double damageFactor() {
            return 1 + damage / 100.0;
        }

        public double respawnFactor() {
            return 1 - Math.min(MAX_RESPAWN_REDUCTION, respawn) / 100.0;
        }
    }

    public TalentLoadout(int health, int energy, int regen, int damage, int crit, List<SkillDefinition> skills) {
        this(health, energy, regen, damage, crit, skills, Familiar.NONE);
    }

    /** Plafonds : les talents ne rendent jamais une compétence gratuite ni sans recharge. */
    public static final int MAX_COST_REDUCTION = 60;
    public static final int MAX_COOLDOWN_REDUCTION = 50;
    public static final int MAX_CRIT = 50;

    public TalentLoadout {
        skills = List.copyOf(skills);
        familiar = familiar == null ? Familiar.NONE : familiar;
        if (skills.size() != ClassDefinition.SKILL_SLOTS) {
            throw new IllegalArgumentException("Il faut " + ClassDefinition.SKILL_SLOTS + " compétences actives");
        }
    }

    /** Aucun talent : les deux compétences de la classe, sans bonus. */
    public static TalentLoadout base(ClassDefinition definition) {
        return new TalentLoadout(0, 0, 0, 0, 0, definition.skills());
    }

    public SkillDefinition skill(int slot) {
        return skills.get(slot);
    }

    /** Compétence active de cet effet, ou {@code null}. */
    public SkillDefinition active(com.arcadia.dungeon.core.clazz.SkillEffect effect) {
        for (SkillDefinition skill : skills) {
            if (skill.effect() == effect) {
                return skill;
            }
        }
        return null;
    }

    /** Facteur des dégâts en plus (1 sans talent). */
    public double damageFactor() {
        return 1 + damage / 100.0;
    }

    /** Facteur de l'énergie rendue (1 sans talent). */
    public double regenFactor() {
        return 1 + regen / 100.0;
    }
}
