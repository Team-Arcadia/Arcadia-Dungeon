package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Effets du lieu central. {@code npc_greet} (phase = rôle) : un personnage répond au joueur : cercle au sol qui se trace
 * à la couleur de son rôle, onde, glyphes qui montent autour de lui, éclat au-dessus de sa tête ; le maître des
 * classes fait tourner les trois couleurs des classes. {@code trade} (phase 0 : achat, 1 : vente) : gerbe de rouages
 * (éclats dorés) autour du joueur, anneau qui se resserre à l'achat, s'ouvre à la vente. Sans allocation au rendu.
 */
public final class SanctuaryFx {

    public static final String GREET = "arcadia_dungeon:npc_greet";
    public static final String TRADE = "arcadia_dungeon:trade";
    private static final int[] CLASSES = {FxColors.GUARDIAN, FxColors.MAGE, FxColors.ENGINEER, FxColors.HUNTER};
    private static final int COPPER = 0xFFE3A25E;

    private SanctuaryFx() {}

    public static void register() {
        FxEngine.register(GREET, new Greet());
        FxEngine.register(TRADE, new Trade());
    }

    private static int roleColor(int phase) {
        NpcRole role = NpcRole.byOrdinal(phase);
        if (role == null) {
            return FxColors.GUARDIAN;
        }
        return switch (role) {
            case DUNGEON_MASTER -> FxColors.GUARDIAN;
            case CLASS_MASTER -> FxColors.MAGE;
            case MERCHANT -> COPPER;
        };
    }

    private static final class Greet implements FxHandler {
        private static final int DURATION = 46;
        private static final int FADE = 28;

        @Override
        public int durationTicks(FxInstance fx) {
            return DURATION;
        }

