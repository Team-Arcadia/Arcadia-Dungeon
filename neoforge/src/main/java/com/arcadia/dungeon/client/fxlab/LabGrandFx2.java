package com.arcadia.dungeon.client.fxlab;

import com.arcadia.dungeon.client.fx.mesh.*;
import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.FxSounds;
import com.arcadia.dungeon.fxlab.LabSpell;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;

import static com.arcadia.dungeon.client.fx.mesh.FxEmit.*;

/**
 * Grands sorts d'essai, deuxième partie : arche d'engrenages (neuf engrenages géants en arche dans le ciel qui
 * font pleuvoir des pieux chauffés à blanc), flèche de cristal (tourelle d'améthyste cerclée de cuivre qui sort du
 * sol et tire des rayons) et marteau-pilon céleste (tête de piston géante qui sort d'un cercle du ciel et frappe).
 */
final class LabGrandFx2 {

    private LabGrandFx2() {}

    static void register() {
        LabClient.register(new Arch());
        LabClient.register(new Spire());
        LabClient.register(new Hammer());
    }

    // ---------------------------------------------------------------- arche d'engrenages

    private static final class Arch extends LabFx {
        private static final int GEARS = 9;
        private static final float SPAN = 10;
        private static final float BUILD = 14;
        private static final float FALL = 6;

        Arch() {
            super(LabSpell.GEAR_ARCH, 0xFFFFB32E, 0xFF4FA8FF, 5, 10, 2);
        }

        private static final double[] G = new double[3];

        /** Centre de l'engrenage g de l'arche (plan face au lanceur, en retrait derrière la zone), dans {@link #G}. */
        private static void gear(FxInstance fx, int g) {
            float yaw = fx.yaw * DEG;
            float fx0 = -(float) Math.sin(yaw);
            float fz0 = (float) Math.cos(yaw);
            float a = (float) Math.PI * (0.06f + 0.88f * g / (GEARS - 1));
            double side = Math.cos(a) * SPAN;
            G[0] = fx.x + fz0 * side + fx0 * 3;
            G[1] = fx.y + 3 + Math.sin(a) * LabSpell.ARCH_HEIGHT * 0.8f;
            G[2] = fx.z - fx0 * side + fz0 * 3;
        }

        private static final float DEG = (float) (Math.PI / 180);

        private static float drop(int i) {
            return BUILD + i * (LabSpell.ARCH_LAST - BUILD - FALL) / (float) LabSpell.ARCH_STAKES;
        }

        /** Point d'impact du pieu i dans la zone. */
        private static double impactX(FxInstance fx, int i) {
            float a = FxDraw.unit(fx.seed, 70 + i) * TAU;
            return fx.x + Math.cos(a) * LabSpell.ARCH_RADIUS * Math.sqrt(FxDraw.unit(fx.seed, 170 + i));
        }

        private static double impactZ(FxInstance fx, int i) {
            float a = FxDraw.unit(fx.seed, 70 + i) * TAU;
            return fx.z + Math.sin(a) * LabSpell.ARCH_RADIUS * Math.sqrt(FxDraw.unit(fx.seed, 170 + i));
        }

