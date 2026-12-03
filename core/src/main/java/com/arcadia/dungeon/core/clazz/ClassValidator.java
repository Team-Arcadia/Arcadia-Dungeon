package com.arcadia.dungeon.core.clazz;

import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.progression.Levels;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Règles qu'une classe doit respecter pour être jouable. */
final class ClassValidator {

    /** Maximum de l'attribut de vie dans Minecraft. */
    private static final double MAX_HEALTH = 1024;
    private static final double MAX_ENERGY = 10_000;
    private static final int MAX_COUNT = 99;

    private ClassValidator() {}

    static List<String> problems(String id, String nameKey, String descriptionKey, ClassStats stats,
                                 List<KitEntry> kit, PassiveDefinition passive, List<SkillDefinition> skills) {
        List<String> problems = new ArrayList<>();
        if (!Identifiers.isNamespaced(id)) {
            problems.add(Problem.of("class_id_invalid", id));
        }
        if (nameKey.isBlank() || descriptionKey.isBlank()) {
            problems.add(Problem.of("class_text_keys_empty"));
        }
        checkStats(stats, problems);
        checkKit(kit, problems);
        checkParams("passive." + passive.effect().id(), passive.effect().params(), passive.params(), problems);
        if (skills.size() != ClassDefinition.SKILL_SLOTS) {
            problems.add(Problem.of("class_skill_count", ClassDefinition.SKILL_SLOTS));
        }
        Set<SkillEffect> seen = new HashSet<>();
        for (SkillDefinition skill : skills) {
            String name = skill.effect().id();
            if (!seen.add(skill.effect())) {
                problems.add(Problem.of("class_skill_duplicate", name));
            }
            // Un coût au-dessus de l'énergie de base rendrait la compétence inutilisable.
            if (!(skill.cost() >= 0 && skill.cost() <= stats.energy())) {
                problems.add(name + " : " + Problem.of("class_skill_cost"));
            }
            checkParams(name, skill.effect().params(), skill.params(), problems);
        }
        return problems;
    }

    private static void checkStats(ClassStats stats, List<String> problems) {
        if (!(stats.health() >= 1)) {
            problems.add(Problem.of("class_health_min"));
        }
        if (!(stats.healthPerLevel() >= 0) || !(stats.healthAt(Levels.MAX_LEVEL) <= MAX_HEALTH)) {
            problems.add(Problem.of("class_health_per_level"));
        }
        if (!(stats.energy() > 0 && stats.energy() <= MAX_ENERGY)) {
            problems.add(Problem.of("class_energy_range"));
        }
        if (!(stats.energyRegen() > 0 && stats.energyRegen() <= MAX_ENERGY)) {
            problems.add(Problem.of("class_energy_regen_range"));
        }
        if (!(stats.energyPerLevel() >= 0 && stats.energyPerLevel() <= MAX_ENERGY)) {
            problems.add(Problem.of("class_energy_per_level_range"));
        }
    }

    private static void checkKit(List<KitEntry> kit, List<String> problems) {
        if (kit.isEmpty()) {
            problems.add(Problem.of("class_kit_empty"));
        }
        Set<ItemSlot> used = new HashSet<>();
        for (KitEntry entry : kit) {
            if (!Identifiers.isNamespaced(entry.item())) {
                problems.add(Problem.of("class_item_id_invalid", entry.item()));
            }
            if (entry.count() < 1 || entry.count() > MAX_COUNT) {
                problems.add(entry.item() + " : " + Problem.of("class_item_count", MAX_COUNT));
            }
            if (!used.add(entry.slot())) {
                problems.add(entry.item() + " : " + Problem.of("class_item_slot_taken"));
            }
        }
    }

    /** Règles d'une compétence seule. */
    static List<String> skillProblems(SkillDefinition skill, double maxCost) {
        List<String> problems = new ArrayList<>();
        if (!(skill.cost() >= 0 && skill.cost() <= maxCost)) {
            problems.add(skill.effect().id() + " : " + Problem.of("class_skill_cost"));
        }
        checkParams(skill.effect().id(), skill.effect().params(), skill.params(), problems);
        return problems;
    }

    /** Règles du bloc facultatif {@code basic_attack}. */
    static List<String> basicAttackProblems(BasicAttack attack) {
        List<String> problems = new ArrayList<>();
        checkParams("basic_attack " + attack.style().id(), attack.style().params(), attack.params(), problems);
        return problems;
    }

    private static void checkParams(String owner, Map<String, ParamRule> expected, Map<String, Double> actual,
                                    List<String> problems) {
        new TreeMap<>(expected).forEach((name, rule) -> {
            Double value = actual.get(name);
            if (value == null) {
                problems.add(owner + " : " + Problem.of("class_param_missing", name));
            } else if (!rule.accepts(value)) {
                problems.add(owner + " : " + Problem.of(rule.code, name));
            }
        });
        actual.keySet().stream()
                .filter(name -> !expected.containsKey(name))
                .sorted()
                .forEach(name -> problems.add(owner + " : " + Problem.of("class_param_unknown", name)));
    }
}
