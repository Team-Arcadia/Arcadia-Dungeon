package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;

import java.util.ArrayList;
import java.util.List;

/**
 * Contrat des portes (docs/KITS.md, Grille) : dans la cellule de la sortie, sol à {@code y = 4},
 * ouverture de {@link #FIRST} à {@link #LAST} le long du mur et de {@link #HEIGHT} blocs de haut,
 * dans le bloc de bord de la pièce. Deux pièces voisines se raccordent ainsi toujours.
 */
public final class Doors {

    public static final int FLOOR = 4;
    public static final int FIRST = 5;
    public static final int LAST = 10;
    public static final int HEIGHT = 5;

    private Doors() {}

    /** Blocs de l'ouverture d'une sortie, en blocs locaux à la pièce (qui doivent être libres). */
    public static List<BlockPoint> opening(Exit exit) {
        Cell cell = exit.cell();
        int baseX = cell.x() * Grid.CELL;
        int baseY = cell.y() * Grid.CELL + FLOOR + 1;
        int baseZ = cell.z() * Grid.CELL;
        List<BlockPoint> blocks = new ArrayList<>((LAST - FIRST + 1) * HEIGHT);
        for (int u = FIRST; u <= LAST; u++) {
            for (int dy = 0; dy < HEIGHT; dy++) {
                int y = baseY + dy;
                blocks.add(switch (exit.side()) {
                    case NORTH -> new BlockPoint(baseX + u, y, baseZ);
                    case SOUTH -> new BlockPoint(baseX + u, y, baseZ + Grid.CELL - 1);
                    case WEST -> new BlockPoint(baseX, y, baseZ + u);
                    case EAST -> new BlockPoint(baseX + Grid.CELL - 1, y, baseZ + u);
                });
            }
        }
        return blocks;
    }

    /** Coin minimal et maximal de l'ouverture, en blocs locaux. */
    public static BlockPoint[] bounds(Exit exit) {
        List<BlockPoint> blocks = opening(exit);
        return new BlockPoint[] {blocks.getFirst(), blocks.getLast()};
    }
}
