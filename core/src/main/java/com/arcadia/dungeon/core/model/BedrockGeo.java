package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Passerelle de la géométrie Bedrock ({@code .geo.json}), écrite d'après la documentation publique du format ;
 * aucun code tiers repris. Écriture en {@code format_version} 1.12.0 ({@code minecraft:geometry}) ; lecture de ce
 * format et de l'ancien 1.8.0 ({@code geometry.<nom>} à la racine, {@code texturewidth}/{@code textureheight}).
 *
 * <p>Repère : celui de l'atelier avec l'axe x retourné. Pivot {@code (-x, y, z)} ; rotation {@code (-x, -y, z)} ;
 * coin d'un cube {@code (-(x + largeur), y, z)}. La même conversion sert dans les deux sens. UV boîte ({@code uv}
 * à deux nombres, {@code mirror}) ou par face ({@code uv}/{@code uv_size}, {@code uv_rotation}). Ce que le format
 * n'a pas (os lumineux, os cachés, noms de cubes) est écrit dans la section {@value #EXTRA} de la géométrie, que
 * Bedrock ignore, et relu à l'import. Les éléments autres que des cubes (locators, poly_mesh, texture_meshes) sont
 * ignorés.
 */
public final class BedrockGeo {

    public static final String FORMAT_VERSION = "1.12.0";
    public static final int MAX_FILE_BYTES = 4 * 1024 * 1024;
    /** Section d'extension du mod dans la géométrie : {@code glow}, {@code hidden} (noms d'os), {@code cubes}. */
    public static final String EXTRA = "arcadia_dungeon:extra";

    private BedrockGeo() {}

    // ---------------------------------------------------------------- écriture

