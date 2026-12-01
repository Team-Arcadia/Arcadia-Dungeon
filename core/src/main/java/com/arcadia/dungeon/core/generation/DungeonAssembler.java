package com.arcadia.dungeon.core.generation;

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
import java.util.Optional;
import java.util.Set;

/**
 * Assemble un donjon en arbre à partir d'un kit et d'une seed.
 *
 * <p>Chaque sortie ouverte réserve la cellule qui lui fait face : une pièce n'est posée que si
 * toutes ses sorties pourront recevoir une voisine. Les sorties restantes sont fermées par des
 * culs-de-sac. Le budget de pièces compte les sorties encore ouvertes, donc le maximum n'est
 * jamais dépassé.</p>
 *
 * <p>Déterminisme : les choix ne dépendent que de la seed et de l'ordre des pièces du kit.</p>
 */
public final class DungeonAssembler {

    static final int MAX_ATTEMPTS = 400;

    /** Profondeur à partir de laquelle un cul-de-sac peut être posé pendant la croissance. */
    private static final int MIN_DEAD_END_DEPTH = 3;
    private static final int ANTECHAMBER_BOOST = 20;
    /** Une antichambre a deux sorties : sa pose ajoute une pièce au total final. */
    private static final int ANTECHAMBER_COST = 1;

    private DungeonAssembler() {}

