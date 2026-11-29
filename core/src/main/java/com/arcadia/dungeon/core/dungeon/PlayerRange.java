package com.arcadia.dungeon.core.dungeon;

/** Nombre de joueurs permis. */
public record PlayerRange(int min, int max) {

    /** Taille maximale d'un groupe. */
    public static final int LIMIT = 4;

    public boolean contains(int count) {
        return count >= min && count <= max;
    }
}
