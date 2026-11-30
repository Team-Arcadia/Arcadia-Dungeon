package com.arcadia.dungeon.core.clazz;

import com.arcadia.dungeon.core.json.Identifiers;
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
            problems.add("identifiant de classe invalide : " + id);
        }
        if (nameKey.isBlank() || descriptionKey.isBlank()) {
            problems.add("name et description sont des clés de traduction non vides");
        }
        checkStats(stats, problems);
        checkKit(kit, problems);
        checkParams("passif " + passive.effect().id(), passive.effect().params(), passive.params(), problems);
        if (skills.size() != ClassDefinition.SKILL_SLOTS) {
            problems.add("il faut exactement " + ClassDefinition.SKILL_SLOTS + " compétences");
        }
        Set<SkillEffect> seen = new HashSet<>();
        for (SkillDefinition skill : skills) {
            String name = skill.effect().id();
            if (!seen.add(skill.effect())) {
                problems.add("compétence en double : " + name);
            }
            // Un coût au-dessus de l'énergie de base rendrait la compétence inutilisable.
            if (!(skill.cost() >= 0 && skill.cost() <= stats.energy())) {
                problems.add(name + " : cost doit être entre 0 et l'énergie de base");
            }
            checkParams(name, skill.effect().params(), skill.params(), problems);
        }
        return problems;
    }

    private static void checkStats(ClassStats stats, List<String> problems) {
        if (!(stats.health() >= 1)) {
            problems.add("health doit valoir au moins 1");
        }
        if (!(stats.healthPerLevel() >= 0) || !(stats.healthAt(Levels.MAX_LEVEL) <= MAX_HEALTH)) {
            problems.add("health_per_level doit être positif ou nul, sans dépasser 1024 points de vie");
        }
        if (!(stats.energy() > 0 && stats.energy() <= MAX_ENERGY)) {
            problems.add("energy doit être positive, au plus 10000");
        }
        if (!(stats.energyRegen() > 0 && stats.energyRegen() <= MAX_ENERGY)) {
            problems.add("energy_regen doit être positive, au plus 10000");
        }
        if (!(stats.energyPerLevel() >= 0 && stats.energyPerLevel() <= MAX_ENERGY)) {
            problems.add("energy_per_level doit être entre 0 et 10000");
        }
    }

    private static void checkKit(List<KitEntry> kit, List<String> problems) {
        if (kit.isEmpty()) {
            problems.add("le kit d'équipement est vide");
        }
        Set<ItemSlot> used = new HashSet<>();
        for (KitEntry entry : kit) {
            if (!Identifiers.isNamespaced(entry.item())) {
                problems.add("identifiant d'objet invalide : " + entry.item());
            }
            if (entry.count() < 1 || entry.count() > MAX_COUNT) {
                problems.add(entry.item() + " : count doit être entre 1 et " + MAX_COUNT);
            }
            if (!used.add(entry.slot())) {
                problems.add(entry.item() + " : emplacement déjà occupé");
            }
        }
    }

    /** Règles d'une compétence seule. */
    static List<String> skillProblems(SkillDefinition skill, double maxCost) {
        List<String> problems = new ArrayList<>();
        if (!(skill.cost() >= 0 && skill.cost() <= maxCost)) {
            problems.add(skill.effect().id() + " : cost doit être entre 0 et l'énergie de base");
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
                problems.add(owner + " : paramètre manquant : " + name);
            } else if (!rule.accepts(value)) {
                problems.add(owner + " : " + name + " " + rule.expectation);
            }
        });
        actual.keySet().stream()
                .filter(name -> !expected.containsKey(name))
                .sorted()
                .forEach(name -> problems.add(owner + " : paramètre inconnu : " + name));
    }
}
