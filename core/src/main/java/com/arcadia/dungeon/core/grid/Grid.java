package com.arcadia.dungeon.core.grid;

/**
 * Contrat de grille des kits, et rotations autour de l'axe vertical.
 *
 * <p>Une rotation s'exprime en quarts de tour horaires (0 à 3). Après rotation, une pièce est
 * toujours recalée pour que son empreinte commence en (0, 0).</p>
 */
public final class Grid {

    /** Côté d'une cellule, en blocs. */
    public static final int CELL = 16;

    private Grid() {}

    /** Cellule locale d'une pièce de {@code size} cellules, après rotation. */
    public static Cell rotateCell(Cell cell, Cell size, int quarterTurns) {
        int x = cell.x();
        int z = cell.z();
        int width = size.x();
        int depth = size.z();
        for (int i = 0; i < Math.floorMod(quarterTurns, 4); i++) {
            int nextX = depth - 1 - z;
            z = x;
            x = nextX;
            int swap = width;
            width = depth;
            depth = swap;
        }
        return new Cell(x, cell.y(), z);
    }

    /** Empreinte, en cellules, après rotation. */
    public static Cell rotateSize(Cell size, int quarterTurns) {
        return Math.floorMod(quarterTurns, 2) == 0 ? size : new Cell(size.z(), size.y(), size.x());
    }

    /** Bloc local d'une pièce de {@code width} x {@code depth} blocs, après rotation. */
    public static BlockPoint rotatePoint(BlockPoint point, int width, int depth, int quarterTurns) {
        return switch (Math.floorMod(quarterTurns, 4)) {
            case 1 -> new BlockPoint(depth - 1 - point.z(), point.y(), point.x());
            case 2 -> new BlockPoint(width - 1 - point.x(), point.y(), depth - 1 - point.z());
            case 3 -> new BlockPoint(point.z(), point.y(), width - 1 - point.x());
            default -> point;
        };
    }

    /**
     * Décalage à ajouter à la position de pose quand le moteur tourne la structure autour de son
     * coin (0, 0) : c'est l'image de ce coin après recalage.
     */
    public static BlockPoint placementOffset(int width, int depth, int quarterTurns) {
        return rotatePoint(new BlockPoint(0, 0, 0), width, depth, quarterTurns);
    }
}