    /** Le fichier de géométrie du modèle, d'identifiant {@code geometry.<nom>}. */
    public static String write(String name, ModelDefinition model) {
        JsonObject root = new JsonObject();
        root.addProperty("format_version", FORMAT_VERSION);
        JsonObject geometry = new JsonObject();
        JsonObject description = new JsonObject();
        description.addProperty("identifier", "geometry." + name);
        description.addProperty("texture_width", model.textureWidth());
        description.addProperty("texture_height", model.textureHeight());
        double reach = 8;
        double top = 16;
        for (Bone bone : model.bones()) {
            for (Cube cube : bone.cubes()) {
                reach = Math.max(reach, Math.max(Math.abs(cube.from().x()), Math.abs(cube.from().x() + cube.size().x())));
                reach = Math.max(reach, Math.max(Math.abs(cube.from().z()), Math.abs(cube.from().z() + cube.size().z())));
                top = Math.max(top, cube.from().y() + cube.size().y());
            }
        }
        double height = Math.ceil(top / 16 * 2) / 2 + 0.5;
        description.addProperty("visible_bounds_width", Math.ceil(reach / 16 * 2) + 1);
        description.addProperty("visible_bounds_height", height);
        JsonArray offset = new JsonArray();
        offset.add(0);
        offset.add(height / 2);
        offset.add(0);
        description.add("visible_bounds_offset", offset);
        geometry.add("description", description);
        JsonArray bones = new JsonArray();
        for (Bone bone : model.bones()) {
            JsonObject b = new JsonObject();
            b.addProperty("name", bone.name());
            if (!bone.parent().isEmpty()) {
                b.addProperty("parent", bone.parent());
            }
            b.add("pivot", array(-bone.pivot().x(), bone.pivot().y(), bone.pivot().z()));
            if (!bone.rotation().isZero()) {
                b.add("rotation", array(-bone.rotation().x(), -bone.rotation().y(), bone.rotation().z()));
            }
            if (!bone.cubes().isEmpty()) {
                JsonArray cubes = new JsonArray();
                for (Cube cube : bone.cubes()) {
                    cubes.add(cube(cube));
                }
                b.add("cubes", cubes);
            }
            bones.add(b);
        }
        geometry.add("bones", bones);
        JsonObject extra = extra(model);
        if (extra.size() > 1) {
            geometry.add(EXTRA, extra);
        }
        JsonArray list = new JsonArray();
        list.add(geometry);
        root.add("minecraft:geometry", list);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    /** Ce que le format ne porte pas : os lumineux, os cachés, noms de cubes autres que « cube ». */
    private static JsonObject extra(ModelDefinition model) {
        JsonObject extra = new JsonObject();
        extra.addProperty("version", 1);
        JsonArray glow = new JsonArray();
        JsonArray hidden = new JsonArray();
        JsonObject names = new JsonObject();
        for (Bone bone : model.bones()) {
            if (bone.glow()) {
                glow.add(bone.name());
            }
            if (!bone.visible()) {
                hidden.add(bone.name());
            }
            JsonArray own = new JsonArray();
            boolean named = false;
            for (Cube cube : bone.cubes()) {
                own.add(cube.name());
                named |= !"cube".equals(cube.name());
            }
            if (named) {
                names.add(bone.name(), own);
            }
        }
        if (glow.size() > 0) {
            extra.add("glow", glow);
        }
        if (hidden.size() > 0) {
            extra.add("hidden", hidden);
        }
        if (names.size() > 0) {
            extra.add("cubes", names);
        }
        return extra;
    }

    /** Remet sur les os lus ce que la section d'extension décrit ; une entrée incohérente est ignorée. */
    private static List<Bone> restore(JsonObject geometry, List<Bone> bones) {
        if (!geometry.has(EXTRA) || !geometry.get(EXTRA).isJsonObject()) {
            return bones;
        }
        JsonObject extra = geometry.getAsJsonObject(EXTRA);
        Set<String> glow = names(extra, "glow");
        Set<String> hidden = names(extra, "hidden");
        JsonObject cubes = extra.has("cubes") && extra.get("cubes").isJsonObject() ? extra.getAsJsonObject("cubes")
                : new JsonObject();
        List<Bone> out = new ArrayList<>();
        for (Bone bone : bones) {
            List<Cube> own = bone.cubes();
            JsonElement named = cubes.get(bone.name());
            if (named != null && named.isJsonArray() && named.getAsJsonArray().size() == own.size()) {
                List<Cube> renamed = new ArrayList<>();
                for (int i = 0; i < own.size(); i++) {
                    Cube c = own.get(i);
                    JsonElement n = named.getAsJsonArray().get(i);
                    String name = n.isJsonPrimitive() && ModelLimits.validName(n.getAsString()) ? n.getAsString()
                            : c.name();
                    renamed.add(new Cube(name, c.from(), c.size(), c.inflate(), c.pivot(), c.rotation(), c.mirror(),
                            c.boxU(), c.boxV(), c.faces()));
                }
                own = renamed;
            }
            out.add(new Bone(bone.name(), bone.parent(), bone.pivot(), bone.rotation(), glow.contains(bone.name()),
                    !hidden.contains(bone.name()), own));
        }
        return out;
    }

    private static Set<String> names(JsonObject extra, String field) {
        Set<String> out = new HashSet<>();
        if (extra.has(field) && extra.get(field).isJsonArray()) {
            for (JsonElement e : extra.getAsJsonArray(field)) {
                if (out.size() < ModelLimits.MAX_BONES && e.isJsonPrimitive()) {
                    out.add(e.getAsString());
                }
            }
        }
        return out;
    }

    private static JsonObject cube(Cube cube) {
        JsonObject c = new JsonObject();
        Vec3 f = cube.from();
        Vec3 s = cube.size();
        c.add("origin", array(-(f.x() + s.x()), f.y(), f.z()));
        c.add("size", array(s.x(), s.y(), s.z()));
        if (cube.inflate() != 0) {
            c.addProperty("inflate", number(cube.inflate()));
        }
        if (cube.rotated()) {
            c.add("pivot", array(-cube.pivot().x(), cube.pivot().y(), cube.pivot().z()));
            c.add("rotation", array(-cube.rotation().x(), -cube.rotation().y(), cube.rotation().z()));
        }
        if (cube.boxUv()) {
            JsonArray uv = new JsonArray();
            uv.add(cube.boxU());
            uv.add(cube.boxV());
            c.add("uv", uv);
            if (cube.mirror()) {
                c.addProperty("mirror", true);
            }
        } else {
            JsonObject uv = new JsonObject();
            for (Map.Entry<Face, FaceUv> e : cube.faces().entrySet()) {
                FaceUv face = e.getValue();
                JsonObject o = new JsonObject();
                JsonArray at = new JsonArray();
                at.add(number(face.u0()));
                at.add(number(face.v0()));
                o.add("uv", at);
                JsonArray size = new JsonArray();
                size.add(number(face.u1() - face.u0()));
                size.add(number(face.v1() - face.v0()));
                o.add("uv_size", size);
                if (face.rotation() != 0) {
                    o.addProperty("uv_rotation", face.rotation());
                }
                uv.add(e.getKey().id(), o);
            }
            c.add("uv", uv);
        }
        return c;
    }

    private static JsonArray array(double x, double y, double z) {
        JsonArray a = new JsonArray();
        a.add(number(x));
        a.add(number(y));
        a.add(number(z));
        return a;
    }

    /** Six décimales, zéro sans signe, entier écrit sans virgule. */
    private static Number number(double v) {
        double r = Math.rint(v * 1e6) / 1e6;
        if (r == 0) {
            return 0;
        }
        return r == Math.rint(r) && Math.abs(r) < 1e9 ? (Number) (long) r : (Number) r;
    }

    // ---------------------------------------------------------------- lecture

    /** Résultat d'une lecture : nom ramené à {@code [a-z0-9_]} et modèle (à passer au validateur). */
    public record Imported(String name, ModelDefinition model) {}

    public static Imported read(byte[] utf8) {
        if (utf8.length > MAX_FILE_BYTES) {
            throw new DataException(Problem.of("geo_too_large"));
        }
        return read(new String(utf8, java.nio.charset.StandardCharsets.UTF_8));
    }

    /** Lit la première géométrie du fichier. */
    public static Imported read(String text) {
        try {
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            JsonObject geometry = null;
            String identifier = "";
            int width = 64;
            int height = 64;
            if (root.has("minecraft:geometry") && root.get("minecraft:geometry").isJsonArray()
                    && root.getAsJsonArray("minecraft:geometry").size() > 0) {
                geometry = root.getAsJsonArray("minecraft:geometry").get(0).getAsJsonObject();
                if (geometry.has("description")) {
                    JsonObject d = geometry.getAsJsonObject("description");
                    identifier = d.has("identifier") ? d.get("identifier").getAsString() : "";
                    width = d.has("texture_width") ? (int) d.get("texture_width").getAsDouble() : width;
                    height = d.has("texture_height") ? (int) d.get("texture_height").getAsDouble() : height;
                }
            } else {
                // Ancien format : « geometry.<nom> » (ou « geometry.<nom>:geometry.<parent> ») à la racine.
                for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                    if (e.getKey().startsWith("geometry.") && e.getValue().isJsonObject()) {
                        geometry = e.getValue().getAsJsonObject();
                        identifier = e.getKey().indexOf(':') < 0 ? e.getKey()
                                : e.getKey().substring(0, e.getKey().indexOf(':'));
                        width = geometry.has("texturewidth") ? (int) geometry.get("texturewidth").getAsDouble() : width;
                        height = geometry.has("textureheight") ? (int) geometry.get("textureheight").getAsDouble()
                                : height;
                        break;
                    }
                }
            }
            if (geometry == null) {
                throw new DataException(Problem.of("geo_none"));
            }
            String name = identifier.startsWith("geometry.") ? identifier.substring("geometry.".length()) : identifier;
            return new Imported(ModelLimits.cleanName(name, "modele"),
                    new ModelDefinition(width, height, restore(geometry, bones(geometry))));
        } catch (DataException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            throw new DataException(Problem.of("geo_unreadable"));
        }
    }

