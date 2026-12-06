package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Lecture et écriture d'un modèle au format du mod ({@code schema_version} {@value ModelLimits#SCHEMA_VERSION}).
 * La lecture refuse tout ce qui sort du contrat ({@link DataException}) et valide le résultat ; l'écriture produit
 * un texte stable (un cube par ligne), relu à l'identique.
 */
public final class ModelJson {

    private ModelJson() {}

    /** Lit et valide ; {@link DataException} si le texte est trop gros, illisible ou invalide. */
    public static ModelDefinition parse(byte[] utf8) {
        if (utf8 == null || utf8.length > ModelLimits.MAX_JSON_BYTES) {
            throw new DataException(Problem.of("model_too_large", ModelLimits.MAX_JSON_BYTES));
        }
        return parse(new String(utf8, StandardCharsets.UTF_8));
    }

    public static ModelDefinition parse(String text) {
        ModelDefinition model = read(text);
        List<String> problems = ModelValidator.problems(model);
        if (!problems.isEmpty()) {
            // Tous les refus codés ; le message porte le premier.
            throw new DataException(problems);
        }
        return model;
    }

    /** Lit sans valider les bornes du modèle (la structure du JSON est vérifiée). */
    public static ModelDefinition read(String text) {
        JsonObject root;
        try {
            JsonElement element = JsonParser.parseString(text);
            if (!element.isJsonObject()) {
                throw new DataException(Problem.of("model_object_expected"));
            }
            root = element.getAsJsonObject();
        } catch (DataException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            throw new DataException(Problem.of("model_json_unreadable"));
        }
        try {
            int version = integer(root, "schema_version");
            if (version != ModelLimits.SCHEMA_VERSION) {
                throw new DataException(Problem.of("model_schema_unsupported", version));
            }
            JsonObject texture = object(root.get("texture"), "texture");
            JsonArray bones = array(root.get("bones"), "bones");
            if (bones.size() > ModelLimits.MAX_BONES) {
                throw new DataException(Problem.of("model_too_many_bones"));
            }
            List<Bone> out = new ArrayList<>(bones.size());
            int cubes = 0;
            for (JsonElement b : bones) {
                JsonObject bone = object(b, "bone");
                JsonArray list = bone.has("cubes") ? array(bone.get("cubes"), "cubes") : new JsonArray();
                cubes += list.size();
                if (cubes > ModelLimits.MAX_CUBES) {
                    throw new DataException(Problem.of("model_too_many_cubes"));
                }
                List<Cube> cubeList = new ArrayList<>(list.size());
                for (JsonElement c : list) {
                    cubeList.add(cube(object(c, "cube")));
                }
                out.add(new Bone(string(bone, "name"), bone.has("parent") ? string(bone, "parent") : "",
                        vec(bone, "pivot"), vec(bone, "rotation").wrapped(), bool(bone, "glow", false),
                        bool(bone, "visible", true), cubeList));
            }
            return new ModelDefinition(integer(texture, "width"), integer(texture, "height"), out);
        } catch (DataException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new DataException(Problem.of("model_field_type"));
        }
    }

