package com.arcadia.dungeon.talent;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.SkillDefinition;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.core.talent.TalentAnswer;
import com.arcadia.dungeon.core.talent.TalentBuild;
import com.arcadia.dungeon.core.talent.TalentLoadout;
import com.arcadia.dungeon.core.talent.TalentNode;
import com.arcadia.dungeon.core.talent.TalentTree;
import com.arcadia.dungeon.core.talent.Talents;
import com.arcadia.dungeon.data.DataRegistry;
import com.arcadia.dungeon.net.TalentAction;
import com.arcadia.dungeon.net.TalentState;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunManager;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Talents des joueurs : arbre de la classe choisie, achats, réinitialisation, emplacements actifs, et ce que tout
 * cela donne à l'entrée en donjon. Serveur seul juge : chaque demande est vérifiée par {@link Talents}. Rien ne
 * change pendant une partie (ni dans le salon, ni en donjon).
 */
public final class TalentService {

    private final RunManager runs;
    private final DataRegistry<TalentTree> trees;
    /** Arbres déjà signalés comme incompatibles avec leur classe (une erreur par arbre au journal). */
    private final Set<String> reported = new HashSet<>();

    public TalentService(RunManager runs, DataRegistry<TalentTree> trees) {
        this.runs = runs;
        this.trees = trees;
    }

    public DataRegistry<TalentTree> trees() {
        return trees;
    }

    /** Arbre de la classe s'il est jouable avec elle, sinon {@code null} (la classe se joue alors sans talent). */
    public TalentTree tree(ClassDefinition definition) {
        TalentTree tree = trees.get(definition.id()).orElse(null);
        if (tree == null) {
            return null;
        }
        List<String> problems = tree.problems(definition);
        if (!problems.isEmpty()) {
            if (reported.add(definition.id())) {
                ArcadiaDungeon.LOGGER.error("Arbre de talents {} écarté : {}", definition.id(),
                        String.join(" ; ", problems));
            }
            return null;
        }
        return tree;
    }

    /** Choix du joueur pour la classe, remis d'aplomb si les données ont changé. */
    public TalentBuild build(ServerPlayer player, ClassDefinition definition) {
        int level = level(player, definition);
        TalentStore store = TalentStore.get(player.server);
        return Talents.sanitize(tree(definition), definition, store.build(player.getUUID(), definition.id()), level,
                store.bonus(player.getUUID(), definition.id()));
    }

    /** Ce que les talents donnent en donjon à ce joueur pour cette classe. */
    public TalentLoadout loadout(ServerPlayer player, ClassDefinition definition) {
        TalentStore store = TalentStore.get(player.server);
        return Talents.loadout(tree(definition), definition, store.build(player.getUUID(), definition.id()),
                level(player, definition), store.bonus(player.getUUID(), definition.id()));
    }

    private static int level(ServerPlayer player, ClassDefinition definition) {
        return ProfileStore.get(player.server).get(player.getUUID()).level(definition.id());
    }

    private ClassDefinition selected(ServerPlayer player) {
        PlayerProgress progress = ProfileStore.get(player.server).get(player.getUUID());
        return progress.selected().flatMap(id -> runs.classes().get(id)).orElse(null);
    }

    // ---------------------------------------------------------------- demandes

    /** Applique une demande déjà limitée en fréquence ; {@code null} si elle est mal formée. */
    public TalentAnswer act(ServerPlayer player, TalentAction action) {
        if (action.action() != TalentAction.BUY && action.action() != TalentAction.RESET
                && action.action() != TalentAction.ASSIGN) {
            return null;
        }
        ClassDefinition definition = selected(player);
        TalentTree tree = definition == null ? null : tree(definition);
        if (tree == null) {
            return TalentAnswer.NO_CLASS;
        }
        if (runs.isInside(player) || runs.runOf(player.getUUID()).isPresent()) {
            return TalentAnswer.IN_RUN;
        }
        UUID id = player.getUUID();
        int level = level(player, definition);
        TalentBuild build = build(player, definition);
        Talents.Result result = switch (action.action()) {
            case TalentAction.BUY -> Talents.buy(tree, build, level,
                    TalentStore.get(player.server).bonus(id, definition.id()), action.target());
            case TalentAction.ASSIGN -> Talents.assign(tree, definition, build, action.slot(), action.target());
            default -> new Talents.Result(TalentAnswer.OK, Talents.reset());
        };
        if (result.answer().ok()) {
            TalentStore.get(player.server).put(id, definition.id(), result.build());
        }
        return result.answer();
    }

    // ---------------------------------------------------------------- état envoyé au client

    public TalentState state(ServerPlayer player) {
        ClassDefinition definition = selected(player);
        TalentTree tree = definition == null ? null : tree(definition);
        if (tree == null) {
            return TalentState.NONE;
        }
        int level = level(player, definition);
        TalentBuild build = build(player, definition);
        List<TalentState.Node> nodes = new ArrayList<>(tree.nodes().size());
        List<Integer> ranks = new ArrayList<>(tree.nodes().size());
        for (TalentNode node : tree.nodes()) {
            List<Integer> requires = new ArrayList<>(node.requires().size());
            for (String parent : node.requires()) {
                requires.add(tree.nodes().indexOf(tree.node(parent).orElseThrow()));
            }
            nodes.add(new TalentState.Node(node.id(), node.column(), node.row(), node.maxRank(), requires,
                    node.level(), node.effect(), node.skill(), node.param(), (float) node.value()));
            ranks.add(build.rank(node.id()));
        }
        List<SkillDefinition> unlocked = Talents.availableSkills(tree, definition, build);
        List<TalentState.Skill> skills = new ArrayList<>();
        List<SkillDefinition> known = new ArrayList<>(definition.skills());
        known.addAll(tree.skills());
        for (SkillDefinition skill : known) {
            SkillDefinition shown = Talents.withTalents(tree, definition, build, skill);
            skills.add(new TalentState.Skill(skill.effect().id(), (int) Math.round(shown.cost()),
                    definition.cooldownTicks(shown), unlocked.contains(skill)));
        }
        return new TalentState(definition.id(), level, Talents.available(build, level,
                TalentStore.get(player.server).bonus(player.getUUID(), definition.id())),
                runs.runOf(player.getUUID()).isEmpty(), nodes, ranks, skills, Talents.slots(tree, definition, build));
    }
}
