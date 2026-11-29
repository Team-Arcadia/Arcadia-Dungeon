package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * Gardien : or et lumière sacrée, lourde. Charge = prise d'élan (cercle sacré, FOV resserré), course (ruban
 * d'or épais, mur de lumière devant, braises), arrivée (onde déchirée, fissures, colonne de lumière, centaines
 * d'étincelles, débris, impact frame pour le lanceur). Rempart = grand cercle tracé, colonne qui s'abat, bulles
 * à fresnel sur chaque allié avec éclats en orbite, puis bris en éclats.
 */
final class GuardianFx {

    private static final int GOLD = FxColors.GUARDIAN;
    private static final int WHITE_GOLD = 0xFFFFF1C8;
    private static final int DEEP_GOLD = 0xFFE0861E;
    private static final float DASH_LENGTH = 7;
    private static final double WARD_RADIUS = 8;
    private static final int MAX_WARDED = 6;

    private GuardianFx() {}

    static void register() {
        FxEngine.register(SkillFxHandlers.id("charge"), new Charge());
        FxEngine.register(SkillFxHandlers.id("ward"), new Ward());
    }

    // ---------------------------------------------------------------- Charge

    private static final class Charge implements FxHandler {
        private final double[] head = new double[3];

        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("charge", fx.phase);
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = GOLD;
            fx.lod = SkillFxHandlers.lod(distance);
            double rad = Math.toRadians(fx.yaw);
            fx.dx = (float) -Math.sin(rad);
            fx.dy = 0;
            fx.dz = (float) Math.cos(rad);
        }

        /** Tête de la course : le lanceur s'il est visible, sinon la ligne du regard. */
        private void head(FxInstance fx, float age, float partial) {
            Player caster = FxOrigin.caster(fx);
            if (caster != null && age < SkillTimelines.CHARGE_DASH + 2) {
                head[0] = caster.xo + (caster.getX() - caster.xo) * partial;
                head[1] = caster.yo + (caster.getY() - caster.yo) * partial;
                head[2] = caster.zo + (caster.getZ() - caster.zo) * partial;
                return;
            }
            float d = DASH_LENGTH * FxCurves.easeOutCubic(FxCurves.window(age, SkillTimelines.CHARGE_WINDUP,
                    SkillTimelines.CHARGE_DASH));
            head[0] = fx.x + fx.dx * d;
            head[1] = fx.y;
            head[2] = fx.z + fx.dz * d;
        }

