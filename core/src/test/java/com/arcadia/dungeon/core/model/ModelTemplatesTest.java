package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.enemy.EnemyDefinition;
import com.arcadia.dungeon.core.enemy.EnemyParser;
import com.arcadia.dungeon.core.enemy.EnemyWriter;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Modèles créés de zéro : identifiants, gabarits, texture de départ, nom affiché, champ {@code model} des ennemis. */
class ModelTemplatesTest {

    @Test
    void customIdentifiers() {
        assertTrue(ModelLimits.custom("mon_dragon_2"));
        assertFalse(ModelLimits.custom("sanctum_soldier"), "un modèle par défaut n'est pas personnalisé");
        assertFalse(ModelLimits.custom("Mon_Dragon"));
        assertFalse(ModelLimits.custom("a-b"));
        assertFalse(ModelLimits.custom(""));
        assertFalse(ModelLimits.custom(null));
        assertFalse(ModelLimits.custom("history"), "dossier réservé");
        assertFalse(ModelLimits.custom("a".repeat(ModelLimits.MAX_CUSTOM_ID + 1)));
        assertTrue(ModelLimits.custom("a".repeat(ModelLimits.MAX_CUSTOM_ID)));
        assertTrue(ModelLimits.usable("sanctum_soldier"));
        assertTrue(ModelLimits.usable("mon_dragon_2"));
        assertFalse(ModelLimits.usable("../x"));
        assertFalse(ModelLimits.usable(null));
    }

    @Test
    void everyTemplateIsValidAtEverySize() {
        for (ModelTemplates.Kind kind : ModelTemplates.Kind.values()) {
            for (int size : new int[] {16, 32, 64, 128, 512}) {
                ModelDefinition model = ModelTemplates.create(kind, size, size);
                assertTrue(ModelValidator.valid(model), kind + " en " + size);
                assertEquals(Math.max(size, kind.minTexture()), model.textureWidth(), kind + " en " + size);
                assertNotNull(model.bone("root"));
                assertEquals(model, ModelJson.parse(ModelJson.write(model)), "aller-retour du gabarit " + kind);
            }
            assertEquals(kind, ModelTemplates.Kind.byId(kind.id()));
        }
        assertThrows(IllegalArgumentException.class, () -> ModelTemplates.create(ModelTemplates.Kind.EMPTY, 8, 16));
        assertThrows(IllegalArgumentException.class, () -> ModelTemplates.create(ModelTemplates.Kind.EMPTY, 16, 1024));
    }

    @Test
    void emptyStartsWithOneRootBone() {
        ModelDefinition model = ModelTemplates.create(ModelTemplates.Kind.EMPTY, 16, 16);
        assertEquals(List.of("root"), model.boneNames());
        assertEquals(0, model.cubeCount());
    }

    @Test
    void templatesUseTheAnimationBoneNames() {
        ModelDefinition humanoid = ModelTemplates.create(ModelTemplates.Kind.HUMANOID, 64, 64);
        for (String bone : List.of("root", "body", "head", "arm_r", "arm_l", "leg_r", "leg_l", "weapon", "shield",
                "core")) {
            assertNotNull(humanoid.bone(bone), "humanoïde : " + bone);
        }
        assertTrue(humanoid.bone("arm_r").pivot().x() > 0, "le suffixe _r est du côté +x");
        assertTrue(humanoid.bone("core").glow());
        ModelDefinition quadruped = ModelTemplates.create(ModelTemplates.Kind.QUADRUPED, 64, 64);
        for (String bone : List.of("root", "body", "head", "jaw", "leg_r", "leg_l", "hind_r", "hind_l", "tail")) {
            assertNotNull(quadruped.bone(bone), "quadrupède : " + bone);
        }
        ModelDefinition flyer = ModelTemplates.create(ModelTemplates.Kind.FLYER, 64, 64);
        for (String bone : List.of("body", "head", "wing_r", "wing_l", "tail")) {
            assertNotNull(flyer.bone(bone), "volant : " + bone);
        }
        assertNotNull(ModelTemplates.create(ModelTemplates.Kind.OBJECT, 32, 32).bone("weapon"));
        assertNotNull(ModelTemplates.create(ModelTemplates.Kind.BLOCK, 64, 64).bone("block"));
    }