    public static Layout assemble(Kit kit, long seed) {
        if (!kit.acts().isEmpty()) {
            // Kit à actes : chemin principal acte par acte (ActAssembler). Les kits sans acte ne changent pas.
            return ActAssembler.assemble(kit, seed);
        }
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            Optional<List<PlacedPiece>> pieces =
                    new Attempt(kit, SeededRandom.stream(seed, "layout", attempt)).run();
            if (pieces.isPresent()) {
                return new Layout(seed, attempt, pieces.get());
            }
        }
        throw new GenerationException("aucun plan valable après " + MAX_ATTEMPTS
                + " essais (seed " + seed + ") : vérifier les limites et les sorties du kit");
    }

    /** Sortie en attente d'une voisine. */
    private record OpenExit(int piece, Side side, Cell from) {}

    private record Candidate(PieceDefinition definition, int rotation, Cell origin, int weight) {}

    private static final class Attempt {
        private final Kit kit;
        private final GenerationSettings settings;
        private final SeededRandom random;
        private final List<PlacedPiece> placed = new ArrayList<>();
        private final Set<Cell> occupied = new HashSet<>();
        /** Cellule réservée vers la sortie qui l'attend, dans l'ordre d'ouverture. */
        private final Map<Cell, OpenExit> open = new LinkedHashMap<>();
        private final Map<String, Integer> counts = new HashMap<>();
        private boolean antechamberPlaced;
        private boolean bossPlaced;

        Attempt(Kit kit, SeededRandom random) {
            this.kit = kit;
            this.settings = kit.settings();
            this.random = random;
        }

        Optional<List<PlacedPiece>> run() {
            if (!placeStart()) {
                return Optional.empty();
            }
            while (!open.isEmpty()) {
                Cell target = nextTarget();
                List<Candidate> candidates = candidates(target);
                if (candidates.isEmpty()) {
                    // Cette sortie sera fermée par un cul-de-sac ; les autres peuvent grandir.
                    if (!close(target)) {
                        return Optional.empty();
                    }
                    continue;
                }
                Candidate chosen = pick(candidates);
                OpenExit source = open.remove(target);
                add(chosen, source, target);
            }
            boolean valid = bossPlaced && placed.size() >= settings.minPieces();
            return valid ? Optional.of(placed) : Optional.empty();
        }

        private boolean placeStart() {
            List<Candidate> starts = new ArrayList<>();
            for (PieceDefinition piece : kit.pieces()) {
                if (piece.kind() != PieceKind.START) {
                    continue;
                }
                for (int rotation = 0; rotation < 4; rotation++) {
                    if (fits(piece, rotation, Cell.ZERO, null, null)
                            && finalCount(piece.exits().size() + 1) + ANTECHAMBER_COST <= settings.maxPieces()) {
                        starts.add(new Candidate(piece, rotation, Cell.ZERO, Math.max(1, piece.weight())));
                    }
                }
            }
            if (starts.isEmpty()) {
                return false;
            }
            add(pick(starts), null, null);
            return true;
        }

        /** Nombre de pièces à la fin si toutes les sorties ouvertes sont simplement fermées. */
        private int finalCount(int extra) {
            return placed.size() + open.size() + extra;
        }

        private Cell nextTarget() {
            if (!bossPlaced) {
                for (Map.Entry<Cell, OpenExit> entry : open.entrySet()) {
                    if (kindOf(entry.getValue()) == PieceKind.ANTECHAMBER) {
                        return entry.getKey();
                    }
                }
            }
            List<Cell> targets = new ArrayList<>(open.keySet());
            return targets.get(random.nextInt(targets.size()));
        }

        private PieceKind kindOf(OpenExit exit) {
            return placed.get(exit.piece()).definition().kind();
        }

        private List<Candidate> candidates(Cell target) {
            OpenExit source = open.get(target);
            PieceDefinition from = placed.get(source.piece()).definition();
            int depth = placed.get(source.piece()).depth() + 1;
            boolean bossDoor = from.kind() == PieceKind.ANTECHAMBER && !bossPlaced;
            Side needed = source.side().opposite();

            List<Candidate> candidates = new ArrayList<>();
            for (PieceDefinition piece : kit.pieces()) {
                if (!allowed(piece, from, depth, bossDoor)) {
                    continue;
                }
                int exitsLeft = piece.exits().size() - 1;
                // La sortie visée disparaît, la pièce arrive avec ses autres sorties.
                int total = finalCount(exitsLeft);
                boolean needsReserve = !antechamberPlaced && piece.kind() != PieceKind.ANTECHAMBER;
                if (total + (needsReserve ? ANTECHAMBER_COST : 0) > settings.maxPieces()) {
                    continue;
                }
                // Tant que le boss manque, il faut garder au moins une sortie où continuer.
                if (!bossPlaced && piece.kind() != PieceKind.BOSS && open.size() - 1 + exitsLeft == 0) {
                    continue;
                }
                int weight = weight(piece, from);
                for (int rotation = 0; rotation < 4; rotation++) {
                    for (Exit exit : piece.exits()) {
                        if (exit.side().rotate(rotation) != needed) {
                            continue;
                        }
                        Cell origin = target.minus(Grid.rotateCell(exit.cell(), piece.size(), rotation));
                        if (fits(piece, rotation, origin, new Exit(needed, target), target)) {
                            candidates.add(new Candidate(piece, rotation, origin, weight));
                        }
                    }
                }
            }
            return candidates;
        }

        private boolean allowed(PieceDefinition piece, PieceDefinition from, int depth, boolean bossDoor) {
            PieceKind kind = piece.kind();
            if (kind == PieceKind.START || exhausted(piece)) {
                return false;
            }
            if (bossDoor) {
                return kind == PieceKind.BOSS;
            }
            return switch (kind) {
                case BOSS -> false;
                case ANTECHAMBER -> !antechamberPlaced && depth + 1 >= settings.minBossDepth()
                        && !twoRests(piece, from);
                case DEAD_END -> depth >= MIN_DEAD_END_DEPTH && !twoRests(piece, from);
                default -> !twoRests(piece, from);
            };
        }

        private boolean twoRests(PieceDefinition piece, PieceDefinition from) {
            return piece.role() == PieceRole.REST && from.role() == PieceRole.REST;
        }

        private boolean exhausted(PieceDefinition piece) {
            return piece.maxCount() > 0 && counts.getOrDefault(piece.id(), 0) >= piece.maxCount();
        }

        private int weight(PieceDefinition piece, PieceDefinition from) {
            int weight = piece.weight() * 10;
            if (piece.kind() == PieceKind.ANTECHAMBER && placed.size() * 2 >= settings.minPieces()) {
                weight *= ANTECHAMBER_BOOST;
            }
            if (piece.role() == PieceRole.TRAP && from.role() == PieceRole.TRAP) {
                weight = Math.max(1, weight * 3 / 10);
            }
            return weight;
        }

        /**
         * L'empreinte doit être libre et dans les limites, et chaque autre sortie doit donner sur
         * une cellule encore disponible.
         */
        private boolean fits(PieceDefinition piece, int rotation, Cell origin, Exit entry, Cell target) {
            List<Cell> footprint = PlacedPiece.footprint(piece, rotation, origin);
            for (Cell cell : footprint) {
                if (!inBounds(cell) || occupied.contains(cell)
                        || (open.containsKey(cell) && !cell.equals(target))) {
                    return false;
                }
            }
            Set<Cell> claimed = new HashSet<>();
            for (Exit exit : PlacedPiece.worldExits(piece, rotation, origin)) {
                // La porte d'entrée est celle qui regarde la sortie visée.
                if (entry != null && exit.side() == entry.side() && exit.cell().equals(entry.cell())) {
                    continue;
                }
                Cell facing = exit.cell().neighbor(exit.side());
                if (!inBounds(facing) || occupied.contains(facing) || open.containsKey(facing)
                        || footprint.contains(facing) || facing.equals(target) || !claimed.add(facing)) {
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

        private Candidate pick(List<Candidate> candidates) {
            int total = 0;
            for (Candidate candidate : candidates) {
                total += candidate.weight();
            }
            int roll = random.nextInt(total);
            for (Candidate candidate : candidates) {
                roll -= candidate.weight();
                if (roll < 0) {
                    return candidate;
                }
            }
            throw new IllegalStateException("tirage pondéré incohérent");
        }

        private void add(Candidate chosen, OpenExit source, Cell target) {
            PieceDefinition piece = chosen.definition();
            int depth = source == null ? 0 : placed.get(source.piece()).depth() + 1;
            int parent = source == null ? -1 : source.piece();
            PlacedPiece result = new PlacedPiece(piece, chosen.rotation(), chosen.origin(), depth, parent);
            int index = placed.size();
            placed.add(result);
            occupied.addAll(result.footprint());
            counts.merge(piece.id(), 1, Integer::sum);
            antechamberPlaced |= piece.kind() == PieceKind.ANTECHAMBER;
            bossPlaced |= piece.kind() == PieceKind.BOSS;
            for (Exit exit : result.worldExits()) {
                boolean isEntry = source != null && exit.cell().equals(target)
                        && exit.side() == source.side().opposite();
                if (!isEntry) {
                    open.put(exit.cell().neighbor(exit.side()), new OpenExit(index, exit.side(), exit.cell()));
                }
            }
        }

        /** Ferme une sortie par un cul-de-sac. Échoue si cela condamne l'accès au boss. */
        private boolean close(Cell target) {
            OpenExit source = open.get(target);
            if (!bossPlaced && (kindOf(source) == PieceKind.ANTECHAMBER || open.size() == 1)) {
                return false;
            }
            PieceDefinition from = placed.get(source.piece()).definition();
            Side needed = source.side().opposite();
            List<Candidate> closers = new ArrayList<>();
            List<Candidate> fallback = new ArrayList<>();
            for (PieceDefinition piece : kit.pieces()) {
                if (piece.kind() != PieceKind.DEAD_END || exhausted(piece)) {
                    continue;
                }
                Exit exit = piece.exits().getFirst();
                for (int rotation = 0; rotation < 4; rotation++) {
                    if (exit.side().rotate(rotation) != needed) {
                        continue;
                    }
                    Cell origin = target.minus(Grid.rotateCell(exit.cell(), piece.size(), rotation));
                    if (fits(piece, rotation, origin, new Exit(needed, target), target)) {
                        // Les culs-de-sac déjà utilisés sont tirés moins souvent.
                        int weight = Math.max(1, piece.weight() * 100 / (1 + 2 * counts.getOrDefault(piece.id(), 0)));
                        Candidate candidate = new Candidate(piece, rotation, origin, weight);
                        fallback.add(candidate);
                        if (!twoRests(piece, from)) {
                            closers.add(candidate);
                        }
                    }
                }
            }
            List<Candidate> pool = closers.isEmpty() ? fallback : closers;
            if (pool.isEmpty()) {
                return false;
            }
            Candidate chosen = pick(pool);
            open.remove(target);
            add(chosen, source, target);
            return true;
        }
    }
}
