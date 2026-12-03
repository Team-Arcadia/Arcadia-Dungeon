package com.arcadia.dungeon.core.anim;

/**
 * Cinématique inverse, outil d'édition : le solveur écrit des rotations ordinaires dans une pose, que l'Atelier cuit
 * en clés ; à l'exécution il n'y a que de la cinématique directe.
 *
 * <p>Deux os : solveur analytique (loi des cosinus), coude placé du côté du pôle ; cible hors d'atteinte = membre
 * tendu vers elle. Un os : simple visée. L'orientation d'un os est « la rotation la plus courte qui amène sa
 * direction de repos (pivot → pivot de l'enfant, ou → bout de chaîne) sur la direction voulue », reconvertie en
 * angles au plus près des précédents : nos os ne pendent pas forcément le long de +y.
 */
public final class IkSolver {

    private static final double EPS = 1.0e-4;

    private IkSolver() {}

    /**
     * Membre à deux os dans un repère quelconque : place l'articulation {@code mid} et le bout {@code end}.
     *
     * @return vrai si la cible est à portée (sinon le membre est tendu, ou replié au plus court)
     */
    public static boolean twoBone(double[] root, double a, double b, double[] target, double[] pole, double[] mid,
                                  double[] end) {
        double dx = target[0] - root[0], dy = target[1] - root[1], dz = target[2] - root[2];
        double wanted = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (wanted < 1.0e-9) {
            dx = 0;
            dy = 1;
            dz = 0;
        } else {
            dx /= wanted;
            dy /= wanted;
            dz /= wanted;
        }
        double lo = Math.abs(a - b) + EPS, hi = a + b - EPS;
        double d = Math.max(lo, Math.min(hi, wanted));
        double cos = Math.max(-1, Math.min(1, (a * a + d * d - b * b) / (2 * a * d)));
        double sin = Math.sqrt(1 - cos * cos);
        // Composante du pôle perpendiculaire à l'axe racine → cible ; pôle sur l'axe : vers l'avant, puis un axe au choix.
        double px = pole[0], py = pole[1], pz = pole[2];
        double[][] fallbacks = {{px, py, pz}, {0, 0, -1}, {1, 0, 0}, {0, 1, 0}};
        double qx = 0, qy = 0, qz = 0;
        for (double[] f : fallbacks) {
            double along = f[0] * dx + f[1] * dy + f[2] * dz;
            qx = f[0] - along * dx;
            qy = f[1] - along * dy;
            qz = f[2] - along * dz;
            double n = Math.sqrt(qx * qx + qy * qy + qz * qz);
            if (n > 1.0e-6) {
                qx /= n;
                qy /= n;
                qz /= n;
                break;
            }
        }
        mid[0] = root[0] + dx * a * cos + qx * a * sin;
        mid[1] = root[1] + dy * a * cos + qy * a * sin;
        mid[2] = root[2] + dz * a * cos + qz * a * sin;
        end[0] = root[0] + dx * d;
        end[1] = root[1] + dy * d;
        end[2] = root[2] + dz * d;
        return wanted >= lo - 2 * EPS && wanted <= hi + 2 * EPS;
    }

    /**
     * Résout une chaîne du rig vers une cible (repère de la racine du modèle) et écrit les rotations dans la pose.
     * {@code pole} : direction dans le repère de la racine, {@code null} pour celle de la chaîne.
     *
     * @return vrai si la cible est atteinte
     */
    public static boolean solve(Skeleton sk, float[] pose, IkRig.Chain chain, double[] target, double[] pole) {
        int a = sk.index(chain.bones().get(0));
        int b = chain.bones().size() > 1 ? sk.index(chain.bones().get(1)) : -1;
        if (a < 0 || chain.bones().size() > 1 && b < 0) {
            return false;
        }
        double[] world = new double[sk.size() * 12];
        sk.world(pose, world);
        double[] root = new double[3], parentRot = new double[9], dir = new double[3], local = new double[3];
        Skeleton.point(world, a, 0, 0, 0, root);
        Skeleton.rotation(world, sk.parent[a], parentRot);
        normalizeColumns(parentRot);
        double[] tip = chain.tip();
        if (b < 0) {
            dir[0] = target[0] - root[0];
            dir[1] = target[1] - root[1];
            dir[2] = target[2] - root[2];
            transposed(parentRot, dir, local);
            aimBone(sk, pose, a, tip, local, limit(chain.min(), 0), limit(chain.max(), 0));
            return true;
        }
        int p = b * AnimClip.CHANNEL_COUNT;
        double[] lower = {sk.rest[b * 6] + pose[p + 3], sk.rest[b * 6 + 1] + pose[p + 4], sk.rest[b * 6 + 2] + pose[p + 5]};
        double la = length(lower), lb = length(tip);
        double[] mid = new double[3], end = new double[3];
        boolean reached = twoBone(root, la, lb, target, pole == null ? chain.pole() : pole, mid, end);
        dir[0] = mid[0] - root[0];
        dir[1] = mid[1] - root[1];
        dir[2] = mid[2] - root[2];
        transposed(parentRot, dir, local);
        aimBone(sk, pose, a, lower, local, limit(chain.min(), 0), limit(chain.max(), 0));
        // Le bas est visé dans le repère du haut tel qu'il vient d'être posé.
        sk.world(pose, world);
        double[] upperRot = new double[9];
        Skeleton.rotation(world, a, upperRot);
        normalizeColumns(upperRot);
        Skeleton.point(world, b, 0, 0, 0, mid);
        dir[0] = end[0] - mid[0];
        dir[1] = end[1] - mid[1];
        dir[2] = end[2] - mid[2];
        transposed(upperRot, dir, local);
        aimBone(sk, pose, b, tip, local, limit(chain.min(), 1), limit(chain.max(), 1));
        return reached;
    }

