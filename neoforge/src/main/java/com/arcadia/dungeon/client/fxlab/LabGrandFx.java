package com.arcadia.dungeon.client.fxlab;

import com.arcadia.dungeon.client.fx.mesh.*;
import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.FxParticles;
import com.arcadia.dungeon.client.fx.FxSounds;
import com.arcadia.dungeon.fxlab.LabSpell;
import net.minecraft.sounds.SoundEvents;

import static com.arcadia.dungeon.client.fx.mesh.FxEmit.*;

/**
 * Grands sorts d'essai, première partie : porte des chaînes (portail au sol d'où jaillissent douze chaînes en
 * maillage qui montent en arche puis se referment sur la zone, blocs du terrain en lévitation) et cœur de machine
 * (sphère arcanique cerclée d'engrenages qui aspire blocs et créatures puis explose).
 */
final class LabGrandFx {

    private static final double[] P = new double[3];
    private static final double[] RIB = new double[3 * 24];

    private LabGrandFx() {}

    static void register() {
        LabClient.register(new Gate());
        LabClient.register(new Heart());
    }

    /** Point d'une courbe de Bézier quadratique (a, b, c) à {@code s}, dans {@link #P}. */
    static void bezier(double ax, double ay, double az, double bx, double by, double bz, double cx, double cy,
                       double cz, float s) {
        float u = 1 - s;
        P[0] = u * u * ax + 2 * u * s * bx + s * s * cx;
        P[1] = u * u * ay + 2 * u * s * by + s * s * cy;
        P[2] = u * u * az + 2 * u * s * bz + s * s * cz;
    }

    // ---------------------------------------------------------------- porte des chaînes

    private static final class Gate extends LabFx {
        private static final int CHAINS = 12;
        private static final int LINKS = 26;
        private static final float RADIUS = 5.2f;
        private static final float RISE = 8;
        private static final float GROW = 9;

        Gate() {
            super(LabSpell.CHAIN_GATE, 0xFF7A3DFF, 0xFFFFC23D, 5, 22, 2);
        }

        private static float angle(FxInstance fx, int c) {
            return c * TAU / CHAINS + FxDraw.unit(fx.seed, 11) * TAU;
        }

        /** Points de contrôle de la chaîne c : ancre au sol, sommet de l'arche, bout serré sur la zone. */
        private static void control(FxInstance fx, int c, float tight, double[] out) {
            float a = angle(fx, c);
            float twist = a + 0.9f;
            out[0] = fx.x + Math.cos(a) * RADIUS;
            out[1] = fx.y + 0.05;
            out[2] = fx.z + Math.sin(a) * RADIUS;
            out[3] = fx.x + Math.cos(twist) * RADIUS * (0.75f - 0.25f * tight);
            out[4] = fx.y + RISE * (1 - 0.35f * tight);
            out[5] = fx.z + Math.sin(twist) * RADIUS * (0.75f - 0.25f * tight);
            float end = a + (float) Math.PI * 0.85f;
            float rr = 0.7f + 1.4f * (1 - tight);
            out[6] = fx.x + Math.cos(end) * rr;
            out[7] = fx.y + 1.1 + 0.4f * FxDraw.signed(fx.seed, 40 + c);
            out[8] = fx.z + Math.sin(end) * rr;
        }

        private static final double[] C = new double[9];