        @Override
        void act(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                sound(fx.x, fx.y + 10, fx.z, SoundEvents.IRON_DOOR_OPEN, 2, 0.4f);
                sound(fx.x, fx.y + 10, fx.z, SoundEvents.BEACON_ACTIVATE, 2, 0.7f);
            }
            if (age < BUILD && age % 3 == 0) {
                sound(fx.x, fx.y + 10, fx.z, SoundEvents.ANVIL_PLACE, 0.5f, 0.5f + age * 0.05f);
            }
            for (int i = 0; i < LabSpell.ARCH_STAKES; i++) {
                if (age == Math.round(drop(i) + FALL)) {
                    double ix = impactX(fx, i);
                    double iz = impactZ(fx, i);
                    if (i % 3 == 0) {
                        sound(ix, fx.y, iz, SoundEvents.ANVIL_LAND, 0.5f, 1.3f + 0.3f * FxDraw.unit(fx.seed, i));
                        LabStage.thud(ix, fx.y, iz, 0.5f);
                    }
                    sparks(fx, 300 + i, 5, ix, fx.y + 0.1, iz, 0.25f, 0.5f, fx.y);
                }
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            float build = easeOut(span(age, 0, BUILD));
            float fade = 1 - span(age, 80, 96);
            for (int g = 0; g < GEARS; g++) {
                gear(fx, g);
                float a = clamp(build * 1.6f - g * 0.07f) * fade;
                float yaw = fx.yaw * DEG;
                float nx = -(float) Math.sin(yaw);
                float nz = (float) Math.cos(yaw);
                draw.circle(G[0], G[1], G[2], nx, 0, nz, 2.6f, age * 0.03f * (g % 2 == 0 ? 1 : -1),
                        FxDraw.CIRCLE_ENGINEER, g & 3, a, alpha(main, 0.85f * a));
                FxMesh.ring(draw, G[0], G[1], G[2], nx, 0, nz, 2.3f, 0.22f, 0, 0, 1, alpha(accent, a), 0.6f);
                draw.halo(G[0], G[1], G[2], 4.5f * a, alpha(main, 0.4f * a));
            }
            for (int i = 0; i < LabSpell.ARCH_STAKES; i++) {
                float t0 = drop(i);
                float k = span(age, t0, t0 + FALL);
                if (age < t0) {
                    continue;
                }
                double ix = impactX(fx, i);
                double iz = impactZ(fx, i);
                gear(fx, i % GEARS);
                if (k < 1) {
                    double y = G[1] + (fx.y + 1.2 - G[1]) * easeIn(k);
                    double x = G[0] + (ix - G[0]) * easeIn(k);
                    double z = G[2] + (iz - G[2]) * easeIn(k);
                    draw.streak(G[0], G[1], G[2], x, y, z, 0.25f, alpha(accent, 0.7f), 0.8f);
                    draw.halo(x, y, z, 1.4f, alpha(main, 0.9f));
                } else {
                    float cool = span(age, t0 + FALL, t0 + FALL + 30);
                    float hit = 1 - span(age, t0 + FALL, t0 + FALL + 8);
                    draw.groundCore(ix, fx.y + 0.04, iz, 0.9f + 1.4f * hit, 0, FxAtlas.CRACKS,
                            alpha(main, (1 - cool) * fade), 0.4f);
                    if (hit > 0) {
                        FxMesh.flatRing(draw, ix, fx.y + 0.06, iz, 0.4f + 1.8f * (1 - hit), 0.25f,
                                alpha(0xFFFFFFFF, hit), 0.8f);
                        draw.column(ix, fx.y, iz, 0.8f, 3 * hit, FxDraw.FLAME, fx.seed + i, alpha(main, hit));
                    }
                }
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            float build = easeOut(span(age, 0, BUILD));
            float leave = 1 - easeIn(span(age, 84, 96));
            float yaw = fx.yaw;
            for (int g = 0; g < GEARS; g++) {
                gear(fx, g);
                float sc = clamp(build * 1.6f - g * 0.07f) * leave;
                if (sc <= 0.01f) {
                    continue;
                }
                s.push(G[0], G[1], G[2]);
                s.yaw(-yaw);
                s.scale(sc, sc, sc);
                s.gear(2.1f, 0.35f, 16, age * (g % 2 == 0 ? 3 : -3) + g * 11, g % 3 == 1 ? FxSolids.COPPER
                        : FxSolids.BRASS, 0xFFFFFFFF, s.glow());
                s.pop();
            }
            for (int i = 0; i < LabSpell.ARCH_STAKES; i++) {
                float t0 = drop(i);
                if (age < t0) {
                    continue;
                }
                float k = span(age, t0, t0 + FALL);
                double ix = impactX(fx, i);
                double iz = impactZ(fx, i);
                gear(fx, i % GEARS);
                double x = G[0] + (ix - G[0]) * easeIn(k);
                double y = G[1] + (fx.y - 0.6 - G[1]) * easeIn(k);
                double z = G[2] + (iz - G[2]) * easeIn(k);
                float out = 1 - easeIn(span(age, 86, 96));
                if (out <= 0.01f) {
                    continue;
                }
                float heat = 1 - span(age, t0 + FALL, t0 + FALL + 30);
                s.push(x, y, z);
                s.alignY((float) (G[0] - ix), (float) (G[1] - fx.y), (float) (G[2] - iz));
                s.scale(out, out, out);
                s.box(0, 1.1f, 0, 0.22f, 2.2f, 0.22f, FxSolids.IRON, heated(heat), s.glow());
                s.box(0, 0.2f, 0, 0.12f, 0.4f, 0.12f, FxSolids.IRON, heated(heat), s.glow());
                s.box(0, 2.1f, 0, 0.42f, 0.16f, 0.42f, FxSolids.BRASS, 0xFFFFFFFF, s.light());
                s.pop();
            }
        }
    }

