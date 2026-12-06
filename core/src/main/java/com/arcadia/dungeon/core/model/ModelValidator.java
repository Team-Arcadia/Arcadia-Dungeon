package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Validation d'un modèle : bornes (os, cubes, texture), noms, arbre sans cycle (parent déclaré avant l'enfant),
 * nombres finis et bornés, UV dans la texture. Renvoie la liste des problèmes (vide : modèle valide), au plus
 * {@value #MAX_PROBLEMS} pour qu'un fichier hostile ne fabrique pas un rapport géant.
 */
public final class ModelValidator {

    public static final int MAX_PROBLEMS = 16;

    private ModelValidator() {}

    public static boolean valid(ModelDefinition model) {
        return problems(model).isEmpty();
    }

    public static List<String> problems(ModelDefinition model) {
        List<String> out = new ArrayList<>();
        int w = model.textureWidth();
        int h = model.textureHeight();
        if (w < 1 || h < 1 || w > ModelLimits.MAX_TEXTURE || h > ModelLimits.MAX_TEXTURE) {
            add(out, Problem.of("texture_range", w, h, ModelLimits.MAX_TEXTURE));
        }
        if (model.bones().isEmpty()) {
            add(out, Problem.of("model_no_bone"));
        }
        if (model.bones().size() > ModelLimits.MAX_BONES) {
            add(out, Problem.of("bone_count", model.bones().size(), ModelLimits.MAX_BONES));
            return out;
        }
        if (model.cubeCount() > ModelLimits.MAX_CUBES) {
            add(out, Problem.of("cube_count", model.cubeCount(), ModelLimits.MAX_CUBES));
            return out;
        }
        Set<String> seen = new HashSet<>();
        for (Bone bone : model.bones()) {
            String name = bone.name();
            if (!ModelLimits.validName(name)) {
                add(out, Problem.of("bone_name_invalid", clip(name)));
                continue;
            }
            if (!bone.parent().isEmpty() && !seen.contains(bone.parent())) {
                // Parent inconnu, déclaré après l'enfant ou l'os lui-même : cela couvre aussi les cycles.
                add(out, Problem.of("bone_parent_missing", name, clip(bone.parent())));
            }
            if (!seen.add(name)) {
                add(out, Problem.of("bone_duplicate", name));
            }
            if (!bounded(bone.pivot())) {
                add(out, Problem.of("bone_pivot_range", name));
            }
            if (!bounded(bone.rotation())) {
                add(out, Problem.of("bone_rotation_range", name));
            }
            for (Cube cube : bone.cubes()) {
                cube(out, name, cube, w, h);
            }
            if (out.size() >= MAX_PROBLEMS) {
                break;
            }
        }
        return out;
    }

    private static void cube(List<String> out, String bone, Cube cube, int w, int h) {
        String name = clip(cube.name());
        if (!ModelLimits.validName(cube.name())) {
            add(out, Problem.of("cube_name_invalid", bone, name));
        }
        Vec3 s = cube.size();
        if (!bounded(cube.from()) || !bounded(s) || !bounded(cube.pivot()) || !bounded(cube.rotation())
                || !Double.isFinite(cube.inflate()) || Math.abs(cube.inflate()) > 16) {
            add(out, Problem.of("cube_number_range", name, bone));
            return;
        }
        if (s.x() < 0 || s.y() < 0 || s.z() < 0) {
            add(out, Problem.of("cube_size_negative", name, bone));
        }
        if (cube.boxUv()) {
            if (!cube.faces().isEmpty()) {
                add(out, Problem.of("cube_uv_both", name, bone));
            }
            // Même emprise que le dépliage (côtés arrondis au pixel supérieur) : un cube de 0,5 px prend 1 px.
            int[] extent = UvLayout.boxExtent(cube);
            if ((long) cube.boxU() + extent[0] > w || (long) cube.boxV() + extent[1] > h) {
                add(out, Problem.of("cube_box_uv_outside", name, bone));
            }
        } else {
            if (cube.boxU() != -1 || cube.boxV() != -1) {
                add(out, Problem.of("cube_box_uv_negative", name, bone));
            }
            for (FaceUv uv : cube.faces().values()) {
                if (!inside(uv.u0(), w) || !inside(uv.u1(), w) || !inside(uv.v0(), h) || !inside(uv.v1(), h)) {
                    add(out, Problem.of("cube_face_uv_outside", name, bone));
                    break;
                }
                if (uv.rotation() != 0 && uv.rotation() != 90 && uv.rotation() != 180 && uv.rotation() != 270) {
                    add(out, Problem.of("cube_uv_rotation", name, bone));
                    break;
                }
            }
        }
    }

    private static boolean inside(double v, int max) {
        return Double.isFinite(v) && v >= 0 && v <= max;
    }

    private static boolean bounded(Vec3 v) {
        return v != null && v.isFinite() && Math.abs(v.x()) <= ModelLimits.MAX_COORD
                && Math.abs(v.y()) <= ModelLimits.MAX_COORD && Math.abs(v.z()) <= ModelLimits.MAX_COORD;
    }

    private static String clip(String text) {
        if (text == null) {
            return "-";
        }
        return text.length() > 32 ? text.substring(0, 32) + "…" : text;
    }

    private static void add(List<String> out, String problem) {
        if (out.size() < MAX_PROBLEMS) {
            out.add(problem);
        }
    }
}
