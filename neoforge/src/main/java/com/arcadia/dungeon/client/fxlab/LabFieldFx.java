package com.arcadia.dungeon.client.fxlab;

import com.arcadia.dungeon.client.fx.mesh.*;
import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.FxSounds;
import com.arcadia.dungeon.fxlab.LabSpell;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.state.BlockState;

import static com.arcadia.dungeon.client.fx.mesh.FxEmit.*;

/**
 * Sorts d'essai de zone : broyeur d'engrenages (cercle de cristal, trois engrenages de cuivre qui s'engrènent au
 * sol, cristaux aux moyeux), arc en chaîne (cristal au-dessus de la main, paratonnerres qui jaillissent près de
 * chaque cible, arc qui saute de l'un à l'autre), geyser de vapeur (sceau fissuré, tuyère de cuivre, jet de
 * vapeur et rivets projetés).
 */
final class LabFieldFx {

    private static final double[] HAND = new double[3];

    private LabFieldFx() {}

    static void register() {
        LabClient.register(new Gears());
        LabClient.register(new Tesla());
        LabClient.register(new Geyser());
    }

    // ---------------------------------------------------------------- broyeur d'engrenages

    private static final class Gears extends LabFx {
        private static final float BIG = 1.25f;
        private static final float SMALL = 0.75f;
        private static final int BIG_TEETH = 12;
        private static final int SMALL_TEETH = 8;

        Gears() {
            super(LabSpell.GEAR_GRINDER, 0xFFFFB52E, 0xFF2EE6C8, 3.6f, 10, 1.2f);
        }

        /** Angle (radians) de l'engrenage satellite {@code j} (0 ou 1) autour du grand. */
        private static float around(FxInstance fx, int j) {
            return FxDraw.unit(fx.seed, 1) * TAU + j * 2.6f;
        }

