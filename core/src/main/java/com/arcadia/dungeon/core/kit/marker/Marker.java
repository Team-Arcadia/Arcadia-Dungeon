package com.arcadia.dungeon.core.kit.marker;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Grid;

import java.util.List;

/**
 * Un marqueur d'une pièce : un point ({@code min == max}) ou une zone de blocs, bornes comprises.
 * Dans le manifeste, les positions sont locales à la pièce ; {@link #rotate} et {@link #translate}
 * les mènent dans le repère du donjon, puis du monde.
 *
 * @param facing orientation, {@code null} si absente
 * @param links  identifiants d'autres marqueurs de la même pièce
 */
public record Marker(String id, MarkerType type, BlockPoint min, BlockPoint max, Facing facing,
                     MarkerParams params, List<String> links) {

    public Marker {
        links = List.copyOf(links);
    }

    public boolean isBox() {
        return !min.equals(max);
    }

    public int sizeX() {
        return max.x() - min.x() + 1;
    }

    public int sizeY() {
        return max.y() - min.y() + 1;
    }

    public int sizeZ() {
        return max.z() - min.z() + 1;
    }

    public int volume() {
        return sizeX() * sizeY() * sizeZ();
    }

    public boolean contains(int x, int y, int z) {
        return x >= min.x() && x <= max.x() && y >= min.y() && y <= max.y() && z >= min.z() && z <= max.z();
    }

    /**
     * Le même marqueur dans une pièce de {@code width} x {@code depth} blocs tournée de
     * {@code quarterTurns} quarts de tour horaires : même rotation que les blocs de la pièce
     * ({@link Grid#rotatePoint}), zone remise en ordre, orientation tournée.
     */
    public Marker rotate(int width, int depth, int quarterTurns) {
        BlockPoint a = Grid.rotatePoint(min, width, depth, quarterTurns);
        BlockPoint b = Grid.rotatePoint(max, width, depth, quarterTurns);
        return new Marker(id, type,
                new BlockPoint(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z())),
                new BlockPoint(Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z())),
                facing == null ? null : facing.rotate(quarterTurns), params, links);
    }

    public Marker translate(BlockPoint offset) {
        return new Marker(id, type, min.plus(offset), max.plus(offset), facing, params, links);
    }
}
