package com.arcadia.dungeon.core.generation;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.PieceDefinition;

import java.util.List;

/**
 * Une pièce posée dans le plan.
 *
 * @param rotation quarts de tour horaires
 * @param origin   cellule de plus petites coordonnées de l'empreinte tournée
 * @param depth    passages de porte depuis le départ
 * @param parent   index de la pièce d'où elle a été ouverte, -1 pour le départ
 */
public record PlacedPiece(PieceDefinition definition, int rotation, Cell origin, int depth, int parent) {

    /** Cellules occupées. */
    public List<Cell> footprint() {
        return footprint(definition, rotation, origin);
    }

    /** Sorties exprimées dans le repère du donjon. */
    public List<Exit> worldExits() {
        return worldExits(definition, rotation, origin);
    }

    /** Coin de l'empreinte, en blocs relatifs à l'origine du donjon. */
    public BlockPoint blockOrigin() {
        return new BlockPoint(origin.x() * Grid.CELL, origin.y() * Grid.CELL, origin.z() * Grid.CELL);
    }

    /** Marqueurs en blocs relatifs à l'origine du donjon. */
    public List<BlockPoint> markers(String name) {
        return definition.marker(name).stream()
                .map(point -> blockOrigin().plus(Grid.rotatePoint(
                        point, definition.widthBlocks(), definition.depthBlocks(), rotation)))
                .toList();
    }

    static List<Cell> footprint(PieceDefinition definition, int rotation, Cell origin) {
        Cell size = Grid.rotateSize(definition.size(), rotation);
        Cell[] cells = new Cell[size.x() * size.y() * size.z()];
        int i = 0;
        for (int x = 0; x < size.x(); x++) {
            for (int y = 0; y < size.y(); y++) {
                for (int z = 0; z < size.z(); z++) {
                    cells[i++] = origin.plus(new Cell(x, y, z));
                }
            }
        }
        return List.of(cells);
    }

    static List<Exit> worldExits(PieceDefinition definition, int rotation, Cell origin) {
        return definition.exits().stream()
                .map(exit -> new Exit(
                        exit.side().rotate(rotation),
                        origin.plus(Grid.rotateCell(exit.cell(), definition.size(), rotation))))
                .toList();
    }
}
