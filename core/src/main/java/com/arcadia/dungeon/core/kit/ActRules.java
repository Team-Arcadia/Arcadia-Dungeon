package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.model.Problem;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Structure en actes d'un kit : actes dans l'ordre et raccords interdits entre familles de décor. Un kit sans acte
 * ({@link #NONE}) s'assemble comme avant, en arbre libre.
 *
 * @param acts           actes, du départ au boss
 * @param forbiddenLinks paires de {@code style} qui ne se touchent jamais par une porte
 */
public record ActRules(List<ActDefinition> acts, List<List<String>> forbiddenLinks) {

    public static final ActRules NONE = new ActRules(List.of(), List.of());

    /** Nombre maximal de pièces d'une étape. */
    public static final int MAX_STEP = 12;

    public ActRules {
        acts = List.copyOf(acts);
        forbiddenLinks = forbiddenLinks.stream().map(List::copyOf).toList();
    }

    public boolean isEmpty() {
        return acts.isEmpty();
    }

    /** Index de l'acte, -1 s'il est inconnu ou vide. */
    public int indexOf(String act) {
        for (int i = 0; i < acts.size(); i++) {
            if (acts.get(i).id().equals(act)) {
                return i;
            }
        }
        return -1;
    }

    public boolean forbidden(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        for (List<String> pair : forbiddenLinks) {
            if ((pair.get(0).equals(a) && pair.get(1).equals(b)) || (pair.get(0).equals(b) && pair.get(1).equals(a))) {
                return true;
            }
        }
        return false;
    }

    /** Pièces qui peuvent tenir une étape de l'acte, dans l'ordre du kit. */
    public static List<PieceDefinition> pool(List<PieceDefinition> pieces, ActDefinition act, ActDefinition.Step step) {
        List<PieceDefinition> pool = new ArrayList<>();
        for (PieceDefinition piece : pieces) {
            if (piece.act().act().equals(act.id()) && step.slots().contains(piece.act().slot())) {
                pool.add(piece);
            }
        }
        return pool;
    }

    List<String> problems(List<PieceDefinition> pieces) {
        List<String> problems = new ArrayList<>();
        if (isEmpty()) {
            return problems;
        }
        for (List<String> pair : forbiddenLinks) {
            if (pair.size() != 2) {
                problems.add(Problem.of("kit_forbidden_links_pair"));
                return problems;
            }
        }
        Set<String> ids = new HashSet<>();
        for (int a = 0; a < acts.size(); a++) {
            ActDefinition act = acts.get(a);
            if (act.id().isEmpty() || !ids.add(act.id())) {
                problems.add(Problem.of("kit_act_id", act.id()));
            }
            if (act.sequence().isEmpty()) {
                problems.add(Problem.of("kit_act_empty_sequence", act.id()));
            }
            boolean signature = false;
            for (int s = 0; s < act.sequence().size(); s++) {
                ActDefinition.Step step = act.sequence().get(s);
                boolean first = a == 0 && s == 0;
                boolean last = a == acts.size() - 1 && s == act.sequence().size() - 1;
                checkStep(pieces, act, step, first, last, problems);
                signature |= step.slots().contains(ActInfo.SIGNATURE) && step.min() >= 1;
            }
            if (!signature) {
                problems.add(Problem.of("kit_act_no_signature", act.id()));
            }
        }
        if (problems.isEmpty()) {
            checkRestBeforeBoss(pieces, problems);
        }
        for (PieceDefinition piece : pieces) {
            ActInfo info = piece.act();
            if (!info.act().isEmpty() && indexOf(info.act()) < 0) {
                problems.add(piece.id() + " : " + Problem.of("kit_act_unknown", info.act()));
            }
            if (info.slot().isEmpty()) {
                problems.add(piece.id() + " : " + Problem.of("kit_slot_missing"));
            } else if (info.act().isEmpty() && !info.slot().equals(ActInfo.SIDE)) {
                problems.add(piece.id() + " : " + Problem.of("kit_side_only_without_act"));
            }
            if (info.slot().equals(ActInfo.SIDE) && piece.exits().size() != 1) {
                problems.add(piece.id() + " : " + Problem.of("kit_side_one_exit"));
            }
        }
        return problems;
    }

    private void checkStep(List<PieceDefinition> pieces, ActDefinition act, ActDefinition.Step step,
                           boolean first, boolean last, List<String> problems) {
        if (step.slots().isEmpty() || step.min() < 0 || step.max() < step.min() || step.max() > MAX_STEP
                || step.max() == 0) {
            problems.add(Problem.of("kit_step_range", act.id(), step.slots(), MAX_STEP));
            return;
        }
        if (step.slots().contains(ActInfo.SIDE)) {
            problems.add(Problem.of("kit_step_side", act.id(), step.slots()));
        }
        List<PieceDefinition> pool = pool(pieces, act, step);
        if (pool.isEmpty()) {
            problems.add(Problem.of("kit_step_no_piece", act.id(), step.slots()));
        }
        if ((first || last) && (step.min() != 1 || step.max() != 1)) {
            problems.add(Problem.of("kit_step_single_piece", act.id(), step.slots()));
        }
        for (PieceDefinition piece : pool) {
            boolean start = piece.kind() == PieceKind.START;
            boolean boss = piece.kind() == PieceKind.BOSS;
            if (start != first || boss != last) {
                problems.add(piece.id() + " : " + Problem.of("kit_start_boss_ends"));
            }
            if (!boss && !start && piece.exits().size() < 2) {
                problems.add(piece.id() + " : " + Problem.of("kit_path_two_exits"));
            }
            if (piece.kind() == PieceKind.DEAD_END) {
                problems.add(piece.id() + " : " + Problem.of("kit_dead_end_side_only"));
            }
        }
    }

    /** L'étape qui précède le boss est une pièce de repos obligatoire. */
    private void checkRestBeforeBoss(List<PieceDefinition> pieces, List<String> problems) {
        ActDefinition lastAct = acts.getLast();
        if (lastAct.sequence().size() < 2) {
            problems.add(Problem.of("kit_rest_step_missing", lastAct.id()));
            return;
        }
        ActDefinition.Step rest = lastAct.sequence().get(lastAct.sequence().size() - 2);
        boolean allRest = pool(pieces, lastAct, rest).stream().allMatch(p -> p.role() == PieceRole.REST);
        if (rest.min() < 1 || !allRest) {
            problems.add(Problem.of("kit_rest_before_boss", lastAct.id()));
        }
    }
}
