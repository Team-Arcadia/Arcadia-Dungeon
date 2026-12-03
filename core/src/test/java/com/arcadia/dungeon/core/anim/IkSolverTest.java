package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cinématique inverse : deux os (cible atteinte, hors de portée, pôle), visée, limites, miroir, tenue d'épée. */
class IkSolverTest {

    /** Buste, deux bras à coude (le droit pend, le gauche part de côté : repos qui n'est pas +y), une tête. */
    private static ModelDefinition model() {
        Cube box = Cube.box("c", new Vec3(-1, 0, -1), new Vec3(2, 2, 2), 0, 0, 0);
        return new ModelDefinition(64, 64, List.of(
                new Bone("root", "", Vec3.ZERO, Vec3.ZERO, false, true, List.of()),
                new Bone("body", "root", new Vec3(0, 12, 0), new Vec3(10, 20, 0), false, true, List.of(box)),
                new Bone("arm_r", "body", new Vec3(-6, 22, 0), new Vec3(0, 0, 15), false, true, List.of(box)),
                new Bone("arm_r_low", "arm_r", new Vec3(-6, 14, 0), Vec3.ZERO, false, true,
                        List.of(Cube.box("c", new Vec3(-7, 7, -1), new Vec3(2, 7, 2), 0, 0, 0))),
                new Bone("arm_l", "body", new Vec3(6, 22, 0), new Vec3(0, 0, -15), false, true, List.of(box)),
                new Bone("arm_l_low", "arm_l", new Vec3(13, 22, 1), Vec3.ZERO, false, true,
                        List.of(Cube.box("c", new Vec3(13, 21, 0), new Vec3(6, 2, 2), 0, 0, 0))),
                new Bone("head", "body", new Vec3(0, 24, 0), Vec3.ZERO, false, true, List.of(box))));
    }

    private static double[] tip(Skeleton sk, float[] pose, IkRig.Chain chain) {
        double[] world = new double[sk.size() * 12], out = new double[3];
        sk.world(pose, world);
        int last = sk.index(chain.bones().get(chain.bones().size() - 1));
        Skeleton.point(world, last, chain.tip()[0], chain.tip()[1], chain.tip()[2], out);
        return out;
    }