        @Override
        void act(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.x, fx.y, fx.z, ModSounds.MAGE_CAST.get(), 0.8f, 0.9f);
            }
            if (FxSounds.cue(fx, 2, age, 6)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.PISTON_EXTEND, 0.8f, 0.5f);
                debris(fx, 10, fx.x, fx.y, fx.z, 0.2f);
            }
            if (age >= 14 && age <= 78) {
                if (age % 2 == 0) {
                    for (int j = 0; j < 2; j++) {
                        float a = around(fx, j);
                        sparks(fx, age * 2 + j, 3, fx.x + Math.cos(a) * BIG, fx.y + 0.2, fx.z + Math.sin(a) * BIG,
                                0.25f, 0.55f, fx.y);
                    }
                }
                if (age % 10 == 4) {
                    sound(fx.x, fx.y, fx.z, SoundEvents.GRINDSTONE_USE, 0.6f, 0.8f);
                    steam(fx, 50 + age, 3, fx.x, fx.y + 0.2, fx.z, LabSpell.ZONE_RADIUS, 0.05f, 0.6f);
                }
            }
            if (FxSounds.cue(fx, 3, age, 80)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.PISTON_CONTRACT, 0.8f, 0.6f);
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float open = easeOut(span(age, 0, 10));
            float fade = 1 - span(age, 80, 90);
            draw.groundCircle(fx.x, fx.y, fx.z, LabSpell.ZONE_RADIUS + 0.4f, -age * 0.02f, FxDraw.CIRCLE_MAGE,
                    (int) (fx.seed & 3), open, alpha(ARCANE, 0.85f * fade));
            draw.ground(fx.x, fx.y + 0.04, fx.z, LabSpell.ZONE_RADIUS * 2.2f, 0, FxAtlas.HALO,
                    alpha(ARCANE, 0.3f * open * fade));
            float up = easeOut(span(age, 6, 14)) * fade;
            if (up > 0) {
                double y = fx.y + 0.45;
                draw.sprite(fx.x, y, fx.z, 0.7f, age * 0.1f, FxAtlas.SHARD, alpha(ARCANE_PALE, up), 0.7f);
                draw.halo(fx.x, y, fx.z, 1.3f, alpha(ARCANE, 0.7f * up));
                for (int j = 0; j < 2; j++) {
                    float a = around(fx, j);
                    double cx = fx.x + Math.cos(a) * (BIG + SMALL + 0.02);
                    double cz = fx.z + Math.sin(a) * (BIG + SMALL + 0.02);
                    draw.sprite(cx, y, cz, 0.45f, -age * 0.15f, FxAtlas.SHARD, alpha(ARCANE_PALE, up), 0.7f);
                    draw.halo(cx, y, cz, 0.9f, alpha(ARCANE, 0.6f * up));
                }
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            float rise = easeOut(span(age, 6, 14));
            float sink = span(age, 80, 90);
            if (rise <= 0 || sink >= 1) {
                return;
            }
            s.lightAt(fx.x, fx.y, fx.z);
            int light = s.light();
            double y = fx.y + 0.12 - 0.3 * (1 - rise) - 0.35 * sink;
            float turn = age * 4;
            gear(s, fx.x, y, fx.z, BIG, BIG_TEETH, turn, light);
            for (int j = 0; j < 2; j++) {
                float a = around(fx, j);
                double d = BIG + SMALL + 0.02;
                float mesh = 180f / SMALL_TEETH + a * 57.29578f * (1 + BIG / SMALL);
                gear(s, fx.x + Math.cos(a) * d, y + 0.01 * (j + 1), fx.z + Math.sin(a) * d, SMALL, SMALL_TEETH,
                        -turn * BIG / SMALL + mesh, light);
            }
        }

        private static void gear(FxSolids s, double x, double y, double z, float r, int teeth, float degrees,
                                 int light) {
            s.push(x, y, z);
            s.yaw(degrees);
            float side = 1.5f * r;
            s.box(0, 0, 0, side, 0.14f, side, FxSolids.COPPER, METAL, light);
            s.yaw(45);
            s.box(0, 0, 0, side, 0.14f, side, FxSolids.COPPER, METAL, light);
            s.box(0, 0.06f, 0, side * 0.5f, 0.06f, side * 0.5f, FxSolids.IRON, 0xFFC8C0B8, light);
            s.box(0, 0.1f, 0, r * 0.35f, 0.12f, r * 0.35f, FxSolids.BRASS, METAL, light);
            float width = (float) (Math.PI * r / teeth);
            for (int k = 0; k < teeth; k++) {
                s.pushLocal(0, 0, 0);
                s.yaw(k * 360f / teeth);
                s.box(0, 0, r * 0.98f, width, 0.14f, 0.32f, FxSolids.COPPER, 0xFFE8D0C0, light);
                s.pop();
            }
            s.pop();
        }
    }

    // ---------------------------------------------------------------- arc en chaîne

    private static final class Tesla extends LabFx {
        private static final BlockState ROD = Blocks.LIGHTNING_ROD.defaultBlockState()
                .setValue(LightningRodBlock.FACING, Direction.UP);
        private static final float ROD_SCALE = 1.5f;

        Tesla() {
            super(LabSpell.TESLA_CHAIN, 0xFF6FE8FF, 0xFFB070FF, 2.4f, 4, 1.1f);
        }

        private static float delay(FxInstance fx) {
            return fx.phase * LabSpell.TESLA_STEP;
        }

        private static double rodX(FxInstance fx) {
            return fx.x + Math.cos(fx.yaw * 0.017453292f + fx.phase) * 0.95;
        }

        private static double rodZ(FxInstance fx) {
            return fx.z + Math.sin(fx.yaw * 0.017453292f + fx.phase) * 0.95;
        }

        private static double rodTop(FxInstance fx) {
            return fx.y + ROD_SCALE + 0.05;
        }

        @Override
        public int durationTicks(FxInstance fx) {
            return spell.fxTicks + LabSpell.TESLA_STEP * fx.phase;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            super.start(fx, distance);
            FxInstance prev = fx.phase > 0 ? LabClient.find(LabSpell.TESLA_CHAIN, fx.seed, fx.phase - 1) : null;
            if (prev != null) {
                fx.ox = rodX(prev);
                fx.oy = rodTop(prev);
                fx.oz = rodZ(prev);
            } else {
                casterHand(fx, HAND);
                fx.ox = HAND[0];
                fx.oy = HAND[1] + 0.5;
                fx.oz = HAND[2];
            }
        }

        @Override
        void act(FxInstance fx, int age) {
            int at = (int) delay(fx);
            if (fx.phase == 0 && FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.ox, fx.oy, fx.oz, ModSounds.MAGE_CAST.get(), 0.7f, 1.4f);
            }
            if (FxSounds.cue(fx, 2, age, Math.max(0, at - 3))) {
                sound(fx.x, fx.y, fx.z, SoundEvents.PISTON_EXTEND, 0.5f, 1.6f);
            }
            if (FxSounds.cue(fx, 3, age, at)) {
                sound(fx.x, fx.y, fx.z, ModSounds.TURRET_SHOOT.get(), 0.8f, 1.3f);
                sound(fx.x, fx.y, fx.z, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.35f, 1.8f);
                sparks(fx, 10, 14, rodX(fx), rodTop(fx), rodZ(fx), 0.3f, 0.4f, fx.y);
                sparks(fx, 11, 10, fx.x, fx.y + 1, fx.z, 0.25f, 0.3f, fx.y);
                shake(0.12f, fx.x, fx.y, fx.z);
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float la = age - delay(fx);
            if (fx.phase == 0) {
                float c = span(age, 0, 3) * (1 - span(age, 12, 18)) * nearFade(fx.ox, fx.oy, fx.oz);
                if (c > 0) {
                    draw.sprite(fx.ox, fx.oy, fx.oz, 0.6f, age * 0.2f, FxAtlas.SHARD, alpha(ARCANE_PALE, c), 0.8f);
                    draw.halo(fx.ox, fx.oy, fx.oz, 1.4f, alpha(ARCANE, 0.8f * c));
                    draw.disc(fx.ox, fx.oy - 0.25, fx.oz, 0, 1, 0, 0.6f, age * 0.2f, FxAtlas.RING,
                            alpha(ARCANE, c), 0.4f);
                }
            }
            float circle = span(la, -4, 0) * (1 - span(la, 20, 28));
            if (circle > 0) {
                draw.groundCircle(rodX(fx), fx.y, rodZ(fx), 0.8f, age * 0.06f, FxDraw.CIRCLE_MAGE, fx.phase & 3,
                        circle, alpha(ARCANE, 0.9f));
            }
            if (la >= 0 && la < 9) {
                float fade = 1 - span(la, 5, 9);
                long seed = fx.seed + fx.phase * 31L + (long) (age / 2);
                double tx = rodX(fx);
                double ty = rodTop(fx);
                double tz = rodZ(fx);
                draw.lightning(fx.ox, fx.oy, fx.oz, tx, ty, tz, seed, 10, 0.45f, 0.14f, alpha(ARCANE_PALE, fade), 2);
                draw.lightning(fx.ox, fx.oy, fx.oz, tx, ty, tz, seed + 7, 8, 0.3f, 0.06f, alpha(SPARK, fade), 0);
                if (la >= 1) {
                    draw.lightning(tx, ty, tz, fx.x, fx.y + 1, fx.z, seed + 3, 6, 0.3f, 0.1f,
                            alpha(ARCANE_PALE, fade), 1);
                }
                draw.flare(tx, ty, tz, 1.2f * fade, age, alpha(ARCANE_PALE, fade));
                draw.halo(fx.x, fx.y + 1, fx.z, 1.5f, alpha(ARCANE, 0.6f * fade));
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            float la = age - delay(fx);
            float rise = back(span(la, -3, 1));
            float sink = span(la, 20, 28);
            if (la < -3 || sink >= 1) {
                return;
            }
            double x = rodX(fx);
            double z = rodZ(fx);
            double y = fx.y - (ROD_SCALE + 0.1) * (1 - rise) - (ROD_SCALE + 0.1) * sink;
            s.lightAt(x, fx.y, z);
            float heat = la < 0 ? 0 : 1 - span(la, 2, 14);
            s.push(x, y, z);
            s.scale(ROD_SCALE, ROD_SCALE, ROD_SCALE);
            s.block(ROD, heat > 0.2f ? s.glow() : s.light());
            s.pop();
            s.push(x, y, z);
            for (int k = 0; k < 3; k++) {
                s.box(0, 0.3f + k * 0.32f, 0, 0.3f, 0.07f, 0.3f, FxSolids.BRASS, heated(heat * (k + 1) / 3f),
                        heat > 0.3f ? s.glow() : s.light());
            }
            s.box(0, 0.04f, 0, 0.6f, 0.08f, 0.6f, FxSolids.DARK, 0xFF9090A0, s.light());
            s.pop();
        }
    }

    // ---------------------------------------------------------------- geyser de vapeur

    private static final class Geyser extends LabFx {
        private static final float JET = 10;
        private static final float JET_END = 40;

        Geyser() {
            super(LabSpell.STEAM_GEYSER, 0xFF5FFFE0, 0xFFFF8A3A, 2.6f, 10, 1.2f);
        }

        @Override
        void act(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.x, fx.y, fx.z, ModSounds.MAGE_CAST.get(), 0.7f, 0.8f);
            }
            if (FxSounds.cue(fx, 2, age, 4)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.PISTON_EXTEND, 0.7f, 0.7f);
                debris(fx, 8, fx.x, fx.y, fx.z, 0.18f);
            }
            if (FxSounds.cue(fx, 3, age, (int) JET)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.FIRE_EXTINGUISH, 1.2f, 0.5f);
                sound(fx.x, fx.y, fx.z, SoundEvents.LAVA_EXTINGUISH, 1, 0.7f);
                shards(fx, 10, 12, fx.x, fx.y + 0.8, fx.z, 0.22f, fx.y);
                sparks(fx, 11, 18, fx.x, fx.y + 0.8, fx.z, 0.3f, 0.8f, fx.y);
                shake(0.3f, fx.x, fx.y, fx.z);
            }
            if (age >= JET && age < JET_END) {
                steam(fx, 100 + age, age < JET + 6 ? 8 : 5, fx.x, fx.y + 0.85, fx.z, 0.22f, 0.5f, 1.3f);
                if (age % 8 == 2) {
                    sound(fx.x, fx.y, fx.z, SoundEvents.FIRE_EXTINGUISH, 0.5f, 0.8f);
                }
            }
            if (age >= JET_END && age < JET_END + 10 && age % 3 == 0) {
                steam(fx, 200 + age, 2, fx.x, fx.y + 0.8, fx.z, 0.2f, 0.12f, 0.8f);
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float open = easeOut(span(age, 0, 8));
            float fade = 1 - span(age, 48, 60);
            draw.groundCircle(fx.x, fx.y, fx.z, 1.8f, age * 0.03f, FxDraw.CIRCLE_MAGE, (int) (fx.seed & 3), open,
                    alpha(ARCANE, 0.9f * fade));
            draw.groundCore(fx.x, fx.y + 0.04, fx.z, 2.2f, fx.seed % 5, FxAtlas.CRACKS, alpha(ARCANE_PALE,
                    0.8f * open * fade), 0.4f);
            float jet = span(age, JET, JET + 3) * (1 - span(age, JET_END - 6, JET_END));
            if (jet > 0) {
                for (int h = 0; h < 7; h++) {
                    float k = h / 7f;
                    draw.sprite(fx.x, fx.y + 0.9 + h * 0.75 * jet, fx.z, (0.8f + 0.35f * h) * (0.7f + 0.3f * jet),
                            age * 0.12f + h, FxAtlas.SMOKE, alpha(STEAM, 0.6f * jet * (1 - k)), 0);
                }
                draw.halo(fx.x, fx.y + 0.9, fx.z, 1.6f, alpha(ARCANE, 0.6f * jet));
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            float rise = easeOut(span(age, 4, 10));
            float sink = span(age, 44, 54);
            if (rise <= 0 || sink >= 1) {
                return;
            }
            s.lightAt(fx.x, fx.y, fx.z);
            int light = s.light();
            float heat = span(age, JET, JET + 4) * (1 - span(age, JET_END, JET_END + 12));
            s.push(fx.x, fx.y - 0.9 * (1 - rise) - 0.95 * sink, fx.z);
            s.yaw(-fx.yaw);
            s.box(0, 0.35f, 0, 0.55f, 0.7f, 0.55f, FxSolids.COPPER, METAL, light);
            s.box(0, 0.08f, 0, 0.8f, 0.16f, 0.8f, FxSolids.DARK, 0xFF9090A0, light);
            s.box(0, 0.62f, 0, 0.75f, 0.12f, 0.75f, FxSolids.COPPER, 0xFFD0B8A8, light);
            for (int k = 0; k < 4; k++) {
                float cx = (k & 1) == 0 ? -0.3f : 0.3f;
                float cz = k < 2 ? -0.3f : 0.3f;
                s.box(cx, 0.7f, cz, 0.08f, 0.05f, 0.08f, FxSolids.BRASS, METAL, light);
            }
            s.box(0, 0.75f, 0, 0.42f, 0.08f, 0.42f, FxSolids.IRON, heated(heat), heat > 0.3f ? s.glow() : light);
            s.pop();
        }
    }
}
