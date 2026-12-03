package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Géométrie Bedrock ({@code .geo.json}) : fichiers écrits à la main d'après la documentation publique du format
 * (1.12.0 et ancien 1.8.0), puis aller-retour export → import de tous les modèles livrés. Le fichier d'essai décrit
 * le même os que {@code hand_v4.bbmodel}.
 */
class ModelBedrockGeoTest {

    private static String resource(String name) {
        try (InputStream in = ModelBedrockGeoTest.class.getResourceAsStream("/exchange/" + name)) {
            assertNotNull(in, "ressource de test absente : " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void handWrittenFileIsReadInAtelierSpace() {
        BedrockGeo.Imported imported = BedrockGeo.read(resource("hand.geo.json"));
        assertEquals("hand", imported.name());
        ModelDefinition model = imported.model();
        assertEquals(64, model.textureWidth());
        assertEquals(32, model.textureHeight());
        // Le parent, écrit après son enfant dans le fichier, est remis avant lui.
        assertEquals("root", model.bones().get(0).name());
        Bone arm = model.bone("arm_r");
        assertEquals("root", arm.parent());
        // Axe x retourné : pivot (-x, y, z), rotation (-x, -y, z), coin (-(x + largeur), y, z).
        assertEquals(new Vec3(5, 22, 0), arm.pivot());
        assertEquals(new Vec3(-10, -20, 30), arm.rotation());
        Cube box = arm.cubes().get(0);
        assertEquals(new Vec3(4, 12, -2), box.from());
        assertEquals(new Vec3(4, 12, 4), box.size());
        assertEquals(40, box.boxU());
        assertEquals(16, box.boxV());
        assertFalse(box.mirror());
        Cube turned = arm.cubes().get(1);
        assertTrue(turned.mirror());
        assertEquals(0.25, turned.inflate());
        assertEquals(new Vec3(6, 11, 0), turned.pivot());
        assertEquals(new Vec3(0, 0, 45), turned.rotation());
        Cube faces = arm.cubes().get(2);
        assertFalse(faces.boxUv());
        assertEquals(3, faces.faces().size(), "une face absente n'est pas dessinée");
        assertEquals(new FaceUv(0, 0, 2, 2, 0), faces.faces().get(Face.NORTH));
        assertEquals(new FaceUv(4, 2, 2, 0, 0), faces.faces().get(Face.UP), "taille négative : face retournée");
        assertEquals(new FaceUv(8, 0, 10, 2, 90), faces.faces().get(Face.EAST));
        // Nom hors de [a-z0-9_] nettoyé, rendu unique, parent suivi ; le locator est ignoré.
        Bone third = model.bones().get(2);
        assertTrue(ModelLimits.validName(third.name()) && !third.name().equals("arm_r"), third.name());
        assertEquals("arm_r", third.parent());
        assertTrue(ModelValidator.problems(model).isEmpty(), ModelValidator.problems(model).toString());
        // Même os que le fichier .bbmodel écrit à la main.
        try (InputStream in = getClass().getResourceAsStream("/exchange/hand_v4.bbmodel")) {
            Bone bb = BbModel.read(in.readAllBytes()).model().bone("arm_r");
            assertEquals(bb.pivot(), arm.pivot());
            assertEquals(bb.rotation(), arm.rotation());
            assertEquals(bb.cubes().get(0).from(), box.from());
            assertEquals(bb.cubes().get(0).size(), box.size());
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void legacyFormatIsRead() {
        BedrockGeo.Imported imported = BedrockGeo.read(resource("hand_legacy.geo.json"));
        assertEquals("hand_legacy", imported.name());
        ModelDefinition model = imported.model();
        assertEquals(64, model.textureWidth());
        Bone arm = model.bone("arm_r");
        assertEquals(new Vec3(5, 22, 0), arm.pivot());
        assertEquals(new Vec3(-10, -20, 30), arm.rotation());
        assertEquals(new Vec3(4, 12, -2), arm.cubes().get(0).from());
        assertTrue(arm.cubes().get(0).mirror(), "miroir de l'os repris par ses cubes");
    }

    /** Seul le pivot d'un cube sans rotation propre (sans effet, non écrit) est neutralisé avant de comparer. */
    private static ModelDefinition comparable(ModelDefinition model) {
        List<Bone> bones = new ArrayList<>();
        for (Bone bone : model.bones()) {
            List<Cube> cubes = new ArrayList<>();
            for (Cube c : bone.cubes()) {
                cubes.add(new Cube(c.name(), c.from(), c.size(), c.inflate(), c.rotated() ? c.pivot() : Vec3.ZERO,
                        c.rotation(), c.mirror(), c.boxU(), c.boxV(), c.faces()));
            }
            bones.add(new Bone(bone.name(), bone.parent(), bone.pivot(), bone.rotation(), bone.glow(),
                    bone.visible(), cubes));
        }
        return new ModelDefinition(model.textureWidth(), model.textureHeight(), bones);
    }

    @Test
    void everyShippedModelRoundTrips() throws IOException {
        Path folder = Path.of(System.getProperty("arcadia.testModels"));
        List<Path> files;
        try (Stream<Path> list = Files.list(folder)) {
            files = list.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList();
        }
        assertTrue(files.size() >= 30, "modèles livrés trouvés : " + files.size());
        for (Path file : files) {
            ModelDefinition model = ModelJson.parse(Files.readAllBytes(file));
            String name = file.getFileName().toString().replace(".json", "");
            String geo = BedrockGeo.write(name, model);
            BedrockGeo.Imported back = BedrockGeo.read(geo);
            assertEquals(name, back.name());
            ModelDefinition expected = comparable(model);
            assertEquals(expected.bones().size(), back.model().bones().size(), name);
            for (int i = 0; i < expected.bones().size(); i++) {
                Bone e = expected.bones().get(i);
                Bone g = back.model().bones().get(i);
                assertEquals(e.cubes().size(), g.cubes().size(), name + "/" + e.name());
                for (int c = 0; c < e.cubes().size(); c++) {
                    assertEquals(e.cubes().get(c), g.cubes().get(c), name + "/" + e.name() + " cube " + c);
                }
                assertEquals(e, g, name + "/" + e.name());
            }
            assertEquals(expected, back.model(), name);
            assertEquals(geo, BedrockGeo.write(name, back.model()), name + " : second export identique");
        }
    }

    @Test
    void glowHiddenBonesAndCubeNamesComeBackThroughTheExtension() {
        Bone body = new Bone("body", "", new Vec3(0, 12, 0), Vec3.ZERO, false, true,
                List.of(Cube.box("torse", new Vec3(-4, 12, -2), new Vec3(8, 12, 4), 0, 0, 0)));
        Bone eyes = new Bone("eyes", "body", new Vec3(0, 24, 0), Vec3.ZERO, true, true,
                List.of(Cube.box("oeil_g", new Vec3(-3, 26, -3), new Vec3(2, 1, 1), 0, 0, 16),
                        Cube.box("cube", new Vec3(1, 26, -3), new Vec3(2, 1, 1), 0, 6, 16)));
        Bone ghost = new Bone("ghost", "body", new Vec3(0, 12, 0), Vec3.ZERO, false, false, List.of());
        ModelDefinition model = new ModelDefinition(64, 32, List.of(body, eyes, ghost));
        String geo = BedrockGeo.write("lumineux", model);
        assertTrue(geo.contains("\"" + BedrockGeo.EXTRA + "\""), geo);
        ModelDefinition back = BedrockGeo.read(geo).model();
        assertEquals(model, back);
        assertTrue(back.bone("eyes").glow());
        assertFalse(back.bone("ghost").visible());
        assertEquals("oeil_g", back.bone("eyes").cubes().get(0).name());
        assertEquals(geo, BedrockGeo.write("lumineux", back));
        // Section retirée ou incohérente : le modèle se lit quand même, sans ce qu'elle portait.
        ModelDefinition bare = BedrockGeo.read(geo.replace(BedrockGeo.EXTRA, "autre:section")).model();
        assertFalse(bare.bone("eyes").glow());
        assertEquals("cube", bare.bone("eyes").cubes().get(0).name());
        ModelDefinition odd = BedrockGeo.read(geo.replace("\"oeil_g\"", "\"Pas Valide\"")).model();
        assertEquals("cube", odd.bone("eyes").cubes().get(0).name());
        assertTrue(odd.bone("eyes").glow());
    }

    @Test
    void windowsReservedNamesAreNotModelIds() {
        for (String id : List.of("con", "prn", "aux", "nul", "com0", "com1", "com9", "lpt0", "lpt9")) {
            assertTrue(ModelLimits.reservedName(id), id);
            assertFalse(ModelLimits.custom(id), id);
            assertFalse(ModelLimits.usable(id), id);
            assertFalse(com.arcadia.dungeon.core.anim.AnimJson.validState(id), id);
        }
        assertTrue(ModelLimits.reservedName("COM1"));
        assertTrue(ModelLimits.reservedName("nul.x"));
        assertTrue(ModelLimits.reservedName("Aux.tar.gz"));
        assertTrue(ModelLimits.reservedName("con "));
        assertFalse(ModelLimits.custom("nul.x"), "un point n'est pas permis dans un identifiant");
        for (String id : List.of("console", "com", "com10", "lpt", "nul_", "auxiliaire", "icon", "comx")) {
            assertFalse(ModelLimits.reservedName(id), id);
            assertTrue(ModelLimits.custom(id), id);
        }
        assertFalse(ModelLimits.reservedName(null));
        assertTrue(com.arcadia.dungeon.core.anim.AnimJson.validState("attack1"));
    }

    @Test
    void faceUvRoundTripsAndBrokenFilesAreRefused() {
        ModelDefinition model = BedrockGeo.read(resource("hand.geo.json")).model();
        assertEquals(model, BedrockGeo.read(BedrockGeo.write("hand", model)).model());
        assertThrows(DataException.class, () -> BedrockGeo.read("{}"));
        assertThrows(DataException.class, () -> BedrockGeo.read("[1, 2]"));
        // Deux os parents l'un de l'autre.
        assertThrows(DataException.class, () -> BedrockGeo.read("{\"minecraft:geometry\": [{\"bones\": ["
                + "{\"name\": \"a\", \"parent\": \"b\"}, {\"name\": \"b\", \"parent\": \"a\"}]}]}"));
    }
}
