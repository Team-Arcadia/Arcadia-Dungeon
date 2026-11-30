package com.arcadia.dungeon.client.fxlab;

import com.arcadia.dungeon.client.fx.mesh.*;
import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.FxSounds;
import com.arcadia.dungeon.fxlab.LabSpell;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static com.arcadia.dungeon.client.fx.mesh.FxEmit.*;

/**
 * Sorts d'essai qui saisissent : chaînes du portail (cercle arcanique d'où jaillissent quatre chaînes qui
 * s'enroulent puis se tendent autour de la cible, menottes), mâchoire à ressort (cercle de cristal, piège de fer qui
 * claque), grappin (portail à la main, crochet au bout d'une chaîne qui ramène la cible).
 */
final class LabBindFx {

    private static final double[] HAND = new double[3];
    private static final double[] PT = new double[6];

    private LabBindFx() {}

    static void register() {
        LabClient.register(new Chains());
        LabClient.register(new Jaw());
        LabClient.register(new Grapple());
    }

    static BlockState chain() {
        return Blocks.CHAIN.defaultBlockState();
    }

    // ---------------------------------------------------------------- chaînes du portail

    private static final class Chains extends LabFx {
        private static final int CHAINS = 4;
        private static final int SEGMENTS = 14;
        private static final float ROOT = 1.75f;
        private static final float LOCK = 16;

        Chains() {
            super(LabSpell.CHAIN_PORTAL, 0xFF3D7BFF, 0xFFFFC23D, 3.2f, 10, 1.3f);
        }

