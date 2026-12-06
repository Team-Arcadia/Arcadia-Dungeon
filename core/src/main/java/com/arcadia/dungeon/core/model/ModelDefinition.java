package com.arcadia.dungeon.core.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Modèle en données : taille de texture et liste d'os, chacun avec ses cubes. Repère de l'atelier (celui d'un
 * modélisateur à cubes) : unités en pixels (16 par bloc), y vers le haut, face du modèle vers -z ; pivots et coins
 * des cubes absolus (pas relatifs à l'os parent) ; rotations en degrés. Un os racine a un parent vide ; un parent
 * est toujours déclaré avant ses enfants. La conversion vers le repère du jeu est faite par le client au moment de
 * construire le maillage.
 */
public record ModelDefinition(int textureWidth, int textureHeight, List<Bone> bones) {

    public ModelDefinition {
        bones = List.copyOf(bones);
    }

    /** Vecteur de trois nombres. */
    public record Vec3(double x, double y, double z) {
        public static final Vec3 ZERO = new Vec3(0, 0, 0);

        public Vec3 {
            // Pas de zéro négatif : deux vecteurs nuls sont égaux.
            x = x == 0 ? 0 : x;
            y = y == 0 ? 0 : y;
            z = z == 0 ? 0 : z;
        }

        public boolean isZero() {
            return x == 0 && y == 0 && z == 0;
        }

        public boolean isFinite() {
            return Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z);
        }

        /** Angle en degrés ramené dans (-180, 180] : 450 devient 90, -180 devient 180. */
        public static double wrapDegrees(double degrees) {
            if (!Double.isFinite(degrees)) {
                return degrees;
            }
            double d = degrees % 360;
            if (d > 180) {
                d -= 360;
            } else if (d <= -180) {
                d += 360;
            }
            return d;
        }

        /** Les trois composantes lues comme des angles, ramenées dans (-180, 180]. */
        public Vec3 wrapped() {
            return new Vec3(wrapDegrees(x), wrapDegrees(y), wrapDegrees(z));
        }
    }

    /** Faces d'un cube, dans l'ordre d'écriture. */
    public enum Face {
        NORTH, EAST, SOUTH, WEST, UP, DOWN;

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public static Face byId(String id) {
            for (Face face : values()) {
                if (face.id().equals(id)) {
                    return face;
                }
            }
            return null;
        }
    }

    /** UV d'une face, en pixels de texture (coin haut-gauche puis bas-droit), tournée de 0, 90, 180 ou 270°. */
    public record FaceUv(double u0, double v0, double u1, double v1, int rotation) {}

    /**
     * Cube. UV boîte ({@code boxU}, {@code boxV} ≥ 0, dépliage classique) ou UV par face ({@code boxU} = -1 et
     * {@code faces} ; une face absente n'est pas dessinée). {@code pivot} et {@code rotation} : rotation propre du
     * cube autour de son pivot (rotation nulle : aucun effet).
     */
    public record Cube(String name, Vec3 from, Vec3 size, double inflate, Vec3 pivot, Vec3 rotation, boolean mirror,
                       int boxU, int boxV, Map<Face, FaceUv> faces) {

        public Cube {
            EnumMap<Face, FaceUv> copy = new EnumMap<>(Face.class);
            copy.putAll(faces);
            faces = Collections.unmodifiableMap(copy);
            inflate = inflate == 0 ? 0 : inflate;
        }

        public boolean boxUv() {
            return boxU >= 0;
        }

        public boolean rotated() {
            return !rotation.isZero();
        }

        /** Cube à UV boîte, sans rotation propre. */
        public static Cube box(String name, Vec3 from, Vec3 size, double inflate, int u, int v) {
            return new Cube(name, from, size, inflate, Vec3.ZERO, Vec3.ZERO, false, u, v, Map.of());
        }
    }

    /** Os : nom unique, parent (vide pour une racine), pivot, rotation de repos, lumineux, visible, cubes. */
    public record Bone(String name, String parent, Vec3 pivot, Vec3 rotation, boolean glow, boolean visible,
                       List<Cube> cubes) {

        public Bone {
            cubes = List.copyOf(cubes);
        }
    }

    public int cubeCount() {
        int count = 0;
        for (Bone bone : bones) {
            count += bone.cubes().size();
        }
        return count;
    }

    /** Os de ce nom, ou {@code null}. */
    public Bone bone(String name) {
        for (Bone bone : bones) {
            if (bone.name().equals(name)) {
                return bone;
            }
        }
        return null;
    }

    public List<String> boneNames() {
        List<String> names = new ArrayList<>(bones.size());
        for (Bone bone : bones) {
            names.add(bone.name());
        }
        return names;
    }
}
