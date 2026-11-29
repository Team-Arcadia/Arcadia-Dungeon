package com.arcadia.dungeon.core.grid;

/** Position dans la grille, en cellules de {@link Grid#CELL} blocs. */
public record Cell(int x, int y, int z) {

    public static final Cell ZERO = new Cell(0, 0, 0);

    public Cell plus(Cell other) {
        return new Cell(x + other.x, y + other.y, z + other.z);
    }

    public Cell minus(Cell other) {
        return new Cell(x - other.x, y - other.y, z - other.z);
    }

    public Cell neighbor(Side side) {
        return new Cell(x + side.dx(), y, z + side.dz());
    }
}
