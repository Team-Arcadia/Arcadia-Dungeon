package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.atelier.AtelierUv;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.ModelValidator;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;

import static com.arcadia.dungeon.client.mcp.McpKit.angles;
import static com.arcadia.dungeon.client.mcp.McpKit.array;
import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.number;
import static com.arcadia.dungeon.client.mcp.McpKit.string;
import static com.arcadia.dungeon.client.mcp.McpKit.vec;

/**
 * Outils de l'Atelier sur l'arbre du modèle : os et cubes ajoutés, modifiés, déplacés, supprimés. Un changement qui
 * rend le modèle invalide est défait aussitôt et refusé.
 */
final class AtelierTreeTools {

    private AtelierTreeTools() {}

    /**
     * Remplace les os du document en une étape d'annulation ; si le résultat n'est pas un modèle valide, l'étape
     * est défaite et l'outil échoue avec les problèmes trouvés.
     */
    static void apply(AtelierDoc doc, List<Bone> bones, Sel select) {
        ModelDefinition next = new ModelDefinition(doc.width(), doc.height(), bones);
        List<String> problems = ModelValidator.problems(next);
        if (!problems.isEmpty()) {
            throw fail("Refused, the model would be invalid: " + String.join("; ", problems.subList(0,
                    Math.min(4, problems.size()))));
        }
        doc.label("MCP");
        try {
            doc.replace(next, doc.pixels());
        } finally {
            doc.label("");
        }
        if (select != null) {
            doc.select(select, false);
        }
    }

    static String freeName(ModelDefinition model, String base, String bone) {
        for (int n = 1; n < 10_000; n++) {
            String name = n == 1 ? base : base + n;
            boolean taken = false;
            for (Bone b : model.bones()) {
                if (bone == null) {
                    taken |= b.name().equals(name);
                } else if (b.name().equals(bone)) {
                    for (Cube c : b.cubes()) {
                        taken |= c.name().equals(name);
                    }
                }
            }
            if (!taken) {
                return name;
            }
        }
        throw fail("No free name.");
    }

    static McpResult addBone(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        ModelDefinition model = doc.model();
        String parent = string(args, "parent", "");
        Bone p = parent.isEmpty() ? null : model.bone(parent);
        if (!parent.isEmpty() && p == null) {
            throw fail("Unknown parent bone '" + parent + "'.");
        }
        String name = string(args, "name", "");
        if (name.isEmpty()) {
            name = freeName(model, "bone", null);
        } else if (model.bone(name) != null) {
            throw fail("A bone named '" + name + "' already exists.");
        }
        List<Bone> bones = new ArrayList<>(model.bones());
        bones.add(new Bone(name, parent, vec(args, "pivot", p == null ? Vec3.ZERO : p.pivot()),
                angles(args, "rotation", Vec3.ZERO), false, true, List.of()));
        apply(doc, order(bones), new Sel(name, -1));
        return McpResult.json(AtelierTools.tree(screen));
    }

    static McpResult addCube(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        ModelDefinition model = doc.model();
        String into = args.get("bone").getAsString();
        Bone target = model.bone(into);
        if (target == null) {
            throw fail("Unknown bone '" + into + "'. Read atelier_tree for the bone names.");
        }
        String name = string(args, "name", "");
        if (name.isEmpty()) {
            name = freeName(model, "cube", into);
        }
        Vec3 size = vec(args, "size", new Vec3(2, 2, 2));
        Vec3 pivot = target.pivot();
        Vec3 from = vec(args, "from", new Vec3(pivot.x() - size.x() / 2, pivot.y(), pivot.z() - size.z() / 2));
        int[] uv = args.has("uv") ? new int[] {args.getAsJsonArray("uv").get(0).getAsInt(),
                args.getAsJsonArray("uv").get(1).getAsInt()} : AtelierUv.free(model, size.x(), size.y(), size.z());
        Cube cube = Cube.box(name, from, size, number(args, "inflate", 0), uv[0], uv[1]);
        List<Bone> bones = new ArrayList<>();
        int index = 0;
        for (Bone bone : model.bones()) {
            if (bone.name().equals(into)) {
                List<Cube> cubes = new ArrayList<>(bone.cubes());
                cubes.add(cube);
                index = cubes.size() - 1;
                bone = new Bone(bone.name(), bone.parent(), bone.pivot(), bone.rotation(), bone.glow(),
                        bone.visible(), cubes);
            }
            bones.add(bone);
        }
        apply(doc, bones, new Sel(into, index));
        JsonObject out = new JsonObject();
        out.addProperty("bone", into);
        out.addProperty("cube", index);
        out.addProperty("name", name);
        out.add("from", array(from));
        out.add("size", array(size));
        JsonArray at = new JsonArray();
        at.add(uv[0]);
        at.add(uv[1]);
        out.add("uv", at);
        out.addProperty("cube_count", doc.model().cubeCount());
        return McpResult.json(out);
    }