    /** Les dépliages d'un gabarit ne se chevauchent pas : chaque cube garde sa couleur de départ. */
    @Test
    void unwrapsDoNotOverlapAndFillColoursEveryCube() {
        for (ModelTemplates.Kind kind : ModelTemplates.Kind.values()) {
            ModelDefinition model = ModelTemplates.create(kind, 64, 64);
            List<int[]> boxes = new ArrayList<>();
            for (Bone bone : model.bones()) {
                for (Cube cube : bone.cubes()) {
                    int sx = (int) Math.ceil(cube.size().x());
                    int sy = (int) Math.ceil(cube.size().y());
                    int sz = (int) Math.ceil(cube.size().z());
                    int[] box = {cube.boxU(), cube.boxV(), 2 * (sx + sz), sy + sz};
                    for (int[] other : boxes) {
                        assertFalse(box[0] < other[0] + other[2] && other[0] < box[0] + box[2]
                                && box[1] < other[1] + other[3] && other[1] < box[1] + box[3], kind + " : "
                                + cube.name() + " chevauche un autre dépliage");
                    }
                    boxes.add(box);
                }
            }
            int[] pixels = ModelTemplates.fill(model);
            assertEquals(model.textureWidth() * model.textureHeight(), pixels.length);
            int painted = 0;
            for (int pixel : pixels) {
                painted += pixel >>> 24 == 0xFF ? 1 : 0;
            }
            if (model.cubeCount() == 0) {
                assertEquals(0, painted, "vide : texture transparente");
            } else {
                assertTrue(painted > 0, kind + " : rien de peint");
                int[] first = boxes.get(0);
                Cube cube = model.bones().stream().filter(b -> !b.cubes().isEmpty()).findFirst().orElseThrow().cubes()
                        .get(0);
                int sz = (int) Math.ceil(cube.size().z());
                assertEquals(0xFF, pixels[(first[1] + sz) * model.textureWidth() + first[0] + sz] >>> 24,
                        "face avant du premier cube peinte");
            }
        }
        for (int pixel : ModelTemplates.blank(16, 16)) {
            assertEquals(0, pixel);
        }
    }

    @Test
    void labelTravelsInTheJson() {
        ModelDefinition model = ModelTemplates.create(ModelTemplates.Kind.OBJECT, 32, 32);
        byte[] json = ModelJson.bytes(model, "  Épée \"du\" garde\\  ");
        assertEquals("Épée du garde", ModelJson.label(json));
        assertEquals(model, ModelJson.parse(json), "le nom ne change pas le modèle lu");
        assertEquals("", ModelJson.label(ModelJson.bytes(model)));
        assertEquals("", ModelJson.label(new byte[] {'{'}));
        assertEquals(ModelLimits.MAX_LABEL, ModelLimits.cleanLabel("x".repeat(200)).length());
    }

    @Test
    void enemyModelFieldIsOptionalAndChecked() {
        String base = "{\"schema_version\":1,\"health\":10,\"damage\":1,\"armor\":0,\"speed\":0.2,"
                + "\"knockback_resistance\":0,\"follow_range\":16,\"attacks\":[]";
        EnemyDefinition plain = EnemyParser.parse("a:b", base + "}");
        assertEquals("", plain.model(), "absent : modèle d'origine");
        assertFalse(EnemyWriter.write(plain).contains("\"model\""));
        EnemyDefinition dressed = EnemyParser.parse("a:b", base + ",\"model\":\"mon_dragon\"}");
        assertEquals("mon_dragon", dressed.model());
        assertEquals(dressed, EnemyParser.parse("a:b", EnemyWriter.write(dressed)));
        assertEquals("", dressed.withModel("").model());
        assertEquals("", EnemyParser.parse("a:b", base + ",\"model\":\"\"}").model());
        assertThrows(DataException.class, () -> EnemyParser.parse("a:b", base + ",\"model\":\"Pas Bon\"}"));
    }
}
