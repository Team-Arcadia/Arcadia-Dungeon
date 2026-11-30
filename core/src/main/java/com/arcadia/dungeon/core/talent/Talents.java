package com.arcadia.dungeon.core.talent;

import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.SkillDefinition;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Règles des talents, sans Minecraft : un point par niveau de classe, un point par rang, nœuds requis et niveau
 * minimal, réinitialisation gratuite, deux emplacements actifs choisis parmi les compétences de la classe et celles
 * débloquées. Le serveur appelle ceci ; le client n'en tire rien.
 */
public final class Talents {

    private Talents() {}

    /** Résultat d'une demande : la réponse et les choix qui en sortent (inchangés si refusée). */
    public record Result(TalentAnswer answer, TalentBuild build) {}

    /** Points gagnés au niveau donné : un par niveau. */
    public static int points(int level) {
        return Math.max(0, level);
    }

    /** Points encore à dépenser. */
    public static int available(TalentBuild build, int level) {
        return available(build, level, 0);
    }

    /** @param bonus points donnés en plus des niveaux (menu d'administration) */
    public static int available(TalentBuild build, int level, int bonus) {
        return points(level) + Math.max(0, bonus) - build.spent();
    }

    /** Ce que donnerait l'achat d'un rang du nœud, sans rien changer. */
    public static TalentAnswer check(TalentTree tree, TalentBuild build, int level, String nodeId) {
        return check(tree, build, level, 0, nodeId);
    }

    public static TalentAnswer check(TalentTree tree, TalentBuild build, int level, int bonus, String nodeId) {
        TalentNode node = tree.node(nodeId).orElse(null);
        if (node == null) {
            return TalentAnswer.UNKNOWN;
        }
        if (build.rank(nodeId) >= node.maxRank()) {
            return TalentAnswer.MAXED;
        }
        if (level < node.level()) {
            return TalentAnswer.LEVEL;
        }
        for (String parent : node.requires()) {
            if (build.rank(parent) < 1) {
                return TalentAnswer.LOCKED;
            }
        }
        if (available(build, level, bonus) < 1) {
            return TalentAnswer.NO_POINTS;
        }
        return TalentAnswer.OK;
    }

    /** Achète un rang du nœud. */
    public static Result buy(TalentTree tree, TalentBuild build, int level, String nodeId) {
        return buy(tree, build, level, 0, nodeId);
    }

    public static Result buy(TalentTree tree, TalentBuild build, int level, int bonus, String nodeId) {
        TalentAnswer answer = check(tree, build, level, bonus, nodeId);
        return answer.ok() ? new Result(answer, build.withRank(nodeId, build.rank(nodeId) + 1))
                : new Result(answer, build);
    }

    /** Tous les points rendus, emplacements remis aux compétences de la classe. */
    public static TalentBuild reset() {
        return TalentBuild.EMPTY;
    }

    /** Compétence de la classe ou de l'arbre par id court. */
    public static Optional<SkillDefinition> skillOf(TalentTree tree, ClassDefinition definition, String effectId) {
        for (SkillDefinition skill : definition.skills()) {
            if (skill.effect().id().equals(effectId)) {
                return Optional.of(skill);
            }
        }
        return tree == null ? Optional.empty() : tree.skill(effectId);
    }

    /** Compétences utilisables : celles de la classe, puis celles débloquées par l'arbre. */
    public static List<SkillDefinition> availableSkills(TalentTree tree, ClassDefinition definition, TalentBuild build) {
        List<SkillDefinition> skills = new ArrayList<>(definition.skills());
        if (tree != null) {
            for (TalentNode node : tree.nodes()) {
                if (node.effect() == TalentEffect.UNLOCK_SKILL && build.rank(node.id()) > 0) {
                    tree.skill(node.skill()).ifPresent(skills::add);
                }
            }
        }
        return skills;
    }

    /** Compétences des deux emplacements (id courts) ; celles de la classe si le choix enregistré ne vaut plus. */
    public static List<String> slots(TalentTree tree, ClassDefinition definition, TalentBuild build) {
        List<String> defaults = List.of(definition.skill(0).effect().id(), definition.skill(1).effect().id());
        List<String> slots = build.slots();
        if (slots.size() != ClassDefinition.SKILL_SLOTS || slots.get(0).equals(slots.get(1))) {
            return defaults;
        }
        List<SkillDefinition> available = availableSkills(tree, definition, build);
        for (String slot : slots) {
            if (available.stream().noneMatch(skill -> skill.effect().id().equals(slot))) {
                return defaults;
            }
        }
        return slots;
    }

    /** Met une compétence débloquée dans un emplacement ; déjà dans l'autre, les deux s'échangent. */
    public static Result assign(TalentTree tree, ClassDefinition definition, TalentBuild build, int slot,
                                String effectId) {
        if (slot < 0 || slot >= ClassDefinition.SKILL_SLOTS) {
            return new Result(TalentAnswer.BAD_SLOT, build);
        }
        if (skillOf(tree, definition, effectId).isEmpty()) {
            return new Result(TalentAnswer.UNKNOWN, build);
        }
        if (availableSkills(tree, definition, build).stream().noneMatch(s -> s.effect().id().equals(effectId))) {
            return new Result(TalentAnswer.NOT_UNLOCKED, build);
        }
        List<String> slots = new ArrayList<>(slots(tree, definition, build));
        int other = 1 - slot;
        if (slots.get(other).equals(effectId)) {
            slots.set(other, slots.get(slot));
        }
        slots.set(slot, effectId);
        return new Result(TalentAnswer.OK, build.withSlots(slots));
    }