    // ---------------------------------------------------------------- flèche de cristal

    private static final class Spire extends LabFx {
        private static final float RISE = 14;
        private static final int SHOT_TICKS = 12;

        Spire() {
            super(LabSpell.CRYSTAL_SPIRE, 0xFFC86BFF, 0xFF5FF6FF, 3, 14, 1.5f);
        }

        @Override
        int lead(FxInstance fx) {
            return fx.phase == 0 ? spell.charge : 0;
        }

        @Override
        int actTicks(FxInstance fx) {
            return fx.phase == 0 ? super.actTicks(fx) : SHOT_TICKS;
        }

        /** Hauteur de la flèche (0 à 1) à l'âge donné depuis la relâche. */
        private float height(float age) {
            int end = spell.fxTicks - spell.charge;
            return easeOut(span(age, 0, RISE)) * (1 - easeIn(span(age, end - 14, end)));
        }

        @Override
        void act(FxInstance fx, int age) {
            if (fx.phase > 0) {
                if (FxSounds.cue(fx, 1, age, 0)) {
                    sound(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_BLOCK_BREAK, 1.5f, 0.6f);
                    sound(fx.x, fx.y, fx.z, SoundEvents.BEACON_DEACTIVATE, 1, 1.8f);
                    sparks(fx, 10, 12, fx.x, fx.y, fx.z, 0.35f, 0.3f, fx.y - 1);
                    LabStage.thud(fx.x, fx.y, fx.z, 0.6f);
                }
                return;
            }
            if (age < RISE && age % 2 == 0) {
                sound(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_CLUSTER_PLACE, 1.5f, 0.5f + age * 0.06f);
                sound(fx.x, fx.y, fx.z, SoundEvents.PISTON_EXTEND, 0.6f, 0.5f);
            }
            if (FxSounds.cue(fx, 2, age, (int) RISE)) {
                sound(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_BLOCK_CHIME, 2, 0.5f);
            }
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase > 0) {
                FxInstance base = LabClient.find(spell, fx.seed, 0);
                double tx = base != null ? base.x : fx.x;
                double ty = base != null ? base.y + LabSpell.SPIRE_HEIGHT + 0.6 : fx.y + 6;
                double tz = base != null ? base.z : fx.z;
                float k = 1 - span(age, 2, SHOT_TICKS);
                draw.beam(tx, ty, tz, fx.x, fx.y, fx.z, 0.9f * k, alpha(main, k));
                draw.beam(tx, ty, tz, fx.x, fx.y, fx.z, 0.3f * k, alpha(0xFFFFFFFF, k));
                draw.lightning(tx, ty, tz, fx.x, fx.y, fx.z, fx.seed + (long) age, 12, 0.5f, 0.12f, alpha(accent, k),
                        2);
                draw.flare(fx.x, fx.y, fx.z, 3 * k, age * 0.2f, alpha(0xFFFFFFFF, k));
                FxMesh.gyro(draw, fx.x, fx.y, fx.z, 0.6f + 1.2f * (1 - k), 0.1f, age * 0.3f, alpha(accent, k), 0.6f);
                return;
            }
            float h = height(age) * LabSpell.SPIRE_HEIGHT;
            double top = fx.y + h + 0.6;
            draw.groundCircle(fx.x, fx.y, fx.z, 3.4f, age * 0.02f, FxDraw.CIRCLE_MAGE, 1, height(age),
                    alpha(main, 0.8f));
            FxMesh.rays(draw, fx.x, fx.y, fx.z, 4.5f, 12, fx.seed, alpha(accent, 0.7f * height(age)));
            draw.beam(fx.x, fx.y, fx.z, fx.x, top, fx.z, 0.8f, alpha(main, 0.6f * height(age)));
            FxMesh.orb(draw, fx.x, top + 0.6, fx.z, 0.35f + 0.08f * (float) Math.sin(age * 0.5f), age * 0.2f,
                    alpha(accent, height(age)), alpha(main, height(age)));
            for (int k = 0; k < 3; k++) {
                float y = (float) (fx.y + h * (0.3f + 0.3f * k));
                FxMesh.ring(draw, fx.x, y, fx.z, 0, 1, 0, 1.1f - 0.2f * k, 0.12f, age * 0.1f * (k % 2 == 0 ? 1 : -1),
                        0, 1, alpha(accent, height(age)), 0.6f);
            }
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            if (fx.phase > 0) {
                return;
            }
            float h = height(age);
            if (h <= 0.01f) {
                return;
            }
            float sink = (1 - h) * LabSpell.SPIRE_HEIGHT;
            BlockState body = Blocks.AMETHYST_BLOCK.defaultBlockState();
            BlockState bud = Blocks.BUDDING_AMETHYST.defaultBlockState();
            BlockState tip = Blocks.AMETHYST_CLUSTER.defaultBlockState()
                    .setValue(AmethystClusterBlock.FACING, Direction.UP);
            // Corps en trois tronçons qui s'affinent, sortis du sol (le bas reste sous terre pendant la montée).
            for (int k = 0; k < 4; k++) {
                float w = 1.5f - 0.3f * k;
                float y = k * 1.35f - sink;
                if (y + 1.35f < -0.2f) {
                    continue;
                }
                s.push(fx.x, fx.y + y, fx.z);
                s.yaw(k * 23 + age * 0.6f);
                s.scale(w, 1.35f, w);
                s.block(k % 2 == 0 ? body : bud, s.glow());
                s.pop();
            }
            s.push(fx.x, fx.y + 4 * 1.35f - sink, fx.z);
            s.scale(1.6f, 1.8f, 1.6f);
            s.block(tip, s.glow());
            s.pop();
            // Bagues de cuivre qui tournent autour du cristal.
            for (int k = 0; k < 3; k++) {
                s.push(fx.x, fx.y + (0.9f + 1.5f * k) - sink, fx.z);
                s.pitch(90);
                s.gear(1.05f - 0.15f * k, 0.18f, 12, age * (k % 2 == 0 ? 6 : -6), FxSolids.COPPER, 0xFFFFFFFF,
                        s.light());
                s.pop();
            }
        }
    }

