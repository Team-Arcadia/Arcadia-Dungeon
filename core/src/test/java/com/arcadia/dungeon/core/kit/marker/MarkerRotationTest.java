package com.arcadia.dungeon.core.kit.marker;

import com.arcadia.dungeon.core.TestKits;
import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Grid;
import com.arcadia.dungeon.core.grid.Side;
import com.arcadia.dungeon.core.kit.Kit;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les marqueurs tournent exactement comme les blocs de leur pièce ({@link Grid#rotatePoint}). */
class MarkerRotationTest {

    private static final List<Marker> MARKERS = MarkerParserTest.parse("""
            [
              { "id": "door", "type": "hidden_door", "box": { "min": [6, 5, 0], "max": [9, 8, 0] } },
              { "id": "arrows", "type": "arrow_trap", "pos": [0, 6, 7], "facing": "east" },
              { "id": "jet", "type": "fire_jet", "pos": [3, 4, 3], "facing": "up" }
            ]""");

    @Test
    void facingTurnsClockwiseLikeSides() {
        for (int turns = 0; turns < 8; turns++) {
            for (Side side : Side.values()) {
                Facing facing = Facing.valueOf(side.name());
                assertEquals(side.rotate(turns).name(), facing.rotate(turns).name());
            }
            assertEquals(Facing.UP, Facing.UP.rotate(turns));
            assertEquals(Facing.DOWN, Facing.DOWN.rotate(turns));
        }
    }

    @Test
    void pointsAndBoxesFollowGridRotation() {
        Marker door = MARKERS.getFirst();
        for (int turns = 0; turns < 4; turns++) {
            Marker rotated = door.rotate(16, 32, turns);
            // Chaque bloc de la zone tournée est l'image d'un bloc de la zone d'origine, et inversement.
            assertEquals(door.volume(), rotated.volume(), "tour " + turns);
            for (int x = door.min().x(); x <= door.max().x(); x++) {
                for (int y = door.min().y(); y <= door.max().y(); y++) {
                    BlockPoint image = Grid.rotatePoint(new BlockPoint(x, y, door.min().z()), 16, 32, turns);
                    assertTrue(rotated.contains(image.x(), image.y(), image.z()), "tour " + turns + " : " + image);
                }
            }
        }
    }

    @Test
    void aMarkerOnTheNorthWallEndsOnTheWallOfTheRotatedNorthExit() {
        // Porte cachée dans le mur nord d'une pièce d'une cellule : elle suit la sortie nord.
        Marker door = MARKERS.getFirst();
        for (int turns = 0; turns < 4; turns++) {
            Marker rotated = door.rotate(Grid.CELL, Grid.CELL, turns);
            Side wall = Side.NORTH.rotate(turns);
            boolean onWall = switch (wall) {
                case NORTH -> rotated.min().z() == 0 && rotated.max().z() == 0;
                case SOUTH -> rotated.min().z() == 15 && rotated.max().z() == 15;
                case WEST -> rotated.min().x() == 0 && rotated.max().x() == 0;
                case EAST -> rotated.min().x() == 15 && rotated.max().x() == 15;
            };
            assertTrue(onWall, "tour " + turns + " : " + rotated.min() + " - " + rotated.max() + " pas sur le mur " + wall);
        }
    }

    @Test
    void arrowTrapStillShootsIntoTheRoom() {
        Marker arrows = MARKERS.get(1);
        for (int turns = 0; turns < 4; turns++) {
            Marker rotated = arrows.rotate(Grid.CELL, Grid.CELL, turns);
            BlockPoint target = new BlockPoint(rotated.min().x() + rotated.facing().dx(), rotated.min().y(),
                    rotated.min().z() + rotated.facing().dz());
            BlockPoint expected = Grid.rotatePoint(new BlockPoint(1, 6, 7), Grid.CELL, Grid.CELL, turns);
            assertEquals(expected, target, "tour " + turns);
        }
        assertEquals(Facing.UP, MARKERS.get(2).rotate(16, 16, 3).facing());
    }

    @Test
    void fourQuarterTurnsGiveTheSameMarker() {
        for (Marker marker : MARKERS) {
            Marker turned = marker;
            for (int i = 0; i < 4; i++) {
                turned = turned.rotate(16, 16, 1);
            }
            assertEquals(marker, turned);
        }
    }

    @Test
    void placedPiecesRotateAndOffsetTheirMarkers() {
        Kit kit = TestKits.bundled();
        int seen = 0;
        for (long seed = 1; seed <= 200; seed++) {
            Layout layout = DungeonAssembler.assemble(kit, seed);
            for (PlacedPiece piece : layout.pieces()) {
                List<Marker> local = piece.definition().markers();
                List<Marker> placed = piece.markers();
                assertEquals(local.size(), placed.size());
                for (int i = 0; i < local.size(); i++) {
                    BlockPoint expected = piece.blockOrigin().plus(Grid.rotatePoint(local.get(i).min(),
                            piece.definition().widthBlocks(), piece.definition().depthBlocks(), piece.rotation()));
                    assertTrue(placed.get(i).contains(expected.x(), expected.y(), expected.z()));
                    // Le marqueur reste dans les cellules de la pièce.
                    BlockPoint min = placed.get(i).min();
                    Cell cell = new Cell(Math.floorDiv(min.x(), Grid.CELL), Math.floorDiv(min.y(), Grid.CELL),
                            Math.floorDiv(min.z(), Grid.CELL));
                    assertTrue(piece.footprint().contains(cell), piece.definition().id() + " : " + min);
                    seen++;
                }
            }
        }
        assertTrue(seen > 0, "aucun marqueur dans les plans");
    }
}
