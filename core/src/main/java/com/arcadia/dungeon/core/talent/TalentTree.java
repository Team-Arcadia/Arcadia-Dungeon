package com.arcadia.dungeon.core.talent;

import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.progression.Levels;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * L'arbre de talents d'une classe : {@code data/<ns>/dungeon_talent/<classe>.json}, même identifiant que la classe.
 * Les règles propres à l'arbre sont vérifiées à la construction ; celles qui dépendent de la classe (compétences
 * visées, paramètres) par {@link #problems(ClassDefinition)}.
 *
 * @param skills compétences débloquables par l'arbre (une par classe dans les données livrées)
 */
public record TalentTree(String classId, List<SkillDefinition> skills, List<TalentNode> nodes) {

    public static final int COLUMNS = 5;
    public static final int ROWS = 7;
    public static final int MAX_NODES = 24;
    public static final int MAX_RANK = 5;
    /** Nœuds requis par un nœud au plus (borne du paquet d'état). */
    public static final int MAX_REQUIRES = 8;
    /** Compétences connues au plus, de la classe puis de l'arbre (borne du paquet d'état). */
    public static final int MAX_SKILLS = 8;
    private static final Pattern NODE_ID = Pattern.compile("[a-z0-9_]{1,32}");

    public TalentTree {
        skills = List.copyOf(skills);
        nodes = List.copyOf(nodes);
        List<String> problems = intrinsicProblems(classId, skills, nodes);
        if (!problems.isEmpty()) {
            throw new DataException(String.join(" ; ", problems));
        }
    }

    public Optional<TalentNode> node(String id) {
        for (TalentNode node : nodes) {
            if (node.id().equals(id)) {
                return Optional.of(node);
            }
        }
        return Optional.empty();
    }

    /** Compétence de l'arbre par id court. */
    public Optional<SkillDefinition> skill(String effectId) {
        for (SkillDefinition skill : skills) {
            if (skill.effect().id().equals(effectId)) {
                return Optional.of(skill);
            }
        }
        return Optional.empty();
    }

    /** Somme des rangs maximaux : plus que de points au niveau maximal, pour qu'il y ait des choix. */
    public int totalRanks() {
        int total = 0;
        for (TalentNode node : nodes) {
            total += node.maxRank();
        }
        return total;
    }

    private static List<String> intrinsicProblems(String classId, List<SkillDefinition> skills,
                                                  List<TalentNode> nodes) {
        List<String> problems = new ArrayList<>();
        if (!Identifiers.isNamespaced(classId)) {
            problems.add(Problem.of("class_id_invalid", classId));
        }
        if (nodes.isEmpty() || nodes.size() > MAX_NODES) {
            problems.add(Problem.of("talent_node_count", MAX_NODES));
        }
        Set<String> ids = new HashSet<>();
        Set<Integer> cells = new HashSet<>();
        Set<String> unlocked = new HashSet<>();
        for (TalentNode node : nodes) {
            String name = node.id();
            if (node.requires().size() > MAX_REQUIRES) {
                problems.add(Problem.of("talent_requires_max", name, MAX_REQUIRES));
            }
            if (!NODE_ID.matcher(node.id()).matches()) {
                problems.add(Problem.of("talent_node_id_invalid", name));
            }
            for (String parent : node.requires()) {
                if (!ids.contains(parent)) {
                    problems.add(Problem.of("talent_requires_order", name, parent));
                }
            }
            if (!ids.add(node.id())) {
                problems.add(Problem.of("talent_node_duplicate", name));
            }
            if (node.column() < 0 || node.column() >= COLUMNS || node.row() < 0 || node.row() >= ROWS) {
                problems.add(Problem.of("talent_off_grid", name, COLUMNS, ROWS));
            } else if (!cells.add(node.row() * COLUMNS + node.column())) {
                problems.add(Problem.of("talent_cell_taken", name));
            }
            if (node.maxRank() < 1 || node.maxRank() > MAX_RANK) {
                problems.add(Problem.of("talent_max_rank", name, MAX_RANK));
            }
            if (node.level() < 1 || node.level() > Levels.MAX_LEVEL) {
                problems.add(Problem.of("talent_level_range", name, Levels.MAX_LEVEL));
            }
            TalentEffect effect = node.effect();
            if (effect.needsSkill() == node.skill().isEmpty()) {
                problems.add(Problem.of(effect.needsSkill() ? "talent_skill_required" : "talent_skill_forbidden",
                        name, effect.id()));
            }
            if (effect.needsParam() == node.param().isEmpty()) {
                problems.add(Problem.of(effect.needsParam() ? "talent_param_required" : "talent_param_forbidden",
                        name, effect.id()));
            }
            if (effect == TalentEffect.UNLOCK_SKILL) {
                if (node.maxRank() != 1 || node.value() != 0) {
                    problems.add(Problem.of("talent_unlock_shape", name));
                }
                if (skills.stream().noneMatch(s -> s.effect().id().equals(node.skill()))) {
                    problems.add(Problem.of("talent_skill_missing", name, node.skill()));
                } else if (!unlocked.add(node.skill())) {
                    problems.add(Problem.of("talent_skill_unlocked_twice", name));
                }
            } else if (!(node.value() > 0 && node.value() <= effect.maxValue())) {
                problems.add(Problem.of("talent_value_range", name, effect.maxValue()));
            }
        }
        if (skills.size() > MAX_SKILLS - ClassDefinition.SKILL_SLOTS) {
            problems.add(Problem.of("talent_skills_max", MAX_SKILLS - ClassDefinition.SKILL_SLOTS));
        }
        Set<String> skillIds = new HashSet<>();
        for (SkillDefinition skill : skills) {
            if (!skillIds.add(skill.effect().id())) {
                problems.add(Problem.of("talent_skill_duplicate", skill.effect().id()));
            }
            if (!unlocked.contains(skill.effect().id())) {
                problems.add(Problem.of("talent_skill_never_unlocked", skill.effect().id()));
            }
        }
        return problems;
    }

    /** Règles qui dépendent de la classe : compétences et paramètres visés, compétences de l'arbre jouables. */
    public List<String> problems(ClassDefinition definition) {
        List<String> problems = new ArrayList<>();
        if (!definition.id().equals(classId)) {
            problems.add(Problem.of("talent_tree_class_mismatch", classId, definition.id()));
        }
        for (SkillDefinition skill : skills) {
            if (definition.skills().stream().anyMatch(s -> s.effect() == skill.effect())) {
                problems.add(Problem.of("talent_skill_of_class", skill.effect().id()));
            }
            problems.addAll(skill.problems(definition.stats().energy()));
        }
        for (TalentNode node : nodes) {
            if (!node.effect().needsSkill() || node.effect() == TalentEffect.UNLOCK_SKILL) {
                continue;
            }
            String name = node.id();
            SkillDefinition target = Talents.skillOf(this, definition, node.skill()).orElse(null);
            if (target == null) {
                problems.add(Problem.of("talent_skill_unknown", name, node.skill()));
                continue;
            }
            if (node.effect() == TalentEffect.SKILL_PARAM) {
                if (!target.effect().scalable(node.param())) {
                    problems.add(Problem.of("talent_param_not_scalable", name, node.param()));
                } else if (!target.effect().accepts(node.param(),
                        target.param(node.param()) * (1 + node.total(node.maxRank()) / 100))) {
                    problems.add(Problem.of("talent_param_out_at_max", name, node.param()));
                }
            }
        }
        return problems;
    }
}