    private static double distance(double[] a, double[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }

    @Test
    void twoBoneReachesTargetWithElbowOnPoleSide() {
        double[] mid = new double[3], end = new double[3], root = {1, 2, 3};
        double[] target = {1 + 9, 2 + 4, 3 - 2};
        assertTrue(IkSolver.twoBone(root, 8, 7, target, new double[] {0, 0, 1}, mid, end));
        assertEquals(0, distance(end, target), 1e-6);
        assertEquals(8, distance(root, mid), 1e-9);
        assertEquals(7, distance(mid, end), 1e-6);
        assertTrue(mid[2] - root[2] > (target[2] - root[2]) * 0.5, "coude du côté du pôle (+z)");
        IkSolver.twoBone(root, 8, 7, target, new double[] {0, 0, -1}, mid, end);
        assertTrue(mid[2] < root[2] - 1, "coude de l'autre côté quand le pôle s'inverse");
    }

    @Test
    void twoBoneOutOfReachStretchesAndDegeneratePoleIsFinite() {
        double[] mid = new double[3], end = new double[3], root = {0, 0, 0};
        assertFalse(IkSolver.twoBone(root, 8, 7, new double[] {0, 40, 0}, new double[] {0, 0, 1}, mid, end));
        assertEquals(15, end[1], 1e-3);
        assertEquals(8, mid[1], 0.1);
        // Trop près : replié au plus court, sans NaN.
        assertFalse(IkSolver.twoBone(root, 8, 3, new double[] {0, 1, 0}, new double[] {0, 0, 1}, mid, end));
        // Pôle sur l'axe, puis cible sur la racine : toujours des nombres finis et des longueurs justes.
        assertTrue(IkSolver.twoBone(root, 8, 7, new double[] {0, 0, -10}, new double[] {0, 0, -1}, mid, end));
        assertEquals(8, distance(root, mid), 1e-9);
        IkSolver.twoBone(root, 8, 7, new double[] {0, 0, 0}, new double[] {0, 0, 0}, mid, end);
        for (int i = 0; i < 3; i++) {
            assertTrue(Double.isFinite(mid[i]) && Double.isFinite(end[i]));
        }
    }

    @Test
    void chainSolveRebuiltByForwardKinematicsHitsTarget() {
        ModelDefinition model = model();
        Skeleton sk = new Skeleton(model);
        IkRig rig = IkRig.guess(model);
        for (String name : new String[] {"arm_r", "arm_l"}) {
            IkRig.Chain chain = rig.chain(name);
            assertNotNull(chain);
            assertEquals(2, chain.bones().size());
            float[] pose = sk.neutral();
            double[] rest = tip(sk, pose, chain);
            // Cible à portée, décalée du repos : la chaîne reconstruite par cinématique directe l'atteint.
            double[] target = {rest[0] * 0.6 + 2, rest[1] - 3, rest[2] - 4};
            assertTrue(IkSolver.solve(sk, pose, chain, target, null), name);
            assertEquals(0, distance(tip(sk, pose, chain), target), 1e-3, name);
            // Seuls les os de la chaîne ont bougé, et seulement en rotation.
            for (int i = 0; i < pose.length; i++) {
                String bone = sk.names[i / 9];
                if (!chain.bones().contains(bone) || i % 9 >= 3) {
                    assertEquals(i % 9 >= 6 ? 1 : 0, pose[i], 0);
                }
            }
            // Hors de portée : membre tendu vers la cible.
            double[] far = {target[0] * 30, target[1], target[2] - 300};
            assertFalse(IkSolver.solve(sk, pose, chain, far, null));
            double[] world = new double[sk.size() * 12], root = new double[3];
            sk.world(pose, world);
            Skeleton.point(world, sk.index(name), 0, 0, 0, root);
            double[] end = tip(sk, pose, chain);
            double reach = distance(root, end);
            double align = ((end[0] - root[0]) * (far[0] - root[0]) + (end[1] - root[1]) * (far[1] - root[1])
                    + (end[2] - root[2]) * (far[2] - root[2])) / (reach * distance(root, far));
            assertEquals(1, align, 1e-3, "tendu vers la cible");
        }
    }

    @Test
    void singleBoneAimsAndLimitsClamp() {
        ModelDefinition model = model();
        Skeleton sk = new Skeleton(model);
        IkRig.Chain head = IkRig.guess(model).chain("head");
        float[] pose = sk.neutral();
        double[] world = new double[sk.size() * 12], root = new double[3];
        sk.world(pose, world);
        Skeleton.point(world, sk.index("head"), 0, 0, 0, root);
        double[] target = {root[0] + 5, root[1] - 5, root[2] - 5};
        IkSolver.solve(sk, pose, head, target, null);
        double[] look = tip(sk, pose, head);
        double n = distance(root, look), d = distance(root, target);
        assertEquals(1, ((look[0] - root[0]) * 5 + (look[1] - root[1]) * -5 + (look[2] - root[2]) * -5) / (n * d), 1e-6);
        // Limites d'articulation : l'écart au repos est borné.
        IkRig.Chain limited = new IkRig.Chain("head", head.bones(), head.tip(), head.pole(),
                new double[][] {{-10, -10, -10}}, new double[][] {{10, 10, 10}});
        float[] clamped = sk.neutral();
        IkSolver.solve(sk, clamped, limited, target, null);
        int h = sk.index("head") * 9;
        for (int i = 0; i < 3; i++) {
            assertTrue(Math.abs(clamped[h + i]) <= 10.0001);
        }
        assertTrue(Math.abs(clamped[h]) > 9.99 || Math.abs(clamped[h + 1]) > 9.99);
    }

    @Test
    void mirrorSwapsSidesAndRigRoundTrips() {
        ModelDefinition model = model();
        Skeleton sk = new Skeleton(model);
        IkRig rig = IkRig.parse(IkRig.guess(model).write());
        assertEquals("arm_l", rig.twin("arm_r"));
        assertEquals("arm_r_low", rig.twin("arm_l_low"));
        assertEquals(3, rig.chains.size());
        assertEquals(rig.write(), IkRig.parse(rig.write()).write());
        float[] pose = sk.neutral();
        int r = sk.index("arm_r") * 9, l = sk.index("arm_l") * 9, b = sk.index("body") * 9;
        pose[r] = 30;
        pose[r + 1] = 20;
        pose[r + 2] = -10;
        pose[r + 3] = 2;
        pose[l] = -5;
        pose[b + 1] = 12;
        IkSolver.mirror(sk, rig, pose, null);
        assertEquals(30, pose[l], 0);
        assertEquals(-20, pose[l + 1], 0);
        assertEquals(10, pose[l + 2], 0);
        assertEquals(-2, pose[l + 3], 0);
        assertEquals(-5, pose[r], 0);
        assertEquals(-12, pose[b + 1], 0);
        // Deux fois = identité.
        IkSolver.mirror(sk, rig, pose, null);
        assertEquals(30, pose[r], 0);
        assertEquals(12, pose[b + 1], 0);
    }

    /**
     * La tenue d'épée du champion (bras rigides visés depuis l'épaule) s'exprime avec une chaîne à un os : la visée
     * du moteur redonne, à la précision des flottants, la matrice et les angles de la formule du solveur existant
     * (rotation la plus courte de +y vers la direction, recopiée ici telle qu'elle est dans le rendu).
     */
    @Test
    void swordGripAimIsASingleBoneChain() {
        double[][] directions = {{0.2, 0.9, -0.4}, {-0.7, 0.1, -0.7}, {0.5, -0.6, 0.6}, {0, 1, 0}, {0.01, -0.3, -0.95},
                {-0.3, 0.4, 0.86}};
        double[] m = new double[9], out = new double[3];
        for (double[] d : directions) {
            float[] expected = new float[9];
            gripAim((float) d[0], (float) d[1], (float) d[2], expected);
            AnimMath.aim(0, 1, 0, d[0], d[1], d[2], m);
            for (int i = 0; i < 9; i++) {
                assertEquals(expected[i], m[i], 2e-6, "matrice[" + i + "]");
            }
            AnimMath.nearestEuler(m, new double[3], out);
            assertEquals(Math.atan2(expected[7], expected[8]), out[0], 1e-5);
            assertEquals(Math.asin(Math.max(-1, Math.min(1, -expected[6]))), out[1], 1e-5);
            assertEquals(Math.atan2(expected[3], expected[0]), out[2], 1e-5);
        }
    }

    /** Formule de visée du solveur de tenue d'épée (référence). */
    private static void gripAim(float x, float y, float z, float[] m) {
        float n = (float) Math.sqrt(x * x + y * y + z * z);
        x /= n;
        y /= n;
        z /= n;
        float s = (float) Math.sqrt(x * x + z * z);
        float kx = s < 1.0E-4F ? 1 : z / s;
        float kz = s < 1.0E-4F ? 0 : -x / s;
        float c = y;
        m[0] = c + (1 - c) * kx * kx;
        m[1] = -s * kz;
        m[2] = (1 - c) * kx * kz;
        m[3] = s * kz;
        m[4] = c;
        m[5] = -s * kx;
        m[6] = (1 - c) * kx * kz;
        m[7] = s * kx;
        m[8] = c + (1 - c) * kz * kz;
    }
}
