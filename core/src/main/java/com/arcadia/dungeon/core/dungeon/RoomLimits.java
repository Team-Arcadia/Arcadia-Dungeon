package com.arcadia.dungeon.core.dungeon;

import com.arcadia.dungeon.core.generation.GenerationSettings;

/**
 * Nombre de salles et profondeur du boss propres au donjon, à la place de ceux du kit ; {@link #KIT} : ceux du kit.
 *
 * @param minPieces    pièces au moins
 * @param maxPieces    pièces au plus, culs-de-sac compris
 * @param minBossDepth passages de porte au moins entre le départ et le boss
 */
public record RoomLimits(int minPieces, int maxPieces, int minBossDepth) {

    public static final RoomLimits KIT = new RoomLimits(0, 0, 0);
    /** Au-delà, la génération devient longue et l'instance trop vaste. */
    public static final int MAX_PIECES = 60;

    public boolean isKit() {
        return equals(KIT);
    }

    /** Réglages de génération du kit, avec ces limites s'il y en a. */
    public GenerationSettings apply(GenerationSettings kit) {
        return isKit() ? kit : new GenerationSettings(minPieces, maxPieces, minBossDepth, kit.minLevel(),
                kit.maxLevel(), kit.maxRadius());
    }
}
