package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.generation.GenerationSettings;
import com.arcadia.dungeon.core.generation.TrapDraw;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.kit.marker.MarkerValidator;
import com.arcadia.dungeon.core.model.Problem;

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
                problems.add(Problem.of("kit_id_duplicate", piece.id()));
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
            problems.add(Problem.of("kit_dead_end_required"));
        }
        return problems;
    }

    private static void require(List<PieceDefinition> pieces, PieceKind kind, List<String> problems) {
        if (pieces.stream().noneMatch(p -> p.kind() == kind)) {
            problems.add(Problem.of("kit_kind_missing", kind.name().toLowerCase(java.util.Locale.ROOT)));
        }
    }

    private static void checkPiece(PieceDefinition piece, List<String> problems) {
        Cell size = piece.size();
        if (size.x() < 1 || size.y() < 1 || size.z() < 1) {
            problems.add(piece.id() + " : " + Problem.of("kit_size_invalid"));
            return;
        }
        if (piece.weight() < 1 && piece.kind() != PieceKind.START) {
            problems.add(piece.id() + " : " + Problem.of("kit_weight_min"));
        }
        if (piece.maxCount() < 0) {
            problems.add(piece.id() + " : " + Problem.of("kit_max_count_negative"));
        }
        if (piece.exits().isEmpty()) {
            problems.add(piece.id() + " : " + Problem.of("kit_no_exit"));
        }
        if (piece.kind() == PieceKind.ANTECHAMBER && piece.exits().size() != 2) {
            problems.add(piece.id() + " : " + Problem.of("kit_antechamber_exits"));
        }
        if (piece.kind() == PieceKind.DEAD_END && piece.exits().size() != 1) {
            problems.add(piece.id() + " : " + Problem.of("kit_dead_end_exits"));
        }
        if (piece.kind() == PieceKind.BOSS && piece.exits().size() != 1) {
            problems.add(piece.id() + " : " + Problem.of("kit_boss_exits"));
        }
        if (piece.kind() == PieceKind.START && piece.points(Points.PLAYER_SPAWNS).isEmpty()) {
            problems.add(piece.id() + " : " + Problem.of("kit_start_player_spawns"));
        }
        problems.addAll(MarkerValidator.problems(piece.id(), piece.markers(),
                piece.widthBlocks(), piece.heightBlocks(), piece.depthBlocks()));
        if (piece.kind() == PieceKind.BOSS && piece.hasMarker(MarkerType.BOSS_SPAWN)
                && !piece.points(Points.BOSS_SPAWNS).isEmpty()) {
            problems.add(piece.id() + " : " + Problem.of("kit_boss_spawns_twice"));
        }
        if (piece.hasMarker(MarkerType.MOB_SPAWN) && !piece.points(Points.WAVE_SPAWNS).isEmpty()) {
            problems.add(piece.id() + " : " + Problem.of("kit_wave_spawns_twice"));
        }
        if (TrapDraw.trapFree(piece.kind(), piece.role())
                && piece.markers().stream().anyMatch(marker -> marker.type().isTrap())) {
            problems.add(piece.id() + " : " + Problem.of("kit_trap_forbidden"));
        }
        if (piece.hasMarker(MarkerType.BOSS_SPAWN) && piece.kind() != PieceKind.BOSS) {
            problems.add(piece.id() + " : " + Problem.of("kit_boss_spawn_outside"));
        }
        Set<Exit> seen = new HashSet<>();
        for (Exit exit : piece.exits()) {
            if (!seen.add(exit)) {
                problems.add(piece.id() + " : " + Problem.of("kit_exit_duplicate"));
            }
            if (!isOnBorder(exit, size)) {
                problems.add(piece.id() + " : " + Problem.of("kit_exit_not_border", exit));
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