    /** Os bruts du fichier : nom d'origine, parent d'origine, os construit sans parent. */
    private record Raw(String name, String parent, JsonObject json) {}

    private static List<Bone> bones(JsonObject geometry) {
        List<Raw> raws = new ArrayList<>();
        if (geometry.has("bones") && geometry.get("bones").isJsonArray()) {
            JsonArray list = geometry.getAsJsonArray("bones");
            if (list.size() > ModelLimits.MAX_BONES) {
                throw new DataException(Problem.of("geo_too_many_bones"));
            }
            for (JsonElement e : list) {
                JsonObject b = e.getAsJsonObject();
                raws.add(new Raw(b.has("name") ? b.get("name").getAsString() : "", b.has("parent")
                        ? b.get("parent").getAsString() : "", b));
            }
        }
        // Noms nettoyés et uniques ; les parents suivent le renommage.
        Map<String, String> renamed = new HashMap<>();
        Set<String> names = new HashSet<>();
        List<String> clean = new ArrayList<>();
        for (Raw raw : raws) {
            String base = ModelLimits.cleanName(raw.name(), "os");
            String name = base;
            for (int n = 2; !names.add(name); n++) {
                String suffix = "_" + n;
                name = (base.length() + suffix.length() > ModelLimits.MAX_NAME
                        ? base.substring(0, ModelLimits.MAX_NAME - suffix.length()) : base) + suffix;
            }
            clean.add(name);
            renamed.putIfAbsent(raw.name(), name);
        }
        // Un parent est toujours déclaré avant ses enfants : tri par profondeur, ordre du fichier gardé sinon.
        Map<String, Bone> built = new LinkedHashMap<>();
        int cubes = 0;
        boolean progress = true;
        boolean[] done = new boolean[raws.size()];
        while (progress) {
            progress = false;
            for (int i = 0; i < raws.size(); i++) {
                if (done[i]) {
                    continue;
                }
                Raw raw = raws.get(i);
                String parent = renamed.getOrDefault(raw.parent(), "");
                if (raw.parent().isEmpty() || !renamed.containsKey(raw.parent()) || parent.equals(clean.get(i))) {
                    parent = "";
                } else if (!built.containsKey(parent)) {
                    continue;
                }
                List<Cube> own = new ArrayList<>();
                JsonObject b = raw.json();
                if (b.has("cubes") && b.get("cubes").isJsonArray()) {
                    for (JsonElement c : b.getAsJsonArray("cubes")) {
                        if (++cubes > ModelLimits.MAX_CUBES) {
                            throw new DataException(Problem.of("geo_too_many_cubes"));
                        }
                        own.add(cube(c.getAsJsonObject(), b.has("mirror") && b.get("mirror").getAsBoolean(),
                                b.has("inflate") ? b.get("inflate").getAsDouble() : 0));
                    }
                }
                Vec3 pivot = vec(b, "pivot");
                Vec3 rotation = vec(b, b.has("rotation") ? "rotation" : "bind_pose_rotation");
                built.put(clean.get(i), new Bone(clean.get(i), parent, new Vec3(-pivot.x(), pivot.y(), pivot.z()),
                        new Vec3(-rotation.x(), -rotation.y(), rotation.z()), false, true, own));
                done[i] = true;
                progress = true;
            }
        }
        if (built.size() != raws.size()) {
            throw new DataException(Problem.of("geo_bone_cycle"));
        }
        return new ArrayList<>(built.values());
    }