        @Override
        public void start(FxInstance fx, float distanceToCamera) {
            fx.color = roleColor(fx.phase);
            fx.lod = SkillFxHandlers.lod(distanceToCamera);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, SoundEvents.AMETHYST_BLOCK_CHIME, 0.7F, 0.9F + 0.15F * fx.phase);
            }
            if (age < 24 && age % 2 == 0) {
                int n = SkillFxHandlers.count(fx, 2);
                for (int i = 0; i < n; i++) {
                    float a = FxDraw.signed(fx.seed, age * 3 + i) * 3.1416F;
                    float r = 0.75F + 0.2F * FxDraw.unit(fx.seed, age + i * 7);
                    int color = fx.phase == NpcRole.CLASS_MASTER.ordinal() ? CLASSES[(age / 2 + i) % CLASSES.length] : fx.color;
                    FxParticles.spawn(i == 0 ? FxParticles.GLYPH : FxParticles.EMBER, fx.x + Mth.cos(a) * r,
                            fx.y + 0.2, fx.z + Mth.sin(a) * r, -Mth.sin(a) * 0.02F, 0.05F + 0.02F * FxDraw.unit(fx.seed, i),
                            Mth.cos(a) * 0.02F, 26, 0.09F, FxColors.withAlpha(color, 0.9F), 0.97F, -0.0015F, Double.NaN);
                }
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            double x = fx.x;
            double y = fx.y + 0.03;
            double z = fx.z;
            float grow = FxCurves.easeOutCubic(Mth.clamp(age / 10F, 0, 1));
            float fade = 1 - Mth.clamp((age - FADE) / (float) (DURATION - FADE), 0, 1);
            int color = fx.color;
            if (age < 12) {
                float t = age / 12F;
                draw.shockRing(x, y, z, 0.4F + 1.4F * FxCurves.easeOutCubic(t), FxColors.withAlpha(color, 0.6F * (1 - t)),
                        fx.seed);
            }
            int style = fx.phase == NpcRole.DUNGEON_MASTER.ordinal() ? FxDraw.CIRCLE_GUARDIAN
                    : fx.phase == NpcRole.CLASS_MASTER.ordinal() ? FxDraw.CIRCLE_MAGE : FxDraw.CIRCLE_ENGINEER;
            draw.groundCircle(x, y, z, 1.05F, age * 0.02F, style, (int) (fx.seed & 3), Mth.clamp(age / 14F, 0, 1),
                    FxColors.withAlpha(color, 0.8F * fade));
            draw.ground(x, y + 0.01, z, 1.4F, 0, FxAtlas.HALO, FxColors.withAlpha(color, 0.3F * grow * fade));
            if (fx.phase == NpcRole.CLASS_MASTER.ordinal()) {
                // Couleurs des classes en orbite au-dessus du cercle.
                for (int i = 0; i < CLASSES.length; i++) {
                    float a = age * 0.12F + i * Mth.TWO_PI / CLASSES.length;
                    draw.sprite(x + Mth.cos(a) * 0.9, y + 1.1 + 0.15 * Mth.sin(age * 0.2F + i), z + Mth.sin(a) * 0.9,
                            0.22F, age * 0.1F, FxAtlas.STAR, FxColors.withAlpha(CLASSES[i], grow * fade), 0.8F);
                }
            }
            float lift = FxCurves.easeOutCubic(Mth.clamp(age / 16F, 0, 1));
            double top = y + 2.25 + 0.2 * lift;
            draw.halo(x, top, z, 0.7F, FxColors.withAlpha(color, 0.45F * grow * fade));
            draw.sprite(x, top, z, 0.3F, age * 0.06F, FxAtlas.STAR, FxColors.withAlpha(color, grow * fade), 0.7F);
        }
    }

    private static final class Trade implements FxHandler {
        private static final int DURATION = 34;

        @Override
        public int durationTicks(FxInstance fx) {
            return DURATION;
        }

        @Override
        public void start(FxInstance fx, float distanceToCamera) {
            fx.color = fx.phase == 0 ? FxColors.GUARDIAN : COPPER;
            fx.lod = SkillFxHandlers.lod(distanceToCamera);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                int n = SkillFxHandlers.count(fx, 14);
                for (int i = 0; i < n; i++) {
                    float a = i * 6.2832F / n + FxDraw.signed(fx.seed, i) * 0.3F;
                    float speed = 0.05F + 0.05F * FxDraw.unit(fx.seed, i + 30);
                    float in = fx.phase == 0 ? -1 : 1;
                    double r = fx.phase == 0 ? 1.1 : 0.2;
                    FxParticles.spawn(i % 3 == 0 ? FxParticles.SHARD : FxParticles.SPARK, fx.x + Mth.cos(a) * r,
                            fx.y + 0.9 + 0.3 * FxDraw.signed(fx.seed, i + 60), fx.z + Mth.sin(a) * r,
                            Mth.cos(a) * speed * in, 0.08F + 0.06F * FxDraw.unit(fx.seed, i + 90), Mth.sin(a) * speed * in,
                            16, 0.06F, FxColors.withAlpha(fx.color, 1), 0.92F, 0.02F, fx.y);
                }
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            float t = Mth.clamp(age / DURATION, 0, 1);
            float on = 1 - FxCurves.easeInOutSine(t);
            float ring = fx.phase == 0 ? 1.3F - 0.9F * FxCurves.easeOutCubic(t) : 0.3F + 1.1F * FxCurves.easeOutCubic(t);
            draw.groundCircle(fx.x, fx.y + 0.03, fx.z, ring, age * 0.05F, FxDraw.CIRCLE_ENGINEER, (int) (fx.seed & 3),
                    1, FxColors.withAlpha(fx.color, 0.7F * on));
            draw.ground(fx.x, fx.y + 0.04, fx.z, ring * 1.2F, -age * 0.03F, FxAtlas.GEAR,
                    FxColors.withAlpha(fx.color, 0.45F * on));
            draw.flare(fx.x, fx.y + 1.0 + 0.4 * t, fx.z, 0.35F * on, age * 0.08F, FxColors.withAlpha(fx.color, 0.8F * on));
        }
    }
}
