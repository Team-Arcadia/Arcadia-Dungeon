package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.arcadia.dungeon.core.model.UvLayout.Island;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Dépliage UV à la main : îles, UV par face, densité, chevauchements, gestes, rangement d'une sélection. */
class UvLayoutTest {

    private static ModelDefinition model(Cube... cubes) {
        return new ModelDefinition(64, 64, List.of(new Bone("corps", "", Vec3.ZERO, Vec3.ZERO, false, true,
                List.of(cubes))));
    }

    private static Cube box(int u, int v) {
        return Cube.box("c", Vec3.ZERO, new Vec3(4, 4, 4), 0, u, v);
    }

    @Test
    void boxFacesBecomeIslandsWithoutOverlap() {
        ModelDefinition m = model(box(0, 0));
        List<Island> islands = UvLayout.islands(m);
        assertEquals(6, islands.size());
        assertTrue(UvLayout.overlaps(islands).isEmpty());
        Cube faces = UvLayout.toFaces(box(0, 0));
        assertTrue(!faces.boxUv());
        assertEquals(UvLayout.faces(box(0, 0)), faces.faces());
        // Densité : 4 pixels de texture pour 4 pixels de modèle.
        for (Island i : islands) {
            assertEquals(1.0, i.density(), 1e-9);
        }
    }

    @Test
    void overlapAndDensityDeviation() {
        ModelDefinition m = model(box(0, 0), box(4, 4));
        assertTrue(!UvLayout.overlaps(UvLayout.islands(m)).isEmpty());
        Cube big = UvLayout.withFaces(box(0, 0), Map.of(Face.NORTH, new FaceUv(32, 32, 40, 40, 0)));
        List<Island> islands = UvLayout.islands(model(box(0, 0), big));
        Island north = islands.stream().filter(i -> i.cube() == 1).findFirst().orElseThrow();
        assertEquals(2.0, north.density(), 1e-9);
        double ref = UvLayout.medianDensity(islands);
        assertEquals(1.0, ref, 1e-9);
        assertEquals(1.0, UvLayout.deviation(north, ref), 1e-9);
        FaceUv fixed = UvLayout.toDensity(big.faces().get(Face.NORTH), north, 1.0);
        assertEquals(new FaceUv(32, 32, 36, 36, 0), fixed);
    }

    @Test
    void faceGestures() {
        FaceUv f = new FaceUv(0, 0, 4, 2, 0);
        assertEquals(new FaceUv(3, 1, 7, 3, 0), UvLayout.move(f, 3, 1));
        assertEquals(new FaceUv(0, 0, 4, 2, 90), UvLayout.rotate(f, 1));
        assertEquals(new FaceUv(0, 0, 4, 2, 270), UvLayout.rotate(f, -1));
        assertEquals(new FaceUv(4, 0, 0, 2, 0), UvLayout.flip(f, true));
        assertEquals(new FaceUv(6, 0, 0, 2, 0), UvLayout.resize(UvLayout.flip(f, true), 6, 2));
        assertEquals(new FaceUv(1, 2, 4, 3, 0), UvLayout.snap(new FaceUv(0.6, 2.2, 3.7, 3.4, 0)));
        Island other = new Island("o", 0, Face.NORTH, 10, 0, 14, 4, 4, 4, 0);
        assertEquals(new FaceUv(6, 0, 10, 2, 0), UvLayout.snapTo(new FaceUv(5, 0, 9, 2, 0), List.of(other), 2));
        double[][] left = UvLayout.align(List.of(new double[] {2, 0, 4, 2}, new double[] {5, 3, 9, 6}), "left");
        assertEquals(-3, left[1][0]);
        double[][] spread = UvLayout.distribute(List.of(new double[] {0, 0, 2, 2}, new double[] {3, 0, 5, 2},
                new double[] {10, 0, 12, 2}), true);
        assertEquals(2, spread[1][0]);
    }

    @Test
    void packSelectionKeepsLockedIslands() {
        ModelDefinition m = model(box(0, 0), box(0, 0));
        Map<String, int[]> placed = UvLayout.pack(m, Set.of("corps/1"), 64, 64);
        assertNotNull(placed);
        int[] at = placed.get("corps/1");
        Cube moved = Cube.box("c", Vec3.ZERO, new Vec3(4, 4, 4), 0, at[0], at[1]);
        assertTrue(UvLayout.overlaps(UvLayout.islands(model(box(0, 0), moved))).isEmpty());
        assertNull(UvLayout.pack(model(box(0, 0), Cube.box("g", Vec3.ZERO, new Vec3(40, 40, 40), 0, 0, 0)),
                Set.of("corps/1"), 64, 64));
    }
}