    /**
     * Choix enregistrés remis d'aplomb après un changement des données : nœuds disparus retirés, rangs plafonnés,
     * tout rendu si les points ne suffisent plus ou qu'un nœud a perdu ses prérequis.
     */
    public static TalentBuild sanitize(TalentTree tree, ClassDefinition definition, TalentBuild build, int level) {
        return sanitize(tree, definition, build, level, 0);
    }

    public static TalentBuild sanitize(TalentTree tree, ClassDefinition definition, TalentBuild build, int level,
                                       int bonus) {
        if (tree == null) {
            return TalentBuild.EMPTY;
        }
        Map<String, Integer> ranks = new HashMap<>();
        boolean valid = true;
        for (Map.Entry<String, Integer> entry : build.ranks().entrySet()) {
            TalentNode node = tree.node(entry.getKey()).orElse(null);
            if (node == null) {
                continue;
            }
            ranks.put(node.id(), Math.min(entry.getValue(), node.maxRank()));
        }
        TalentBuild kept = new TalentBuild(ranks, build.slots());
        for (TalentNode node : tree.nodes()) {
            if (kept.rank(node.id()) == 0) {
                continue;
            }
            valid &= level >= node.level() && node.requires().stream().allMatch(parent -> kept.rank(parent) > 0);
        }
        if (!valid || kept.spent() > points(level) + Math.max(0, bonus)) {
            return TalentBuild.EMPTY;
        }
        return kept.withSlots(slots(tree, definition, kept));
    }

    /** Bonus et compétences actives modifiées, à prendre à l'entrée en donjon. */
    public static TalentLoadout loadout(TalentTree tree, ClassDefinition definition, TalentBuild build, int level) {
        return loadout(tree, definition, build, level, 0);
    }

    public static TalentLoadout loadout(TalentTree tree, ClassDefinition definition, TalentBuild build, int level,
                                        int bonus) {
        if (tree == null) {
            return TalentLoadout.base(definition);
        }
        TalentBuild clean = sanitize(tree, definition, build, level, bonus);
        double[] totals = new double[TalentEffect.values().length];
        for (TalentNode node : tree.nodes()) {
            if (!node.effect().needsSkill()) {
                totals[node.effect().ordinal()] += node.total(clean.rank(node.id()));
            }
        }
        List<SkillDefinition> skills = new ArrayList<>(ClassDefinition.SKILL_SLOTS);
        for (String id : slots(tree, definition, clean)) {
            skills.add(modified(tree, skillOf(tree, definition, id).orElseThrow(), clean,
                    totals[TalentEffect.COOLDOWN.ordinal()]));
        }
        return new TalentLoadout((int) Math.round(totals[TalentEffect.HEALTH.ordinal()]),
                (int) Math.round(totals[TalentEffect.ENERGY.ordinal()]),
                (int) Math.round(totals[TalentEffect.ENERGY_REGEN.ordinal()]),
                (int) Math.round(totals[TalentEffect.DAMAGE.ordinal()]),
                (int) Math.min(TalentLoadout.MAX_CRIT, Math.round(totals[TalentEffect.CRIT.ordinal()])), skills,
                new TalentLoadout.Familiar((int) Math.round(totals[TalentEffect.FAMILIAR_HEALTH.ordinal()]),
                        (int) Math.round(totals[TalentEffect.FAMILIAR_DAMAGE.ordinal()]),
                        (int) Math.round(totals[TalentEffect.FAMILIAR_RESPAWN.ordinal()])));
    }

    /** Une compétence telle que les talents achetés la rendent (affichage du hub), active ou non. */
    public static SkillDefinition withTalents(TalentTree tree, ClassDefinition definition, TalentBuild build,
                                              SkillDefinition skill) {
        if (tree == null) {
            return skill;
        }
        double cooldown = 0;
        for (TalentNode node : tree.nodes()) {
            if (node.effect() == TalentEffect.COOLDOWN) {
                cooldown += node.total(build.rank(node.id()));
            }
        }
        return modified(tree, skill, build, cooldown);
    }

    /** La compétence avec les talents qui la visent ; une valeur qui sortirait des bornes garde la valeur d'origine. */
    static SkillDefinition modified(TalentTree tree, SkillDefinition skill, TalentBuild build, double globalCooldown) {
        Map<String, Double> params = new HashMap<>(skill.params());
        double cost = 0;
        double cooldown = globalCooldown;
        String id = skill.effect().id();
        for (TalentNode node : tree.nodes()) {
            int rank = build.rank(node.id());
            if (rank == 0 || !node.skill().equals(id)) {
                continue;
            }
            switch (node.effect()) {
                case SKILL_PARAM -> {
                    Double base = params.get(node.param());
                    if (base != null && skill.effect().scalable(node.param())) {
                        double value = base * (1 + node.total(rank) / 100);
                        if (skill.effect().accepts(node.param(), value)) {
                            params.put(node.param(), value);
                        }
                    }
                }
                case SKILL_COST -> cost += node.total(rank);
                case SKILL_COOLDOWN -> cooldown += node.total(rank);
                default -> {}
            }
        }
        double newCost = skill.cost() * (1 - Math.min(TalentLoadout.MAX_COST_REDUCTION, cost) / 100);
        int ticks = skill.cooldownTicks();
        int newTicks = ticks <= 0 ? ticks : Math.max(1, (int) Math.round(ticks
                * (1 - Math.min(TalentLoadout.MAX_COOLDOWN_REDUCTION, cooldown) / 100)));
        return skill.with(params, newCost, newTicks);
    }
}