    private static Cube cube(JsonObject c) {
        int u = -1;
        int v = -1;
        Map<Face, FaceUv> faces = new EnumMap<>(Face.class);
        if (c.has("uv")) {
            JsonArray uv = array(c.get("uv"), "uv");
            if (uv.size() != 2) {
                throw new DataException(Problem.of("model_box_uv_pair"));
            }
            u = whole(uv.get(0));
            v = whole(uv.get(1));
            if (u < 0 || v < 0) {
                throw new DataException(Problem.of("model_box_uv_negative"));
            }
        } else if (c.has("faces")) {
            JsonObject map = object(c.get("faces"), "faces");
            for (Map.Entry<String, JsonElement> entry : map.entrySet()) {
                Face face = Face.byId(entry.getKey());
                if (face == null) {
                    throw new DataException(Problem.of("model_face_unknown"));
                }
                JsonObject f = object(entry.getValue(), "face");
                JsonArray uv = array(f.get("uv"), "uv");
                if (uv.size() != 4) {
                    throw new DataException(Problem.of("model_face_uv_four"));
                }
                faces.put(face, new FaceUv(uv.get(0).getAsDouble(), uv.get(1).getAsDouble(),
                        uv.get(2).getAsDouble(), uv.get(3).getAsDouble(),
                        f.has("rotation") ? whole(f.get("rotation")) : 0));
            }
        }
        return new Cube(string(c, "name"), vec(c, "from"), vec(c, "size"),
                c.has("inflate") ? c.get("inflate").getAsDouble() : 0, vec(c, "pivot"), vec(c, "rotation").wrapped(),
                bool(c, "mirror", false), u, v, faces);
    }

    private static JsonObject object(JsonElement element, String what) {
        if (element == null || !element.isJsonObject()) {
            throw new DataException(Problem.of("model_field_malformed", what));
        }
        return element.getAsJsonObject();
    }

    private static JsonArray array(JsonElement element, String what) {
        if (element == null || !element.isJsonArray()) {
            throw new DataException(Problem.of("model_field_malformed", what));
        }
        return element.getAsJsonArray();
    }