    private static double[] limit(double[][] limits, int bone) {
        return limits == null || bone >= limits.length ? null : limits[bone];
    }

    /** Tourne un os pour que sa direction de repos {@code from} (repère de l'os) pointe vers {@code to} (repère du parent). */
    private static void aimBone(Skeleton sk, float[] pose, int bone, double[] from, double[] to, double[] min,
                                double[] max) {
        double[] m = new double[9], prev = new double[3], out = new double[3];
        AnimMath.aim(from[0], from[1], from[2], to[0], to[1], to[2], m);
        int p = bone * AnimClip.CHANNEL_COUNT;
        for (int i = 0; i < 3; i++) {
            prev[i] = sk.rest[bone * 6 + 3 + i] + pose[p + i] * AnimMath.DEG;
        }
        AnimMath.nearestEuler(m, prev, out);
        for (int i = 0; i < 3; i++) {
            double delta = (out[i] - sk.rest[bone * 6 + 3 + i]) / AnimMath.DEG;
            if (min != null) {
                delta = Math.max(min[i], delta);
            }
            if (max != null) {
                delta = Math.min(max[i], delta);
            }
            pose[p + i] = (float) delta;
        }
    }

    private static double length(double[] v) {
        return Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
    }

    private static void transposed(double[] m, double[] v, double[] out) {
        out[0] = m[0] * v[0] + m[3] * v[1] + m[6] * v[2];
        out[1] = m[1] * v[0] + m[4] * v[1] + m[7] * v[2];
        out[2] = m[2] * v[0] + m[5] * v[1] + m[8] * v[2];
    }

    /** Retire l'échelle d'une matrice monde pour n'en garder que la rotation. */
    private static void normalizeColumns(double[] m) {
        for (int c = 0; c < 3; c++) {
            double n = Math.sqrt(m[c] * m[c] + m[3 + c] * m[3 + c] + m[6 + c] * m[6 + c]);
            if (n > 1.0e-9) {
                m[c] /= n;
                m[3 + c] /= n;
                m[6 + c] /= n;
            }
        }
    }

    /**
     * Pose miroir (symétrie gauche/droite) : chaque os reçoit la pose réfléchie de son jumeau (ou la sienne s'il
     * n'en a pas) ; ry, rz et tx changent de signe. Toutes les valeurs sont lues avant d'écrire : les deux côtés
     * s'échangent. {@code only} : os à écrire ({@code null} = tous).
     */
    public static void mirror(Skeleton sk, IkRig rig, float[] pose, boolean[] only) {
        float[] source = pose.clone();
        for (int i = 0; i < sk.size(); i++) {
            if (only != null && !only[i]) {
                continue;
            }
            String twin = rig.twin(sk.names[i]);
            int from = twin == null ? i : sk.index(twin);
            if (from < 0) {
                from = i;
            }
            int p = i * AnimClip.CHANNEL_COUNT, s = from * AnimClip.CHANNEL_COUNT;
            for (int ch = 0; ch < AnimClip.CHANNEL_COUNT; ch++) {
                pose[p + ch] = ch == 1 || ch == 2 || ch == 3 ? -source[s + ch] : source[s + ch];
            }
        }
    }
}
