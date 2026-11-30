package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.generation.GenerationSettings;
import com.arcadia.dungeon.core.generation.TrapDraw;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.kit.marker.MarkerValidator;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Règles qu'un kit doit respecter pour que l'assembleur puisse s'en servir. */
final class KitValidator {

    private KitValidator() {}

    static List<String> problems(GenerationSettings settings, List<PieceDefinition> pieces) {
        List<String> problems = new ArrayList<>(settings.problems());
        Set<String> ids = new HashSet<>();
        for (PieceDefinition piece : pieces) {
            if (!ids.add(piece.id())) {
                problems.add("identifiant en double : " + piece.id());
            }
            checkPiece(piece, problems);
        }
        require(pieces, PieceKind.START, problems);
        require(pieces, PieceKind.ANTECHAMBER, problems);
        require(pieces, PieceKind.BOSS, problems);
        // Il faut un cul-de-sac toujours disponible pour fermer n'importe quelle sortie.
        boolean closer = pieces.stream().anyMatch(p -> p.kind() == PieceKind.DEAD_END
                && p.maxCount() == 0
                && p.size().equals(new Cell(1, 1, 1)));
        if (!closer) {
            problems.add("il faut un dead_end de 1x1x1 sans limite d'exemplaires");
        }
        return problems;
    }

    private static void require(List<PieceDefinition> pieces, PieceKind kind, List<String> problems) {
        if (pieces.stream().noneMatch(p -> p.kind() == kind)) {
            problems.add("aucune pièce de type " + kind.name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    private static void checkPiece(PieceDefinition piece, List<String> problems) {
        Cell size = piece.size();
        if (size.x() < 1 || size.y() < 1 || size.z() < 1) {
            problems.add(piece.id() + " : taille invalide");
            return;
        }
        if (piece.weight() < 1 && piece.kind() != PieceKind.START) {
            problems.add(piece.id() + " : le poids doit être d'au moins 1");
        }
        if (piece.maxCount() < 0) {
            problems.add(piece.id() + " : max_count négatif");
        }
        if (piece.exits().isEmpty()) {
            problems.add(piece.id() + " : aucune sortie");
        }
        if (piece.kind() == PieceKind.ANTECHAMBER && piece.exits().size() != 2) {
            problems.add(piece.id() + " : une antichambre a exactement deux sorties");
        }
        if (piece.kind() == PieceKind.DEAD_END && piece.exits().size() != 1) {
            problems.add(piece.id() + " : un dead_end a exactement une sortie");
        }
        if (piece.kind() == PieceKind.BOSS && piece.exits().size() != 1) {
            problems.add(piece.id() + " : une salle de boss a exactement une sortie");
        }
        if (piece.kind() == PieceKind.START && piece.points(Points.PLAYER_SPAWNS).isEmpty()) {
            problems.add(piece.id() + " : la pièce de départ doit avoir un marqueur player_spawns");
        }
        problems.addAll(MarkerValidator.problems(piece.id(), piece.markers(),
                piece.widthBlocks(), piece.heightBlocks(), piece.depthBlocks()));
        if (piece.kind() == PieceKind.BOSS && piece.hasMarker(MarkerType.BOSS_SPAWN)
                && !piece.points(Points.BOSS_SPAWNS).isEmpty()) {
            problems.add(piece.id() + " : boss_spawns et marqueur boss_spawn à la fois, garder l'un des deux");
        }
        if (piece.hasMarker(MarkerType.MOB_SPAWN) && !piece.points(Points.WAVE_SPAWNS).isEmpty()) {
            problems.add(piece.id() + " : wave_spawns et marqueurs mob_spawn à la fois, garder l'un des deux");
        }
        if (TrapDraw.trapFree(piece.kind(), piece.role())
                && piece.markers().stream().anyMatch(marker -> marker.type().isTrap())) {
            problems.add(piece.id() + " : aucun piège dans la pièce de départ, la salle de boss ou une pièce de repos");
        }
        if (piece.hasMarker(MarkerType.BOSS_SPAWN) && piece.kind() != PieceKind.BOSS) {
            problems.add(piece.id() + " : boss_spawn n'a de sens que dans une salle de boss");
        }
        Set<Exit> seen = new HashSet<>();
        for (Exit exit : piece.exits()) {
            if (!seen.add(exit)) {
                problems.add(piece.id() + " : sortie en double");
            }
            if (!isOnBorder(exit, size)) {
                problems.add(piece.id() + " : la sortie " + exit + " n'est pas sur le bord de la pièce");
            }
        }
    }

    private static boolean isOnBorder(Exit exit, Cell size) {
        Cell cell = exit.cell();
        boolean inside = cell.x() >= 0 && cell.x() < size.x()
                && cell.y() >= 0 && cell.y() < size.y()
                && cell.z() >= 0 && cell.z() < size.z();
        if (!inside) {
            return false;
        }
        return switch (exit.side()) {
            case NORTH -> cell.z() == 0;
            case SOUTH -> cell.z() == size.z() - 1;
            case WEST -> cell.x() == 0;
            case EAST -> cell.x() == size.x() - 1;
        };
    }
}
