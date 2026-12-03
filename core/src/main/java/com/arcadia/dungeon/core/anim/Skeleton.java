package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.GameSpace;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;

/**
 * Squelette d'un modèle dans le repère des os du jeu (pixels, y vers le bas, rotation Rz·Ry·Rx) : noms, parents et
 * poses de repos, plus la cinématique directe. Sert à l'Atelier (pose dans la vue, poignées, cinématique inverse) et
 * aux tests ; le rendu en jeu n'en a pas besoin, il écrit directement sur les pièces.
 *
 * <p>Pose = tableau {@code os × 9} d'écarts au repos (degrés, pixels, échelle ; voir {@link AnimClip#CHANNELS}).
 * Matrice monde d'un os = 12 nombres : rotation (échelle comprise) par lignes, puis translation.
 */
public final class Skeleton {

    public final String[] names;
    public final int[] parent;
    /** Repos par os : x, y, z (pixels, relatif au pivot du parent), rx, ry, rz (radians). */
    public final double[] rest;

    public Skeleton(ModelDefinition model) {
        int n = model.bones().size();
        names = new String[n];
        parent = new int[n];
        rest = new double[n * 6];
        for (int i = 0; i < n; i++) {
            Bone b = model.bones().get(i);
            names[i] = b.name();
            parent[i] = b.parent().isEmpty() ? -1 : index(b.parent());
            GameSpace.Pose p = GameSpace.pose(b.pivot(), b.rotation(),
                    parent[i] < 0 ? GameSpace.ROOT_PARENT : model.bones().get(parent[i]).pivot());
            rest[i * 6] = p.x();
            rest[i * 6 + 1] = p.y();
            rest[i * 6 + 2] = p.z();
            rest[i * 6 + 3] = p.rx();
            rest[i * 6 + 4] = p.ry();
            rest[i * 6 + 5] = p.rz();
        }
    }

    public int size() {
        return names.length;
    }

    public int index(String name) {
        for (int i = 0; i < names.length; i++) {
            if (name.equals(names[i])) {
                return i;
            }
        }
        return -1;
    }

    /** Pose neutre : écarts nuls, échelles à 1. */
    public float[] neutral() {
        float[] pose = new float[names.length * AnimClip.CHANNEL_COUNT];
        reset(pose);
        return pose;
    }

    public static void reset(float[] pose) {
        for (int i = 0; i < pose.length; i++) {
            pose[i] = i % AnimClip.CHANNEL_COUNT >= 6 ? 1 : 0;
        }
    }

    /** Matrices monde de tous les os pour une pose ({@code null} : repos) ; {@code out} = {@code os × 12}. */
    public void world(float[] pose, double[] out) {
        double[] local = new double[9];
        for (int i = 0; i < names.length; i++) {
            int p = i * AnimClip.CHANNEL_COUNT, r = i * 6, o = i * 12;
            double rx = rest[r + 3], ry = rest[r + 4], rz = rest[r + 5];
            double x = rest[r], y = rest[r + 1], z = rest[r + 2];
            double sx = 1, sy = 1, sz = 1;
            if (pose != null) {
                rx += pose[p] * AnimMath.DEG;
                ry += pose[p + 1] * AnimMath.DEG;
                rz += pose[p + 2] * AnimMath.DEG;
                x += pose[p + 3];
                y += pose[p + 4];
                z += pose[p + 5];
                sx = pose[p + 6];
                sy = pose[p + 7];
                sz = pose[p + 8];
            }
            AnimMath.euler(rx, ry, rz, local);
            int q = parent[i] * 12;
            for (int row = 0; row < 3; row++) {
                for (int col = 0; col < 3; col++) {
                    double s = col == 0 ? sx : col == 1 ? sy : sz;
                    double v;
                    if (parent[i] < 0) {
                        v = local[row * 3 + col];
                    } else {
                        v = out[q + row * 3] * local[col] + out[q + row * 3 + 1] * local[3 + col]
                                + out[q + row * 3 + 2] * local[6 + col];
                    }
                    out[o + row * 3 + col] = v * s;
                }
                out[o + 9 + row] = parent[i] < 0 ? (row == 0 ? x : row == 1 ? y : z)
                        : out[q + row * 3] * x + out[q + row * 3 + 1] * y + out[q + row * 3 + 2] * z + out[q + 9 + row];
            }
        }
    }

    /** Point local d'un os porté dans le repère de la racine. */
    public static void point(double[] world, int bone, double lx, double ly, double lz, double[] out) {
        int o = bone * 12;
        for (int row = 0; row < 3; row++) {
            out[row] = world[o + row * 3] * lx + world[o + row * 3 + 1] * ly + world[o + row * 3 + 2] * lz
                    + world[o + 9 + row];
        }
    }

    /** Rotation monde d'un os (-1 : identité) recopiée dans une matrice 3×3. */
    public static void rotation(double[] world, int bone, double[] m) {
        if (bone < 0) {
            AnimMath.identity(m);
        } else {
            System.arraycopy(world, bone * 12, m, 0, 9);
        }
    }

    /** Repère de la racine du jeu → repère de l'atelier (y vers le haut, 24 pixels au-dessus du sol), sur place. */
    public static void toModeler(double[] p) {
        p[0] = -p[0];
        p[1] = 24 - p[1];
    }
}