    // ---------------------------------------------------------------- marteau-pilon céleste

    private static final class Hammer extends LabFx {
        private static final float SLAM = 12;
        private static final float HEAD = 5;

        Hammer() {
            super(LabSpell.SKY_HAMMER, 0xFFFFD04A, 0xFFFF2E4A, 5, 30, 2.5f);
        }

        /** Hauteur du bas de la tête au-dessus du sol, âge depuis le lancement. */
        private float headY(float age) {
            int c = spell.charge;
            if (age < c) {
                return LabSpell.HAMMER_HEIGHT - 5 * easeOut(age / c);
            }
            float t = age - c;
            if (t < SLAM) {
                return (LabSpell.HAMMER_HEIGHT - 5) * (1 - easeIn(t / SLAM));
            }
            return LabSpell.HAMMER_HEIGHT * easeIn(span(t, 40, 66));
        }

        @Override
        void act(FxInstance fx, int age) {
            if (age < SLAM && age % 2 == 0) {
                sound(fx.x, fx.y + 6, fx.z, SoundEvents.PISTON_EXTEND, 2, 0.4f + age * 0.02f);
            }
            if (FxSounds.cue(fx, 1, age, (int) SLAM)) {
                LabStage.release(fx.x, fx.y, fx.z, 3, accent, 18);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.GENERIC_EXPLODE, 3, 0.4f);
                sound(fx.x, fx.y, fx.z, SoundEvents.ANVIL_LAND, 3, 0.4f);
                sound(fx.x, fx.y, fx.z, SoundEvents.WARDEN_SONIC_BOOM, 2, 0.5f);
                sparks(fx, 700, 50, fx.x, fx.y + 0.2, fx.z, 0.8f, 0.3f, fx.y);
                dustRing(fx, 701, 40, fx.x, fx.y, fx.z, HEAD, 0.4f);
            }
            if (FxSounds.cue(fx, 2, age, 40)) {
                sound(fx.x, fx.y + 6, fx.z, SoundEvents.PISTON_CONTRACT, 2, 0.4f);
            }
        }

