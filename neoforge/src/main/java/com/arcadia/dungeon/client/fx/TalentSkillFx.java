package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.sound.ModSounds;
import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Player;

/**
 * Les trois compétences débloquées par les talents, dans la signature de leur classe. Fracture (Gardien) : marteau
 * levé dans un halo d'or, coup au sol, onde déchirée, failles incandescentes qui rayonnent puis s'éteignent en
 * braises. Chute d'astre (Mage) : sceau au-dessus de la tête, cible marquée d'un cercle runique qui se resserre,
 * astre bleu qui tombe en biais avec sa traînée, éclat (sphère, colonne, onde) et flammes arcaniques. Surcadençage
 * (Ingénieur) : déclic d'engrenages, deux cercles hexagonaux contrarotatifs aux pieds, éclats qui orbitent reliés
 * par des arcs, bouffées de vapeur, pendant toute la durée par défaut.
 */
final class TalentSkillFx {

    private static final int GOLD = FxColors.GUARDIAN;
    private static final int MOLTEN = 0xFFFF9A3C;
    private static final int WHITE_GOLD = 0xFFFFF1C8;
    private static final int ARCANE = FxColors.MAGE;
    private static final int ETHER = 0xFFB8D8FF;
    private static final int VIOLET = 0xFF9A86FF;
    private static final int VOLT = FxColors.ENGINEER;
    private static final int BRIGHT = 0xFFC8FFE8;
    private static final float SLAM_RADIUS = 4;
    private static final float METEOR_RADIUS = 3.5f;
    /** Hauteur et décalage de départ de l'astre. */
    private static final float METEOR_HEIGHT = 14;
    private static final float METEOR_DRIFT = 6;
    private static final int CRACKS = 9;
    private static final int CRACK_STEPS = 4;

    private TalentSkillFx() {}

    static void register() {
        FxEngine.register(SkillFxHandlers.id("slam"), new Slam());
        FxEngine.register(SkillFxHandlers.id("meteor"), new Meteor());
        FxEngine.register(SkillFxHandlers.id("overclock"), new Overclock());
    }

    // ---------------------------------------------------------------- Fracture