    private static Cube cube(JsonObject c, boolean boneMirror, double boneInflate) {
        Vec3 origin = vec(c, "origin");
        Vec3 size = vec(c, "size");
        // Six décimales : la somme ne laisse pas de bruit binaire dans le coin (3,4 et non 3,4000000000000004).
        Vec3 from = new Vec3(Math.rint(-(origin.x() + size.x()) * 1e6) / 1e6, origin.y(), origin.z());
        Vec3 rotation = vec(c, "rotation");
        Vec3 pivot = vec(c, "pivot");
        boolean rotated = !rotation.isZero();
        int u = -1;
        int v = -1;
        boolean mirror = false;
        Map<Face, FaceUv> faces = new EnumMap<>(Face.class);
        if (c.has("uv") && c.get("uv").isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : c.getAsJsonObject("uv").entrySet()) {
                Face face = Face.byId(e.getKey());
                if (face == null || !e.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject o = e.getValue().getAsJsonObject();
                if (!o.has("uv") || o.getAsJsonArray("uv").size() != 2) {
                    continue;
                }
                double u0 = o.getAsJsonArray("uv").get(0).getAsDouble();
                double v0 = o.getAsJsonArray("uv").get(1).getAsDouble();
                // Sans taille écrite, le format prend celle de la face du cube ; on la demande explicite.
                if (!o.has("uv_size") || o.getAsJsonArray("uv_size").size() != 2) {
                    continue;
                }
                double w = o.getAsJsonArray("uv_size").get(0).getAsDouble();
                double h = o.getAsJsonArray("uv_size").get(1).getAsDouble();
                int turn = o.has("uv_rotation") ? (int) o.get("uv_rotation").getAsDouble() : 0;
                faces.put(face, new FaceUv(u0, v0, u0 + w, v0 + h, turn));
            }
        } else {
            JsonArray uv = c.has("uv") && c.get("uv").isJsonArray() ? c.getAsJsonArray("uv") : null;
            u = uv != null && uv.size() == 2 ? (int) uv.get(0).getAsDouble() : 0;
            v = uv != null && uv.size() == 2 ? (int) uv.get(1).getAsDouble() : 0;
            mirror = c.has("mirror") ? c.get("mirror").getAsBoolean() : boneMirror;
        }
        return new Cube("cube", from, size, c.has("inflate") ? c.get("inflate").getAsDouble() : boneInflate,
                rotated ? new Vec3(-pivot.x(), pivot.y(), pivot.z()) : Vec3.ZERO,
                new Vec3(-rotation.x(), -rotation.y(), rotation.z()), mirror, u, v, faces);
    }

    private static Vec3 vec(JsonObject object, String name) {
        if (!object.has(name) || !object.get(name).isJsonArray() || object.getAsJsonArray(name).size() != 3) {
            return Vec3.ZERO;
        }
        JsonArray a = object.getAsJsonArray(name);
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }
}
