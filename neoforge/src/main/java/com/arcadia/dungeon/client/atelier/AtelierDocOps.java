package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.arcadia.dungeon.core.model.ModelLimits;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Calculs purs du document de l'Atelier : à partir d'un modèle (immuable), d'une sélection et des os verrouillés,
 * rendent la nouvelle liste d'os. {@link AtelierDoc} garde l'état (modèle courant, annulation, sélection) et pose le
 * résultat ; rien ici ne modifie quoi que ce soit.
 */
final class AtelierDocOps {

    private AtelierDocOps() {}

    static Bone with(Bone b, List<Cube> cubes) {
        return new Bone(b.name(), b.parent(), b.pivot(), b.rotation(), b.glow(), b.visible(), cubes);
    }

    private static Vec3 add(Vec3 v, double x, double y, double z) {
        return new Vec3(v.x() + x, v.y() + y, v.z() + z);
    }

    static double clamp(double v) {
        return Math.max(-ModelLimits.MAX_COORD, Math.min(ModelLimits.MAX_COORD, v));
    }

    /** Vrai si {@code bone} est {@code ancestor} ou l'un de ses descendants. */
    static boolean descends(ModelDefinition model, String bone, String ancestor) {
        for (int guard = 0; guard < 300 && bone != null && !bone.isEmpty(); guard++) {
            if (bone.equals(ancestor)) {
                return true;
            }
            Bone b = model.bone(bone);
            bone = b == null ? null : b.parent();
        }
        return false;
    }

    /** Nom libre pour un os du modèle, ou pour un cube de l'os {@code inBone}. */
    static String freeName(ModelDefinition model, String base, boolean boneName, String inBone) {
        String clean = ModelLimits.cleanName(base, boneName ? "bone" : "cube");
        for (int i = 1; i < 4000; i++) {
            String name = i == 1 ? clean : clean.substring(0, Math.min(clean.length(), ModelLimits.MAX_NAME - 5)) + "_" + i;
            boolean taken = false;
            if (boneName) {
                taken = model.bone(name) != null;
            } else {
                Bone bone = model.bone(inBone);
                for (Cube cube : bone == null ? List.<Cube>of() : bone.cubes()) {
                    taken |= cube.name().equals(name);
                }
            }
            if (!taken) {
                return name;
            }
        }
        return clean;
    }

    /** Centre de la sélection (pivot d'un os, milieu d'un cube), en pixels du modèle. */
    static double[] center(ModelDefinition model, Set<Sel> selection) {
        double x = 0, y = 0, z = 0;
        int n = 0;
        for (Sel sel : selection) {
            Bone bone = model.bone(sel.bone());
            Cube cube = bone == null || sel.cube() < 0 || sel.cube() >= bone.cubes().size() ? null
                    : bone.cubes().get(sel.cube());
            if (cube != null) {
                x += cube.from().x() + cube.size().x() / 2;
                y += cube.from().y() + cube.size().y() / 2;
                z += cube.from().z() + cube.size().z() / 2;
                n++;
            } else if (bone != null) {
                x += bone.pivot().x();
                y += bone.pivot().y();
                z += bone.pivot().z();
                n++;
            }
        }
        return n == 0 ? new double[] {0, 12, 0} : new double[] {x / n, y / n, z / n};
    }

    /** Parents avant enfants (exigé par le format), ordre d'origine gardé entre frères. */
    static List<Bone> order(List<Bone> bones) {
        List<Bone> out = new ArrayList<>();
        place(bones, "", out, 0);
        return out.size() == bones.size() ? out : bones;
    }

    private static void place(List<Bone> bones, String parent, List<Bone> out, int depth) {
        if (depth > 256) {
            return;
        }
        for (Bone bone : bones) {
            if (bone.parent().equals(parent)) {
                out.add(bone);
                place(bones, bone.name(), out, depth + 1);
            }
        }
    }

    /** Pivot d'un cube : le sien s'il tourne déjà, sinon son centre. */
    static Vec3 pivotOf(Cube c) {
        return c.rotated() || !c.pivot().isZero() ? c.pivot()
                : new Vec3(c.from().x() + c.size().x() / 2, c.from().y() + c.size().y() / 2,
                c.from().z() + c.size().z() / 2);
    }

    /**
     * Valeur numérique d'un élément : le cube {@code c} s'il existe, sinon l'os {@code b}. {@code field} : 0
     * position, 1 taille, 2 rotation, 3 pivot, 4 gonflement ; {@code axis} 0 à 2.
     */
    static double value(Bone b, Cube c, int field, int axis) {
        Vec3 v;
        if (c != null) {
            if (field == 4) {
                return c.inflate();
            }
            v = field == 0 ? c.from() : field == 1 ? c.size() : field == 2 ? c.rotation() : AtelierDocOps.pivotOf(c);
        } else if (b != null) {
            v = field == 2 ? b.rotation() : field == 1 || field == 4 ? Vec3.ZERO : b.pivot();
        } else {
            return 0;
        }
        return axis == 0 ? v.x() : axis == 1 ? v.y() : v.z();
    }

    /** Applique {@code f} à chaque cube choisi (les os choisis : à tous leurs cubes si {@code wholeBones}). */
    static List<Bone> mapSelected(ModelDefinition model, Set<Sel> selection, Set<String> locked, boolean wholeBones,
                                  UnaryOperator<Cube> f) {
        List<Bone> out = new ArrayList<>();
        for (Bone bone : model.bones()) {
            if (locked.contains(bone.name())) {
                out.add(bone);
                continue;
            }
            boolean whole = wholeBones && selection.contains(new Sel(bone.name(), -1));
            List<Cube> cubes = new ArrayList<>(bone.cubes());
            boolean changed = false;
            for (int i = 0; i < cubes.size(); i++) {
                if (whole || selection.contains(new Sel(bone.name(), i))) {
                    cubes.set(i, f.apply(cubes.get(i)));
                    changed = true;
                }
            }
            out.add(changed ? with(bone, cubes) : bone);
        }
        return out;
    }

