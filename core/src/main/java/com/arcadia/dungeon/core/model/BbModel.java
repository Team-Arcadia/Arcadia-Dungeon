package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Passerelle avec le format de fichier {@code .bbmodel} (JSON) : lecture de l'arbre ({@code outliner}), des cubes
 * ({@code elements} : UV boîte ou par face, gonflement, rotation propre), de la première texture embarquée en
 * base64 ; écriture d'un fichier au gabarit « entité moddée » que le modélisateur rouvre. Seul le format de fichier
 * est repris ; aucun code tiers. Convention du dépôt : un groupe de couleur {@value #GLOW_COLOR} est un os lumineux.
 * Les cubes hors de tout groupe vont dans un os {@code root} ajouté ; les éléments qui ne sont pas des cubes sont
 * ignorés ; les noms sont ramenés à {@code [a-z0-9_]} et rendus uniques pour les os.
 */
public final class BbModel {

    public static final int GLOW_COLOR = 4;
    /** Octets d'un fichier lu au plus (texture embarquée comprise). */
    public static final int MAX_FILE_BYTES = 4 * 1024 * 1024;
    private static final String PNG_PREFIX = "data:image/png;base64,";
    private static final int MAX_DEPTH = 64;

    /** Modèle lu, sa texture PNG ({@code null} si le fichier n'en embarque pas) et son nom. */
    public record Imported(String name, ModelDefinition model, byte[] texture) {}

    private BbModel() {}

    public static Imported read(byte[] utf8) {
        if (utf8 == null || utf8.length > MAX_FILE_BYTES) {
            throw new DataException(Problem.of("bb_too_large", MAX_FILE_BYTES));
        }
        return read(new String(utf8, StandardCharsets.UTF_8));
    }

    /** Lit un fichier ; {@link DataException} s'il est illisible. Le modèle rendu n'est pas validé. */
    public static Imported read(String text) {
        try {
            JsonElement parsed = JsonParser.parseString(text);
            if (!parsed.isJsonObject()) {
                throw new DataException(Problem.of("bb_object_expected"));
            }
            return read(parsed.getAsJsonObject());
        } catch (DataException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            throw new DataException(Problem.of("bb_unreadable"));
        }
    }

    private static Imported read(JsonObject root) {
        JsonObject meta = root.has("meta") && root.get("meta").isJsonObject() ? root.getAsJsonObject("meta")
                : new JsonObject();
        boolean boxDefault = meta.has("box_uv") && meta.get("box_uv").getAsBoolean();
        int width = 16;
        int height = 16;
        if (root.has("resolution") && root.get("resolution").isJsonObject()) {
            JsonObject res = root.getAsJsonObject("resolution");
            width = res.has("width") ? (int) res.get("width").getAsDouble() : 16;
            height = res.has("height") ? (int) res.get("height").getAsDouble() : 16;
        }
        // Cubes par uuid, dans l'ordre du fichier.
        Map<String, Cube> cubes = new LinkedHashMap<>();
        int anonymous = 0;
        if (root.has("elements") && root.get("elements").isJsonArray()) {
            JsonArray elements = root.getAsJsonArray("elements");
            if (elements.size() > ModelLimits.MAX_CUBES * 2) {
                throw new DataException(Problem.of("bb_too_many_elements"));
            }
            for (JsonElement e : elements) {
                if (!e.isJsonObject()) {
                    continue;
                }
                JsonObject element = e.getAsJsonObject();
                if (element.has("type") && !"cube".equals(element.get("type").getAsString())) {
                    continue;
                }
                String uuid = element.has("uuid") ? element.get("uuid").getAsString() : "anonyme-" + anonymous++;
                cubes.put(uuid, cube(element, boxDefault));
            }
        }
        List<Bone> bones = new ArrayList<>();
        Set<String> names = new HashSet<>();
        Set<String> used = new HashSet<>();
        List<Cube> loose = new ArrayList<>();
        // Depuis le format 5.0, les groupes sont écrits à part (« groups ») et l'arbre ne porte plus que leur
        // identifiant et leurs enfants : on les retrouve par uuid.
        Map<String, JsonObject> groups = new HashMap<>();
        if (root.has("groups") && root.get("groups").isJsonArray()) {
            JsonArray list = root.getAsJsonArray("groups");
            if (list.size() > ModelLimits.MAX_BONES * 2) {
                throw new DataException(Problem.of("bb_too_many_groups"));
            }
            for (JsonElement g : list) {
                if (g.isJsonObject() && g.getAsJsonObject().has("uuid")) {
                    groups.put(g.getAsJsonObject().get("uuid").getAsString(), g.getAsJsonObject());
                }
            }
        }
        if (root.has("outliner") && root.get("outliner").isJsonArray()) {
            for (JsonElement node : root.getAsJsonArray("outliner")) {
                if (node.isJsonObject()) {
                    group(node.getAsJsonObject(), "", cubes, groups, bones, names, used, 0);
                } else if (node.isJsonPrimitive() && cubes.containsKey(node.getAsString())
                        && used.add(node.getAsString())) {
                    loose.add(cubes.get(node.getAsString()));
                }
            }
        }
        for (Map.Entry<String, Cube> entry : cubes.entrySet()) {
            if (!used.contains(entry.getKey())) {
                loose.add(entry.getValue());
            }
        }
        if (!loose.isEmpty()) {
            bones.add(0, new Bone(unique("root", names), "", Vec3.ZERO, Vec3.ZERO, false, true, loose));
        }
        byte[] texture = null;
        if (root.has("textures") && root.get("textures").isJsonArray()) {
            for (JsonElement t : root.getAsJsonArray("textures")) {
                if (t.isJsonObject() && t.getAsJsonObject().has("source")) {
                    String source = t.getAsJsonObject().get("source").getAsString();
                    if (source.startsWith(PNG_PREFIX)) {
                        // Base64 d'au plus MAX_PNG_BYTES : au-delà, rien n'est décodé.
                        if (source.length() - PNG_PREFIX.length() <= (ModelLimits.MAX_PNG_BYTES + 2) / 3 * 4) {
                            byte[] png = Base64.getDecoder().decode(source.substring(PNG_PREFIX.length()));
                            // Dimensions lues dans l'en-tête, avant tout décodage de l'image : une texture trop
                            // grande (ou qui n'est pas un PNG) est laissée de côté, le modèle reste importé.
                            texture = ModelLimits.pngSize(png) == null ? null : png;
                        }
                        break;
                    }
                }
            }
        }
        String name = root.has("name") && root.get("name").isJsonPrimitive() ? root.get("name").getAsString() : "";
        return new Imported(ModelLimits.cleanName(name, "modele"), new ModelDefinition(width, height, bones), texture);
    }

    private static void group(JsonObject node, String parent, Map<String, Cube> cubes,
                              Map<String, JsonObject> groups, List<Bone> bones, Set<String> names, Set<String> used,
                              int depth) {
        if (depth > MAX_DEPTH || bones.size() > ModelLimits.MAX_BONES) {
            throw new DataException(Problem.of("bb_tree_too_deep"));
        }
        // Format 5.0 : les réglages du groupe sont dans « groups » ; avant, dans le nœud de l'arbre lui-même.
        JsonObject apart = node.has("uuid") && node.get("uuid").isJsonPrimitive()
                ? groups.get(node.get("uuid").getAsString()) : null;
        JsonObject group = apart != null && !node.has("name") ? apart : node;
        String name = unique(ModelLimits.cleanName(text(group, "name"), "os"), names);
        List<Cube> own = new ArrayList<>();
        int slot = bones.size();
        bones.add(null);
        boolean glow = group.has("color") && group.get("color").isJsonPrimitive()
                && group.get("color").getAsDouble() == GLOW_COLOR;
        boolean visible = !group.has("visibility") || group.get("visibility").getAsBoolean();
        if (node.has("children") && node.get("children").isJsonArray()) {
            for (JsonElement child : node.getAsJsonArray("children")) {
                if (child.isJsonObject()) {
                    group(child.getAsJsonObject(), name, cubes, groups, bones, names, used, depth + 1);
                } else if (child.isJsonPrimitive() && cubes.containsKey(child.getAsString())
                        && used.add(child.getAsString())) {
                    own.add(cubes.get(child.getAsString()));
                }
            }
        }
        bones.set(slot, new Bone(name, parent, vec(group, "origin"), vec(group, "rotation").wrapped(), glow, visible, own));
    }

    private static Cube cube(JsonObject e, boolean boxDefault) {
        Vec3 from = vec(e, "from");
        Vec3 to = vec(e, "to");
        Vec3 size = new Vec3(round(to.x() - from.x()), round(to.y() - from.y()), round(to.z() - from.z()));
        boolean box = e.has("box_uv") ? e.get("box_uv").getAsBoolean() : boxDefault;
        int u = -1;
        int v = -1;
        Map<Face, FaceUv> faces = new EnumMap<>(Face.class);
        if (box) {
            Vec3 offset = e.has("uv_offset") ? vec2(e.getAsJsonArray("uv_offset")) : Vec3.ZERO;
            u = Math.max(0, (int) offset.x());
            v = Math.max(0, (int) offset.y());
        } else if (e.has("faces") && e.get("faces").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : e.getAsJsonObject("faces").entrySet()) {
                Face face = Face.byId(entry.getKey());
                if (face == null || !entry.getValue().isJsonObject()) {
                    continue;
                }
                JsonObject f = entry.getValue().getAsJsonObject();
                if (!f.has("uv") || !f.get("uv").isJsonArray() || f.getAsJsonArray("uv").size() != 4
                        || !f.has("texture") || f.get("texture").isJsonNull()) {
                    continue;
                }
                JsonArray uv = f.getAsJsonArray("uv");
                int rotation = f.has("rotation") ? (int) f.get("rotation").getAsDouble() : 0;
                faces.put(face, new FaceUv(uv.get(0).getAsDouble(), uv.get(1).getAsDouble(),
                        uv.get(2).getAsDouble(), uv.get(3).getAsDouble(), rotation));
            }
        }
        Vec3 rotation = vec(e, "rotation").wrapped();
        return new Cube(ModelLimits.cleanName(text(e, "name"), "cube"), from, size,
                e.has("inflate") ? e.get("inflate").getAsDouble() : 0, rotation.isZero() ? Vec3.ZERO : vec(e, "origin"),
                rotation, box && e.has("mirror_uv") && e.get("mirror_uv").getAsBoolean(), u, v, faces);
    }

    private static double round(double v) {
        return Math.rint(v * 1e6) / 1e6;
    }

    private static String text(JsonObject object, String name) {
        return object.has(name) && object.get(name).isJsonPrimitive() ? object.get(name).getAsString() : "";
    }

    private static Vec3 vec(JsonObject object, String name) {
        if (!object.has(name) || !object.get(name).isJsonArray() || object.getAsJsonArray(name).size() != 3) {
            return Vec3.ZERO;
        }
        JsonArray a = object.getAsJsonArray(name);
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    private static Vec3 vec2(JsonArray a) {
        return a.size() < 2 ? Vec3.ZERO : new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), 0);
    }

    private static String unique(String name, Set<String> names) {
        String candidate = name;
        for (int i = 2; !names.add(candidate); i++) {
            String suffix = "_" + i;
            candidate = name.substring(0, Math.min(name.length(), ModelLimits.MAX_NAME - suffix.length())) + suffix;
        }
        return candidate;
    }

    // ---------------------------------------------------------------- écriture

    /** Écrit un {@code .bbmodel} (gabarit entité moddée) ; {@code texture} : PNG embarqué, ou {@code null}. */
    public static String write(String name, ModelDefinition model, byte[] texture) {
        boolean allBox = true;
        for (Bone bone : model.bones()) {
            for (Cube cube : bone.cubes()) {
                allBox &= cube.boxUv();
            }
        }
        JsonObject root = new JsonObject();
        JsonObject meta = new JsonObject();
        meta.addProperty("format_version", "4.10");
        meta.addProperty("model_format", "modded_entity");
        meta.addProperty("box_uv", allBox);
        root.add("meta", meta);
        root.addProperty("name", name);
        root.addProperty("model_identifier", name);
        root.addProperty("modded_entity_version", "Official 1.17+");
        root.addProperty("modded_entity_flip_y", true);
        JsonObject resolution = new JsonObject();
        resolution.addProperty("width", model.textureWidth());
        resolution.addProperty("height", model.textureHeight());
        root.add("resolution", resolution);
        JsonArray elements = new JsonArray();
        Map<String, JsonObject> groups = new HashMap<>();
        JsonArray outliner = new JsonArray();
        for (Bone bone : model.bones()) {
            JsonObject group = new JsonObject();
            group.addProperty("name", bone.name());
            group.add("origin", array(bone.pivot()));
            group.addProperty("color", bone.glow() ? GLOW_COLOR : 0);
            group.add("rotation", array(bone.rotation()));
            group.addProperty("uuid", uuid(name, "bone", bone.name()));
            group.addProperty("export", true);
            group.addProperty("mirror_uv", false);
            group.addProperty("isOpen", true);
            group.addProperty("locked", false);
            group.addProperty("visibility", bone.visible());
            group.addProperty("autouv", 0);
            JsonArray children = new JsonArray();
            int index = 0;
            for (Cube cube : bone.cubes()) {
                String id = uuid(name, "cube", bone.name(), Integer.toString(index++));
                elements.add(element(cube, bone, id, texture != null));
                children.add(id);
            }
            group.add("children", children);
            groups.put(bone.name(), group);
            JsonObject parent = groups.get(bone.parent());
            if (parent == null) {
                outliner.add(group);
            } else {
                parent.getAsJsonArray("children").add(group);
            }
        }
        root.add("elements", elements);
        root.add("outliner", outliner);
        JsonArray textures = new JsonArray();
        if (texture != null) {
            JsonObject t = new JsonObject();
            t.addProperty("path", "");
            t.addProperty("name", name + ".png");
            t.addProperty("folder", "entity");
            t.addProperty("namespace", "arcadia_dungeon");
            t.addProperty("id", "0");
            t.addProperty("width", model.textureWidth());
            t.addProperty("height", model.textureHeight());
            t.addProperty("uv_width", model.textureWidth());
            t.addProperty("uv_height", model.textureHeight());
            t.addProperty("particle", false);
            t.addProperty("render_mode", "default");
            t.addProperty("render_sides", "auto");
            t.addProperty("frame_time", 1);
            t.addProperty("frame_order_type", "loop");
            t.addProperty("frame_order", "");
            t.addProperty("frame_interpolate", false);
            t.addProperty("visible", true);
            t.addProperty("internal", true);
            t.addProperty("saved", true);
            t.addProperty("uuid", uuid(name, "texture"));
            t.addProperty("source", PNG_PREFIX + Base64.getEncoder().encodeToString(texture));
            textures.add(t);
        }
        root.add("textures", textures);
        root.add("animations", new JsonArray());
        return new Gson().toJson(root) + "\n";
    }

    private static JsonObject element(Cube cube, Bone bone, String id, boolean textured) {
        JsonObject e = new JsonObject();
        Vec3 f = cube.from();
        Vec3 s = cube.size();
        e.addProperty("name", cube.name());
        e.addProperty("box_uv", cube.boxUv());
        e.addProperty("rescale", false);
        e.addProperty("locked", false);
        e.addProperty("render_order", "default");
        e.addProperty("allow_mirror_modeling", true);
        e.add("from", array(f));
        e.add("to", array(new Vec3(round(f.x() + s.x()), round(f.y() + s.y()), round(f.z() + s.z()))));
        e.addProperty("autouv", 0);
        e.addProperty("color", bone.glow() ? GLOW_COLOR : 1);
        e.addProperty("inflate", number(cube.inflate()));
        e.add("origin", array(cube.rotated() ? cube.pivot() : bone.pivot()));
        e.add("rotation", array(cube.rotation()));
        if (cube.mirror()) {
            e.addProperty("mirror_uv", true);
        }
        JsonObject faces = new JsonObject();
        if (cube.boxUv()) {
            JsonArray offset = new JsonArray();
            offset.add(cube.boxU());
            offset.add(cube.boxV());
            e.add("uv_offset", offset);
            double u = cube.boxU();
            double v = cube.boxV();
            double w = Math.floor(s.x());
            double h = Math.floor(s.y());
            double d = Math.floor(s.z());
            faces.add("north", face(u + d, v + d, w, h, 0, textured));
            faces.add("east", face(u, v + d, d, h, 0, textured));
            faces.add("south", face(u + 2 * d + w, v + d, w, h, 0, textured));
            faces.add("west", face(u + d + w, v + d, d, h, 0, textured));
            faces.add("up", face(u + d, v, w, d, 0, textured));
            faces.add("down", face(u + d + w, v, w, d, 0, textured));
        } else {
            for (Face face : Face.values()) {
                FaceUv uv = cube.faces().get(face);
                if (uv == null) {
                    JsonObject none = face(0, 0, 0, 0, 0, false);
                    faces.add(face.id(), none);
                } else {
                    // Une face décrite garde une texture (0) même sans image embarquée, pour être relue.
                    faces.add(face.id(), face(uv.u0(), uv.v0(), uv.u1() - uv.u0(), uv.v1() - uv.v0(),
                            uv.rotation(), true));
                }
            }
        }
        e.add("faces", faces);
        e.addProperty("type", "cube");
        e.addProperty("uuid", id);
        return e;
    }

    private static JsonObject face(double u, double v, double w, double h, int rotation, boolean textured) {
        JsonObject face = new JsonObject();
        JsonArray uv = new JsonArray();
        uv.add(number(u));
        uv.add(number(v));
        uv.add(number(u + w));
        uv.add(number(v + h));
        face.add("uv", uv);
        if (rotation != 0) {
            face.addProperty("rotation", rotation);
        }
        if (textured) {
            face.addProperty("texture", 0);
        } else {
            face.add("texture", JsonNull.INSTANCE);
        }
        return face;
    }

    private static JsonArray array(Vec3 v) {
        JsonArray a = new JsonArray();
        a.add(number(v.x()));
        a.add(number(v.y()));
        a.add(number(v.z()));
        return a;
    }

    /** Entier quand le nombre est entier (le fichier reste lisible), décimal sinon. */
    private static Number number(double value) {
        if (value == Math.rint(value) && Math.abs(value) < 1e15) {
            return (long) value;
        }
        return value;
    }

    private static String uuid(String... parts) {
        return UUID.nameUUIDFromBytes(String.join("/", parts).getBytes(StandardCharsets.UTF_8)).toString();
    }
}
