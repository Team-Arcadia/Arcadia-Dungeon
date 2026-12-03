package com.arcadia.dungeon.core.creator;

import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.generation.GenerationException;
import com.arcadia.dungeon.core.generation.GenerationSettings;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.grid.Side;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.PieceKind;
import com.arcadia.dungeon.core.kit.PieceRole;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Assemblage à la main : les pièces sont posées porte par porte, avec les règles de l'assembleur par seed (empreinte
 * libre et dans les limites du kit, chaque autre sortie donne sur une cellule libre, boss seulement derrière
 * l'antichambre, pas deux repos de suite, {@code max_count}). Les portes laissées ouvertes sont fermées par le premier
 * cul-de-sac du kit qui y entre. Déterministe : même kit et mêmes pas, même plan.
 */
public final class ManualAssembler {

    /** Pièce posable à une porte. */
    public record Candidate(String piece, int rotation, int entry) {}

    /** Porte encore ouverte : sortie {@code exit} de la pièce {@code piece}, qui donne sur {@code target}. */
    public record Door(int piece, int exit, Cell target, Side side) {}

    /** Résultat de la relecture des pas : pièces posées, portes ouvertes, et la raison du premier pas refusé. */
    public static final class State {
        private final Kit kit;
        private final GenerationSettings settings;
        private final List<PlacedPiece> placed = new ArrayList<>();
        private final Set<Cell> occupied = new HashSet<>();
        private final Map<Cell, Door> open = new LinkedHashMap<>();
        private final Map<String, Integer> counts = new HashMap<>();
        private boolean antechamber;
        private boolean boss;
        private String problem = "";

        State(Kit kit) {
            this.kit = kit;
            this.settings = kit.settings();
        }

        public List<PlacedPiece> placed() {
            return List.copyOf(placed);
        }

        public List<Door> doors() {
            return List.copyOf(open.values());
        }

        public boolean bossPlaced() {
            return boss;
        }

        /** Raison du premier pas refusé, vide si tous ont été posés. */
        public String problem() {
            return problem;
        }
    }

    private ManualAssembler() {}

    /** Relit les pas ; s'arrête au premier refusé (sa raison dans {@link State#problem()}). */
    public static State replay(Kit kit, CreatorSpec spec) {
        State state = new State(kit);
        PieceDefinition start = spec.startPiece().isEmpty() ? firstOf(kit, PieceKind.START)
                : CreatorSpec.find(kit, spec.startPiece());
        if (start == null || start.kind() != PieceKind.START) {
            state.problem = Problem.of("cr_no_start");
            return state;
        }
        add(state, new PlacedPiece(start, 0, Cell.ZERO, 0, -1), null);
        for (int i = 0; i < spec.steps().size(); i++) {
            String refused = apply(state, spec.steps().get(i), spec);
            if (refused != null) {
                state.problem = numbered(i + 1, refused);
                break;
            }
        }
        return state;
    }

    /** Pièces du kit posables à une porte ouverte, dans l'ordre du kit. */
    public static List<Candidate> candidates(Kit kit, State state, Door door, String bossPiece) {
        List<Candidate> out = new ArrayList<>();
        PlacedPiece from = state.placed.get(door.piece());
        boolean bossDoor = from.definition().kind() == PieceKind.ANTECHAMBER && !state.boss;
        for (PieceDefinition piece : kit.pieces()) {
            if (!allowed(state, piece, from.definition(), bossDoor, bossPiece)) {
                continue;
            }
            for (int rotation = 0; rotation < 4; rotation++) {
                for (int entry = 0; entry < piece.exits().size(); entry++) {
                    if (placement(state, door, piece, rotation, entry) != null) {
                        out.add(new Candidate(piece.id(), rotation, entry));
                    }
                }
            }
        }
        return out;
    }

    /** Plan complet : pas relus, portes restantes fermées. Échoue si un pas est refusé ou si le boss manque. */
    public static Layout layout(Kit kit, CreatorSpec spec) {
        State state = replay(kit, spec);
        if (!state.problem.isEmpty()) {
            throw new GenerationException(state.problem);
        }
        if (!state.boss) {
            throw new GenerationException(Problem.of("cr_no_boss"));
        }
        while (!state.open.isEmpty()) {
            Door door = state.open.values().iterator().next();
            if (!close(state, door)) {
                throw new GenerationException(Problem.of("cr_door_open", door.target()));
            }
        }
        return new Layout(spec.seed(), 0, state.placed);
    }

    /** Refus d'un pas, avec le numéro de la pièce en premier argument. */
    private static String numbered(int number, String refused) {
        Problem problem = Problem.decode(refused);
        List<String> args = new ArrayList<>();
        args.add(Integer.toString(number));
        args.addAll(problem.args());
        return new Problem(problem.code(), args).encode();
    }

