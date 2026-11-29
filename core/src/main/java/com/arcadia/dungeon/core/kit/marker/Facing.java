package com.arcadia.dungeon.core.kit.marker;

import java.util.Locale;

/**
 * Orientation d'un marqueur. Les quatre faces horizontales suivent le sens horaire, comme
 * {@link com.arcadia.dungeon.core.grid.Side} : un quart de tour horaire envoie le nord à l'est.
 */
public enum Facing {
    NORTH(0, 0, -1),
    EAST(1, 0, 0),
    SOUTH(0, 0, 1),
    WEST(-1, 0, 0),
    UP(0, 1, 0),
    DOWN(0, -1, 0);

    private static final Facing[] HORIZONTAL = {NORTH, EAST, SOUTH, WEST};

    private final int dx;
    private final int dy;
    private final int dz;

    Facing(int dx, int dy, int dz) {
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
    }

    public int dx() {
        return dx;
    }

    public int dy() {
        return dy;
    }

    public int dz() {
        return dz;
    }

    public boolean horizontal() {
        return dy == 0;
    }

    /** Orientation après {@code quarterTurns} quarts de tour horaires ; le haut et le bas ne bougent pas. */
    public Facing rotate(int quarterTurns) {
        if (!horizontal()) {
            return this;
        }
        return HORIZONTAL[Math.floorMod(ordinal() + quarterTurns, HORIZONTAL.length)];
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** @return {@code null} si la valeur n'est pas une orientation */
    static Facing parse(String value) {
        for (Facing facing : values()) {
            if (facing.id().equals(value)) {
                return facing;
            }
        }
        return null;
    }
}
