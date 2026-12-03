package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.generation.GenerationSettings;
import com.arcadia.dungeon.core.model.Problem;

import java.util.List;

/**
 * Un kit de donjon. L'ordre des pièces fait partie du kit : le changer change les donjons obtenus
 * à partir d'une même seed.
 */
public record Kit(int version, GenerationSettings settings, List<PieceDefinition> pieces, ActRules acts) {

    public Kit {
        pieces = List.copyOf(pieces);
        List<String> problems = KitValidator.problems(settings, pieces);
        problems.addAll(acts.problems(pieces));
        if (!problems.isEmpty()) {
            throw new KitException(String.join(" ; ", problems));
        }
    }

    /** Kit sans acte : assemblé en arbre libre. */
    public Kit(int version, GenerationSettings settings, List<PieceDefinition> pieces) {
        this(version, settings, pieces, ActRules.NONE);
    }

    /** Le même kit (actes compris) avec d'autres limites et d'autres pièces. */
    public Kit with(GenerationSettings newSettings, List<PieceDefinition> newPieces) {
        return new Kit(version, newSettings, newPieces, acts);
    }

    public PieceDefinition piece(String id) {
        for (PieceDefinition piece : pieces) {
            if (piece.id().equals(id)) {
                return piece;
            }
        }
        throw new IllegalArgumentException(Problem.of("kit_piece_unknown", id));
    }
}
