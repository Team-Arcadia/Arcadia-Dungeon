package com.arcadia.dungeon.core.anim;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Rotations : ordre du jeu, retour en angles « au plus près », quaternions, courbes. */
class AnimMathTest {

    @Test
    void eulerFollowsGameOrder() {
        // Un bras pendu (+y) tourné de −90° sur x pointe vers −z.
        double[] m = new double[9];
        AnimMath.euler(-Math.PI / 2, 0, 0, m);
        assertEquals(0, m[1], 1e-9);
        assertEquals(0, m[4], 1e-9);
        assertEquals(-1, m[7], 1e-9);
        // Rz·Ry·Rx : composer les trois matrices élémentaires redonne la même.
        double[] x = new double[9], y = new double[9], z = new double[9], zy = new double[9], zyx = new double[9];
        AnimMath.euler(0.3, 0, 0, x);
        AnimMath.euler(0, -0.7, 0, y);
        AnimMath.euler(0, 0, 1.1, z);
        AnimMath.mul(z, y, zy);
        AnimMath.mul(zy, x, zyx);
        AnimMath.euler(0.3, -0.7, 1.1, m);
        assertTrue(AnimMath.distance(m, zyx) < 1e-12);
    }

    @Test
    void nearestEulerKeepsRotationAndTurns() {
        Random random = new Random(7);
        double[] m = new double[9], back = new double[9], out = new double[3];
        for (int i = 0; i < 500; i++) {
            double[] e = {(random.nextDouble() - 0.5) * 20, (random.nextDouble() - 0.5) * 20,
                    (random.nextDouble() - 0.5) * 20};
            AnimMath.euler(e[0], e[1], e[2], m);
            // Précédent proche des angles d'origine (plusieurs tours) : on doit les retrouver, tours compris.
            double[] prev = {e[0] + 0.05, e[1] - 0.05, e[2] + 0.02};
            AnimMath.nearestEuler(m, prev, out);
            AnimMath.euler(out[0], out[1], out[2], back);
            assertTrue(AnimMath.distance(m, back) < 1e-9);
            assertEquals(e[0], out[0], 1e-6);
            assertEquals(e[1], out[1], 1e-6);
            assertEquals(e[2], out[2], 1e-6);
        }
    }

    @Test
    void nearestEulerDoesNotJumpThroughGimbalLock() {
        double[] m = new double[9], back = new double[9], prev = {0.4, 1.2, -0.3}, out = new double[3];
        // y traverse +90° : chaque pas reste proche du précédent et redonne la bonne rotation.
        for (int i = 0; i <= 80; i++) {
            double y = 1.2 + i * 0.01;
            AnimMath.euler(0.4, y, -0.3, m);
            AnimMath.nearestEuler(m, prev, out);
            AnimMath.euler(out[0], out[1], out[2], back);
            assertTrue(AnimMath.distance(m, back) < 1e-6, "rotation perdue à y=" + y);
            assertTrue(Math.abs(out[0] - prev[0]) + Math.abs(out[1] - prev[1]) + Math.abs(out[2] - prev[2]) < 0.2,
                    "saut à y=" + y);
            System.arraycopy(out, 0, prev, 0, 3);
        }
        // Au blocage exact, x garde sa valeur.
        AnimMath.euler(0.4, Math.PI / 2, -0.3, m);
        AnimMath.nearestEuler(m, new double[] {0.9, 1.5, 0}, out);
        assertEquals(0.9, out[0], 1e-9);
        AnimMath.euler(out[0], out[1], out[2], back);
        assertTrue(AnimMath.distance(m, back) < 1e-6);
        AnimMath.euler(0.4, -Math.PI / 2, -0.3, m);
        AnimMath.nearestEuler(m, new double[] {-0.2, -1.5, 0}, out);
        AnimMath.euler(out[0], out[1], out[2], back);
        assertTrue(AnimMath.distance(m, back) < 1e-6);
    }

    @Test
    void quaternionMatchesMatrixAndSlerpTakesShortestPath() {
        double[] q = new double[4], m = new double[9], e = new double[9];
        AnimMath.quat(0.3, -0.7, 1.1, q);
        AnimMath.matrix(q, m);
        AnimMath.euler(0.3, -0.7, 1.1, e);
        assertTrue(AnimMath.distance(m, e) < 1e-12);
        // De 170° à −170° sur z : le plus court chemin passe par 180°, pas par 0.
        double[] a = new double[4], b = new double[4], h = new double[4];
        AnimMath.quat(0, 0, 170 * AnimMath.DEG, a);
        AnimMath.quat(0, 0, -170 * AnimMath.DEG, b);
        AnimMath.slerp(a, b, 0.5, h);
        AnimMath.matrix(h, m);
        AnimMath.euler(0, 0, Math.PI, e);
        assertTrue(AnimMath.distance(m, e) < 1e-9);
        AnimMath.slerp(a, b, 0, h);
        assertEquals(a[2], h[2], 1e-12);
    }

