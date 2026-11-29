package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.generation.GenerationSettings;

import java.util.List;

/**
 * Un kit de donjon. L'ordre des pièces fait partie du kit : le changer change les donjons obtenus
 * à partir d'une même seed.
 */
public record Kit(int version, GenerationSettings settings, List<PieceDefinition> pieces) {

    public Kit {
        pieces = List.copyOf(pieces);
        List<String> problems = KitValidator.problems(settings, pieces);
        if (!problems.isEmpty()) {
            throw new KitException(String.join(" ; ", problems));
        }
    }

    public PieceDefinition piece(String id) {
        for (PieceDefinition piece : pieces) {
            if (piece.id().equals(id)) {
                return piece;
            }
        }
        throw new IllegalArgumentException("Pièce inconnue : " + id);
    }
}
