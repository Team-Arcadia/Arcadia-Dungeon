package com.arcadia.dungeon.core.generation;

import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.grid.Side;
import com.arcadia.dungeon.core.kit.ActDefinition;
import com.arcadia.dungeon.core.kit.ActInfo;
import com.arcadia.dungeon.core.kit.ActRules;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.PieceRole;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Assemble un donjon à actes (docs/KITS.md, « Actes ») : un chemin principal posé acte par acte, étape par étape,
 * puis les sorties latérales fermées par des pièces à une sortie (salles secrètes, trésors, alcôves).
 *
 * <p>Le nombre de pièces de chaque étape est tiré d'abord ; le chemin est ensuite cherché en profondeur, avec retour
 * en arrière quand une pièce ne trouve pas sa place. Chaque sortie latérale réserve la cellule qui lui fait face,
 * donc elle pourra toujours être fermée.</p>
 *
 * <p>Déterminisme : les choix ne dépendent que de la seed et de l'ordre des pièces du kit.</p>
 */
final class ActAssembler {

    /** Poses défaites au plus par essai, avant de repartir d'un autre tirage. */
    private static final int MAX_UNDO = 600;

    private ActAssembler() {}

    static Layout assemble(Kit kit, long seed) {
        for (int attempt = 0; attempt < DungeonAssembler.MAX_ATTEMPTS; attempt++) {
            Attempt run = new Attempt(kit, SeededRandom.stream(seed, "acts", attempt));
            if (run.run()) {
                return new Layout(seed, attempt, run.placed, run.acts);
            }
        }
        throw new GenerationException("aucun plan en actes valable après " + DungeonAssembler.MAX_ATTEMPTS
                + " essais (seed " + seed + ") : vérifier les limites, les séquences et les sorties du kit");
    }

    /** Une pièce à poser sur le chemin : acte et étape. */
    private record Slot(int act, ActDefinition.Step step) {}

    /** Sortie par laquelle le chemin continue. */
    private record Cursor(int piece, Side side, Cell target) {}

    /** Sortie latérale en attente de sa pièce. */
    private record SideExit(int piece, Side side) {}

    /** Une façon de poser une pièce : rotation, coin, et sortie par laquelle le chemin repart (-1 : aucune). */
    private record Option(PieceDefinition piece, int rotation, Cell origin, int entry, int out) {}

    private static final class Attempt {
        private final Kit kit;
        private final ActRules rules;
        private final GenerationSettings settings;
        private final SeededRandom random;
        private final List<Slot> slots = new ArrayList<>();
        final List<PlacedPiece> placed = new ArrayList<>();
        final List<Integer> acts = new ArrayList<>();
        private final Set<Cell> occupied = new HashSet<>();
        private final Map<Cell, SideExit> reserved = new LinkedHashMap<>();
        private final Map<String, Integer> counts = new HashMap<>();
        private int undone;

        Attempt(Kit kit, SeededRandom random) {
            this.kit = kit;
            this.rules = kit.acts();
            this.settings = kit.settings();
            this.random = random;
        }

        boolean run() {
            for (int a = 0; a < rules.acts().size(); a++) {
                for (ActDefinition.Step step : rules.acts().get(a).sequence()) {
                    int count = step.min() + random.nextInt(step.max() - step.min() + 1);
                    for (int i = 0; i < count; i++) {
                        slots.add(new Slot(a, step));
                    }
                }
            }
            if (!place(0, null) || !closeSides()) {
                return false;
            }
            return placed.size() >= settings.minPieces() && placed.size() <= settings.maxPieces();
        }

        /** Pose la pièce du chemin d'index {@code slot} et toutes les suivantes. */
        private boolean place(int slot, Cursor cursor) {
            if (slot == slots.size()) {
                return true;
            }
            Slot current = slots.get(slot);
            boolean last = slot == slots.size() - 1;
            PieceDefinition from = cursor == null ? null : placed.get(cursor.piece()).definition();
            for (PieceDefinition piece : ordered(pool(current, from))) {
                List<Option> options = options(piece, cursor, last);
                shuffle(options);
                for (Option option : options) {
                    int index = add(option, cursor, current.act());
                    Cursor next = null;
                    if (option.out() >= 0) {
                        Exit out = placed.get(index).worldExits().get(option.out());
                        Cell target = out.cell().neighbor(out.side());
                        reserved.remove(target);
                        next = new Cursor(index, out.side(), target);
                    }
                    if (place(slot + 1, next)) {
                        return true;
                    }
                    remove(index);
                    if (++undone > MAX_UNDO) {
                        return false;
                    }
                }
            }
            return false;
        }

