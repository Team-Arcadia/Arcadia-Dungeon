package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.generation.DungeonAssembler;
import com.arcadia.dungeon.core.generation.Layout;
import com.arcadia.dungeon.core.generation.PlacedPiece;
import com.arcadia.dungeon.core.grid.Cell;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Hauteur des donjons du kit « peaks » : une instance est posée avec l'origine de la grille à y = 64 dans une dimension
 * de 0 à 255 (InstanceSlots, dimension_type) ; donc toute cellule doit avoir un niveau entre -4 et 11.
 */
class PeaksHeightTest {

    static final int ORIGIN_Y = 64;
    static final int WORLD_TOP = 256;

    @Test
    void everyPeaksLayoutFitsTheDimension() throws IOException {
        Path file = Path.of(System.getProperty("arcadia.testData"), "dungeon_kit", "peaks.json");
        Kit kit = KitParser.parse(Files.readString(file));
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        long worst = -1;
        for (long seed = 0; seed < 400; seed++) {
            Layout layout = DungeonAssembler.assemble(kit, seed);
            for (PlacedPiece piece : layout.pieces()) {
                for (Cell cell : piece.footprint()) {
                    low = Math.min(low, cell.y());
                    if (cell.y() > high) {
                        high = cell.y();
                        worst = seed;
                    }
                }
            }
        }
        System.out.println("peaks : niveaux de " + low + " à " + high + " (plus haut : seed " + worst + ")");
        assertTrue(ORIGIN_Y + low * 16 >= 0, "niveau " + low + " sous le fond du monde");
        assertTrue(ORIGIN_Y + (high + 1) * 16 <= WORLD_TOP, "niveau " + high + " (seed " + worst
                + ") dépasse le haut du monde (" + WORLD_TOP + ")");
    }
}
