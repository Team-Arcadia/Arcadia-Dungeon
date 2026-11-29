package com.arcadia.dungeon.core.grid;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GridTest {

    @Test
    void sidesTurnClockwise() {
        assertEquals(Side.EAST, Side.NORTH.rotate(1));
        assertEquals(Side.NORTH, Side.WEST.rotate(1));
        assertEquals(Side.SOUTH, Side.NORTH.opposite());
    }

    @Test
    void rotationKeepsPointsInsideTheRotatedFootprint() {
        // Pièce volontairement non carrée : 32 de large, 16 de profondeur.
        BlockPoint point = new BlockPoint(3, 5, 1);
        assertEquals(new BlockPoint(14, 5, 3), Grid.rotatePoint(point, 32, 16, 1));
        assertEquals(new BlockPoint(28, 5, 14), Grid.rotatePoint(point, 32, 16, 2));
        assertEquals(new BlockPoint(1, 5, 28), Grid.rotatePoint(point, 32, 16, 3));
    }

    @Test
    void placementOffsetMatchesTheRotatedCorner() {
        assertEquals(new BlockPoint(15, 0, 0), Grid.placementOffset(32, 16, 1));
        assertEquals(new BlockPoint(31, 0, 15), Grid.placementOffset(32, 16, 2));
        assertEquals(new BlockPoint(0, 0, 31), Grid.placementOffset(32, 16, 3));
    }

    @Test
    void fourQuarterTurnsAreTheIdentity() {
        Cell size = new Cell(3, 2, 1);
        Cell cell = new Cell(2, 1, 0);
        Cell current = cell;
        Cell currentSize = size;
        for (int i = 0; i < 4; i++) {
            current = Grid.rotateCell(current, currentSize, 1);
            currentSize = Grid.rotateSize(currentSize, 1);
        }
        assertEquals(cell, current);
        assertEquals(Grid.rotateCell(cell, size, 2),
                Grid.rotateCell(Grid.rotateCell(cell, size, 1), Grid.rotateSize(size, 1), 1));
    }
}