        /** Pièces de l'étape, sans variante de la pièce précédente ni raccord interdit, tant qu'il en reste. */
        private List<PieceDefinition> pool(Slot slot, PieceDefinition from) {
            List<PieceDefinition> pool = new ArrayList<>();
            List<PieceDefinition> repeats = new ArrayList<>();
            for (PieceDefinition piece : ActRules.pool(kit.pieces(), rules.acts().get(slot.act()), slot.step())) {
                if (exhausted(piece) || (from != null && rules.forbidden(from.act().style(), piece.act().style()))) {
                    continue;
                }
                boolean repeat = from != null && (from.group().equals(piece.group())
                        || (from.role() == PieceRole.TRAP && piece.role() == PieceRole.TRAP)
                        || (from.role() == PieceRole.REST && piece.role() == PieceRole.REST));
                (repeat ? repeats : pool).add(piece);
            }
            return pool.isEmpty() ? repeats : pool;
        }

        /** Ordre d'essai : tirage pondéré sans remise. */
        private List<PieceDefinition> ordered(List<PieceDefinition> pool) {
            List<PieceDefinition> left = new ArrayList<>(pool);
            List<PieceDefinition> order = new ArrayList<>(pool.size());
            while (!left.isEmpty()) {
                int total = 0;
                for (PieceDefinition piece : left) {
                    total += Math.max(1, piece.weight());
                }
                int roll = random.nextInt(total);
                for (int i = 0; i < left.size(); i++) {
                    roll -= Math.max(1, left.get(i).weight());
                    if (roll < 0) {
                        order.add(left.remove(i));
                        break;
                    }
                }
            }
            return order;
        }

        private void shuffle(List<Option> options) {
            for (int i = options.size() - 1; i > 0; i--) {
                int j = random.nextInt(i + 1);
                Option swap = options.get(i);
                options.set(i, options.get(j));
                options.set(j, swap);
            }
        }

        private List<Option> options(PieceDefinition piece, Cursor cursor, boolean last) {
            List<Option> options = new ArrayList<>();
            int exits = piece.exits().size();
            boolean directed = piece.act().directed();
            if (cursor == null) {
                // Départ : posé à l'origine, le chemin part par sa première sortie (ou n'importe laquelle).
                for (int rotation = 0; rotation < 4; rotation++) {
                    for (int out = 0; out < (directed ? 1 : exits); out++) {
                        if (fits(piece, rotation, Cell.ZERO, -1, null)) {
                            options.add(new Option(piece, rotation, Cell.ZERO, -1, out));
                        }
                    }
                }
                return options;
            }
            Side needed = cursor.side().opposite();
            for (int entry = 0; entry < (directed ? 1 : exits); entry++) {
                Exit exit = piece.exits().get(entry);
                for (int rotation = 0; rotation < 4; rotation++) {
                    if (exit.side().rotate(rotation) != needed) {
                        continue;
                    }
                    Cell origin = cursor.target().minus(Grid.rotateCell(exit.cell(), piece.size(), rotation));
                    if (!fits(piece, rotation, origin, entry, cursor.target())) {
                        continue;
                    }
                    if (last) {
                        options.add(new Option(piece, rotation, origin, entry, -1));
                    } else if (directed) {
                        options.add(new Option(piece, rotation, origin, entry, 1));
                    } else {
                        for (int out = 0; out < exits; out++) {
                            if (out != entry) {
                                options.add(new Option(piece, rotation, origin, entry, out));
                            }
                        }
                    }
                }
            }
            return options;
        }

        /** Empreinte libre et dans les limites ; chaque sortie autre que l'entrée donne sur une cellule disponible. */
        private boolean fits(PieceDefinition piece, int rotation, Cell origin, int entry, Cell target) {
            List<Cell> footprint = PlacedPiece.footprint(piece, rotation, origin);
            for (Cell cell : footprint) {
                if (!inBounds(cell) || occupied.contains(cell) || (reserved.containsKey(cell) && !cell.equals(target))) {
                    return false;
                }
            }
            List<Exit> exits = PlacedPiece.worldExits(piece, rotation, origin);
            Set<Cell> claimed = new HashSet<>();
            for (int i = 0; i < exits.size(); i++) {
                if (i == entry) {
                    continue;
                }
                Cell facing = exits.get(i).cell().neighbor(exits.get(i).side());
                if (!inBounds(facing) || occupied.contains(facing) || reserved.containsKey(facing)
                        || footprint.contains(facing) || !claimed.add(facing)) {
                    return false;
                }
            }
            return true;
        }

