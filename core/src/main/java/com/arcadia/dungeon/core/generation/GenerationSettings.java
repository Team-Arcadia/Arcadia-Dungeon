package com.arcadia.dungeon.core.generation;

import com.arcadia.dungeon.core.model.Problem;

import java.util.ArrayList;
import java.util.List;

/**
 * Limites d'un donjon.
 *
 * @param minPieces    nombre minimal de pièces
 * @param maxPieces    nombre maximal, culs-de-sac compris
 * @param minBossDepth nombre minimal de passages de porte entre le départ et le boss
 * @param minLevel     étage le plus bas, en cellules
 * @param maxLevel     étage le plus haut, en cellules
 * @param maxRadius    distance horizontale maximale au départ, en cellules
 */
public record GenerationSettings(
        int minPieces, int maxPieces, int minBossDepth, int minLevel, int maxLevel, int maxRadius) {

    public static final GenerationSettings DEFAULTS = new GenerationSettings(14, 28, 5, -1, 2, 12);

    /** Emprise maximale acceptée, pour que deux instances voisines ne se touchent jamais. */
    public static final int RADIUS_LIMIT = 24;

    /** Mêmes refus que {@link #problems()}, codés ({@link Problem}) pour être traduits chez le joueur. */
    public List<String> codes() {
        List<String> codes = new ArrayList<>();
        if (minPieces < 3 || maxPieces < minPieces || maxPieces > 200) {
            codes.add(Problem.of("cr_pieces"));
        }
        if (minBossDepth < 2 || minBossDepth >= maxPieces) {
            codes.add(Problem.of("cr_depth"));
        }
        if (minLevel > 0 || maxLevel < 0) {
            codes.add(Problem.of("cr_levels"));
        }
        if (maxRadius < 2 || maxRadius > RADIUS_LIMIT) {
            codes.add(Problem.of("cr_radius", RADIUS_LIMIT));
        }
        return codes;
    }

    public List<String> problems() {
        List<String> problems = new ArrayList<>();
        if (minPieces < 3 || maxPieces < minPieces || maxPieces > 200) {
            problems.add(Problem.of("generation_pieces_range"));
        }
        if (minBossDepth < 2 || minBossDepth >= maxPieces) {
            problems.add(Problem.of("generation_boss_depth_range"));
        }
        if (minLevel > 0 || maxLevel < 0) {
            problems.add(Problem.of("generation_levels_zero"));
        }
        if (maxRadius < 2 || maxRadius > RADIUS_LIMIT) {
            problems.add(Problem.of("generation_max_radius_range", RADIUS_LIMIT));
        }
        return problems;
    }
}