        @Override
        public void tick(FxInstance fx, int age) {
            boolean local = FxOrigin.isLocal(fx);
            if (fx.phase == SkillFx.CAST) {
                if (FxSounds.cue(fx, 1, age, 0)) {
                    FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.ARMOR_EQUIP_NETHERITE, 0.9f, 0.7f);
                    FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BEACON_POWER_SELECT, 0.35f, 1.6f);
                    if (local) {
                        ScreenFx.pullFov(0.05f);
                    }
                }
                if (FxSounds.cue(fx, 2, age, SkillTimelines.CHARGE_WINDUP)) {
                    FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.PLAYER_ATTACK_SWEEP, 0.9f, 0.55f);
                    FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BLAZE_SHOOT, 0.3f, 0.6f);
                    if (local) {
                        ScreenFx.kickFov(0.08f);
                        ScreenFx.kick(0, -1.2f, 0);
                    }
                }
                if (age >= SkillTimelines.CHARGE_WINDUP && age < SkillTimelines.CHARGE_DASH) {
                    head(fx, age, 1);
                    int n = SkillFxHandlers.count(fx, 8);
                    for (int i = 0; i < n; i++) {
                        int k = age * 40 + i * 4;
                        FxParticles.spawn(i % 3 == 0 ? FxParticles.EMBER : FxParticles.SPARK,
                                head[0] + FxDraw.signed(fx.seed, k) * 0.5, head[1] + 0.3 + FxDraw.unit(fx.seed, k + 1) * 1.5,
                                head[2] + FxDraw.signed(fx.seed, k + 2) * 0.5,
                                -fx.dx * 0.35f + FxDraw.signed(fx.seed, k + 3) * 0.06f, 0.04f + FxDraw.unit(fx.seed, k) * 0.05f,
                                -fx.dz * 0.35f + FxDraw.signed(fx.seed, k + 1) * 0.06f, 10, 0.12f,
                                i % 2 == 0 ? GOLD : WHITE_GOLD, 0.86f, 0.01f, Double.NaN);
                    }
                    if ((age - SkillTimelines.CHARGE_WINDUP) % 3 == 0) {
                        FxSounds.play(head[0], head[1], head[2], SoundEvents.RAVAGER_STEP, 0.5f, 1.25f);
                        SkillFxHandlers.debris(fx.seed + age, 3, head[0], head[1], head[2], 0.12f);
                    }
                }
                return;
            }
            // Arrivée.
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.GENERIC_EXPLODE, 0.55f, 1.25f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.ANVIL_LAND, 0.45f, 0.55f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1f, 0.6f);
                float distance = distanceToPlayer(fx);
                ScreenFx.shake(0.55f, distance);
                ScreenFx.kick(fx.dx * 1.5f, -3.2f, distance);
                if (local) {
                    ScreenFx.kickFov(0.11f);
                    ScreenFx.impactFrame(2, false, WHITE_GOLD);
                }
                if (distance < 24) {
                    ScreenFx.shockwave(fx.x, fx.y + 0.4, fx.z, 6, 12, 0.9f);
                }
                double floor = fx.y + 0.05;
                SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, 150), fx.x, fx.y + 0.4, fx.z, 0.25f, 0.85f,
                        0.45f, 16, 0.16f, WHITE_GOLD, 0.045f, floor);
                SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, 60), fx.x, fx.y + 0.4, fx.z, 0.15f, 0.5f,
                        0.3f, 22, 0.2f, DEEP_GOLD, 0.03f, floor);
                SkillFxHandlers.ringOut(FxParticles.EMBER, fx.seed, 3, SkillFxHandlers.count(fx, 48), fx.x, fx.y, fx.z,
                        0.6f, 0.35f, 14, 0.3f, GOLD);
                SkillFxHandlers.sparks(fx.seed, 4, SkillFxHandlers.count(fx, 14), fx.x, fx.y + 0.6, fx.z, 0.1f, 0.3f,
                        0.6f, 24, 0.35f, WHITE_GOLD, 0.02f, floor);
                for (int i = 0; i < SkillFxHandlers.count(fx, 14); i++) {
                    FxParticles.spawn(FxParticles.SHARD, fx.x, fx.y + 0.8, fx.z, FxDraw.signed(fx.seed, 60 + i) * 0.25f,
                            0.15f + FxDraw.unit(fx.seed, 61 + i) * 0.25f, FxDraw.signed(fx.seed, 62 + i) * 0.25f, 26, 0.4f,
                            GOLD, 0.9f, 0.025f, floor);
                }
                SkillFxHandlers.debris(fx.seed, 26, fx.x, fx.y, fx.z, 0.35f);
            }
            if (FxSounds.cue(fx, 2, age, 2)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.TRIDENT_THUNDER, 0.3f, 1.7f);
            }
            if (FxSounds.cue(fx, 3, age, 5)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BELL_RESONATE, 0.45f, 1.4f);
            }
            if (age >= 6 && age < 28 && age % 3 == 0) {
                SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 5, SkillFxHandlers.count(fx, 5), fx.x, fx.y,
                        fx.z, 3f, 0.05f, 24, 0.22f, GOLD);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase == SkillFx.CAST) {
                renderDash(fx, age, draw);
            } else {
                renderImpact(fx, age, draw);
            }
        }

        private void renderDash(FxInstance fx, float age, FxDraw draw) {
            float windup = FxCurves.window(age, 0, SkillTimelines.CHARGE_WINDUP);
            float fade = 1 - FxCurves.window(age, SkillTimelines.CHARGE_DASH, SkillTimelines.CHARGE_CAST);
            // Anticipation : cercle sacré qui se trace sous les pieds, lumière qui se rassemble.
            draw.groundCircle(fx.x, fx.y, fx.z, 1.8f, age * 0.05f, FxDraw.CIRCLE_GUARDIAN, 0, windup,
                    FxColors.withAlpha(GOLD, 0.9f * fade));
            if (age < SkillTimelines.CHARGE_WINDUP + 1) {
                float g = 1 - windup;
                for (int i = 0; i < 6; i++) {
                    float a = i * 1.0471976f + age * 0.3f;
                    double r = 0.3 + 1.6 * g;
                    draw.streak(fx.x + Math.cos(a) * r, fx.y + 1, fx.z + Math.sin(a) * r, fx.x + Math.cos(a) * (r + 0.6),
                            fx.y + 1.2, fx.z + Math.sin(a) * (r + 0.6), 0.12f, FxColors.withAlpha(WHITE_GOLD, windup), 0.8f);
                }
                draw.halo(fx.x, fx.y + 1, fx.z, 0.8f + 1.6f * windup, FxColors.withAlpha(GOLD, windup));
            }
            if (age < SkillTimelines.CHARGE_WINDUP) {
                return;
            }
            float partial = age - (float) Math.floor(age);
            head(fx, age, partial);
            double hy = head[1] + 1.0;
            int n = SkillFxHandlers.line(fx.x, fx.y + 1.0, fx.z, head[0], hy, head[2], 14);
            draw.ribbon(SkillFxHandlers.TRAIL, n, 1.9f, 0.5f, FxColors.withAlpha(GOLD, 0.85f * fade),
                    FxColors.withAlpha(DEEP_GOLD, 0), FxDraw.BEAM, fx.seed);
            draw.ribbon(SkillFxHandlers.TRAIL, n, 0.55f, 0.1f, FxColors.withAlpha(WHITE_GOLD, fade),
                    FxColors.withAlpha(GOLD, 0), 0, 0);
            // Sillon brûlé au sol.
            draw.streak(fx.x, fx.y + 0.06, fx.z, head[0], head[1] + 0.06, head[2], 0.7f,
                    FxColors.withAlpha(DEEP_GOLD, 0.5f * fade), 0.3f);
            if (age < SkillTimelines.CHARGE_DASH + 2) {
                float on = 1 - FxCurves.window(age, SkillTimelines.CHARGE_DASH, SkillTimelines.CHARGE_DASH + 2);
                // Mur de lumière sacrée devant le Gardien.
                draw.shield(head[0] + fx.dx * 0.7, hy, head[2] + fx.dz * 0.7, 1.15f, false, FxCurves.pulse(age, 6, 0) ,
                        FxColors.withAlpha(GOLD, 0.8f * on));
                draw.flare(head[0] + fx.dx * 0.5, hy, head[2] + fx.dz * 0.5, 1.6f, age * 0.1f,
                        FxColors.withAlpha(WHITE_GOLD, on));
                draw.halo(head[0], hy, head[2], 3.2f, FxColors.withAlpha(GOLD, 0.45f * on));
            }
        }

        private void renderImpact(FxInstance fx, float age, FxDraw draw) {
            float t = FxCurves.window(age, 0, SkillTimelines.CHARGE_SHOCK);
            float end = 1 - FxCurves.window(age, SkillTimelines.CHARGE_SHOCK, SkillTimelines.CHARGE_IMPACT);
            // Impact : éclair de lumière, ondes, colonne.
            if (age < 4) {
                float f = 1 - age / 4;
                draw.halo(fx.x, fx.y + 0.9, fx.z, 7 * f + 1, FxColors.withAlpha(WHITE_GOLD, f));
                draw.flare(fx.x, fx.y + 0.9, fx.z, 4.5f * f, 0.3f, FxColors.withAlpha(WHITE_GOLD, f));
            }
            draw.shockRing(fx.x, fx.y, fx.z, 0.6f + 6.4f * FxCurves.easeOutExpo(t), FxColors.withAlpha(GOLD, 1 - t), fx.seed);
            float t2 = FxCurves.window(age, 2, 14);
            draw.shockRing(fx.x, fx.y, fx.z, 0.4f + 4.2f * FxCurves.easeOutExpo(t2),
                    FxColors.withAlpha(WHITE_GOLD, (1 - t2) * (t2 > 0 ? 0.8f : 0)), fx.seed + 1);
            draw.shockSphere(fx.x, fx.y + 0.9, fx.z, 0.5f + 3 * FxCurves.easeOutExpo(FxCurves.window(age, 0, 8)),
                    FxColors.withAlpha(GOLD, 0.7f * (1 - FxCurves.window(age, 0, 8))), fx.seed);
            float column = 1 - FxCurves.window(age, 2, 16);
            if (column > 0) {
                float rise = FxCurves.easeOutExpo(FxCurves.window(age, 0, 5));
                draw.column(fx.x, fx.y, fx.z, 2.4f * column + 0.4f, 7 * rise, FxDraw.FLAME, fx.seed,
                        FxColors.withAlpha(GOLD, column));
                draw.column(fx.x, fx.y, fx.z, 0.7f * column + 0.1f, 9 * rise, FxDraw.BEAM, fx.seed,
                        FxColors.withAlpha(WHITE_GOLD, column));
                draw.sprite(fx.x, fx.y + 1, fx.z, 5 * rise, age * 0.04f, FxAtlas.RAYS, FxColors.withAlpha(GOLD, column * 0.7f),
                        0.5f);
            }
            // Rémanence : fissures incandescentes et cercle sacré qui s'éteignent.
            float glow = end * (0.4f + 0.6f * (1 - t));
            draw.groundCore(fx.x, fx.y + 0.04, fx.z, 3.4f, FxDraw.unit(fx.seed, 1) * 6.28f, FxAtlas.CRACKS,
                    FxColors.withAlpha(DEEP_GOLD, glow), 0.4f);
            draw.groundCircle(fx.x, fx.y, fx.z, 3.6f, -age * 0.03f, FxDraw.CIRCLE_GUARDIAN, 1, FxCurves.window(age, 0, 6),
                    FxColors.withAlpha(GOLD, 0.7f * end));
        }
    }

    // ---------------------------------------------------------------- Rempart

    private static final class Ward implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.WARD;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = GOLD;
            fx.lod = SkillFxHandlers.lod(distance);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BEACON_ACTIVATE, 0.7f, 1.5f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.ARMOR_EQUIP_GOLD, 1f, 0.8f);
                if (FxOrigin.isLocal(fx)) {
                    ScreenFx.pullFov(0.03f);
                }
            }
            if (FxSounds.cue(fx, 2, age, SkillTimelines.WARD_DRAW)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BELL_BLOCK, 0.6f, 1.6f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_BLOCK_CHIME, 1f, 0.8f);
                ScreenFx.shake(0.18f, distanceToPlayer(fx));
                SkillFxHandlers.ringOut(FxParticles.EMBER, fx.seed, 1, SkillFxHandlers.count(fx, 64), fx.x, fx.y, fx.z,
                        1f, 0.45f, 18, 0.28f, GOLD);
                SkillFxHandlers.rise(FxParticles.EMBER, fx.seed, 2, SkillFxHandlers.count(fx, 50), fx.x, fx.y, fx.z,
                        (float) WARD_RADIUS, 0.06f, 30, 0.22f, WHITE_GOLD);
            }
            boolean breaking = FxSounds.cue(fx, 3, age, SkillTimelines.WARD_BREAK);
            if (breaking) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.GLASS_BREAK, 0.5f, 1.6f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_BLOCK_BREAK, 0.7f, 1.2f);
            }
            boolean motes = age > SkillTimelines.WARD_POP && age < SkillTimelines.WARD_BREAK && age % 6 == 0;
            if (!breaking && !motes) {
                return;
            }
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
            List<? extends Player> players = level.players();
            int done = 0;
            for (int i = 0; i < players.size() && done < MAX_WARDED; i++) {
                Player ally = players.get(i);
                if (ally.isSpectator() || ally.distanceToSqr(fx.x, fx.y, fx.z) > WARD_RADIUS * WARD_RADIUS) {
                    continue;
                }
                done++;
                if (breaking) {
                    for (int s = 0; s < SkillFxHandlers.count(fx, 16); s++) {
                        int k = i * 100 + s * 3;
                        FxParticles.spawn(FxParticles.SHARD, ally.getX() + FxDraw.signed(fx.seed, k) * 0.8,
                                ally.getY() + 0.3 + FxDraw.unit(fx.seed, k + 1) * 1.6, ally.getZ() + FxDraw.signed(fx.seed, k + 2) * 0.8,
                                FxDraw.signed(fx.seed, k) * 0.15f, 0.05f, FxDraw.signed(fx.seed, k + 2) * 0.15f, 20, 0.3f,
                                WHITE_GOLD, 0.92f, 0.03f, ally.getY());
                    }
                } else {
                    SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 10 + i, 2, ally.getX(), ally.getY(),
                            ally.getZ(), 0.8f, 0.05f, 22, 0.16f, GOLD);
                }
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            ClientLevel level = Minecraft.getInstance().level;
            if (level == null) {
                return;
            }
            float draw0 = FxCurves.window(age, 0, SkillTimelines.WARD_DRAW);
            float big = 1 - FxCurves.window(age, SkillTimelines.WARD_POP, 40);
            // Anticipation : grand cercle sacré et colonne qui s'abat sur le Gardien.
            draw.groundCircle(fx.x, fx.y, fx.z, (float) WARD_RADIUS, age * 0.02f, FxDraw.CIRCLE_GUARDIAN, 2, draw0,
                    FxColors.withAlpha(GOLD, 0.85f * big));
            float col = FxCurves.during(age, 0, SkillTimelines.WARD_POP, 3);
            if (col > 0) {
                float fall = FxCurves.easeOutExpo(draw0);
                draw.column(fx.x, fx.y + 14 * (1 - fall), fx.z, 1.6f, 14 * fall, FxDraw.FLAME, fx.seed,
                        FxColors.withAlpha(GOLD, col));
                draw.column(fx.x, fx.y, fx.z, 0.5f, 14 * fall, FxDraw.BEAM, fx.seed, FxColors.withAlpha(WHITE_GOLD, col));
            }
            if (age >= SkillTimelines.WARD_DRAW && age < SkillTimelines.WARD_DRAW + 10) {
                float t = (age - SkillTimelines.WARD_DRAW) / 10;
                draw.shockRing(fx.x, fx.y, fx.z, (float) WARD_RADIUS * FxCurves.easeOutExpo(t),
                        FxColors.withAlpha(WHITE_GOLD, 1 - t), fx.seed);
            }
            if (age < SkillTimelines.WARD_DRAW) {
                return;
            }
            // Impact puis rémanence : une bulle sacrée par allié, éclats en orbite, bris final.
            float pop = FxCurves.easeOutBack(FxCurves.window(age, SkillTimelines.WARD_DRAW, SkillTimelines.WARD_POP));
            float breakT = FxCurves.window(age, SkillTimelines.WARD_BREAK, SkillTimelines.WARD);
            float scale = pop * (1 + 0.04f * (float) Math.sin(age * 0.15f)) * (1 + breakT * 0.25f);
            float alpha = (1 - breakT) * (0.55f + 0.45f * (1 - FxCurves.window(age, SkillTimelines.WARD_POP, 30)));
            float ripple = (age % 40) / 40f;
            float partial = age - (float) Math.floor(age);
            List<? extends Player> players = level.players();
            int drawn = 0;
            for (int i = 0; i < players.size() && drawn < MAX_WARDED; i++) {
                Player ally = players.get(i);
                if (ally.isSpectator() || ally.distanceToSqr(fx.x, fx.y, fx.z) > WARD_RADIUS * WARD_RADIUS) {
                    continue;
                }
                drawn++;
                double x = ally.xo + (ally.getX() - ally.xo) * partial;
                double y = ally.yo + (ally.getY() - ally.yo) * partial;
                double z = ally.zo + (ally.getZ() - ally.zo) * partial;
                boolean firstPerson = ally == Minecraft.getInstance().player
                        && Minecraft.getInstance().options.getCameraType().isFirstPerson();
                if (!firstPerson) {
                    draw.shield(x, y + 1.0, z, 1.25f * scale, false, ripple, FxColors.withAlpha(GOLD, alpha));
                }
                draw.groundCircle(x, y, z, 1.1f * scale, age * 0.04f, FxDraw.CIRCLE_GUARDIAN, 3, 1,
                        FxColors.withAlpha(GOLD, alpha * 0.8f));
                for (int s = 0; s < 3; s++) {
                    float a = age * 0.09f + s * 2.0943952f + i;
                    double sx = x + Math.cos(a) * 1.1 * scale;
                    double sz = z + Math.sin(a) * 1.1 * scale;
                    double sy = y + 1.0 + 0.25 * Math.sin(age * 0.11f + s);
                    draw.sprite(sx, sy, sz, 0.42f, a, FxAtlas.SHARD, FxColors.withAlpha(WHITE_GOLD, alpha), 0.6f);
                    draw.halo(sx, sy, sz, 0.6f, FxColors.withAlpha(GOLD, alpha * 0.5f));
                }
            }
        }
    }

    static float distanceToPlayer(FxInstance fx) {
        Player me = Minecraft.getInstance().player;
        return me == null ? 999 : (float) Math.sqrt(me.distanceToSqr(fx.x, fx.y, fx.z));
    }
}
