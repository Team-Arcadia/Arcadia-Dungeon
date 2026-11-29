package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;

import java.util.List;
import java.util.Map;

/**
 * Une pièce telle que la décrit le manifeste.
 *
 * @param structure identifiant de la structure ({@code namespace:chemin})
 * @param weight    chance relative d'être tirée
 * @param maxCount  nombre d'exemplaires par donjon, 0 pour illimité
 * @param size      taille en cellules
 * @param points    listes de points, en blocs locaux, par nom ({@code player_spawns}, ... : voir {@link Points})
 * @param markers   marqueurs typés (schéma 2), en blocs locaux ; vide en schéma 1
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
        Map<String, List<BlockPoint>> points,
        List<Marker> markers) {

    public PieceDefinition {
        exits = List.copyOf(exits);
        points = Map.copyOf(points);
        markers = List.copyOf(markers);
    }

    /** Pièce sans marqueur typé. */
    public PieceDefinition(String id, String structure, PieceKind kind, PieceRole role, int weight, int maxCount,
                           Cell size, List<Exit> exits, Map<String, List<BlockPoint>> points) {
        this(id, structure, kind, role, weight, maxCount, size, exits, points, List.of());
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

    public List<BlockPoint> points(String name) {
        return points.getOrDefault(name, List.of());
    }

    public boolean hasMarker(MarkerType type) {
        for (Marker marker : markers) {
            if (marker.type() == type) {
                return true;
            }
        }
        return false;
    }
}
