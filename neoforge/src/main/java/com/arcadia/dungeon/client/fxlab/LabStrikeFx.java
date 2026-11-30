package com.arcadia.dungeon.client.fxlab;

import com.arcadia.dungeon.client.fx.mesh.*;
import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.FxSounds;
import com.arcadia.dungeon.client.fx.ScreenFx;
import com.arcadia.dungeon.fxlab.LabSpell;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;

import static com.arcadia.dungeon.client.fx.mesh.FxEmit.*;

/**
 * Sorts d'essai qui frappent : faille à pistons (faille arcanique au sol d'où jaillissent des pistons en
 * séquence), couronne de poinçons (cercle autour du lanceur, pieux de fer chauffés), enclume de choc (portail
 * au-dessus de la cible, enclume qui tombe, onde de poussière et de débris), pluie de boulons (faille dans le ciel,
 * boulons chauffés au rouge qui se plantent).
 */
final class LabStrikeFx {

    private LabStrikeFx() {}

    static void register() {
        LabClient.register(new Pistons());
        LabClient.register(new Spikes());
        LabClient.register(new Anvil());
        LabClient.register(new Bolts());
    }

    private static float dirX(FxInstance fx) {
        return -(float) Math.sin(fx.yaw * 0.017453292f);
    }

    private static float dirZ(FxInstance fx) {
        return (float) Math.cos(fx.yaw * 0.017453292f);
    }

    // ---------------------------------------------------------------- faille à pistons

    private static final class Pistons extends LabFx {
        private static final BlockState BASE = Blocks.PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, Direction.UP).setValue(PistonBaseBlock.EXTENDED, true);
        private static final BlockState HEAD = Blocks.PISTON_HEAD.defaultBlockState()
                .setValue(PistonHeadBlock.FACING, Direction.UP).setValue(PistonHeadBlock.SHORT, false);

        Pistons() {
            super(LabSpell.PISTON_RIFT, 0xFFFF6A1E, 0xFF5FB0FF, 3.0f, 12, 1.2f);
        }

        private static float fire(int i) {
            return LabSpell.PISTON_RIFT.hitTick + i * LabSpell.PISTON_STEP;
        }

        private static float dist(int i) {
            return LabSpell.PISTON_FIRST + i * LabSpell.PISTON_SPACING;
        }

