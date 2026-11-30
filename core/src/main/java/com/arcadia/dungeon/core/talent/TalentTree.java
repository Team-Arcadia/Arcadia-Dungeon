package com.arcadia.dungeon.core.talent;

import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.Identifiers;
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
            problems.add("identifiant de classe invalide : " + classId);
        }
        if (nodes.isEmpty() || nodes.size() > MAX_NODES) {
            problems.add("il faut de 1 à " + MAX_NODES + " nœuds");
        }
        Set<String> ids = new HashSet<>();
        Set<Integer> cells = new HashSet<>();
        Set<String> unlocked = new HashSet<>();
        for (TalentNode node : nodes) {
            String name = "nœud " + node.id();
            if (node.requires().size() > MAX_REQUIRES) {
                problems.add(name + " : au plus " + MAX_REQUIRES + " nœuds dans requires");
            }
            if (!NODE_ID.matcher(node.id()).matches()) {
                problems.add(name + " : identifiant invalide (minuscules, chiffres, tiret bas)");
            }
            for (String parent : node.requires()) {
                if (!ids.contains(parent)) {
                    problems.add(name + " : requires « " + parent + " » doit être un nœud défini avant lui");
                }
            }
            if (!ids.add(node.id())) {
                problems.add(name + " : en double");
            }
            if (node.column() < 0 || node.column() >= COLUMNS || node.row() < 0 || node.row() >= ROWS) {
                problems.add(name + " : position hors de la grille " + COLUMNS + " x " + ROWS);
            } else if (!cells.add(node.row() * COLUMNS + node.column())) {
                problems.add(name + " : case déjà occupée");
            }
            if (node.maxRank() < 1 || node.maxRank() > MAX_RANK) {
                problems.add(name + " : max_rank doit être de 1 à " + MAX_RANK);
            }
            if (node.level() < 1 || node.level() > Levels.MAX_LEVEL) {
                problems.add(name + " : level doit être de 1 à " + Levels.MAX_LEVEL);
            }
            TalentEffect effect = node.effect();
            if (effect.needsSkill() == node.skill().isEmpty()) {
                problems.add(name + " : skill " + (effect.needsSkill() ? "obligatoire" : "interdit")
                        + " pour " + effect.id());
            }
            if (effect.needsParam() == node.param().isEmpty()) {
                problems.add(name + " : param " + (effect.needsParam() ? "obligatoire" : "interdit")
                        + " pour " + effect.id());
            }
            if (effect == TalentEffect.UNLOCK_SKILL) {
                if (node.maxRank() != 1 || node.value() != 0) {
                    problems.add(name + " : un déblocage a un seul rang et aucune valeur");
                }
                if (skills.stream().noneMatch(s -> s.effect().id().equals(node.skill()))) {
                    problems.add(name + " : compétence « " + node.skill() + " » absente de skills");
                } else if (!unlocked.add(node.skill())) {
                    problems.add(name + " : compétence déjà débloquée par un autre nœud");
                }
            } else if (!(node.value() > 0 && node.value() <= effect.maxValue())) {
                problems.add(name + " : value doit être entre 0 (exclu) et " + effect.maxValue());
            }
        }
        if (skills.size() > MAX_SKILLS - ClassDefinition.SKILL_SLOTS) {
            problems.add("au plus " + (MAX_SKILLS - ClassDefinition.SKILL_SLOTS) + " compétences dans l'arbre");
        }
        Set<String> skillIds = new HashSet<>();
        for (SkillDefinition skill : skills) {
            if (!skillIds.add(skill.effect().id())) {
                problems.add("compétence " + skill.effect().id() + " : en double");
            }
            if (!unlocked.contains(skill.effect().id())) {
                problems.add("compétence " + skill.effect().id() + " : aucun nœud ne la débloque");
            }
        }
        return problems;
    }

    /** Règles qui dépendent de la classe : compétences et paramètres visés, compétences de l'arbre jouables. */
    public List<String> problems(ClassDefinition definition) {
        List<String> problems = new ArrayList<>();
        if (!definition.id().equals(classId)) {
            problems.add("arbre de " + classId + " lu pour " + definition.id());
        }
        for (SkillDefinition skill : skills) {
            if (definition.skills().stream().anyMatch(s -> s.effect() == skill.effect())) {
                problems.add("compétence " + skill.effect().id() + " : déjà une compétence de la classe");
            }
            problems.addAll(skill.problems(definition.stats().energy()));
        }
        for (TalentNode node : nodes) {
            if (!node.effect().needsSkill() || node.effect() == TalentEffect.UNLOCK_SKILL) {
                continue;
            }
            String name = "nœud " + node.id();
            SkillDefinition target = Talents.skillOf(this, definition, node.skill()).orElse(null);
            if (target == null) {
                problems.add(name + " : compétence « " + node.skill() + " » inconnue de la classe et de l'arbre");
                continue;
            }
            if (node.effect() == TalentEffect.SKILL_PARAM) {
                if (!target.effect().scalable(node.param())) {
                    problems.add(name + " : paramètre « " + node.param() + " » absent ou non modifiable");
                } else if (!target.effect().accepts(node.param(),
                        target.param(node.param()) * (1 + node.total(node.maxRank()) / 100))) {
                    problems.add(name + " : au rang maximal, " + node.param() + " sort des valeurs permises");
                }
            }
        }
        return problems;
    }
}
