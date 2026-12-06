package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Audit E4 : l'emprise de l'UV boîte est jugée comme elle est dépliée (arrondi au pixel supérieur, un pixel au
 * moins). Les modèles livrés restent valides.
 */
class ModelValidatorE4Test {

    private static final Path MODELS = Path.of(System.getProperty("arcadia.testModels"));

    private static ModelDefinition one(Cube cube) {
        return new ModelDefinition(16, 16,
                List.of(new Bone("root", "", Vec3.ZERO, Vec3.ZERO, false, true, List.of(cube))));
    }

    @Test
    void boxUvFootprintIsJudgedAsItIsUnfolded() {
        // Cube de 0,5 px de côté : déplié sur 1 px par axe, soit 4 × 2 pixels à partir de son coin.
        Cube half = Cube.box("c", Vec3.ZERO, new Vec3(0.5, 0.5, 0.5), 0, 16, 16);
        assertFalse(ModelValidator.valid(one(half)), "coin (16,16) : dépliage hors d'une texture de 16");
        assertFalse(ModelValidator.valid(one(Cube.box("c", Vec3.ZERO, new Vec3(0.5, 0.5, 0.5), 0, 13, 14))),
                "4 pixels de large à partir de 13 : dépasse 16");
        assertFalse(ModelValidator.valid(one(Cube.box("c", Vec3.ZERO, new Vec3(0.5, 0.5, 0.5), 0, 12, 15))),
                "2 pixels de haut à partir de 15 : dépasse 16");
        assertTrue(ModelValidator.valid(one(Cube.box("c", Vec3.ZERO, new Vec3(0.5, 0.5, 0.5), 0, 12, 14))));
        // Taille fractionnaire : 2,5 compte pour 3.
        assertFalse(ModelValidator.valid(one(Cube.box("c", Vec3.ZERO, new Vec3(2.5, 1, 1), 0, 9, 0))));
        assertTrue(ModelValidator.valid(one(Cube.box("c", Vec3.ZERO, new Vec3(2.5, 1, 1), 0, 8, 0))));
        // Le validateur et le dépliage donnent la même emprise.
        Cube c = Cube.box("c", Vec3.ZERO, new Vec3(2.5, 0, 3.2), 0, 0, 0);
        double right = 0, bottom = 0;
        for (FaceUv uv : UvLayout.faces(c).values()) {
            right = Math.max(right, Math.max(uv.u0(), uv.u1()));
            bottom = Math.max(bottom, Math.max(uv.v0(), uv.v1()));
        }
        int[] extent = UvLayout.boxExtent(c);
        assertEquals(right, extent[0]);
        assertEquals(bottom, extent[1]);
    }

    /** Un angle hors de -180..180 (le 450 d'un script) est ramené, pas perdu ; un os hors bornes dit « rotation ». */
    @Test
    void anglesAreBroughtBackIntoHalfTurn() {
        assertEquals(90, Vec3.wrapDegrees(450));
        assertEquals(180, Vec3.wrapDegrees(-180));
        assertEquals(180, Vec3.wrapDegrees(540));
        assertEquals(-170, Vec3.wrapDegrees(190));
        assertEquals(new Vec3(90, -90, 0), new Vec3(450, -450, 720).wrapped());
        ModelDefinition huge = new ModelDefinition(16, 16, List.of(new Bone("root", "", Vec3.ZERO,
                new Vec3(0, 1e9, 0), false, true, List.of())));
        assertTrue(ModelValidator.problems(huge).toString().contains("bone_rotation_range"),
                ModelValidator.problems(huge).toString());
    }

    @Test
    void shippedModelsStayValid() throws IOException {
        int read = 0;
        try (Stream<Path> files = Files.list(MODELS)) {
            for (Path file : files.filter(p -> p.getFileName().toString().endsWith(".json")).toList()) {
                ModelDefinition model = ModelJson.read(Files.readString(file));
                assertTrue(ModelValidator.valid(model), file.getFileName() + " : " + ModelValidator.problems(model));
                read++;
            }
        }
        assertTrue(read >= ModelLimits.IDS.size(), read + " modèles lus");
    }
}