        @Override
        void act(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.x, fx.y, fx.z, ModSounds.MAGE_CAST.get(), 0.7f, 0.8f);
            }
            for (int i = 0; i < LabSpell.PISTONS; i++) {
                double px = fx.x + dirX(fx) * dist(i);
                double pz = fx.z + dirZ(fx) * dist(i);
                if (FxSounds.cue(fx, 2 + i, age, (int) fire(i))) {
                    sound(px, fx.y, pz, SoundEvents.PISTON_EXTEND, 1, 0.75f + 0.08f * i);
                    sparks(fx, 10 + i, 12, px, fx.y + 1.1, pz, 0.28f, 0.6f, fx.y);
                    steam(fx, 20 + i, 5, px, fx.y + 0.1, pz, 0.6f, 0.07f, 0.8f);
                    debris(fx, 6, px, fx.y, pz, 0.2f);
                    shake(0.12f, px, fx.y, pz);
                }
                if (FxSounds.cue(fx, 10 + i, age, (int) fire(i) + 12)) {
                    sound(px, fx.y, pz, SoundEvents.PISTON_CONTRACT, 0.5f, 1);
                    steam(fx, 30 + i, 3, px, fx.y + 0.1, pz, 0.4f, 0.05f, 0.6f);
                }
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float open = easeOut(span(age, 0, 6));
            float fade = 1 - span(age, 40, 50);
            float rot = (float) Math.atan2(dirX(fx), dirZ(fx));
            float last = dist(LabSpell.PISTONS - 1) + 0.8f;
            for (float d = 0.8f; d <= last * open; d += 0.9f) {
                double cx = fx.x + dirX(fx) * d;
                double cz = fx.z + dirZ(fx) * d;
                draw.groundCore(cx, fx.y + 0.03, cz, 0.9f, rot + d, FxAtlas.CRACKS, alpha(ARCANE, 0.9f * fade), 0.5f);
                draw.ground(cx, fx.y + 0.05, cz, 1.1f, 0, FxAtlas.HALO, alpha(ARCANE, 0.3f * fade));
            }
            for (int i = 0; i < LabSpell.PISTONS; i++) {
                float f = fire(i);
                double px = fx.x + dirX(fx) * dist(i);
                double pz = fx.z + dirZ(fx) * dist(i);
                float c = span(age, f - 5, f - 1);
                float gone = span(age, f + 16, f + 22);
                if (c > 0 && gone < 1) {
                    draw.groundCircle(px, fx.y, pz, 0.8f, age * 0.05f, FxDraw.CIRCLE_MAGE, i & 3, c,
                            alpha(ARCANE_PALE, 1 - gone));
                }
                float flash = span(age, f, f + 5);
                if (flash > 0 && flash < 1) {
                    draw.flare(px, fx.y + 1.4, pz, 1.3f * (1 - flash), 0, alpha(SPARK, 1 - flash));
                    draw.halo(px, fx.y + 1.0, pz, 1.6f, alpha(HOT, 0.6f * (1 - flash)));
                }
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            for (int i = 0; i < LabSpell.PISTONS; i++) {
                float f = fire(i);
                if (age < f - 4 || age > f + 22) {
                    continue;
                }
                float t = age - f;
                float ext = t < 0 ? 0 : t < 1.5f ? easeOut(t / 1.5f) : t < 12 ? 1 : 1 - span(age, f + 12, f + 15);
                double baseY = fx.y - 1 + 0.65 * easeOut(span(age, f - 4, f)) - 0.65 * span(age, f + 16, f + 22);
                double px = fx.x + dirX(fx) * dist(i);
                double pz = fx.z + dirZ(fx) * dist(i);
                s.lightAt(px, fx.y, pz);
                s.push(px, baseY, pz);
                s.yaw(-fx.yaw);
                s.block(BASE, s.light());
                s.pushLocal(0, ext, 0);
                s.block(HEAD, s.light());
                s.pop();
                s.pop();
            }
        }
    }

    // ---------------------------------------------------------------- couronne de poinçons

    private static final class Spikes extends LabFx {
        private static final float ERUPT = 6;

        Spikes() {
            super(LabSpell.PUNCH_RING, 0xFFFF3B1E, 0xFFFFD24A, 3.4f, 14, 1.3f);
        }

        private static float angle(FxInstance fx, int j) {
            return j * TAU / LabSpell.RING_SPIKES + FxDraw.unit(fx.seed, 3) * TAU;
        }

        @Override
        void act(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.x, fx.y, fx.z, ModSounds.MAGE_CAST.get(), 0.7f, 1);
            }
            if (FxSounds.cue(fx, 2, age, (int) ERUPT)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.ANVIL_LAND, 0.6f, 1.3f);
                sound(fx.x, fx.y, fx.z, SoundEvents.PISTON_EXTEND, 1, 0.6f);
                for (int j = 0; j < LabSpell.RING_SPIKES; j++) {
                    float a = angle(fx, j);
                    double px = fx.x + Math.cos(a) * LabSpell.RING_RADIUS;
                    double pz = fx.z + Math.sin(a) * LabSpell.RING_RADIUS;
                    sparks(fx, 10 + j, 4, px, fx.y + 0.3, pz, 0.25f, 0.7f, fx.y);
                    if ((j & 1) == 0) {
                        debris(fx, 4, px, fx.y, pz, 0.2f);
                    }
                }
                dustRing(fx, 30, 20, fx.x, fx.y, fx.z, LabSpell.RING_RADIUS, 0.12f);
                shake(0.3f, fx.x, fx.y, fx.z);
            }
            if (FxSounds.cue(fx, 3, age, 24)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.PISTON_CONTRACT, 0.7f, 0.8f);
                steam(fx, 40, 8, fx.x, fx.y + 0.1, fx.z, LabSpell.RING_RADIUS, 0.05f, 0.7f);
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float open = easeOut(span(age, 0, ERUPT));
            float fade = 1 - span(age, 30, 40);
            draw.groundCircle(fx.x, fx.y, fx.z, LabSpell.RING_RADIUS + 0.8f, age * 0.03f, FxDraw.CIRCLE_MAGE,
                    (int) (fx.seed & 3), open, alpha(ARCANE, 0.9f * fade));
            float wave = span(age, ERUPT, ERUPT + 8);
            if (wave > 0 && wave < 1) {
                draw.shockRing(fx.x, fx.y, fx.z, LabSpell.RING_RADIUS + 2.5f * easeOut(wave),
                        alpha(ARCANE_PALE, 1 - wave), fx.seed);
            }
            float flash = span(age, ERUPT, ERUPT + 5);
            if (flash > 0 && flash < 1) {
                for (int j = 0; j < LabSpell.RING_SPIKES; j++) {
                    float a = angle(fx, j);
                    draw.halo(fx.x + Math.cos(a) * LabSpell.RING_RADIUS, fx.y + 0.3,
                            fx.z + Math.sin(a) * LabSpell.RING_RADIUS, 1.4f, alpha(HOT, 0.7f * (1 - flash)));
                }
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            float up = back(span(age, ERUPT, ERUPT + 3));
            float down = easeIn(span(age, 24, 34));
            if (age < ERUPT || down >= 1) {
                return;
            }
            float heat = 1 - span(age, ERUPT + 3, 26);
            s.lightAt(fx.x, fx.y, fx.z);
            int light = s.light();
            double y = fx.y - 1.8 + 1.8 * up * (1 - down);
            for (int j = 0; j < LabSpell.RING_SPIKES; j++) {
                float a = angle(fx, j);
                s.push(fx.x + Math.cos(a) * LabSpell.RING_RADIUS, y, fx.z + Math.sin(a) * LabSpell.RING_RADIUS);
                s.yaw((float) (Math.PI / 2 - a) * 57.29578f);
                s.pitch(16);
                s.box(0, 0.8f, 0, 0.24f, 1.6f, 0.24f, FxSolids.IRON, 0xFFB8B8C4, light);
                s.box(0, 0.3f, 0, 0.32f, 0.1f, 0.32f, FxSolids.BRASS, METAL, light);
                s.box(0, 1.7f, 0, 0.15f, 0.22f, 0.15f, FxSolids.IRON, heated(heat), heat > 0.3f ? s.glow() : light);
                s.box(0, 1.86f, 0, 0.07f, 0.12f, 0.07f, FxSolids.IRON, heated(heat), heat > 0.3f ? s.glow() : light);
                s.pop();
            }
        }
    }

    // ---------------------------------------------------------------- enclume de choc

    private static final class Anvil extends LabFx {
        private static final BlockState ANVIL = Blocks.ANVIL.defaultBlockState();
        private static final float HIGH = 5;

        Anvil() {
            super(LabSpell.SHOCK_ANVIL, 0xFFFFC43A, 0xFFFF3A2A, 3.4f, 16, 1.6f);
        }

        private static double height(float age) {
            float hit = LabSpell.SHOCK_ANVIL.hitTick;
            if (age < 8) {
                return HIGH + 0.6 - 0.9 * easeOut(span(age, 2, 8));
            }
            if (age < hit) {
                return (HIGH - 0.3) * (1 - easeIn(span(age, 8, hit)));
            }
            return -0.12 - 1.3 * easeIn(span(age, 32, 44));
        }

        @Override
        void act(FxInstance fx, int age) {
            int hit = LabSpell.SHOCK_ANVIL.hitTick;
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.x, fx.y + HIGH, fx.z, ModSounds.MAGE_CAST.get(), 1, 0.5f);
            }
            if (FxSounds.cue(fx, 2, age, 8)) {
                sound(fx.x, fx.y + HIGH, fx.z, SoundEvents.CHAIN_BREAK, 1, 0.6f);
            }
            if (FxSounds.cue(fx, 3, age, hit)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.ANVIL_LAND, 1.5f, 0.6f);
                sound(fx.x, fx.y, fx.z, ModSounds.GUARDIAN_SLAM.get(), 0.9f, 0.8f);
                ScreenFx.shockwave(fx.x, fx.y, fx.z, 5, 12, 0.6f);
                shake(0.55f, fx.x, fx.y, fx.z);
                sparks(fx, 10, 40, fx.x, fx.y + 0.3, fx.z, 0.45f, 0.45f, fx.y);
                dustRing(fx, 11, 26, fx.x, fx.y, fx.z, 0.7f, 0.28f);
                debris(fx, 18, fx.x, fx.y, fx.z, 0.32f);
                shards(fx, 12, 8, fx.x, fx.y + 0.4, fx.z, 0.22f, fx.y);
            }
            if (FxSounds.cue(fx, 4, age, hit + 3)) {
                dustRing(fx, 13, 16, fx.x, fx.y, fx.z, 1.6f, 0.16f);
                steam(fx, 14, 6, fx.x, fx.y + 0.2, fx.z, 1.2f, 0.05f, 1);
            }
            if (FxSounds.cue(fx, 5, age, 32)) {
                sound(fx.x, fx.y, fx.z, ModSounds.MAGE_CAST.get(), 0.6f, 0.7f);
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float hit = LabSpell.SHOCK_ANVIL.hitTick;
            float open = easeOut(span(age, 0, 6)) * (1 - span(age, hit, hit + 8));
            if (open > 0) {
                double py = fx.y + HIGH + 0.2;
                draw.circle(fx.x, py, fx.z, 0, -1, 0, 1.9f, age * 0.06f, FxDraw.CIRCLE_MAGE, (int) (fx.seed & 3),
                        open, alpha(ARCANE, 0.95f));
                draw.disc(fx.x, py - 0.02, fx.z, 0, -1, 0, 1.5f * open, -age * 0.1f, FxAtlas.RING,
                        alpha(ARCANE_PALE, open), 0.5f);
                draw.halo(fx.x, py, fx.z, 3.2f * open, alpha(VIOLET, 0.5f * open));
            }
            if (age > 8 && age < hit) {
                double ay = fx.y + height(age);
                draw.streak(fx.x, ay + 0.6, fx.z, fx.x, ay + 3, fx.z, 0.9f, alpha(ARCANE_PALE, 0.5f), 0.4f);
            }
            float wave = span(age, hit, hit + 12);
            if (wave > 0 && wave < 1) {
                draw.shockRing(fx.x, fx.y, fx.z, 0.6f + 4.6f * easeOut(wave), alpha(DUST, 1 - wave), fx.seed);
                draw.shockRing(fx.x, fx.y + 0.02, fx.z, 0.3f + 3.4f * easeOut(wave), alpha(SPARK, 0.8f * (1 - wave)),
                        fx.seed + 1);
                draw.flare(fx.x, fx.y + 0.5, fx.z, 3.5f * (1 - wave), 0, alpha(SPARK, 1 - wave));
            }
            float cracks = span(age, hit, hit + 1) * (1 - span(age, 30, 46));
            if (cracks > 0) {
                draw.groundCore(fx.x, fx.y + 0.03, fx.z, 2.6f, fx.seed % 7, FxAtlas.CRACKS, alpha(HOT, cracks), 0.3f);
            }
            float sink = span(age, 26, 32) * (1 - span(age, 42, 48));
            if (sink > 0) {
                draw.groundCircle(fx.x, fx.y, fx.z, 1.5f, -age * 0.05f, FxDraw.CIRCLE_MAGE, (int) (fx.seed + 1 & 3),
                        sink, alpha(ARCANE, 0.9f));
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            if (age < 2 || age > 44) {
                return;
            }
            double ay = fx.y + height(age);
            s.lightAt(fx.x, Math.max(fx.y, ay), fx.z);
            float sc = 1.6f * (1 - 0.5f * span(age, 36, 44));
            s.push(fx.x, ay, fx.z);
            s.yaw(-fx.yaw);
            s.scale(sc, sc, sc);
            s.block(ANVIL, s.light());
            s.pop();
        }
    }

    // ---------------------------------------------------------------- pluie de boulons

    private static final class Bolts extends LabFx {
        private static final int BOLTS = 24;
        private static final float FIRST = 10;
        private static final float FALL = 6;
        private static final float SKY = 6;

        Bolts() {
            super(LabSpell.BOLT_RAIN, 0xFFFF5A1E, 0xFF9A7BFF, 3.6f, 8, 1.4f);
        }

        private static float start(int j) {
            return FIRST + j * (LabSpell.BOLT_LAST - FALL - FIRST) / (BOLTS - 1);
        }

        private static double bx(FxInstance fx, int j) {
            float a = FxDraw.unit(fx.seed, j * 3) * TAU;
            return fx.x + Math.cos(a) * LabSpell.ZONE_RADIUS * Math.sqrt(FxDraw.unit(fx.seed, j * 3 + 1));
        }

        private static double bz(FxInstance fx, int j) {
            float a = FxDraw.unit(fx.seed, j * 3) * TAU;
            return fx.z + Math.sin(a) * LabSpell.ZONE_RADIUS * Math.sqrt(FxDraw.unit(fx.seed, j * 3 + 1));
        }

        @Override
        void act(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.x, fx.y + SKY, fx.z, ModSounds.MAGE_CAST.get(), 0.9f, 0.7f);
            }
            for (int j = 0; j < BOLTS; j++) {
                if (age == (int) Math.ceil(start(j) + FALL)) {
                    double x = bx(fx, j);
                    double z = bz(fx, j);
                    sparks(fx, 10 + j, 6, x, fx.y + 0.1, z, 0.24f, 0.75f, fx.y);
                    if (j % 3 == 0) {
                        sound(x, fx.y, z, SoundEvents.ANVIL_PLACE, 0.25f, 1.7f + 0.1f * (j % 4));
                        steam(fx, 60 + j, 2, x, fx.y + 0.1, z, 0.2f, 0.05f, 0.5f);
                    }
                }
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float open = easeOut(span(age, 0, 10)) * (1 - span(age, 44, 56));
            if (open > 0) {
                double py = fx.y + SKY + 0.4;
                draw.circle(fx.x, py, fx.z, 0, -1, 0, LabSpell.ZONE_RADIUS + 0.6f, age * 0.04f, FxDraw.CIRCLE_MAGE,
                        (int) (fx.seed & 3), open, alpha(VIOLET, 0.9f));
                draw.disc(fx.x, py - 0.02, fx.z, 0, -1, 0, (LabSpell.ZONE_RADIUS + 0.2f) * open, -age * 0.08f,
                        FxAtlas.RING, alpha(ARCANE_PALE, 0.8f * open), 0.4f);
                draw.halo(fx.x, py, fx.z, 5 * open, alpha(ARCANE, 0.35f * open));
            }
            draw.groundCircle(fx.x, fx.y, fx.z, LabSpell.ZONE_RADIUS, 0, FxDraw.CIRCLE_MAGE, (int) (fx.seed + 2 & 3),
                    open, alpha(ARCANE, 0.5f * open));
            for (int j = 0; j < BOLTS; j++) {
                float f = span(age, start(j), start(j) + FALL);
                if (f <= 0 || f >= 1) {
                    continue;
                }
                double x = bx(fx, j);
                double z = bz(fx, j);
                double y = fx.y + SKY - (SKY - 0.15) * easeIn(f);
                draw.streak(x, y + 0.4, z, x, y + 0.4 + 0.6 + 1.6 * f, z, 0.16f, alpha(SPARK, 0.9f), 0.7f);
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            s.lightAt(fx.x, fx.y, fx.z);
            int light = s.light();
            for (int j = 0; j < BOLTS; j++) {
                float t0 = start(j);
                if (age < t0 || age > t0 + FALL + 22) {
                    continue;
                }
                float f = span(age, t0, t0 + FALL);
                float sink = span(age, t0 + FALL + 14, t0 + FALL + 22);
                float heat = 1 - span(age, t0 + FALL, t0 + FALL + 12);
                int tint = heated(heat);
                int lit = heat > 0.35f ? s.glow() : light;
                double y = fx.y + SKY - (SKY - 0.15) * easeIn(f) - 0.45 * sink;
                s.push(bx(fx, j), y, bz(fx, j));
                s.yaw(FxDraw.unit(fx.seed, j * 3 + 2) * 360);
                if (f >= 1) {
                    s.pitch(24 * FxDraw.signed(fx.seed, j * 3 + 2));
                }
                s.box(0, 0.27f, 0, 0.13f, 0.54f, 0.13f, FxSolids.IRON, tint, lit);
                s.box(0, 0.6f, 0, 0.32f, 0.13f, 0.32f, FxSolids.IRON, tint, lit);
                s.yaw(45);
                s.box(0, 0.6f, 0, 0.32f, 0.13f, 0.32f, FxSolids.IRON, tint, lit);
                s.pop();
            }
        }
    }
}