        @Override
        void act(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.CHAIN_PLACE, 2, 0.5f);
                sound(fx.x, fx.y, fx.z, SoundEvents.END_PORTAL_SPAWN, 0.6f, 1.6f);
            }
            if (age < GROW && age % 2 == 0) {
                sound(fx.x, fx.y, fx.z, SoundEvents.CHAIN_STEP, 1.5f, 0.6f + age * 0.05f);
            }
            if (FxSounds.cue(fx, 2, age, (int) GROW)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.CHAIN_HIT, 2, 0.6f);
                sound(fx.x, fx.y, fx.z, SoundEvents.ANVIL_LAND, 0.7f, 0.5f);
                LabStage.thud(fx.x, fx.y, fx.z, 1.5f);
                for (int c = 0; c < CHAINS; c++) {
                    control(fx, c, 1, C);
                    sparks(fx, 50 + c, 6, C[6], C[7], C[8], 0.3f, 0.5f, fx.y);
                }
            }
            if (age > GROW && age < 76 && age % 9 == 0) {
                sound(fx.x, fx.y, fx.z, SoundEvents.CHAIN_STEP, 1.2f, 0.5f);
            }
            if (FxSounds.cue(fx, 3, age, 78)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.CHAIN_BREAK, 2, 0.6f);
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float open = easeOut(span(age, 0, 6));
            float fade = 1 - span(age, 78, 90);
            float a = open * fade;
            // Portail : disque sombre-violet, deux cercles tracés, anneaux en maillage qui tournent en sens inverse.
            draw.ground(fx.x, fx.y + 0.05, fx.z, RADIUS * 1.25f, age * 0.01f, FxAtlas.HALO, alpha(main, 0.55f * a));
            draw.groundCircle(fx.x, fx.y, fx.z, RADIUS * 1.15f, age * 0.02f, FxDraw.CIRCLE_MAGE, (int) (fx.seed & 3),
                    open, alpha(main, a));
            draw.groundCircle(fx.x, fx.y + 0.02, fx.z, RADIUS * 0.7f, -age * 0.035f, FxDraw.CIRCLE_ENGINEER,
                    (int) (fx.seed >> 2 & 3), open, alpha(accent, a));
            FxMesh.ring(draw, fx.x, fx.y + 0.1, fx.z, 0, 1, 0, RADIUS * 1.2f, 0.35f, age * 0.03f, 0, 1,
                    alpha(main, a), 0.6f);
            FxMesh.ring(draw, fx.x, fx.y + 0.12, fx.z, 0, 1, 0, RADIUS, 0.18f, -age * 0.05f, 0, 1,
                    alpha(accent, a), 0.7f);
            float tight = easeOut(span(age, GROW, GROW + 6));
            float length = easeOut(span(age, 0, GROW)) * (1 - easeIn(span(age, 78, 88)));
            // Énergie le long de chaque chaîne (ruban) et portail à chaque ancre.
            for (int c = 0; c < CHAINS; c++) {
                control(fx, c, tight, C);
                int pts = 12;
                for (int k = 0; k < pts; k++) {
                    bezier(C[0], C[1], C[2], C[3], C[4], C[5], C[6], C[7], C[8], length * (pts - 1 - k) / (pts - 1));
                    RIB[k * 3] = P[0];
                    RIB[k * 3 + 1] = P[1];
                    RIB[k * 3 + 2] = P[2];
                }
                draw.ribbon(RIB, pts, 0.9f, 0.3f, alpha(main, 0.8f * a), alpha(accent, 0.5f * a), FxDraw.ELECTRIC,
                        fx.seed + c);
                draw.groundCore(C[0], fx.y + 0.08, C[2], 1.1f, -age * 0.1f, FxAtlas.RING, alpha(accent, a), 0.5f);
                draw.halo(C[0], fx.y + 0.4, C[2], 1.8f * a, alpha(main, 0.6f * a));
            }
            float lock = span(age, GROW, GROW + 10);
            if (lock > 0) {
                FxMesh.gyro(draw, fx.x, fx.y + 1.2, fx.z, 1.6f - 0.4f * lock, 0.12f, age * 0.12f,
                        alpha(accent, fade), 0.7f);
                draw.flare(fx.x, fx.y + 1.2, fx.z, 5 * (1 - lock), age * 0.1f, alpha(0xFFFFFFFF, 1 - lock));
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            float tight = easeOut(span(age, GROW, GROW + 6));
            float shiver = age > GROW && age < 78 ? 0.03f * (float) Math.sin(age * 4.1f) : 0;
            float length = easeOut(span(age, 0, GROW)) * (1 - easeIn(span(age, 78, 88)));
            if (length > 0.01f) {
                int hot = heated(1 - span(age, GROW, GROW + 20));
                for (int c = 0; c < CHAINS; c++) {
                    control(fx, c, tight, C);
                    C[4] += shiver * 10;
                    bezier(C[0], C[1], C[2], C[3], C[4], C[5], C[6], C[7], C[8], 0);
                    double px = P[0];
                    double py = P[1];
                    double pz = P[2];
                    int links = Math.round(LINKS * length);
                    for (int k = 1; k <= links; k++) {
                        bezier(C[0], C[1], C[2], C[3], C[4], C[5], C[6], C[7], C[8], (float) k / LINKS);
                        s.link(px, py, pz, P[0], P[1], P[2], 0.42f, (k & 1) * 90 + c * 15, FxSolids.IRON,
                                k > links - 3 ? hot : 0xFFB4B4C2, k > links - 3 ? s.glow() : s.light());
                        px = P[0];
                        py = P[1];
                        pz = P[2];
                    }
                }
            }
            FxTerrain.lift(s, fx, age, fx.x, fx.y, fx.z, 18, RADIUS * 1.1f, 3.2f, 88, 0.008f, 3000);
        }
    }

    // ---------------------------------------------------------------- cœur de machine

    private static final class Heart extends LabFx {
        private static final float BLOW = 34;

        Heart() {
            super(LabSpell.ENGINE_HEART, 0xFF35D8FF, 0xFFFF6A1E, 4, 0, 2);
        }

        private static double coreY(FxInstance fx) {
            return fx.y + LabSpell.HEART_HEIGHT;
        }

        @Override
        void act(FxInstance fx, int age) {
            double cy = coreY(fx);
            if (age < BLOW) {
                LabStage.hold(fx.x, fx.y, fx.z, 0.55f + 0.35f * age / BLOW, true);
                if (age % 3 == 0) {
                    sound(fx.x, cy, fx.z, SoundEvents.BEACON_AMBIENT, 1.5f, 0.6f + age * 0.035f);
                }
                if (age % 2 == 0) {
                    for (int k = 0; k < 3; k++) {
                        float a = FxDraw.unit(fx.seed, age * 7 + k) * TAU;
                        float r = LabSpell.HEART_PULL * (0.6f + 0.4f * FxDraw.unit(fx.seed, age * 5 + k));
                        double px = fx.x + Math.cos(a) * r;
                        double pz = fx.z + Math.sin(a) * r;
                        FxParticles.spawn(FxParticles.SPARK, px, fx.y + 0.3, pz, (float) (fx.x - px) * 0.09f,
                                (float) (cy - fx.y) * 0.08f, (float) (fx.z - pz) * 0.09f, 14, 0.18f, accent, 1, 0,
                                fx.y);
                    }
                }
            }
            if (FxSounds.cue(fx, 1, age, (int) BLOW - 10)) {
                sound(fx.x, cy, fx.z, SoundEvents.WARDEN_HEARTBEAT, 3, 0.5f);
            }
            if (FxSounds.cue(fx, 2, age, (int) BLOW - 2)) {
                sound(fx.x, cy, fx.z, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), 1.5f, 0.5f);
            }
            if (FxSounds.cue(fx, 3, age, (int) BLOW)) {
                LabStage.release(fx.x, cy, fx.z, 2.6f, accent, 16);
                FxSounds.play(fx.x, cy, fx.z, SoundEvents.GENERIC_EXPLODE, 3, 0.45f);
                sound(fx.x, cy, fx.z, SoundEvents.WARDEN_SONIC_BOOM, 2, 0.8f);
                sparks(fx, 900, 60, fx.x, cy, fx.z, 0.7f, 0.2f, fx.y);
                shards(fx, 901, 24, fx.x, cy, fx.z, 0.5f, fx.y);
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            double cy = coreY(fx);
            float suck = span(age, 0, BLOW);
            if (age < BLOW + 1) {
                float r = 0.6f + 1.4f * easeIn(suck);
                float throb = 1 + 0.12f * (float) Math.sin(age * (0.6f + suck));
                FxMesh.orb(draw, fx.x, cy, fx.z, r * throb, age * 0.25f, alpha(main, 0.95f), alpha(accent, 0.9f));
                FxMesh.converge(draw, fx.x, cy, fx.z, LabSpell.HEART_PULL, age * 2, 1, Math.round(70 * fx.lod),
                        fx.seed, alpha(main, 0.9f));
                FxMesh.ring(draw, fx.x, cy, fx.z, 0, 1, 0, LabSpell.HEART_PULL * (1 - 0.7f * suck), 0.35f, 0, 0, 1,
                        alpha(accent, 0.8f), 0.6f);
                draw.groundCircle(fx.x, fx.y, fx.z, LabSpell.HEART_PULL, -age * 0.06f, FxDraw.CIRCLE_ENGINEER, 2, 1,
                        alpha(main, 0.8f));
                draw.shield(fx.x, cy, fx.z, r * 2.1f, true, suck, alpha(main, 0.35f));
                for (int k = 0; k < 6; k++) {
                    float a = k * TAU / 6 + age * 0.08f;
                    double ex = fx.x + Math.cos(a) * LabSpell.HEART_PULL;
                    double ez = fx.z + Math.sin(a) * LabSpell.HEART_PULL;
                    draw.lightning(ex, fx.y + 0.2, ez, fx.x, cy, fx.z, fx.seed + k * 31 + (long) age / 2, 10, 0.6f,
                            0.22f, alpha(main, 0.7f * suck), 1);
                }
            }
            float t = age - BLOW;
            if (t >= 0 && t < 40) {
                float k = span(t, 0, 40);
                float grow = easeOut(span(t, 0, 14));
                float fade = 1 - easeIn(k);
                draw.shockSphere(fx.x, cy, fx.z, 2 + 10 * grow, alpha(accent, fade), fx.seed);
                FxMesh.orb(draw, fx.x, cy, fx.z, 3.5f * (1 - span(t, 0, 10)), t * 0.3f, alpha(0xFFFFFFFF, 1),
                        alpha(accent, 1));
                FxMesh.wall(draw, fx.x, fx.y, fx.z, 1 + 13 * grow, 5 * fade, alpha(main, fade), 0.6f);
                FxMesh.flatRing(draw, fx.x, fx.y + 0.1, fx.z, 1 + 15 * grow, 1.2f * fade, alpha(0xFFFFFFFF, fade),
                        0.8f);
                FxMesh.gyro(draw, fx.x, cy, fx.z, 2 + 9 * grow, 0.4f * fade, t * 0.05f, alpha(main, fade), 0.6f);
                FxMesh.pillar(draw, fx.x, fx.y, fx.z, 1.6f * fade, 40, age, alpha(accent, fade));
                FxMesh.rays(draw, fx.x, fx.y, fx.z, 4 + 9 * grow, 18, fx.seed, alpha(accent, fade));
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            double cy = coreY(fx);
            float suck = span(age, 0, BLOW);
            if (age < BLOW + 1) {
                // Cage mécanique : trois engrenages de cuivre et de laiton qui tournent de plus en plus vite.
                float spin = age * (4 + 20 * suck * suck);
                float sc = 0.7f + 0.5f * easeOut(span(age, 0, 8)) - 0.25f * easeIn(span(age, BLOW - 4, BLOW));
                for (int g = 0; g < 3; g++) {
                    s.push(fx.x, cy, fx.z);
                    s.yaw(g * 60 + age * 2);
                    s.pitch(g * 35 + 20);
                    s.scale(sc, sc, sc);
                    s.gear(1.9f - g * 0.25f, 0.14f, 16, (g % 2 == 0 ? spin : -spin),
                            g == 1 ? FxSolids.BRASS : FxSolids.COPPER, 0xFFFFFFFF, s.glow());
                    s.pop();
                }
            }
            FxTerrain.orbit(s, fx, age, fx.x, cy, fx.z, fx.y, 30, LabSpell.HEART_PULL, suck,
                    age < BLOW ? 1 : 0, 5000);
            FxTerrain.blast(s, fx, age - BLOW, fx.x, fx.y, fx.z, 26, LabSpell.HEART_BLAST, 0.32f, 40, 6000);
        }
    }
}
