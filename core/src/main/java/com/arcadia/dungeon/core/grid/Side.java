package com.arcadia.dungeon.core.grid;

/** Face horizontale d'une cellule. L'ordre des constantes suit le sens horaire. */
public enum Side {
    NORTH(0, -1),
    EAST(1, 0),
    SOUTH(0, 1),
    WEST(-1, 0);

    private static final Side[] VALUES = values();

    private final int dx;
    private final int dz;

    Side(int dx, int dz) {
        this.dx = dx;
        this.dz = dz;
    }

    public int dx() {
        return dx;
    }

    public int dz() {
        return dz;
    }

    public Side opposite() {
        return rotate(2);
    }

    /** Face obtenue après {@code quarterTurns} quarts de tour horaires. */
    public Side rotate(int quarterTurns) {
        return VALUES[Math.floorMod(ordinal() + quarterTurns, VALUES.length)];
    }
}