        @Override
        float blastAt() {
            return SLAM;
        }

        @Override
        void preGlow(FxInstance fx, float age, FxDraw draw) {
            shaft(fx, age, draw);
        }

        private void shaft(FxInstance fx, float age, FxDraw draw) {
            float y = headY(age);
            double top = fx.y + LabSpell.HAMMER_HEIGHT + 4;
            FxMesh.pillar(draw, fx.x, fx.y + y + HEAD, fx.z, 1.4f, (float) (top - fx.y - y - HEAD), age,
                    alpha(main, 0.5f));
            draw.halo(fx.x, fx.y + y, fx.z, 9, alpha(accent, 0.4f));
        }

        @Override
        void glow(FxInstance fx, float age, FxDraw draw) {
            shaft(fx, age + spell.charge, draw);
            float t = age - SLAM;
            if (t >= 0) {
                float k = span(t, 0, 36);
                float grow = easeOut(span(t, 0, 14));
                float fade = 1 - easeIn(k);
                FxMesh.wall(draw, fx.x, fx.y, fx.z, HEAD + 14 * grow, 6 * fade, alpha(accent, fade), 0.6f);
                FxMesh.flatRing(draw, fx.x, fx.y + 0.1, fx.z, HEAD + 18 * grow, 1.5f * fade, alpha(0xFFFFFFFF, fade),
                        0.9f);
                draw.shockRing(fx.x, fx.y, fx.z, HEAD + 16 * grow, alpha(main, fade), fx.seed);
                FxMesh.rays(draw, fx.x, fx.y, fx.z, HEAD * 2.5f, 22, fx.seed, alpha(accent, 0.9f * (1 - span(t, 20,
                        58))));
                draw.ground(fx.x, fx.y + 0.04, fx.z, HEAD * 1.6f, 0.3f, FxAtlas.CRACKS, alpha(main, 1 - span(t, 30, 58)));
            }
        }

        @Override
        void preSolids(FxInstance fx, float age, FxSolids s) {
            head(fx, age, s);
        }

        @Override
        void solids(FxInstance fx, float age, FxSolids s) {
            head(fx, age + spell.charge, s);
        }

        /** Tête de piston géante (modèle du piston, face en bas) et tige rivetée jusqu'au cercle du ciel. */
        private void head(FxInstance fx, float age, FxSolids s) {
            float y = headY(age);
            if (y > LabSpell.HAMMER_HEIGHT + 3) {
                return;
            }
            BlockState piston = Blocks.PISTON.defaultBlockState().setValue(DirectionalBlock.FACING, Direction.DOWN);
            s.lightAt(fx.x, fx.y + y, fx.z);
            s.push(fx.x, fx.y + y, fx.z);
            s.scale(HEAD, HEAD * 0.6f, HEAD);
            s.block(piston, s.glow());
            s.pop();
            double top = fx.y + LabSpell.HAMMER_HEIGHT + 4;
            double base = fx.y + y + HEAD * 0.6f;
            float len = (float) (top - base);
            if (len > 0.1f) {
                s.push(fx.x, base, fx.z);
                s.box(0, len / 2, 0, 1.6f, len, 1.6f, FxSolids.IRON, 0xFFC8C8D2, s.glow());
                for (int k = 0; k < 4; k++) {
                    s.box(0, 0.6f + k * len / 4, 0, 2.2f, 0.4f, 2.2f, FxSolids.BRASS, 0xFFFFFFFF, s.glow());
                }
                s.pop();
            }
        }
    }
}