        private boolean inBounds(Cell cell) {
            return cell.y() >= settings.minLevel() && cell.y() <= settings.maxLevel()
                    && Math.abs(cell.x()) <= settings.maxRadius()
                    && Math.abs(cell.z()) <= settings.maxRadius();
        }

        private boolean exhausted(PieceDefinition piece) {
            return piece.maxCount() > 0 && counts.getOrDefault(piece.id(), 0) >= piece.maxCount();
        }

        /** Pose la pièce et réserve la cellule devant chacune de ses sorties, sauf l'entrée. */
        private int add(Option option, Cursor cursor, int act) {
            int depth = cursor == null ? 0 : placed.get(cursor.piece()).depth() + 1;
            int parent = cursor == null ? -1 : cursor.piece();
            PlacedPiece result = new PlacedPiece(option.piece(), option.rotation(), option.origin(), depth, parent);
            int index = placed.size();
            placed.add(result);
            acts.add(act);
            occupied.addAll(result.footprint());
            counts.merge(option.piece().id(), 1, Integer::sum);
            List<Exit> exits = result.worldExits();
            for (int i = 0; i < exits.size(); i++) {
                if (i != option.entry()) {
                    reserved.put(exits.get(i).cell().neighbor(exits.get(i).side()), new SideExit(index, exits.get(i).side()));
                }
            }
            return index;
        }

        /** Défait la dernière pose : la pièce d'index {@code index} est la dernière de la liste. */
        private void remove(int index) {
            PlacedPiece piece = placed.remove(index);
            acts.remove(index);
            piece.footprint().forEach(occupied::remove);
            counts.merge(piece.definition().id(), -1, Integer::sum);
            reserved.values().removeIf(exit -> exit.piece() == index);
            // La cellule où le chemin repartait de la pièce précédente redevient la cible : rien à réserver.
        }

        /** Ferme chaque sortie latérale par une pièce side de son acte, ou commune. */
        private boolean closeSides() {
            List<Map.Entry<Cell, SideExit>> pending = new ArrayList<>(reserved.entrySet());
            for (Map.Entry<Cell, SideExit> entry : pending) {
                Cell target = entry.getKey();
                SideExit source = entry.getValue();
                PieceDefinition from = placed.get(source.piece()).definition();
                int act = acts.get(source.piece());
                String actId = rules.acts().get(act).id();
                Side needed = source.side().opposite();
                List<Option> options = new ArrayList<>();
                List<Integer> weights = new ArrayList<>();
                for (PieceDefinition piece : kit.pieces()) {
                    ActInfo info = piece.act();
                    if (!info.slot().equals(ActInfo.SIDE) || exhausted(piece)
                            || !(info.act().isEmpty() || info.act().equals(actId))
                            || rules.forbidden(from.act().style(), info.style())) {
                        continue;
                    }
                    Exit exit = piece.exits().getFirst();
                    for (int rotation = 0; rotation < 4; rotation++) {
                        if (exit.side().rotate(rotation) != needed) {
                            continue;
                        }
                        Cell origin = target.minus(Grid.rotateCell(exit.cell(), piece.size(), rotation));
                        if (fits(piece, rotation, origin, 0, target)) {
                            options.add(new Option(piece, rotation, origin, 0, -1));
                            // Les pièces déjà utilisées sont tirées moins souvent.
                            weights.add(Math.max(1, piece.weight() * 100 / (1 + 2 * counts.getOrDefault(piece.id(), 0))));
                        }
                    }
                }
                if (options.isEmpty()) {
                    return false;
                }
                int total = 0;
                for (int weight : weights) {
                    total += weight;
                }
                int roll = random.nextInt(total);
                int chosen = 0;
                while ((roll -= weights.get(chosen)) >= 0) {
                    chosen++;
                }
                reserved.remove(target);
                Option option = options.get(chosen);
                int depth = placed.get(source.piece()).depth() + 1;
                PlacedPiece result = new PlacedPiece(option.piece(), option.rotation(), option.origin(), depth, source.piece());
                placed.add(result);
                acts.add(act);
                occupied.addAll(result.footprint());
                counts.merge(option.piece().id(), 1, Integer::sum);
            }
            return true;
        }
    }
}
