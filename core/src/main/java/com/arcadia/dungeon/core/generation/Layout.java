package com.arcadia.dungeon.core.generation;

import com.arcadia.dungeon.core.kit.PieceKind;

import java.util.List;

/**
 * Plan d'un donjon. La pièce d'index 0 est le départ.
 *
 * @param attempt essai qui a abouti, à partir de 0
 * @param acts    index de l'acte de chaque pièce pour un kit à actes, vide sinon
 */
public record Layout(long seed, int attempt, List<PlacedPiece> pieces, List<Integer> acts) {

    /**
     * Version de l'assembleur. À augmenter dès qu'une même seed peut donner un autre plan, et à
     * enregistrer avec chaque partie.
     */
    public static final int ALGORITHM_VERSION = 1;

    public Layout {
        pieces = List.copyOf(pieces);
        acts = List.copyOf(acts);
    }

    /** Plan d'un kit sans acte. */
    public Layout(long seed, int attempt, List<PlacedPiece> pieces) {
        this(seed, attempt, pieces, List.of());
    }

    /** Acte de la pièce d'index donné, -1 pour un kit sans acte. */
    public int actOf(int piece) {
        return acts.isEmpty() ? -1 : acts.get(piece);
    }

    public PlacedPiece start() {
        return pieces.getFirst();
    }

    public PlacedPiece boss() {
        return pieces.stream()
                .filter(p -> p.definition().kind() == PieceKind.BOSS)
                .findFirst()
                .orElseThrow();
    }

    /** Texte stable décrivant le plan, pour comparer deux générations. */
    public String describe() {
        StringBuilder out = new StringBuilder();
        for (PlacedPiece p : pieces) {
            out.append(p.definition().id()).append('@')
                    .append(p.origin().x()).append(',')
                    .append(p.origin().y()).append(',')
                    .append(p.origin().z()).append('r').append(p.rotation()).append(';');
        }
        return out.toString();
    }
}
