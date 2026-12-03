package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Format des modèles en données : aller-retour, refus du lecteur, bornes du validateur. */
class ModelJsonTest {

    private static ModelDefinition sample() {
        Cube box = Cube.box("torse", new Vec3(-4, 12, -2.5), new Vec3(8, 9, 5), 0.25, 0, 0);
        Cube faces = new Cube("lame", new Vec3(0, 0, 0), new Vec3(1, 6.5, 0.4), 0, new Vec3(0.5, 3, 0),
                new Vec3(0, 0, 45), false, -1, -1,
                Map.of(Face.NORTH, new FaceUv(0, 32, 1, 38.5, 0), Face.UP, new FaceUv(2, 32, 3, 33, 90)));
        Cube mirrored = new Cube("bras", new Vec3(4, 12, -2), new Vec3(3, 9, 4), 0, Vec3.ZERO, Vec3.ZERO, true,
                26, 0, Map.of());
        return new ModelDefinition(64, 64, List.of(
                new Bone("root", "", Vec3.ZERO, Vec3.ZERO, false, true, List.of()),
                new Bone("body", "root", new Vec3(0, 12, 0), new Vec3(0, 0, 0), false, true, List.of(box, mirrored)),
                new Bone("blade_glow", "body", new Vec3(0.5, 3, 0), new Vec3(-12.5, 0, 0), true, false,
                        List.of(faces))));
    }

    @Test
    void roundTripKeepsEverything() {
        ModelDefinition model = sample();
        String text = ModelJson.write(model);
        assertEquals(model, ModelJson.parse(text));
        assertEquals(text, ModelJson.write(ModelJson.parse(text)), "écriture stable");
        assertTrue(text.contains("\"schema_version\": 1"));
    }

    @Test
    void readerRefusesWhatIsOutOfContract() {
        String good = ModelJson.write(sample());
        assertThrows(DataException.class, () -> ModelJson.parse("[]"));
        assertThrows(DataException.class, () -> ModelJson.parse("{"));
        assertThrows(DataException.class, () -> ModelJson.parse("{}"));
        assertThrows(DataException.class, () -> ModelJson.parse(good.replace("\"schema_version\": 1", "\"schema_version\": 2")));
        assertThrows(DataException.class, () -> ModelJson.parse(good.replace("\"width\": 64", "\"width\": 1024")));
        assertThrows(DataException.class, () -> ModelJson.parse(good.replace("\"width\": 64", "\"width\": \"x\"")));
        assertThrows(DataException.class, () -> ModelJson.parse(good.replace("\"name\": \"body\"", "\"name\": \"Body!\"")));
        assertThrows(DataException.class, () -> ModelJson.parse(good.replace("\"parent\": \"root\"", "\"parent\": \"nowhere\"")));
        assertThrows(DataException.class, () -> ModelJson.parse(good.replace("[8, 9, 5]", "[8, 1e999, 5]")));
        assertThrows(DataException.class, () -> ModelJson.parse(good.replace("\"uv\": [0, 0]", "\"uv\": [60, 60]")));
        assertThrows(DataException.class, () -> ModelJson.parse(good.replace("\"north\"", "\"devant\"")));
        assertThrows(DataException.class, () -> ModelJson.parse(new byte[ModelLimits.MAX_JSON_BYTES + 1]));
        // JSON très imbriqué : refus propre, pas de débordement de pile.
        assertThrows(DataException.class, () -> ModelJson.parse("[".repeat(200_000)));
    }