    static McpResult edit(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        Sel sel = McpKit.sel(doc, args);
        ModelDefinition model = doc.model();
        String renamed = string(args, "name", null);
        List<Bone> bones = new ArrayList<>();
        if (sel.cube() >= 0) {
            for (String key : new String[] {"parent", "visible", "glow"}) {
                if (args.has(key)) {
                    throw fail("'" + key + "' is a bone field; omit 'cube' to edit the bone.");
                }
            }
            UnaryOperator<Cube> change = c -> {
                boolean turned = args.has("rotation") || args.has("pivot");
                int u = c.boxU(), v = c.boxV();
                if (args.has("uv")) {
                    if (!c.boxUv()) {
                        throw fail("This cube uses per-face UV; its UV cannot be set as a box origin.");
                    }
                    u = args.getAsJsonArray("uv").get(0).getAsInt();
                    v = args.getAsJsonArray("uv").get(1).getAsInt();
                }
                return new Cube(renamed == null ? c.name() : renamed, vec(args, "from", c.from()),
                        vec(args, "size", c.size()), number(args, "inflate", c.inflate()),
                        turned ? vec(args, "pivot", c.pivot()) : c.pivot(), angles(args, "rotation", c.rotation()),
                        flag(args, "mirror", c.mirror()), u, v, c.faces());
            };
            for (Bone bone : model.bones()) {
                if (bone.name().equals(sel.bone())) {
                    List<Cube> cubes = new ArrayList<>(bone.cubes());
                    cubes.set(sel.cube(), change.apply(cubes.get(sel.cube())));
                    bone = new Bone(bone.name(), bone.parent(), bone.pivot(), bone.rotation(), bone.glow(),
                            bone.visible(), cubes);
                }
                bones.add(bone);
            }
            apply(doc, bones, sel);
        } else {
            for (String key : new String[] {"from", "size", "inflate", "uv", "mirror"}) {
                if (args.has(key)) {
                    throw fail("'" + key + "' is a cube field; give the 'cube' index.");
                }
            }
            String name = renamed == null ? sel.bone() : renamed;
            if (!name.equals(sel.bone()) && model.bone(name) != null) {
                throw fail("A bone named '" + name + "' already exists.");
            }
            String parent = string(args, "parent", null);
            if (parent != null && !parent.isEmpty()) {
                if (model.bone(parent) == null) {
                    throw fail("Unknown parent bone '" + parent + "'.");
                }
                for (String up = parent; !up.isEmpty(); up = model.bone(up).parent()) {
                    if (up.equals(sel.bone())) {
                        throw fail("A bone cannot be moved under itself or one of its children.");
                    }
                }
            }
            for (Bone bone : model.bones()) {
                if (bone.name().equals(sel.bone())) {
                    bone = new Bone(name, parent == null ? bone.parent() : parent, vec(args, "pivot", bone.pivot()),
                            angles(args, "rotation", bone.rotation()), flag(args, "glow", bone.glow()),
                            flag(args, "visible", bone.visible()), bone.cubes());
                } else if (bone.parent().equals(sel.bone())) {
                    bone = new Bone(bone.name(), name, bone.pivot(), bone.rotation(), bone.glow(), bone.visible(),
                            bone.cubes());
                }
                bones.add(bone);
            }
            apply(doc, order(bones), new Sel(name, -1));
        }
        return McpResult.json(AtelierTools.tree(screen));
    }

    /** Parents avant enfants, ordre d'origine gardé entre frères (comme l'éditeur). */
    static List<Bone> order(List<Bone> bones) {
        List<Bone> out = new ArrayList<>();
        place(bones, "", out, 0);
        return out.size() == bones.size() ? out : bones;
    }

    static void place(List<Bone> bones, String parent, List<Bone> out, int depth) {
        if (depth > ModelLimits.MAX_BONES) {
            return;
        }
        for (Bone bone : bones) {
            if (bone.parent().equals(parent)) {
                out.add(bone);
                place(bones, bone.name(), out, depth + 1);
            }
        }
    }

    static McpResult move(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        Sel sel = McpKit.sel(doc, args);
        Vec3 offset = vec(args, "offset", Vec3.ZERO);
        doc.select(sel, false);
        doc.label("MCP");
        doc.push();
        doc.label("");
        doc.transform(0, offset.x(), offset.y(), offset.z());
        rollbackIfInvalid(doc);
        return McpResult.json(AtelierTools.tree(screen));
    }

    static void rollbackIfInvalid(AtelierDoc doc) {
        List<String> problems = ModelValidator.problems(doc.model());
        if (!problems.isEmpty()) {
            doc.undo();
            throw fail("Refused and undone, the model would be invalid: " + String.join("; ",
                    problems.subList(0, Math.min(4, problems.size()))));
        }
    }

    static McpResult delete(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierDoc doc = screen.doc();
        Sel sel = McpKit.sel(doc, args);
        doc.select(sel, false);
        doc.label("MCP");
        try {
            doc.delete();
        } finally {
            doc.label("");
        }
        return McpResult.json(AtelierTools.tree(screen));
    }
}