    /**
     * Déplacement appliqué à la sélection. {@code mode} : 0 déplacer (os : pivot, cubes et descendants), 1
     * redimensionner, 2 tourner les cubes choisis (degrés ; les os tournent par {@link #rotateBones}), 3 pivot seul.
     */
    static List<Bone> transform(ModelDefinition model, Set<Sel> selection, Set<String> locked, int mode, double dx,
                                double dy, double dz) {
        if (mode == 1) {
            return mapSelected(model, selection, locked, true, c -> new Cube(c.name(), c.from(),
                    new Vec3(Math.max(0, c.size().x() + dx), Math.max(0, c.size().y() + dy),
                            Math.max(0, c.size().z() + dz)), c.inflate(), c.pivot(), c.rotation(), c.mirror(),
                    c.boxU(), c.boxV(), c.faces()));
        }
        if (mode != 0 && mode != 3) {
            return mapSelected(model, selection, locked, false, c -> new Cube(c.name(), c.from(), c.size(),
                    c.inflate(), pivotOf(c), add(c.rotation(), dx, dy, dz), c.mirror(), c.boxU(), c.boxV(), c.faces()));
        }
        Set<String> moved = new LinkedHashSet<>();
        for (Bone bone : model.bones()) {
            for (Sel sel : selection) {
                if (sel.cube() < 0 && (mode == 0 ? descends(model, bone.name(), sel.bone())
                        : bone.name().equals(sel.bone())) && !locked.contains(bone.name())) {
                    moved.add(bone.name());
                }
            }
        }
        List<Bone> out = new ArrayList<>();
        for (Bone bone : model.bones()) {
            boolean whole = moved.contains(bone.name());
            List<Cube> cubes = new ArrayList<>(bone.cubes());
            boolean changed = whole;
            for (int i = 0; i < cubes.size(); i++) {
                boolean chosen = selection.contains(new Sel(bone.name(), i)) && !locked.contains(bone.name());
                Cube c = cubes.get(i);
                if (mode == 0 && (whole || chosen)) {
                    cubes.set(i, new Cube(c.name(), add(c.from(), dx, dy, dz), c.size(), c.inflate(),
                            c.rotated() ? add(c.pivot(), dx, dy, dz) : c.pivot(), c.rotation(), c.mirror(),
                            c.boxU(), c.boxV(), c.faces()));
                    changed = true;
                } else if (mode == 3 && chosen) {
                    cubes.set(i, new Cube(c.name(), c.from(), c.size(), c.inflate(), add(pivotOf(c), dx, dy, dz),
                            c.rotation(), c.mirror(), c.boxU(), c.boxV(), c.faces()));
                    changed = true;
                }
            }
            out.add(!changed ? bone : new Bone(bone.name(), bone.parent(),
                    whole ? add(bone.pivot(), dx, dy, dz) : bone.pivot(), bone.rotation(), bone.glow(),
                    bone.visible(), cubes));
        }
        return out;
    }

    /** Rotation (degrés) ajoutée aux os choisis et non verrouillés. */
    static List<Bone> rotateBones(ModelDefinition model, Set<Sel> selection, Set<String> locked, double dx, double dy,
                                  double dz) {
        List<Bone> out = new ArrayList<>();
        for (Bone b : model.bones()) {
            out.add(!selection.contains(new Sel(b.name(), -1)) || locked.contains(b.name()) ? b
                    : new Bone(b.name(), b.parent(), b.pivot(), add(b.rotation(), dx, dy, dz), b.glow(), b.visible(),
                    b.cubes()));
        }
        return out;
    }

    private static String twin(String name) {
        return name.endsWith("_r") ? name.substring(0, name.length() - 2) + "_l"
                : name.endsWith("_l") ? name.substring(0, name.length() - 2) + "_r" : null;
    }

    private static Vec3 flip(Vec3 v) {
        return new Vec3(-v.x(), v.y(), v.z());
    }

    /**
     * Symétrie X : l'os {@code name} ({@code *_r} ou {@code *_l}) impose sa pose et la forme de ses cubes à son
     * jumeau (les cubes de même rang gardent leur nom et leur UV). {@code null} s'il n'y a rien à faire.
     */
    static List<Bone> mirror(ModelDefinition model, String name, Set<String> locked) {
        Bone source = model.bone(name);
        String other = twin(name);
        if (source == null || other == null || model.bone(other) == null || locked.contains(other)) {
            return null;
        }
        List<Bone> out = new ArrayList<>();
        for (Bone bone : model.bones()) {
            if (!bone.name().equals(other)) {
                out.add(bone);
                continue;
            }
            List<Cube> cubes = new ArrayList<>(bone.cubes());
            for (int i = 0; i < Math.min(cubes.size(), source.cubes().size()); i++) {
                Cube s = source.cubes().get(i);
                Cube c = cubes.get(i);
                cubes.set(i, new Cube(c.name(), new Vec3(-(s.from().x() + s.size().x()), s.from().y(), s.from().z()),
                        s.size(), s.inflate(), flip(s.pivot()),
                        new Vec3(s.rotation().x(), -s.rotation().y(), -s.rotation().z()), c.mirror(), c.boxU(),
                        c.boxV(), c.faces()));
            }
            out.add(new Bone(bone.name(), bone.parent(), flip(source.pivot()),
                    new Vec3(source.rotation().x(), -source.rotation().y(), -source.rotation().z()), bone.glow(),
                    bone.visible(), cubes));
        }
        return out;
    }
}
