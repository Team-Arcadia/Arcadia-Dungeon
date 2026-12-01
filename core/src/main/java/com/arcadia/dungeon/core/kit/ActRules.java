package com.arcadia.dungeon.core.kit;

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
                problems.add("forbidden_links : chaque raccord interdit nomme deux styles");
                return problems;
            }
        }
        Set<String> ids = new HashSet<>();
        for (int a = 0; a < acts.size(); a++) {
            ActDefinition act = acts.get(a);
            if (act.id().isEmpty() || !ids.add(act.id())) {
                problems.add("acte sans identifiant ou en double : " + act.id());
            }
            if (act.sequence().isEmpty()) {
                problems.add("acte " + act.id() + " : séquence vide");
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
                problems.add("acte " + act.id() + " : aucune étape signature obligatoire");
            }
        }
        if (problems.isEmpty()) {
            checkRestBeforeBoss(pieces, problems);
        }
        for (PieceDefinition piece : pieces) {
            ActInfo info = piece.act();
            if (!info.act().isEmpty() && indexOf(info.act()) < 0) {
                problems.add(piece.id() + " : acte inconnu « " + info.act() + " »");
            }
            if (info.slot().isEmpty()) {
                problems.add(piece.id() + " : slot manquant dans un kit à actes");
            } else if (info.act().isEmpty() && !info.slot().equals(ActInfo.SIDE)) {
                problems.add(piece.id() + " : seule une pièce side peut n'appartenir à aucun acte");
            }
            if (info.slot().equals(ActInfo.SIDE) && piece.exits().size() != 1) {
                problems.add(piece.id() + " : une pièce side a exactement une sortie");
            }
        }
        return problems;
    }

    private void checkStep(List<PieceDefinition> pieces, ActDefinition act, ActDefinition.Step step,
                           boolean first, boolean last, List<String> problems) {
        String where = "acte " + act.id() + ", étape " + step.slots();
        if (step.slots().isEmpty() || step.min() < 0 || step.max() < step.min() || step.max() > MAX_STEP
                || step.max() == 0) {
            problems.add(where + " : il faut 0 <= min <= max <= " + MAX_STEP + " et au moins un slot");
            return;
        }
        if (step.slots().contains(ActInfo.SIDE)) {
            problems.add(where + " : side ne se met pas dans une séquence");
        }
        List<PieceDefinition> pool = pool(pieces, act, step);
        if (pool.isEmpty()) {
            problems.add(where + " : aucune pièce");
        }
        if ((first || last) && (step.min() != 1 || step.max() != 1)) {
            problems.add(where + " : la première et la dernière étape posent exactement une pièce");
        }
        for (PieceDefinition piece : pool) {
            boolean start = piece.kind() == PieceKind.START;
            boolean boss = piece.kind() == PieceKind.BOSS;
            if (start != first || boss != last) {
                problems.add(piece.id() + " : le départ ouvre le premier acte, le boss ferme le dernier, et eux seuls");
            }
            if (!boss && !start && piece.exits().size() < 2) {
                problems.add(piece.id() + " : une pièce du chemin a au moins deux sorties");
            }
            if (piece.kind() == PieceKind.DEAD_END) {
                problems.add(piece.id() + " : un dead_end ne tient que l'emplacement side");
            }
        }
    }

    /** L'étape qui précède le boss est une pièce de repos obligatoire. */
    private void checkRestBeforeBoss(List<PieceDefinition> pieces, List<String> problems) {
        ActDefinition lastAct = acts.getLast();
        if (lastAct.sequence().size() < 2) {
            problems.add("acte " + lastAct.id() + " : il faut une étape de repos avant le boss");
            return;
        }
        ActDefinition.Step rest = lastAct.sequence().get(lastAct.sequence().size() - 2);
        boolean allRest = pool(pieces, lastAct, rest).stream().allMatch(p -> p.role() == PieceRole.REST);
        if (rest.min() < 1 || !allRest) {
            problems.add("acte " + lastAct.id() + " : l'étape avant le boss doit poser une pièce de repos");
        }
    }
}
