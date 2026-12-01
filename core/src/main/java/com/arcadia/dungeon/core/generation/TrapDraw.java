package com.arcadia.dungeon.core.generation;

import com.arcadia.dungeon.core.kit.PieceKind;
import com.arcadia.dungeon.core.kit.PieceRole;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParams;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.trap.TrapKind;
import com.arcadia.dungeon.core.trap.TrapPool;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Tirage des pièges d'un plan, selon la seed : pour chaque marqueur {@code trap} à famille ({@code pool}),
 * le type est tiré parmi les pièges compatibles (poids de {@link TrapPool}) ; un emplacement facultatif
 * ({@code chance} sous 1) n'est gardé qu'avec une probabilité qui monte avec la profondeur de la pièce.
 * Rien n'est posé dans la pièce de départ, la salle de boss ou une pièce de repos (le validateur des kits
 * l'interdit déjà ; ce tirage est la seconde barrière). Les éboulements {@code collapse} suivent la même règle de
 * présence ({@code chance}), sur un flux à part. Un flux de hasard par pièce : changer une pièce
 * ne décale pas les tirages des autres. Voir docs/PIEGES.md.
 */
public final class TrapDraw {

    /** Chance ajoutée par passage de porte depuis le départ. */
    public static final double CHANCE_PER_DEPTH = 0.06;
    /** Au-delà de cette profondeur, la chance ne monte plus. */
    public static final int MAX_DEPTH_BONUS = 10;

    private static final String USAGE = "traps";
    /** Flux à part pour les éboulements : en ajouter un ne décale aucun tirage de piège. */
    private static final String COLLAPSE_USAGE = "collapses";
    private static final int CHANCE_STEPS = 10_000;

    private TrapDraw() {}

    /** Vrai si une pièce de ce genre et de ce rôle ne doit jamais porter de piège. */
    public static boolean trapFree(PieceKind kind, PieceRole role) {
        return kind == PieceKind.START || kind == PieceKind.BOSS || role == PieceRole.BOSS || role == PieceRole.REST;
    }

    /** Chance qu'un emplacement facultatif soit gardé à cette profondeur. */
    public static double chanceAt(double base, int depth) {
        return Math.min(1, base + CHANCE_PER_DEPTH * Math.min(Math.max(depth, 0), MAX_DEPTH_BONUS));
    }

    /** Marqueurs de la pièce {@code room} du plan, pièges tirés, en blocs relatifs à l'origine du donjon. */
    public static List<Marker> markers(Layout layout, int room) {
        PlacedPiece piece = layout.pieces().get(room);
        return draw(piece.markers(), layout.seed(), room, piece.depth(),
                trapFree(piece.definition().kind(), piece.definition().role()));
    }

    /**
     * @param free vrai pour une pièce sans piège : tous les marqueurs de piège en sont retirés
     */
    public static List<Marker> draw(List<Marker> markers, long seed, int room, int depth, boolean free) {
        SeededRandom random = SeededRandom.stream(seed, USAGE, room);
        SeededRandom collapses = null;
        Set<String> dropped = new HashSet<>();
        Map<String, Marker> drawn = new HashMap<>();
        for (Marker marker : markers) {
            if (marker.type() == MarkerType.COLLAPSE) {
                // Éboulement facultatif : même règle que les pièges (chance qui monte avec la profondeur), un tirage
                // par éboulement dans l'ordre du manifeste, sur son propre flux.
                if (collapses == null) {
                    collapses = SeededRandom.stream(seed, COLLAPSE_USAGE, room);
                }
                int presence = collapses.nextInt(CHANCE_STEPS);
                double chance = marker.params().has("chance") ? marker.params().number("chance") : 1;
                if (free || chance < 1 && presence >= chanceAt(chance, depth) * CHANCE_STEPS) {
                    dropped.add(marker.id());
                }
                continue;
            }
            if (free && marker.type().isTrap()) {
                dropped.add(marker.id());
                continue;
            }
            if (marker.type() != MarkerType.TRAP) {
                continue;
            }
            // Les deux tirages sont toujours faits, dans l'ordre du manifeste : le résultat d'un emplacement
            // ne change pas celui des suivants.
            int presence = random.nextInt(CHANCE_STEPS);
            TrapPool pool = TrapPool.parse(marker.params().text("pool"));
            int roll = pool == TrapPool.NONE ? 0 : random.nextInt(pool.totalWeight());
            double chance = marker.params().has("chance") ? marker.params().number("chance") : 1;
            if (chance < 1 && presence >= chanceAt(chance, depth) * CHANCE_STEPS) {
                dropped.add(marker.id());
            } else if (pool != TrapPool.NONE) {
                drawn.put(marker.id(), withKind(marker, pool.pick(roll)));
            }
        }
        if (dropped.isEmpty() && drawn.isEmpty()) {
            return markers;
        }
        List<Marker> result = new ArrayList<>(markers.size());
        for (Marker marker : markers) {
            if (dropped.contains(marker.id())) {
                continue;
            }
            Marker kept = drawn.getOrDefault(marker.id(), marker);
            if (!dropped.isEmpty() && kept.links().stream().anyMatch(dropped::contains)) {
                kept = new Marker(kept.id(), kept.type(), kept.min(), kept.max(), kept.facing(), kept.params(),
                        kept.links().stream().filter(link -> !dropped.contains(link)).toList());
                if (kept.links().isEmpty() && kept.type().needsLinks()) {
                    continue; // une zone ou un levier qui ne visait que des pièges retirés
                }
            }
            result.add(kept);
        }
        return List.copyOf(result);
    }

    private static Marker withKind(Marker marker, TrapKind kind) {
        Map<String, Object> values = new HashMap<>(marker.params().values());
        values.put("kind", kind.id());
        Set<String> explicit = new HashSet<>(marker.params().explicit());
        explicit.add("kind");
        return new Marker(marker.id(), marker.type(), marker.min(), marker.max(), marker.facing(),
                new MarkerParams(values, explicit), marker.links());
    }
}