    @Test
    void validatorBounds() {
        assertTrue(ModelValidator.valid(sample()));
        Bone root = new Bone("root", "", Vec3.ZERO, Vec3.ZERO, false, true, List.of());
        // Cycle : a -> b -> a (aucun ordre ne déclare le parent avant l'enfant).
        ModelDefinition cycle = new ModelDefinition(16, 16, List.of(
                new Bone("a", "b", Vec3.ZERO, Vec3.ZERO, false, true, List.of()),
                new Bone("b", "a", Vec3.ZERO, Vec3.ZERO, false, true, List.of())));
        assertFalse(ModelValidator.valid(cycle));
        ModelDefinition self = new ModelDefinition(16, 16, List.of(
                new Bone("a", "a", Vec3.ZERO, Vec3.ZERO, false, true, List.of())));
        assertFalse(ModelValidator.valid(self));
        ModelDefinition twice = new ModelDefinition(16, 16, List.of(root, root));
        assertFalse(ModelValidator.valid(twice));
        assertFalse(ModelValidator.valid(new ModelDefinition(16, 16, List.of())));
        assertFalse(ModelValidator.valid(new ModelDefinition(513, 16, List.of(root))));
        assertTrue(ModelValidator.valid(new ModelDefinition(512, 512, List.of(root))));

        List<Bone> many = new ArrayList<>();
        many.add(root);
        for (int i = 1; i < ModelLimits.MAX_BONES; i++) {
            many.add(new Bone("b" + i, "root", Vec3.ZERO, Vec3.ZERO, false, true, List.of()));
        }
        assertTrue(ModelValidator.valid(new ModelDefinition(16, 16, many)));
        many.add(new Bone("trop", "root", Vec3.ZERO, Vec3.ZERO, false, true, List.of()));
        assertFalse(ModelValidator.valid(new ModelDefinition(16, 16, many)));

        List<Cube> cubes = new ArrayList<>();
        for (int i = 0; i < ModelLimits.MAX_CUBES; i++) {
            cubes.add(Cube.box("c", Vec3.ZERO, new Vec3(1, 1, 1), 0, 0, 0));
        }
        assertTrue(ModelValidator.valid(new ModelDefinition(16, 16,
                List.of(new Bone("root", "", Vec3.ZERO, Vec3.ZERO, false, true, cubes)))));
        cubes.add(Cube.box("c", Vec3.ZERO, new Vec3(1, 1, 1), 0, 0, 0));
        assertFalse(ModelValidator.valid(new ModelDefinition(16, 16,
                List.of(new Bone("root", "", Vec3.ZERO, Vec3.ZERO, false, true, cubes)))));

        assertFalse(ModelValidator.valid(one(Cube.box("c", Vec3.ZERO, new Vec3(Double.NaN, 1, 1), 0, 0, 0))));
        assertFalse(ModelValidator.valid(one(Cube.box("c", Vec3.ZERO, new Vec3(-1, 1, 1), 0, 0, 0))));
        assertFalse(ModelValidator.valid(one(Cube.box("c", new Vec3(5000, 0, 0), new Vec3(1, 1, 1), 0, 0, 0))));
        assertFalse(ModelValidator.valid(one(Cube.box("C majuscule", Vec3.ZERO, new Vec3(1, 1, 1), 0, 0, 0))));
        assertFalse(ModelValidator.valid(one(Cube.box("c", Vec3.ZERO, new Vec3(1, 1, 1), Double.POSITIVE_INFINITY,
                0, 0))));
        assertFalse(ModelValidator.valid(one(new Cube("c", Vec3.ZERO, new Vec3(1, 1, 1), 0, Vec3.ZERO, Vec3.ZERO,
                false, -1, -1, Map.of(Face.UP, new FaceUv(0, 0, 17, 1, 0))))));
        assertFalse(ModelValidator.valid(one(new Cube("c", Vec3.ZERO, new Vec3(1, 1, 1), 0, Vec3.ZERO, Vec3.ZERO,
                false, -1, -1, Map.of(Face.UP, new FaceUv(0, 0, 1, 1, 45))))));
        assertTrue(ModelValidator.problems(new ModelDefinition(16, 16, List.of(
                new Bone("a", "b", Vec3.ZERO, Vec3.ZERO, false, true, List.of())))).size() <= ModelValidator.MAX_PROBLEMS);
    }

    private static ModelDefinition one(Cube cube) {
        return new ModelDefinition(16, 16,
                List.of(new Bone("root", "", Vec3.ZERO, Vec3.ZERO, false, true, List.of(cube))));
    }

    @Test
    void namesAndPngHeader() {
        assertTrue(ModelLimits.validName("arm_r2"));
        assertFalse(ModelLimits.validName("Arm"));
        assertFalse(ModelLimits.validName(""));
        assertFalse(ModelLimits.validName("../x"));
        assertFalse(ModelLimits.validName("a".repeat(ModelLimits.MAX_NAME + 1)));
        assertEquals("gear_teeth_2", ModelLimits.cleanName("Gear Teeth.2", "x"));
        assertEquals("x", ModelLimits.cleanName("", "x"));

        byte[] png = new byte[64];
        long signature = 0x89504E470D0A1A0AL;
        for (int i = 0; i < 8; i++) {
            png[i] = (byte) (signature >>> (56 - 8 * i));
        }
        png[11] = 13; // longueur du bloc IHDR, vérifiée elle aussi
        png[11] = 13; // longueur du bloc d'en-tête, exigée par pngSize
        png[12] = 'I';
        png[13] = 'H';
        png[14] = 'D';
        png[15] = 'R';
        png[19] = (byte) 128;
        png[22] = 1;
        assertNotNull(ModelLimits.pngSize(png));
        assertEquals(128, ModelLimits.pngSize(png)[0]);
        assertEquals(256, ModelLimits.pngSize(png)[1]);
        png[16] = 0x7F; // image annoncée gigantesque : refus sans décodage
        assertNull(ModelLimits.pngSize(png));
        assertNull(ModelLimits.pngSize(new byte[64]));
        assertNull(ModelLimits.pngSize(new byte[ModelLimits.MAX_PNG_BYTES + 1]));
    }
}
