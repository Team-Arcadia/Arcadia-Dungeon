package com.arcadia.dungeon.core.generation;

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

    public List<String> problems() {
        List<String> problems = new ArrayList<>();
        if (minPieces < 3 || maxPieces < minPieces || maxPieces > 200) {
            problems.add("il faut 3 <= min_pieces <= max_pieces <= 200");
        }
        if (minBossDepth < 2 || minBossDepth >= maxPieces) {
            problems.add("il faut 2 <= min_boss_depth < max_pieces");
        }
        if (minLevel > 0 || maxLevel < 0) {
            problems.add("les étages doivent contenir le niveau 0");
        }
        if (maxRadius < 2 || maxRadius > RADIUS_LIMIT) {
            problems.add("max_radius doit être entre 2 et " + RADIUS_LIMIT);
        }
        return problems;
    }
}
