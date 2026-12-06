package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Donnée et classe Java compilée décrivent la même géométrie : la source de chaque {@code *Geometry.java} générée
 * est relue (os, parent, pose de repos, cubes, UV, gonflement, os lumineux) et comparée au modèle par défaut livré,
 * converti dans le repère du jeu par {@link GameSpace} (la conversion qu'emploie le client).
 */
class ModelParityTest {

    private static final Path SOURCES = Path.of(System.getProperty("arcadia.testSources"));
    private static final Path MODELS = Path.of(System.getProperty("arcadia.testModels"));
    private static final Pattern ID = Pattern.compile("art/blockbench/([a-z0-9_]+)\\.bbmodel");
    private static final Pattern PART = Pattern.compile("PartDefinition (\\w+) = ([\\w.()]+)\\.addOrReplaceChild\\(\"(\\w+)\","
            + " CubeListBuilder\\.create\\(\\)(.*?),\\s*PartPose\\.offsetAndRotation\\(([^)]*)\\)\\);", Pattern.DOTALL);
    private static final Pattern CUBE = Pattern.compile("\\.texOffs\\((\\d+), (\\d+)\\)\\.addBox\\(([-\\d.F, ]+?)"
            + "(?:, new CubeDeformation\\(([-\\d.F]+)\\))?\\)");
    private static final Pattern GLOW = Pattern.compile("boolean\\[] GLOW = \\{([^}]*)}");
    private static final Pattern NAMES = Pattern.compile("String\\[] NAMES = \\{([^}]*)}");

    private record JavaCube(int u, int v, float[] box, float inflate) {}

    private record JavaPart(String name, String parent, float[] pose, List<JavaCube> cubes) {}

    private static float[] floats(String list) {
        String[] tokens = list.split(",");
        float[] out = new float[tokens.length];
        for (int i = 0; i < tokens.length; i++) {
            out[i] = Float.parseFloat(tokens[i].trim().replace("F", ""));
        }
        return out;
    }

    private static Map<String, Path> geometrySources() throws IOException {
        Map<String, Path> out = new HashMap<>();
        try (Stream<Path> stream = Files.walk(SOURCES.resolve("com/arcadia/dungeon/client"))) {
            for (Path file : stream.filter(p -> p.getFileName().toString().endsWith("Geometry.java")).toList()) {
                Matcher id = ID.matcher(Files.readString(file));
                if (id.find()) {
                    out.put(id.group(1), file);
                }
            }
        }
        return out;
    }

    @Test
    void dataAndCompiledClassDescribeTheSameGeometry() throws IOException {
        Map<String, Path> sources = geometrySources();
        int cubes = 0;
        for (String id : ModelLimits.IDS) {
            Path file = sources.get(id);
            assertNotNull(file, "classe de géométrie introuvable pour " + id);
            String java = Files.readString(file);
            ModelDefinition model = ModelJson.parse(Files.readAllBytes(MODELS.resolve(id + ".json")));

            List<JavaPart> parts = new ArrayList<>();
            // Variable Java -> nom de l'os (deux gabarits de générateur : p_<os> ou <os> ; racine du maillage : vide).
            Map<String, String> boneOfVar = new HashMap<>();
            Matcher part = PART.matcher(java);
            while (part.find()) {
                String parent = boneOfVar.getOrDefault(part.group(2), "");
                List<JavaCube> list = new ArrayList<>();
                Matcher cube = CUBE.matcher(part.group(4));
                while (cube.find()) {
                    list.add(new JavaCube(Integer.parseInt(cube.group(1)), Integer.parseInt(cube.group(2)),
                            floats(cube.group(3)), cube.group(4) == null ? 0 : floats(cube.group(4))[0]));
                }
                assertEquals(count(part.group(4), ".addBox("), list.size(), id + " : cube Java non relu");
                parts.add(new JavaPart(part.group(3), parent, floats(part.group(5)), list));
                boneOfVar.put(part.group(1), part.group(3));
            }
            assertEquals(count(java, ".addOrReplaceChild("), parts.size(), id + " : os Java non relu");
            assertEquals(parts.size(), model.bones().size(), id + " : nombre d'os");

            Matcher names = NAMES.matcher(java);
            if (names.find()) {
                List<String> declared = new ArrayList<>();
                for (String n : names.group(1).split(",")) {
                    declared.add(n.trim().replace("\"", ""));
                }
                assertEquals(declared, model.boneNames(), id + " : ordre des os (NAMES)");
            }
            Matcher glow = GLOW.matcher(java);
            assertTrue(glow.find(), id + " : GLOW absent");
            String[] flags = glow.group(1).split(",");

            for (int i = 0; i < parts.size(); i++) {
                JavaPart expected = parts.get(i);
                Bone bone = model.bones().get(i);
                String where = id + "/" + bone.name();
                assertEquals(expected.name(), bone.name(), where + " : nom");
                assertEquals(expected.parent(), bone.parent(), where + " : parent");
                assertEquals(Boolean.parseBoolean(flags[i].trim()), bone.glow(), where + " : lumineux");
                assertTrue(bone.visible(), where + " : visible");
                Vec3 parentPivot = bone.parent().isEmpty() ? GameSpace.ROOT_PARENT
                        : model.bone(bone.parent()).pivot();
                GameSpace.Pose pose = GameSpace.pose(bone.pivot(), bone.rotation(), parentPivot);
                float[] p = expected.pose();
                near(p[0], pose.x(), where);
                near(p[1], pose.y(), where);
                near(p[2], pose.z(), where);
                nearAngle(p[3], pose.rx(), where);
                nearAngle(p[4], pose.ry(), where);
                nearAngle(p[5], pose.rz(), where);
                assertEquals(expected.cubes().size(), bone.cubes().size(), where + " : nombre de cubes");
                for (int c = 0; c < bone.cubes().size(); c++) {
                    Cube cube = bone.cubes().get(c);
                    JavaCube jc = expected.cubes().get(c);
                    String at = where + "/" + cube.name();
                    assertTrue(cube.boxUv() && !cube.rotated() && !cube.mirror(), at + " : UV boîte simple");
                    assertEquals(jc.u(), cube.boxU(), at + " : u");
                    assertEquals(jc.v(), cube.boxV(), at + " : v");
                    GameSpace.Box box = GameSpace.box(cube, bone.pivot());
                    near(jc.box()[0], box.x(), at);
                    near(jc.box()[1], box.y(), at);
                    near(jc.box()[2], box.z(), at);
                    near(jc.box()[3], box.w(), at);
                    near(jc.box()[4], box.h(), at);
                    near(jc.box()[5], box.d(), at);
                    near(jc.inflate(), (float) cube.inflate(), at);
                    cubes++;
                }
            }
        }
        assertTrue(cubes > 1800, "cubes comparés : " + cubes);
    }

    private static int count(String text, String token) {
        int count = 0;
        for (int at = text.indexOf(token); at >= 0; at = text.indexOf(token, at + 1)) {
            count++;
        }
        return count;
    }

    /** Un angle vaut le même à un tour près : les données ramènent les degrés dans (-180, 180]. */
    private static void nearAngle(float expected, float actual, String where) {
        double turn = 2 * Math.PI;
        double diff = ((expected - actual) % turn + turn) % turn;
        assertEquals(0, Math.min(diff, turn - diff), 1.0E-3, where);
    }

    /** Les générateurs arrondissent à quatre décimales. */
    private static void near(float expected, float actual, String where) {
        assertEquals(expected, actual, 1.0E-4F, where);
    }
}
