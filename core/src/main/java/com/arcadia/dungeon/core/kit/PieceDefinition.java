package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;

import java.util.List;
import java.util.Map;

/**
 * Une pièce telle que la décrit le manifeste.
 *
 * @param structure identifiant de la structure ({@code namespace:chemin})
 * @param weight    chance relative d'être tirée
 * @param maxCount  nombre d'exemplaires par donjon, 0 pour illimité
 * @param size      taille en cellules
 * @param markers   points de jeu, en blocs locaux, par nom ({@code player_spawns}, ...)
 */
public record PieceDefinition(
        String id,
        String structure,
        PieceKind kind,
        PieceRole role,
        int weight,
        int maxCount,
        Cell size,
        List<Exit> exits,
        Map<String, List<BlockPoint>> markers) {

    public PieceDefinition {
        exits = List.copyOf(exits);
        markers = Map.copyOf(markers);
    }

    public int widthBlocks() {
        return size.x() * Grid.CELL;
    }

    public int heightBlocks() {
        return size.y() * Grid.CELL;
    }

    public int depthBlocks() {
        return size.z() * Grid.CELL;
    }

    public List<BlockPoint> marker(String name) {
        return markers.getOrDefault(name, List.of());
    }
}