    private static String apply(State state, CreatorSpec.Step step, CreatorSpec spec) {
        if (step.parent() >= state.placed.size()) {
            return "cr_parent";
        }
        PlacedPiece parent = state.placed.get(step.parent());
        List<Exit> exits = parent.worldExits();
        if (step.exit() >= exits.size()) {
            return "cr_exit";
        }
        Exit exit = exits.get(step.exit());
        Door door = state.open.get(exit.cell().neighbor(exit.side()));
        if (door == null || door.piece() != step.parent() || door.exit() != step.exit()) {
            return "cr_door_taken";
        }
        PieceDefinition piece = CreatorSpec.find(state.kit, step.piece());
        if (piece == null) {
            return Problem.of("cr_piece", step.piece());
        }
        boolean bossDoor = parent.definition().kind() == PieceKind.ANTECHAMBER && !state.boss;
        if (!allowed(state, piece, parent.definition(), bossDoor, spec.bossPiece())) {
            return Problem.of("cr_not_allowed", step.piece());
        }
        if (step.entry() >= piece.exits().size()) {
            return "cr_entry";
        }
        PlacedPiece placed = placement(state, door, piece, step.rotation(), step.entry());
        if (placed == null) {
            return Problem.of("cr_no_room", step.piece());
        }
        add(state, placed, door);
        return null;
    }

    private static boolean allowed(State state, PieceDefinition piece, PieceDefinition from, boolean bossDoor,
                                   String bossPiece) {
        PieceKind kind = piece.kind();
        if (kind == PieceKind.START || exhausted(state, piece)) {
            return false;
        }
        if (bossDoor) {
            return kind == PieceKind.BOSS && (bossPiece.isEmpty() || bossPiece.equals(piece.id()));
        }
        boolean twoRests = piece.role() == PieceRole.REST && from.role() == PieceRole.REST;
        return switch (kind) {
            case BOSS -> false;
            case ANTECHAMBER -> !state.antechamber && !twoRests;
            default -> !twoRests;
        };
    }

    private static boolean exhausted(State state, PieceDefinition piece) {
        return piece.maxCount() > 0 && state.counts.getOrDefault(piece.id(), 0) >= piece.maxCount();
    }

    /** La pièce posée à cette porte par cette entrée et cette rotation, ou {@code null} si elle n'y entre pas. */
    private static PlacedPiece placement(State state, Door door, PieceDefinition piece, int rotation, int entry) {
        Exit exit = piece.exits().get(entry);
        Side needed = door.side().opposite();
        if (exit.side().rotate(rotation) != needed) {
            return null;
        }
        Cell origin = door.target().minus(Grid.rotateCell(exit.cell(), piece.size(), rotation));
        int depth = state.placed.get(door.piece()).depth() + 1;
        PlacedPiece candidate = new PlacedPiece(piece, rotation, origin, depth, door.piece());
        return fits(state, candidate, new Exit(needed, door.target())) ? candidate : null;
    }

    private static boolean fits(State state, PlacedPiece piece, Exit entry) {
        List<Cell> footprint = piece.footprint();
        Cell target = entry.cell();
        for (Cell cell : footprint) {
            if (!inBounds(state.settings, cell) || state.occupied.contains(cell)
                    || (state.open.containsKey(cell) && !cell.equals(target))) {
                return false;
            }
        }
        Set<Cell> claimed = new HashSet<>();
        for (Exit exit : piece.worldExits()) {
            if (exit.side() == entry.side() && exit.cell().equals(target)) {
                continue;
            }
            Cell facing = exit.cell().neighbor(exit.side());
            if (!inBounds(state.settings, facing) || state.occupied.contains(facing) || state.open.containsKey(facing)
                    || footprint.contains(facing) || facing.equals(target) || !claimed.add(facing)) {
                return false;
            }
        }
        return true;
    }

    private static boolean inBounds(GenerationSettings settings, Cell cell) {
        return cell.y() >= settings.minLevel() && cell.y() <= settings.maxLevel()
                && Math.abs(cell.x()) <= settings.maxRadius() && Math.abs(cell.z()) <= settings.maxRadius();
    }

    private static void add(State state, PlacedPiece piece, Door door) {
        int index = state.placed.size();
        state.placed.add(piece);
        state.occupied.addAll(piece.footprint());
        state.counts.merge(piece.definition().id(), 1, Integer::sum);
        state.antechamber |= piece.definition().kind() == PieceKind.ANTECHAMBER;
        state.boss |= piece.definition().kind() == PieceKind.BOSS;
        if (door != null) {
            state.open.remove(door.target());
        }
        List<Exit> exits = piece.worldExits();
        for (int i = 0; i < exits.size(); i++) {
            Exit exit = exits.get(i);
            boolean isEntry = door != null && exit.cell().equals(door.target()) && exit.side() == door.side().opposite();
            if (!isEntry) {
                Cell facing = exit.cell().neighbor(exit.side());
                state.open.put(facing, new Door(index, i, facing, exit.side()));
            }
        }
    }

    private static boolean close(State state, Door door) {
        for (PieceDefinition piece : state.kit.pieces()) {
            if (piece.kind() != PieceKind.DEAD_END || exhausted(state, piece)) {
                continue;
            }
            for (int rotation = 0; rotation < 4; rotation++) {
                PlacedPiece placed = placement(state, door, piece, rotation, 0);
                if (placed != null) {
                    add(state, placed, door);
                    return true;
                }
            }
        }
        return false;
    }

    private static PieceDefinition firstOf(Kit kit, PieceKind kind) {
        for (PieceDefinition piece : kit.pieces()) {
            if (piece.kind() == kind) {
                return piece;
            }
        }
        return null;
    }
}