    private static final class Slam implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("slam", fx.phase);
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = GOLD;
            fx.lod = SkillFxHandlers.lod(distance);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (fx.phase == SkillFx.CAST) {
                if (FxSounds.cue(fx, 1, age, 0)) {
                    FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.ARMOR_EQUIP_IRON, 1f, 0.6f);
                    FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BEACON_POWER_SELECT, 0.5f, 0.7f);
                }
                if (age < SkillTimelines.SLAM_CAST - 2) {
                    SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 1, SkillFxHandlers.count(fx, 4), fx.x,
                            fx.y, fx.z, 1.6f, 0.08f, 12, 0.12f, GOLD);
                }
                return;
            }
            if (FxSounds.cue(fx, 2, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, ModSounds.GUARDIAN_SLAM, 1f, 0.85f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.RAVAGER_STEP, 1f, 0.6f);
                float near = GuardianFx.distanceToPlayer(fx);
                if (FxOrigin.isLocal(fx)) {
                    ScreenFx.shake(0.45f, 0);
                    ScreenFx.kickFov(0.05f);
                } else {
                    ScreenFx.shake(0.3f, near);
                }
                if (near < 24) {
                    ScreenFx.shockwave(fx.x, fx.y, fx.z, SLAM_RADIUS + 1, 10, 0.7f);
                }
                SkillFxHandlers.debris(fx.seed, SkillFxHandlers.count(fx, 40), fx.x, fx.y, fx.z, 0.35f);
                SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, 70), fx.x, fx.y + 0.2, fx.z, 0.15f, 0.6f,
                        0.55f, 16, 0.12f, WHITE_GOLD, 0.03f, fx.y);
                SkillFxHandlers.ringOut(FxParticles.PUFF, fx.seed, 3, SkillFxHandlers.count(fx, 26), fx.x, fx.y,
                        fx.z, 0.6f, 0.32f, 18, 0.5f, 0x80C9B08A);
            }
            // Braises qui montent des failles.
            if (age > SkillTimelines.SLAM_HIT && age < SkillTimelines.SLAM_IMPACT - 12 && age % 2 == 0) {
                for (int i = 0; i < SkillFxHandlers.count(fx, 3); i++) {
                    int crack = (int) (FxDraw.unit(fx.seed, age * 13 + i) * CRACKS);
                    float a = crackAngle(fx, crack);
                    float r = SLAM_RADIUS * (0.2f + 0.8f * FxDraw.unit(fx.seed, age * 17 + i));
                    FxParticles.spawn(FxParticles.EMBER, fx.x + Math.cos(a) * r, fx.y + 0.1, fx.z + Math.sin(a) * r,
                            0, 0.05f + 0.04f * FxDraw.unit(fx.seed, age + i), 0, 20, 0.12f, MOLTEN, 0.96f, 0,
                            Double.NaN);
                }
            }
        }

        private static float crackAngle(FxInstance fx, int i) {
            return (i + 0.35f * FxDraw.signed(fx.seed, 700 + i)) / CRACKS * 6.2831855f;
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase == SkillFx.CAST) {
                float gather = FxCurves.easeOutCubic(FxCurves.window(age, 0, SkillTimelines.SLAM_CAST));
                float fade = 1 - FxCurves.window(age, SkillTimelines.SLAM_CAST - 3, SkillTimelines.SLAM_CAST);
                draw.halo(fx.x, fx.y + 1.9, fx.z, 0.6f + 1.4f * gather, FxColors.withAlpha(GOLD, 0.7f * fade));
                draw.flare(fx.x, fx.y + 1.9, fx.z, 1.2f * gather, age * 0.2f, FxColors.withAlpha(WHITE_GOLD, fade));
                draw.groundCircle(fx.x, fx.y, fx.z, 1.2f + 1.6f * gather, age * 0.08f, FxDraw.CIRCLE_GUARDIAN, 1,
                        gather, FxColors.withAlpha(GOLD, 0.6f * fade));
                return;
            }
            float hit = FxCurves.window(age, 0, 10);
            float out = 1 - FxCurves.window(age, 8, SkillTimelines.SLAM_IMPACT);
            // Éclair blanc du coup, onde déchirée qui court jusqu'au bord.
            if (age < 6) {
                float f = 1 - age / 6f;
                draw.halo(fx.x, fx.y + 0.4, fx.z, 3.5f * f + 1, FxColors.withAlpha(WHITE_GOLD, f));
                draw.flare(fx.x, fx.y + 0.4, fx.z, 3f * f, 0.4f, FxColors.withAlpha(WHITE_GOLD, f));
            }
            draw.shockRing(fx.x, fx.y, fx.z, (SLAM_RADIUS + 0.8f) * FxCurves.easeOutExpo(hit),
                    FxColors.withAlpha(GOLD, 1 - hit), fx.seed);
            draw.shockRing(fx.x, fx.y + 0.02, fx.z, SLAM_RADIUS * 0.6f * FxCurves.easeOutExpo(FxCurves.window(age, 2,
                    12)), FxColors.withAlpha(WHITE_GOLD, 0.7f * (1 - FxCurves.window(age, 2, 12))), fx.seed + 1);
            draw.groundCircle(fx.x, fx.y, fx.z, SLAM_RADIUS, 0.3f, FxDraw.CIRCLE_GUARDIAN, 0, 1,
                    FxColors.withAlpha(GOLD, 0.45f * out));
            draw.ground(fx.x, fx.y + 0.02, fx.z, SLAM_RADIUS * 1.1f, 0, FxAtlas.HALO,
                    FxColors.withAlpha(MOLTEN, 0.3f * out));
            // Failles : traits incandescents en étoile, qui s'allongent puis refroidissent.
            float grow = FxCurves.easeOutCubic(FxCurves.window(age, 0, 6));
            int crack = FxDraw.mix(WHITE_GOLD, MOLTEN, FxCurves.window(age, 4, 18));
            int color = FxColors.withAlpha(crack, out);
            for (int i = 0; i < CRACKS; i++) {
                float a = crackAngle(fx, i);
                float len = SLAM_RADIUS * (0.65f + 0.35f * FxDraw.unit(fx.seed, 720 + i)) * grow;
                // Faille brisée en quatre tronçons qui s'amincissent vers le bout.
                double px = fx.x;
                double pz = fx.z;
                for (int k = 1; k <= CRACK_STEPS; k++) {
                    float f = (float) k / CRACK_STEPS;
                    float jag = k == CRACK_STEPS ? 0 : 0.35f * FxDraw.signed(fx.seed, 740 + i * 8 + k) / (1 + k);
                    double nx = fx.x + Math.cos(a + jag) * len * f;
                    double nz = fx.z + Math.sin(a + jag) * len * f;
                    draw.streak(px, fx.y + 0.04, pz, nx, fx.y + 0.04, nz, 0.11f * (1.2f - f), color, 0.5f);
                    px = nx;
                    pz = nz;
                }
            }
        }
    }

    // ---------------------------------------------------------------- Chute d'astre

    private static final class Meteor implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("meteor", fx.phase);
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = ARCANE;
            fx.lod = SkillFxHandlers.lod(distance);
            // Départ de l'astre : haut dans le ciel, décalé dans le dos du lanceur.
            double yaw = Math.toRadians(fx.yaw);
            fx.ox = fx.x + Math.sin(yaw) * METEOR_DRIFT;
            fx.oy = fx.y + METEOR_HEIGHT;
            fx.oz = fx.z - Math.cos(yaw) * METEOR_DRIFT;
        }

        @Override
        public void tick(FxInstance fx, int age) {
            switch (fx.phase) {
                case SkillFx.CAST -> {
                    if (FxSounds.cue(fx, 1, age, 0)) {
                        FxSounds.play(fx.x, fx.y, fx.z, ModSounds.MAGE_CAST, 0.8f, 0.9f);
                        FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.BEACON_POWER_SELECT, 0.5f, 1.6f);
                    }
                    SkillFxHandlers.rise(FxParticles.GLYPH, fx.seed + age, 1, SkillFxHandlers.count(fx, 2), fx.x,
                            fx.y + 0.2, fx.z, 0.7f, 0.09f, 14, 0.2f, ETHER);
                }
                case SkillFx.IMPACT -> {
                    if (FxSounds.cue(fx, 2, age, 0)) {
                        FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.FIREWORK_ROCKET_LAUNCH, 1f, 0.5f);
                        FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.ELYTRA_FLYING, 0.4f, 1.8f);
                    }
                    int fall = SkillTimelines.METEOR_FALL;
                    if (age < fall) {
                        float t = FxCurves.easeInCubic((age + 1f) / fall);
                        SkillFxHandlers.sparks(fx.seed + age, 3, SkillFxHandlers.count(fx, 5), lerp(fx.ox, fx.x, t),
                                lerp(fx.oy, fx.y, t), lerp(fx.oz, fx.z, t), 0.02f, 0.1f, 0.3f, 14, 0.14f, ETHER, 0,
                                Double.NaN);
                    }
                }
                default -> blastTick(fx, age);
            }
        }

        private static void blastTick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 3, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, ModSounds.MAGE_IMPACT, 1f, 0.8f);
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_CLUSTER_BREAK, 1f, 0.6f);
                float near = GuardianFx.distanceToPlayer(fx);
                ScreenFx.shake(0.5f, near);
                if (near < 10) {
                    ScreenFx.flash(0xB8D8FF, 0.25f, 4);
                }
                if (near < 28) {
                    ScreenFx.shockwave(fx.x, fx.y, fx.z, METEOR_RADIUS + 1.5f, 10, 0.8f);
                }
                SkillFxHandlers.debris(fx.seed, SkillFxHandlers.count(fx, 30), fx.x, fx.y, fx.z, 0.4f);
                SkillFxHandlers.sparks(fx.seed, 4, SkillFxHandlers.count(fx, 110), fx.x, fx.y + 0.3, fx.z, 0.15f,
                        0.7f, 0.45f, 18, 0.13f, ETHER, 0.02f, fx.y);
                SkillFxHandlers.sparks(fx.seed, 5, SkillFxHandlers.count(fx, 40), fx.x, fx.y + 0.3, fx.z, 0.05f, 0.3f,
                        0.6f, 24, 0.15f, VIOLET, 0, Double.NaN);
                SkillFxHandlers.rise(FxParticles.GLYPH, fx.seed, 6, SkillFxHandlers.count(fx, 14), fx.x, fx.y, fx.z,
                        METEOR_RADIUS * 0.8f, 0.05f, 30, 0.26f, ARCANE);
            }
            if (age > 4 && age < SkillTimelines.METEOR_IMPACT - 10 && age % 2 == 0) {
                SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 7, SkillFxHandlers.count(fx, 4), fx.x, fx.y,
                        fx.z, METEOR_RADIUS * 0.7f, 0.06f, 20, 0.14f, age % 4 == 0 ? ETHER : ARCANE);
            }
        }

        private static double lerp(double a, double b, float t) {
            return a + (b - a) * t;
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            switch (fx.phase) {
                case SkillFx.CAST -> {
                    float draw0 = FxCurves.easeOutBack(FxCurves.window(age, 0, 5));
                    float fade = 1 - FxCurves.window(age, 9, SkillTimelines.METEOR_CAST);
                    draw.circle(fx.x, fx.y + 2.6, fx.z, 0, 1, 0, 1.3f * draw0, age * 0.15f, FxDraw.CIRCLE_MAGE, 1,
                            FxCurves.window(age, 0, 6), FxColors.withAlpha(ARCANE, fade));
                    draw.halo(fx.x, fx.y + 2.6, fx.z, 1.6f * draw0, FxColors.withAlpha(ETHER, 0.5f * fade));
                    draw.beam(fx.x, fx.y + 1.6, fx.z, fx.x, fx.y + 2.6, fx.z, 0.2f, FxColors.withAlpha(ETHER, 0.6f * fade));
                }
                case SkillFx.IMPACT -> renderFall(fx, age, draw);
                default -> renderBlast(fx, age, draw);
            }
        }

        /** Cible marquée (cercle qui se trace puis se resserre, battement d'alerte) et astre qui tombe. */
        private static void renderFall(FxInstance fx, float age, FxDraw draw) {
            int fall = SkillTimelines.METEOR_FALL;
            float traced = FxCurves.easeOutCubic(FxCurves.window(age, 0, 6));
            float warn = 0.55f + 0.45f * (float) Math.sin(age * 1.4f);
            float closing = FxCurves.window(age, 0, fall);
            draw.groundCircle(fx.x, fx.y, fx.z, METEOR_RADIUS, age * 0.06f, FxDraw.CIRCLE_MAGE, 0, traced,
                    FxColors.withAlpha(ARCANE, 0.85f));
            draw.groundCircle(fx.x, fx.y + 0.01, fx.z, METEOR_RADIUS * (1 - 0.7f * closing), -age * 0.1f,
                    FxDraw.CIRCLE_MAGE, 2, traced, FxColors.withAlpha(VIOLET, 0.7f * warn));
            draw.ground(fx.x, fx.y + 0.02, fx.z, METEOR_RADIUS, 0, FxAtlas.HALO,
                    FxColors.withAlpha(ARCANE, 0.18f + 0.12f * warn));
            if (age >= fall) {
                return;
            }
            float t = FxCurves.easeInCubic(age / fall);
            double hx = lerp(fx.ox, fx.x, t);
            double hy = lerp(fx.oy, fx.y, t) + 0.4;
            double hz = lerp(fx.oz, fx.z, t);
            float tailT = Math.max(0, t - 0.25f);
            double tx = lerp(fx.ox, fx.x, tailT);
            double ty = lerp(fx.oy, fx.y, tailT) + 0.4;
            double tz = lerp(fx.oz, fx.z, tailT);
            int n = SkillFxHandlers.line(tx, ty, tz, hx, hy, hz, 12);
            draw.ribbon(SkillFxHandlers.TRAIL, n, 1.2f, 0.05f, FxColors.withAlpha(ETHER, 0.95f),
                    FxColors.withAlpha(VIOLET, 0), FxDraw.FLAME, fx.seed);
            draw.halo(hx, hy, hz, 3.2f, FxColors.withAlpha(ARCANE, 0.75f));
            draw.flare(hx, hy, hz, 2.6f, age * 0.3f, FxColors.withAlpha(ETHER, 1));
            draw.sprite(hx, hy, hz, 1.1f, age * 0.2f, FxAtlas.HALO, 0xFFFFFFFF, 1);
            // Rai de visée : ce qui va tomber, et où.
            draw.beam(hx, hy, hz, fx.x, fx.y + 0.1, fx.z, 0.08f, FxColors.withAlpha(ETHER, 0.25f * t));
        }

        private static void renderBlast(FxInstance fx, float age, FxDraw draw) {
            float burst = FxCurves.window(age, 0, SkillTimelines.METEOR_BLAST);
            float out = 1 - FxCurves.window(age, SkillTimelines.METEOR_BLAST, SkillTimelines.METEOR_IMPACT);
            if (age < 5) {
                float f = 1 - age / 5f;
                draw.halo(fx.x, fx.y + 0.8, fx.z, 6 * f + 1, FxColors.withAlpha(ETHER, f));
                draw.flare(fx.x, fx.y + 0.8, fx.z, 5 * f, 0.2f, FxColors.withAlpha(0xFFFFFFFF, f));
            }
            draw.shockSphere(fx.x, fx.y + 0.5, fx.z, 0.5f + METEOR_RADIUS * FxCurves.easeOutExpo(burst),
                    FxColors.withAlpha(ARCANE, 0.8f * (1 - burst)), fx.seed);
            draw.shockRing(fx.x, fx.y, fx.z, (METEOR_RADIUS + 1.2f) * FxCurves.easeOutExpo(burst),
                    FxColors.withAlpha(ETHER, 1 - burst), fx.seed);
            float column = FxCurves.envelope(age, 22, 1, 14);
            if (column > 0) {
                draw.column(fx.x, fx.y, fx.z, 1.6f * column, 9 * column, FxDraw.BEAM, fx.seed,
                        FxColors.withAlpha(ETHER, column));
                draw.column(fx.x, fx.y, fx.z, 2.8f * column, 5 * column, FxDraw.FLAME, fx.seed + 1,
                        FxColors.withAlpha(ARCANE, 0.8f * column));
            }
            draw.groundCircle(fx.x, fx.y, fx.z, METEOR_RADIUS, age * 0.02f, FxDraw.CIRCLE_MAGE, 1, 1,
                    FxColors.withAlpha(ARCANE, 0.5f * out));
            draw.ground(fx.x, fx.y + 0.02, fx.z, METEOR_RADIUS * 1.2f, 0, FxAtlas.HALO,
                    FxColors.withAlpha(VIOLET, 0.35f * out));
            // Flammes arcaniques résiduelles autour du cratère.
            for (int i = 0; i < 6; i++) {
                float a = (i + FxDraw.unit(fx.seed, 800 + i) * 0.6f) / 6 * 6.2831855f;
                float r = METEOR_RADIUS * (0.3f + 0.5f * FxDraw.unit(fx.seed, 810 + i));
                float flame = out * FxCurves.envelope(age, SkillTimelines.METEOR_IMPACT, 6, 16);
                if (flame > 0) {
                    draw.column(fx.x + Math.cos(a) * r, fx.y, fx.z + Math.sin(a) * r, 0.5f * flame,
                            (0.8f + 0.6f * FxDraw.unit(fx.seed, 820 + i)) * flame, FxDraw.FLAME, fx.seed + i,
                            FxColors.withAlpha(i % 2 == 0 ? ARCANE : VIOLET, 0.9f * flame));
                }
            }
        }
    }

    // ---------------------------------------------------------------- Surcadençage

    private static final class Overclock implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("overclock", fx.phase);
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = VOLT;
            fx.lod = SkillFxHandlers.lod(distance);
        }

        /** Suit le lanceur s'il est visible ; sinon reste au point de départ. */
        private static void follow(FxInstance fx, float partial) {
            Player caster = FxOrigin.caster(fx);
            if (caster != null) {
                fx.ox = caster.xo + (caster.getX() - caster.xo) * partial;
                fx.oy = caster.yo + (caster.getY() - caster.yo) * partial;
                fx.oz = caster.zo + (caster.getZ() - caster.zo) * partial;
            }
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (fx.phase != SkillFx.CAST) {
                return;
            }
            follow(fx, 1);
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.PISTON_EXTEND, 0.8f, 1.6f);
                FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.BEACON_POWER_SELECT, 0.6f, 1.8f);
                FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.LIGHTNING_BOLT_IMPACT, 0.3f, 2f);
                if (FxOrigin.isLocal(fx)) {
                    ScreenFx.kickFov(0.06f);
                    ScreenFx.shake(0.12f, 0);
                }
                SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, 60), fx.ox, fx.oy + 1, fx.oz, 0.1f, 0.45f,
                        0.3f, 14, 0.1f, BRIGHT, 0.02f, fx.oy);
                SkillFxHandlers.ringOut(FxParticles.HEXBIT, fx.seed, 2, SkillFxHandlers.count(fx, 18), fx.ox, fx.oy,
                        fx.oz, 0.5f, 0.22f, 16, 0.2f, VOLT);
            }
            int life = SkillTimelines.OVERCLOCK;
            if (age < life - 10 && age % 12 == 0) {
                FxSounds.play(fx.ox, fx.oy, fx.oz, SoundEvents.DISPENSER_DISPENSE, 0.15f, 2f);
                SkillFxHandlers.rise(FxParticles.PUFF, fx.seed + age, 3, SkillFxHandlers.count(fx, 3), fx.ox,
                        fx.oy + 0.3, fx.oz, 0.5f, 0.05f, 22, 0.35f, 0x70D8E8E0);
            }
            if (age < life - 10 && age % 3 == 0) {
                SkillFxHandlers.sparks(fx.seed + age, 4, SkillFxHandlers.count(fx, 2), fx.ox, fx.oy + 0.9, fx.oz,
                        0.05f, 0.16f, 0.2f, 8, 0.08f, VOLT, 0.02f, fx.oy);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase != SkillFx.CAST) {
                return;
            }
            follow(fx, age - (float) Math.floor(age));
            int life = SkillTimelines.OVERCLOCK;
            float on = FxCurves.envelope(age, life, SkillTimelines.OVERCLOCK_SPIN, 20);
            if (on <= 0) {
                return;
            }
            double x = fx.ox;
            double y = fx.oy;
            double z = fx.oz;
            // Déclic d'ouverture : onde et éclair bref.
            float pop = FxCurves.window(age, 0, SkillTimelines.OVERCLOCK_BURST);
            if (pop < 1) {
                draw.shockRing(x, y, z, 2.6f * FxCurves.easeOutExpo(pop), FxColors.withAlpha(BRIGHT, 1 - pop), fx.seed);
                draw.halo(x, y + 1, z, 2.5f * (1 - pop) + 0.5f, FxColors.withAlpha(VOLT, 0.8f * (1 - pop)));
            }
            // Deux cercles hexagonaux contrarotatifs : le régime monte au fil de la durée.
            float spin = age * (0.08f + 0.04f * FxCurves.window(age, 0, 40));
            draw.groundCircle(x, y, z, 1.8f, spin, FxDraw.CIRCLE_ENGINEER, 0, on, FxColors.withAlpha(VOLT, 0.85f * on));
            draw.groundCircle(x, y + 0.01, z, 1.1f, -spin * 1.7f, FxDraw.CIRCLE_ENGINEER, 1, on,
                    FxColors.withAlpha(BRIGHT, 0.65f * on));
            draw.ground(x, y + 0.02, z, 2.2f, 0, FxAtlas.HALO, FxColors.withAlpha(VOLT, 0.22f * on));
            // Gaine d'énergie autour du corps, qui bat au rythme du régime.
            float beat = 0.6f + 0.4f * (float) Math.sin(age * 0.9f);
            draw.column(x, y, z, 1.1f, 2.1f, FxDraw.BEAM, fx.seed, FxColors.withAlpha(VOLT, 0.16f * on * beat));
            // Éclats qui orbitent à la taille, reliés par des arcs.
            int bits = 3;
            double prevX = 0;
            double prevY = 0;
            double prevZ = 0;
            for (int i = 0; i <= bits; i++) {
                double a = spin * 2.2 + i * (Math.PI * 2 / bits);
                double bx = x + Math.cos(a) * 0.85;
                double by = y + 1.0 + 0.15 * Math.sin(age * 0.3 + i * 2);
                double bz = z + Math.sin(a) * 0.85;
                if (i < bits) {
                    draw.halo(bx, by, bz, 0.55f, FxColors.withAlpha(VOLT, 0.7f * on));
                    draw.sprite(bx, by, bz, 0.22f, (float) a, FxAtlas.HALO, FxColors.withAlpha(BRIGHT, on), 1);
                }
                if (i > 0 && ((int) age + i) % 4 < 2) {
                    draw.lightning(prevX, prevY, prevZ, bx, by, bz, fx.seed + (int) age / 2 + i, 5, 0.14f, 0.07f,
                            FxColors.withAlpha(BRIGHT, 0.85f * on));
                }
                prevX = bx;
                prevY = by;
                prevZ = bz;
            }
        }
    }
}