    private static String string(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new DataException(Problem.of("model_field_malformed", name));
        }
        String text = element.getAsString();
        if (text.length() > ModelLimits.MAX_NAME) {
            throw new DataException(Problem.of("model_field_long", name));
        }
        return text;
    }

    private static int integer(JsonObject object, String name) {
        JsonElement element = object.get(name);
        if (element == null) {
            throw new DataException(Problem.of("model_field_missing", name));
        }
        return whole(element);
    }

    private static int whole(JsonElement element) {
        double value = element.getAsDouble();
        if (value != Math.rint(value) || Math.abs(value) > 1_000_000) {
            throw new DataException(Problem.of("model_integer_expected"));
        }
        return (int) value;
    }

    private static boolean bool(JsonObject object, String name, boolean fallback) {
        return object.has(name) ? object.get(name).getAsBoolean() : fallback;
    }

    /** Vecteur {@code [x, y, z]} ; absent : zéro. */
    private static Vec3 vec(JsonObject object, String name) {
        if (!object.has(name)) {
            return Vec3.ZERO;
        }
        JsonArray a = array(object.get(name), name);
        if (a.size() != 3) {
            throw new DataException(Problem.of("model_field_three", name));
        }
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    // ---------------------------------------------------------------- écriture

    public static byte[] bytes(ModelDefinition model) {
        return write(model).getBytes(StandardCharsets.UTF_8);
    }

    /** Comme {@link #bytes(ModelDefinition)}, avec le nom affiché du modèle (champ {@code name}, facultatif). */
    public static byte[] bytes(ModelDefinition model, String label) {
        return write(model, label).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * Nom affiché porté par le JSON d'un modèle (champ {@code name} de la racine), vide s'il n'y en a pas ou si le
     * texte est illisible. Le nom est nettoyé ({@link ModelLimits#cleanLabel}).
     */
    public static String label(byte[] utf8) {
        if (utf8 == null || utf8.length == 0 || utf8.length > ModelLimits.MAX_JSON_BYTES) {
            return "";
        }
        try {
            JsonElement element = JsonParser.parseString(new String(utf8, StandardCharsets.UTF_8));
            JsonElement name = element.isJsonObject() ? element.getAsJsonObject().get("name") : null;
            return name != null && name.isJsonPrimitive() ? ModelLimits.cleanLabel(name.getAsString()) : "";
        } catch (RuntimeException | StackOverflowError e) {
            return "";
        }
    }

    public static String write(ModelDefinition model) {
        return write(model, "");
    }

    public static String write(ModelDefinition model, String label) {
        StringBuilder s = new StringBuilder(4096);
        String clean = ModelLimits.cleanLabel(label);
        s.append("{\n  \"schema_version\": ").append(ModelLimits.SCHEMA_VERSION)
                .append(clean.isEmpty() ? "" : ",\n  \"name\": \"" + clean + "\"")
                .append(",\n  \"texture\": {\"width\": ")
                .append(model.textureWidth()).append(", \"height\": ").append(model.textureHeight())
                .append("},\n  \"bones\": [");
        boolean firstBone = true;
        for (Bone bone : model.bones()) {
            s.append(firstBone ? "\n" : ",\n");
            firstBone = false;
            s.append("    {\"name\": ").append(quote(bone.name())).append(", \"parent\": ")
                    .append(quote(bone.parent())).append(", \"pivot\": ");
            vec(s, bone.pivot());
            s.append(", \"rotation\": ");
            vec(s, bone.rotation());
            s.append(", \"glow\": ").append(bone.glow()).append(", \"visible\": ").append(bone.visible())
                    .append(", \"cubes\": [");
            boolean firstCube = true;
            for (Cube cube : bone.cubes()) {
                s.append(firstCube ? "\n" : ",\n");
                firstCube = false;
                cube(s, cube);
            }
            s.append(bone.cubes().isEmpty() ? "]}" : "\n    ]}");
        }
        s.append("\n  ]\n}\n");
        return s.toString();
    }

    private static void cube(StringBuilder s, Cube cube) {
        s.append("      {\"name\": ").append(quote(cube.name())).append(", \"from\": ");
        vec(s, cube.from());
        s.append(", \"size\": ");
        vec(s, cube.size());
        if (cube.inflate() != 0) {
            s.append(", \"inflate\": ");
            number(s, cube.inflate());
        }
        if (cube.rotated() || !cube.pivot().isZero()) {
            s.append(", \"pivot\": ");
            vec(s, cube.pivot());
            s.append(", \"rotation\": ");
            vec(s, cube.rotation());
        }
        if (cube.mirror()) {
            s.append(", \"mirror\": true");
        }
        if (cube.boxUv()) {
            s.append(", \"uv\": [").append(cube.boxU()).append(", ").append(cube.boxV()).append(']');
        } else {
            s.append(", \"faces\": {");
            boolean first = true;
            for (Map.Entry<Face, FaceUv> entry : cube.faces().entrySet()) {
                FaceUv uv = entry.getValue();
                s.append(first ? "" : ", ").append('"').append(entry.getKey().id()).append("\": {\"uv\": [");
                first = false;
                number(s, uv.u0());
                s.append(", ");
                number(s, uv.v0());
                s.append(", ");
                number(s, uv.u1());
                s.append(", ");
                number(s, uv.v1());
                s.append(']');
                if (uv.rotation() != 0) {
                    s.append(", \"rotation\": ").append(uv.rotation());
                }
                s.append('}');
            }
            s.append('}');
        }
        s.append('}');
    }

    private static void vec(StringBuilder s, Vec3 v) {
        s.append('[');
        number(s, v.x());
        s.append(", ");
        number(s, v.y());
        s.append(", ");
        number(s, v.z());
        s.append(']');
    }

    /** Nombre sans décimale inutile ; l'écriture de {@code double} de Java est relue à l'identique. */
    static void number(StringBuilder s, double value) {
        if (!Double.isFinite(value)) {
            s.append('0');
        } else if (value == Math.rint(value) && Math.abs(value) < 1e15) {
            s.append((long) value);
        } else {
            s.append(value);
        }
    }

    private static String quote(String text) {
        StringBuilder s = new StringBuilder(text.length() + 2).append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '"' || c == '\\') {
                s.append('\\').append(c);
            } else if (c < 0x20) {
                s.append(String.format("\\u%04x", (int) c));
            } else {
                s.append(c);
            }
        }
        return s.append('"').toString();
    }
}