    @Test
    void aimIsShortestRotation() {
        double[] m = new double[9];
        AnimMath.aim(0, 1, 0, 0, 0, -1, m);
        assertEquals(-1, m[7], 1e-12);
        assertEquals(1, m[0], 1e-12);
        // Directions opposées : pas de NaN, la direction est bien retournée.
        AnimMath.aim(0, 1, 0, 0, -1, 0, m);
        assertEquals(-1, m[4], 1e-12);
        AnimMath.aim(1, 0, 0, -1, 0, 0, m);
        assertEquals(-1, m[0], 1e-12);
        for (double v : m) {
            assertTrue(Double.isFinite(v));
        }
    }

    @Test
    void curveStepLinearAndHold() {
        AnimCurve c = new AnimCurve();
        assertTrue(Double.isNaN(c.eval(3)));
        c.set(10, 5).interp = AnimCurve.LINEAR;
        c.set(20, 15).interp = AnimCurve.STEP;
        c.set(30, -5);
        assertEquals(5, c.eval(0), 0);
        assertEquals(10, c.eval(15), 1e-12);
        assertEquals(15, c.eval(29.9), 0);
        assertEquals(-5, c.eval(30), 0);
        assertEquals(-5, c.eval(99), 0);
        // Une nouvelle clé hérite de l'interpolation de la précédente ; un déplacement remplace la clé d'arrivée.
        assertEquals(AnimCurve.LINEAR, c.set(12, 0).interp);
        assertTrue(c.move(12, 20));
        assertEquals(3, c.keys().size());
        assertEquals(0, c.eval(20), 0);
        assertTrue(c.move(10, -4));
        assertEquals(0, c.keys().get(0).tick);
    }

    @Test
    void bezierAutoClampedNeverOvershoots() {
        AnimCurve c = new AnimCurve();
        c.set(0, 0);
        c.set(10, 10);
        c.set(12, 10.5);
        c.set(30, -40);
        c.set(40, -40);
        double lo = -40, hi = 10.5, previous = c.eval(0);
        for (double t = 0; t <= 40; t += 0.05) {
            double v = c.eval(t);
            assertTrue(v >= lo - 1e-6 && v <= hi + 1e-6, "dépassement à " + t + " : " + v);
            if (t <= 12) {
                assertTrue(v >= previous - 1e-6, "pas monotone à " + t);
            }
            previous = v;
        }
        // Passe par les clés ; sommet plat.
        assertEquals(10, c.eval(10), 1e-9);
        assertEquals(0, c.keys().get(2).rv, 1e-12);
        // Bézier connue : deux clés à poignées plates = adouci en S, 0,5 au milieu.
        AnimCurve s = new AnimCurve();
        s.set(0, 0);
        s.set(10, 1);
        assertEquals(0.5, s.eval(5), 1e-6);
        assertTrue(s.eval(2) < 0.2);
    }

    @Test
    void bezierHandlesTooLongAreShortenedAndFreeHandlesKept() {
        AnimCurve c = new AnimCurve();
        AnimCurve.Key a = c.set(0, 0);
        AnimCurve.Key b = c.set(10, 10);
        a.handle = AnimCurve.FREE;
        a.rt = 30;
        a.rv = 0;
        b.handle = AnimCurve.FREE;
        b.lt = -30;
        b.lv = 0;
        c.recalc();
        assertEquals(30, a.rt, 0);
        double previous = -1;
        for (double t = 0; t <= 10; t += 0.1) {
            double v = c.eval(t);
            assertTrue(Double.isFinite(v) && v >= previous - 1e-6, "la courbe n'est plus une fonction du temps");
            previous = v;
        }
        // Poignée vecteur : vise la voisine, donc segment droit.
        a.handle = b.handle = AnimCurve.VECTOR;
        c.recalc();
        assertEquals(2.5, c.eval(2.5), 1e-6);
        c.smooth();
        assertEquals(10, c.eval(10), 0);
    }
}