        @Override
        void act(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.x, fx.y, fx.z, ModSounds.MAGE_CAST.get(), 0.8f, 0.6f);
            }
            if (FxSounds.cue(fx, 2, age, 6)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.CHAIN_PLACE, 1.4f, 0.55f);
                sound(fx.x, fx.y, fx.z, SoundEvents.PISTON_EXTEND, 0.6f, 0.7f);
            }
            if (age >= 6 && age < 16 && age % 2 == 0) {
                for (int c = 0; c < CHAINS; c++) {
                    float a = angle(fx, c);
                    sparks(fx, age * 4 + c, 3, fx.x + Math.cos(a) * ROOT, fx.y + 0.05, fx.z + Math.sin(a) * ROOT,
                            0.22f, 0.8f, fx.y);
                }
            }
            if (FxSounds.cue(fx, 3, age, (int) LOCK)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.CHAIN_HIT, 1.2f, 0.7f);
                sound(fx.x, fx.y, fx.z, SoundEvents.ANVIL_PLACE, 0.4f, 1.7f);
                sparks(fx, 90, 26, fx.x, fx.y + 1.3, fx.z, 0.32f, 0.4f, fx.y);
                shards(fx, 91, 6, fx.x, fx.y + 1.3, fx.z, 0.18f, fx.y);
                shake(0.25f, fx.x, fx.y, fx.z);
            }
            if (age > LOCK && age < 68 && age % 5 == 0) {
                motes(fx, 100 + age, 4, fx.x, fx.y, fx.z, 2.1f, ARCANE);
            }
            if (FxSounds.cue(fx, 4, age, 70)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.CHAIN_BREAK, 1, 0.8f);
            }
        }

        private static float angle(FxInstance fx, int c) {
            return c * TAU / CHAINS + FxDraw.unit(fx.seed, 7) * TAU;
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float open = easeOut(span(age, 0, 8));
            float fade = 1 - span(age, 70, 80);
            float a = open * fade;
            draw.groundCircle(fx.x, fx.y, fx.z, 2.3f, age * 0.02f, FxDraw.CIRCLE_MAGE, (int) (fx.seed & 3), open,
                    alpha(ARCANE, 0.9f * fade));
            draw.ground(fx.x, fx.y + 0.04, fx.z, 2.8f, 0, FxAtlas.HALO, alpha(ARCANE, 0.35f * a));
            float erupt = span(age, 5, 9) * (1 - span(age, 18, 30));
            for (int c = 0; c < CHAINS; c++) {
                float ang = angle(fx, c);
                double rx = fx.x + Math.cos(ang) * ROOT;
                double rz = fx.z + Math.sin(ang) * ROOT;
                draw.groundCore(rx, fx.y + 0.05, rz, 0.6f + 0.2f * erupt, -age * 0.15f, FxAtlas.RING,
                        alpha(ARCANE_PALE, 0.8f * a), 0.3f);
                draw.halo(rx, fx.y + 0.2, rz, 0.5f + 0.5f * erupt, alpha(ARCANE, 0.35f * a));
            }
            float lock = span(age, LOCK, LOCK + 6);
            if (lock > 0 && lock < 1) {
                draw.flare(fx.x, fx.y + 1.3, fx.z, 1.6f * (1 - lock), age * 0.1f, alpha(SPARK, 1 - lock));
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            float length = easeOut(span(age, 6, 16)) * (1 - easeIn(span(age, 70, 79)));
            if (length <= 0) {
                return;
            }
            float tension = easeOut(span(age, LOCK, LOCK + 6));
            float shiver = age > LOCK && age < 70 ? 0.015f * (float) Math.sin(age * 5.3f) : 0;
            s.lightAt(fx.x, fx.y, fx.z);
            BlockState chain = chain();
            for (int c = 0; c < CHAINS; c++) {
                float a0 = angle(fx, c);
                point(fx, a0, 0, tension, shiver, 0);
                for (int k = 1; k <= SEGMENTS; k++) {
                    float t = length * k / SEGMENTS;
                    point(fx, a0, t, tension, shiver, 3);
                    s.chainLink(chain, PT[0], PT[1], PT[2], PT[3], PT[4], PT[5], 2.4f, (k & 1) * 90 + c * 30,
                            s.light());
                    PT[0] = PT[3];
                    PT[1] = PT[4];
                    PT[2] = PT[5];
                }
            }
            if (tension > 0 && length > 0.95f) {
                // menottes : anneau de plaques rivetées autour de la cible
                s.push(fx.x, fx.y + 1.3, fx.z);
                float sc = back(tension);
                s.scale(sc, sc, sc);
                for (int j = 0; j < 8; j++) {
                    s.pushLocal(0, 0, 0);
                    s.yaw(j * 45 + 22.5f);
                    s.box(0, 0, 0.5f, 0.42f, 0.18f, 0.1f, FxSolids.IRON, 0xFF9A9AA6, s.light());
                    s.box(0, 0, 0.56f, 0.07f, 0.07f, 0.04f, FxSolids.BRASS, METAL, s.light());
                    s.pop();
                }
                s.pop();
            }
        }

        /** Point d'une chaîne à l'abscisse {@code t} (0 au portail, 1 aux menottes), écrit dans {@code PT[o..o+2]}. */
        private static void point(FxInstance fx, float a0, float t, float tension, float shiver, int o) {
            float smooth = t * t * (3 - 2 * t);
            float ang = a0 + t * 2.4f;
            float r = (ROOT + (0.5f - ROOT) * smooth) * (1 - 0.1f * tension) + shiver;
            PT[o] = fx.x + Math.cos(ang) * r;
            PT[o + 1] = fx.y - 0.3 + t * 1.6 + Math.sin(Math.PI * t) * 0.5 * (1 - tension);
            PT[o + 2] = fx.z + Math.sin(ang) * r;
        }
    }

    // ---------------------------------------------------------------- mâchoire à ressort

    private static final class Jaw extends LabFx {
        private static final float SNAP = 12;
        private static final float RADIUS = 1.15f;
        private static final int ARC = 7;

        Jaw() {
            super(LabSpell.SPRING_JAW, 0xFFA060FF, 0xFF60F0FF, 2.4f, 6, 1);
        }

        @Override
        void act(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.x, fx.y, fx.z, ModSounds.MAGE_CAST.get(), 0.7f, 1.3f);
            }
            if (FxSounds.cue(fx, 2, age, 7)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.PISTON_CONTRACT, 0.8f, 1.5f);
            }
            if (FxSounds.cue(fx, 3, age, (int) SNAP)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.ANVIL_LAND, 0.7f, 1.6f);
                sound(fx.x, fx.y, fx.z, SoundEvents.IRON_DOOR_CLOSE, 1, 0.6f);
                sparks(fx, 10, 30, fx.x, fx.y + 0.6, fx.z, 0.35f, 0.5f, fx.y);
                shards(fx, 11, 6, fx.x, fx.y + 0.5, fx.z, 0.16f, fx.y);
                debris(fx, 10, fx.x, fx.y, fx.z, 0.18f);
                shake(0.35f, fx.x, fx.y, fx.z);
            }
            if (age > SNAP && age < 42 && age % 6 == 0) {
                steam(fx, 20 + age, 2, fx.x, fx.y + 0.2, fx.z, 0.9f, 0.05f, 0.5f);
            }
            if (FxSounds.cue(fx, 4, age, 44)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.PISTON_EXTEND, 0.7f, 1.6f);
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float open = easeOut(span(age, 0, 8));
            float fade = 1 - span(age, 44, 50);
            draw.groundCircle(fx.x, fx.y, fx.z, 1.6f, -age * 0.03f, FxDraw.CIRCLE_MAGE, (int) (fx.seed & 3), open,
                    alpha(VIOLET, 0.9f * fade));
            float charge = span(age, 6, SNAP) * (1 - span(age, SNAP, SNAP + 1));
            if (charge > 0) {
                draw.halo(fx.x, fx.y + 0.3, fx.z, 1.6f + 0.6f * (float) Math.sin(age * 2.5f), alpha(VIOLET, charge));
            }
            float snap = span(age, SNAP, SNAP + 6);
            if (snap > 0 && snap < 1) {
                draw.shockRing(fx.x, fx.y, fx.z, 0.6f + 2.2f * easeOut(snap), alpha(ARCANE_PALE, 1 - snap), fx.seed);
                draw.flare(fx.x, fx.y + 0.7, fx.z, 2.2f * (1 - snap), 0, alpha(SPARK, 1 - snap));
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            float rise = easeOut(span(age, 0, 8));
            float sink = span(age, 46, 50);
            if (rise <= 0 || sink >= 1) {
                return;
            }
            float phi;
            if (age < SNAP) {
                phi = age > 7 ? 4 * (float) Math.sin(age * 3.1f) + 4 : 0;
            } else if (age < SNAP + 1.5f) {
                phi = 90 * easeIn(span(age, SNAP, SNAP + 1.5f));
            } else if (age < 44) {
                float t = age - SNAP - 1.5f;
                phi = 90 - 10 * (float) Math.exp(-t * 0.5f) * Math.abs((float) Math.sin(t * 1.6f));
            } else {
                phi = 90 * (1 - easeOut(span(age, 44, 48)));
            }
            s.lightAt(fx.x, fx.y, fx.z);
            int light = s.light();
            s.push(fx.x, fx.y - 0.3 * (1 - rise) - 0.35 * sink, fx.z);
            s.yaw(-fx.yaw);
            s.box(0, 0.04f, 0, 2.7f, 0.08f, 0.4f, FxSolids.DARK, 0xFFA0A0B0, light);
            s.box(0, 0.08f, 0, 0.6f, 0.06f, 0.6f, FxSolids.BRASS, METAL, light);
            for (int side = -1; side <= 1; side += 2) {
                s.box(side * 1.3f, 0.15f, 0, 0.3f, 0.3f, 0.56f, FxSolids.COPPER, METAL, light);
                s.box(side * 1.3f, 0.15f, 0, 0.34f, 0.07f, 0.6f, FxSolids.DARK, 0xFF8080A0, light);
            }
            for (int side = -1; side <= 1; side += 2) {
                s.pushLocal(0, 0.1f, 0);
                s.pitch(-side * phi);
                jaw(s, side, light);
                s.pop();
            }
            s.pop();
        }

        private static void jaw(FxSolids s, int side, int light) {
            float step = (float) Math.PI / ARC;
            for (int i = 0; i < ARC; i++) {
                float th = step * (i + 0.5f);
                float px = (float) Math.cos(th) * RADIUS;
                float pz = side * (float) Math.sin(th) * RADIUS;
                s.pushLocal(px, 0, pz);
                s.yaw((side > 0 ? -th : (float) Math.PI + th) * 57.29578f);
                s.box(0, 0, 0, 0.14f, 0.14f, RADIUS * step * 1.08f, FxSolids.IRON, 0xFFB4B4BE, light);
                s.box(0, 0.18f, 0, 0.08f, 0.26f, 0.08f, FxSolids.IRON, 0xFFE0E0E8, light);
                s.pop();
            }
        }
    }

    // ---------------------------------------------------------------- grappin

    private static final class Grapple extends LabFx {
        private static final float LATCH = 8;
        private static final float PULLED = 20;

        Grapple() {
            super(LabSpell.GRAPPLE, 0xFF40E0FF, 0xFFFF4FA0, 1.8f, 0, 0.8f);
        }

        @Override
        public void start(FxInstance fx, float distance) {
            super.start(fx, distance);
            casterHand(fx, HAND);
            fx.ox = HAND[0];
            fx.oy = HAND[1];
            fx.oz = HAND[2];
        }

        @Override
        void act(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.ox, fx.oy, fx.oz, ModSounds.MAGE_CAST.get(), 0.6f, 1.6f);
                sound(fx.ox, fx.oy, fx.oz, SoundEvents.CROSSBOW_SHOOT, 1, 0.7f);
            }
            if (age < LATCH && age % 2 == 0) {
                sound(fx.ox, fx.oy, fx.oz, SoundEvents.CHAIN_STEP, 0.6f, 1.2f);
            }
            if (FxSounds.cue(fx, 2, age, (int) LATCH)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.CHAIN_HIT, 1.2f, 0.8f);
                sound(fx.x, fx.y, fx.z, SoundEvents.ANVIL_PLACE, 0.35f, 2);
                sparks(fx, 30, 18, fx.x, fx.y + 1, fx.z, 0.3f, 0.3f, fx.y);
                shake(0.2f, fx.x, fx.y, fx.z);
            }
            if (FxSounds.cue(fx, 3, age, (int) PULLED)) {
                sound(fx.ox, fx.oy, fx.oz, SoundEvents.CHAIN_PLACE, 1, 1.3f);
            }
        }

        /** Tête du crochet à l'âge donné, dans {@code PT[3..5]}. */
        private static void head(FxInstance fx, float age) {
            double tx = fx.x;
            double ty = fx.y + 1;
            double tz = fx.z;
            double f;
            if (age < LATCH) {
                f = easeOut(age / LATCH);
                PT[3] = fx.ox + (tx - fx.ox) * f;
                PT[4] = fx.oy + (ty - fx.oy) * f;
                PT[5] = fx.oz + (tz - fx.oz) * f;
                return;
            }
            f = 0.8 * easeIn(span(age, LATCH, PULLED)) + 0.2 * easeIn(span(age, PULLED, 30));
            PT[3] = tx + (fx.ox - tx) * f;
            PT[4] = ty + (fx.oy - ty) * f;
            PT[5] = tz + (fx.oz - tz) * f;
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            head(fx, age);
            float dx = (float) (PT[3] - fx.ox);
            float dy = (float) (PT[4] - fx.oy);
            float dz = (float) (PT[5] - fx.oz);
            float len = Math.max(1e-3f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
            float fade = (1 - span(age, 26, 32)) * nearFade(fx.ox, fx.oy, fx.oz);
            draw.disc(fx.ox, fx.oy, fx.oz, dx / len, dy / len, dz / len, 0.5f, age * 0.3f, FxAtlas.RING,
                    alpha(ARCANE_PALE, fade), 0.5f);
            draw.halo(fx.ox, fx.oy, fx.oz, 0.9f, alpha(ARCANE, 0.7f * fade));
            if (age < LATCH) {
                float back = Math.min(len, 1.8f);
                draw.streak(PT[3], PT[4], PT[5], PT[3] - dx / len * back, PT[4] - dy / len * back,
                        PT[5] - dz / len * back, 0.25f, alpha(ARCANE, 0.8f), 0.6f);
            }
            float latch = span(age, LATCH, LATCH + 5);
            if (latch > 0 && latch < 1) {
                draw.flare(fx.x, fx.y + 1, fx.z, 1.4f * (1 - latch), 0, alpha(SPARK, 1 - latch));
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            if (age > 30) {
                return;
            }
            head(fx, age);
            double hx = PT[3];
            double hy = PT[4];
            double hz = PT[5];
            float dx = (float) (hx - fx.ox);
            float dy = (float) (hy - fx.oy);
            float dz = (float) (hz - fx.oz);
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            s.lightAt(hx, hy - 0.5, hz);
            int light = s.light();
            int n = Math.max(2, Math.min(28, Math.round(len / 0.45f)));
            float sag = age < LATCH ? 0.25f : 0.04f * (float) Math.sin(age * 4);
            BlockState chain = chain();
            double px = fx.ox;
            double py = fx.oy;
            double pz = fx.oz;
            for (int k = 1; k <= n; k++) {
                float t = (float) k / n;
                double qx = fx.ox + dx * t;
                double qy = fx.oy + dy * t - sag * Math.sin(Math.PI * t);
                double qz = fx.oz + dz * t;
                s.chainLink(chain, px, py, pz, qx, qy, qz, 1.5f, (k & 1) * 90, light);
                px = qx;
                py = qy;
                pz = qz;
            }
            float heat = age < LATCH ? 1 : 1 - span(age, LATCH, LATCH + 10);
            s.push(hx, hy, hz);
            s.alignY(dx, dy, dz);
            s.box(0, -0.12f, 0, 0.1f, 0.42f, 0.1f, FxSolids.IRON, METAL, light);
            s.box(0, 0.12f, 0, 0.15f, 0.15f, 0.15f, FxSolids.IRON, heated(heat), heat > 0.3f ? s.glow() : light);
            for (int j = 0; j < 3; j++) {
                s.pushLocal(0, 0.05f, 0);
                s.yaw(j * 120);
                s.pitch(-42);
                s.box(0, -0.17f, 0, 0.07f, 0.34f, 0.07f, FxSolids.IRON, heated(heat * 0.7f), light);
                s.pop();
            }
            s.pop();
        }
    }
}
