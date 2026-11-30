package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.net.SkillFx;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/**
 * Effets du familier et des compétences qui le mènent : bond (sifflet du maître, griffes croisées et onde sur la
 * cible, entrave), marque du chasseur (réticule qui se resserre puis suit la cible tant que la marque tient),
 * apparition (cercle d'horlogerie, pièces qui s'assemblent, hurlement), morsure (éclats et entaille) et chute
 * (pièces et fumée). Corail et braise comme {@link HunterFx}.
 */
final class FamiliarFx {

    private static final int CORAL = HunterFx.CORAL;
    private static final int EMBER = HunterFx.EMBER;
    private static final int RUST = HunterFx.RUST;
    private static final int BRASS = 0xFFE3B65E;

    private FamiliarFx() {}

    static void register() {
        FxEngine.register(SkillFxHandlers.id("pounce"), new Pounce());
        FxEngine.register(SkillFxHandlers.id("mark"), new Mark());
        FxEngine.register(SkillFxHandlers.id("familiar_summon"), new Summon());
        FxEngine.register(SkillFxHandlers.id("familiar_bite"), new Bite());
        FxEngine.register(SkillFxHandlers.id("familiar_down"), new Down());
    }

    /** Entité vivante la plus proche du point (cible d'une marque), ou -1 ; seulement au départ de l'effet. */
    private static int nearest(double x, double y, double z) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return -1;
        }
        Entity best = null;
        double bestD = 4;
        for (Entity entity : level.getEntities((Entity) null, new AABB(x - 2, y - 3, z - 2, x + 2, y + 1, z + 2),
                e -> e instanceof LivingEntity && !(e instanceof FamiliarEntity)
                        && !(e instanceof net.minecraft.world.entity.player.Player))) {
            double d = entity.distanceToSqr(x, entity.getY() + entity.getBbHeight(), z);
            if (d < bestD) {
                bestD = d;
                best = entity;
            }
        }
        return best == null ? -1 : best.getId();
    }

    // ---------------------------------------------------------------- bond

    private static final class Pounce implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("pounce", fx.phase) + SkillTimelines.FADE;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = CORAL;
            fx.lod = SkillFxHandlers.lod(distance);
            if (fx.phase != SkillFx.CAST) {
                fx.oy = HunterFx.ground(fx.x, fx.y, fx.z);
            }
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (fx.phase == SkillFx.CAST) {
                if (FxSounds.cue(fx, 1, age, 0)) {
                    FxSounds.play(fx.x, fx.y, fx.z, ModSounds.FAMILIAR_HOWL, 0.7f, 1.2f);
                }
                return;
            }
            if (FxSounds.cue(fx, 1, age, 1)) {
                FxSounds.play(fx.x, fx.y, fx.z, ModSounds.FAMILIAR_BITE, 1f, 0.8f);
                SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, 26), fx.x, fx.y, fx.z, 0.08f, 0.3f,
                        0.2f, 12, 0.09f, CORAL, 0.02f, fx.oy);
                SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, 10), fx.x, fx.y, fx.z, 0.04f, 0.14f,
                        0.5f, 16, 0.08f, BRASS, 0.03f, fx.oy);
                SkillFxHandlers.debris(fx.seed, SkillFxHandlers.count(fx, 8), fx.x, fx.oy, fx.z, 0.1f);
                if (FxOrigin.isLocal(fx)) {
                    ScreenFx.shake(0.1f, 0);
                }
            }
            if (age > SkillTimelines.POUNCE_LEAP && age % 5 == 0) {
                SkillFxHandlers.rise(FxParticles.GLYPH, fx.seed + age, 3, 1, fx.x, fx.oy, fx.z, 0.6f, 0.03f, 14, 0.12f,
                        RUST);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase == SkillFx.CAST) {
                // Sifflet : petite onde autour du maître.
                float t = FxCurves.window(age, 0, SkillTimelines.POUNCE_CAST);
                draw.shockRing(fx.x, fx.y + 0.05, fx.z, 0.4f + 1.4f * FxCurves.easeOutCubic(t),
                        FxColors.withAlpha(CORAL, 0.6f * (1 - t)), fx.seed);
                return;
            }
            float hit = FxCurves.easeOutExpo(FxCurves.window(age, 0, 3));
            float fade = 1 - FxCurves.window(age, SkillTimelines.POUNCE_LEAP, SkillTimelines.POUNCE_IMPACT);
            // Trois griffes croisées sur la cible, qui s'ouvrent puis s'effacent.
            for (int i = 0; i < 3; i++) {
                double off = (i - 1) * 0.22;
                double len = 0.9 * hit;
                draw.streak(fx.x - len + off, fx.y + len, fx.z + off, fx.x + len + off, fx.y - len, fx.z - off,
                        0.09f, FxColors.withAlpha(EMBER, fade), 0.9f);
            }
            draw.flare(fx.x, fx.y, fx.z, 1.1f * fade * hit, age * 0.2f, FxColors.withAlpha(CORAL, fade));
            draw.shockRing(fx.x, fx.oy + 0.05, fx.z, 0.3f + 1.6f * FxCurves.easeOutCubic(FxCurves.window(age, 0, 10)),
                    FxColors.withAlpha(CORAL, fade * 0.7f), fx.seed);
            draw.groundCircle(fx.x, fx.oy, fx.z, 1.1f, -age * 0.05f, FxDraw.CIRCLE_ENGINEER, 2,
                    FxCurves.window(age, 0, 6), FxColors.withAlpha(RUST, 0.6f * fade));
        }
    }

    // ---------------------------------------------------------------- marque du chasseur

    private static final class Mark implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.duration("mark", fx.phase) + SkillTimelines.FADE;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = CORAL;
            fx.lod = SkillFxHandlers.lod(distance);
            if (fx.phase == SkillFx.CAST) {
                FxOrigin.fromHeldTip(fx);
            } else {
                fx.aux = nearest(fx.x, fx.y, fx.z);
            }
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (fx.phase == SkillFx.CAST) {
                return;
            }
            if (FxSounds.cue(fx, 1, age, SkillTimelines.MARK_DRAW)) {
                FxSounds.play(fx.x, fx.y, fx.z, net.minecraft.sounds.SoundEvents.AMETHYST_BLOCK_RESONATE, 0.8f, 1.4f);
                FxSounds.play(fx.x, fx.y, fx.z, ModSounds.FAMILIAR_HOWL, 0.4f, 1.5f);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            if (fx.phase == SkillFx.CAST) {
                float fade = 1 - FxCurves.window(age, 4, SkillTimelines.MARK_CAST);
                draw.flare(fx.ox, fx.oy, fx.oz, 0.4f * fade, age * 0.2f, FxColors.withAlpha(CORAL, fade));
                return;
            }
            double x = fx.x;
            double y = fx.y;
            double z = fx.z;
            float alive = 1;
            ClientLevel level = Minecraft.getInstance().level;
            Entity target = level == null || fx.aux < 0 ? null : level.getEntity((int) fx.aux);
            if (target != null) {
                float partial = age - (float) Math.floor(age);
                x = net.minecraft.util.Mth.lerp(partial, target.xo, target.getX());
                y = net.minecraft.util.Mth.lerp(partial, target.yo, target.getY()) + target.getBbHeight() + 0.5;
                z = net.minecraft.util.Mth.lerp(partial, target.zo, target.getZ());
                if (!target.isAlive()) {
                    alive = 0;
                }
            }
            float close = FxCurves.easeOutCubic(FxCurves.window(age, 0, SkillTimelines.MARK_DRAW));
            float fade = (1 - FxCurves.window(age, SkillTimelines.MARK - 10, SkillTimelines.MARK)) * alive;
            if (fade <= 0) {
                return;
            }
            float beat = 0.5f + 0.5f * (float) Math.sin(age * 0.3f);
            // Réticule : grand cercle qui se resserre sur la cible, puis bat au-dessus d'elle.
            float radius = 0.45f + 1.6f * (1 - close);
            draw.circle(x, y, z, 0, 1, 0, radius, age * 0.06f, FxDraw.CIRCLE_GUARDIAN, 3, close,
                    FxColors.withAlpha(CORAL, 0.85f * fade));
            for (int i = 0; i < 4; i++) {
                float a = i * 1.5707964f + age * 0.06f;
                double cx = Math.cos(a);
                double cz = Math.sin(a);
                draw.streak(x + cx * (radius + 0.35), y, z + cz * (radius + 0.35), x + cx * radius * 0.6, y,
                        z + cz * radius * 0.6, 0.06f, FxColors.withAlpha(EMBER, fade), 0.7f);
            }
            draw.halo(x, y, z, (0.25f + 0.08f * beat), FxColors.withAlpha(CORAL, 0.7f * fade));
            draw.sprite(x, y, z, 0.3f + 0.05f * beat, age * 0.1f, FxAtlas.SHARD, FxColors.withAlpha(EMBER, fade), 0.5f);
            if (target != null) {
                draw.groundCircle(x, target.getY(), z, 0.6f + target.getBbWidth() * 0.5f, -age * 0.04f,
                        FxDraw.CIRCLE_GUARDIAN, 0, close, FxColors.withAlpha(RUST, 0.55f * fade));
            }
        }
    }

    // ---------------------------------------------------------------- familier : apparition, morsure, chute

    private static final class Summon implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.FAMILIAR_SUMMON + SkillTimelines.FADE;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = CORAL;
            fx.lod = SkillFxHandlers.lod(distance);
            fx.oy = HunterFx.ground(fx.x, fx.y + 0.5, fx.z);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, ModSounds.FAMILIAR_SUMMON, 0.8f, 1f);
            }
            if (age < 12 && (age & 1) == 0) {
                // Pièces aspirées vers le centre : la bête s'assemble.
                SkillFxHandlers.rise(FxParticles.HEXBIT, fx.seed + age, 1, SkillFxHandlers.count(fx, 3), fx.x, fx.oy,
                        fx.z, 1.2f, 0.06f, 10, 0.1f, BRASS);
            }
            if (FxSounds.cue(fx, 2, age, 12)) {
                FxSounds.play(fx.x, fx.y, fx.z, ModSounds.FAMILIAR_HOWL, 0.6f, 1.3f);
                SkillFxHandlers.sparks(fx.seed, 3, SkillFxHandlers.count(fx, 18), fx.x, fx.oy + 0.5, fx.z, 0.04f,
                        0.16f, 0.3f, 12, 0.07f, CORAL, 0.01f, fx.oy);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            float trace = FxCurves.window(age, 0, 10);
            float fade = 1 - FxCurves.window(age, 18, SkillTimelines.FAMILIAR_SUMMON);
            draw.groundCircle(fx.x, fx.oy, fx.z, 1.3f, age * 0.05f, FxDraw.CIRCLE_ENGINEER, 1, trace,
                    FxColors.withAlpha(CORAL, 0.8f * fade));
            draw.groundCircle(fx.x, fx.oy + 0.01, fx.z, 0.8f, -age * 0.08f, FxDraw.CIRCLE_GUARDIAN, 2, trace,
                    FxColors.withAlpha(BRASS, 0.6f * fade));
            float pop = FxCurves.window(age, 10, 16);
            if (pop > 0 && pop < 1) {
                draw.column(fx.x, fx.oy, fx.z, 0.9f * (1 - pop), 1.6f, FxDraw.BEAM, fx.seed,
                        FxColors.withAlpha(EMBER, 1 - pop));
                draw.flare(fx.x, fx.oy + 0.5, fx.z, 1.2f * (1 - pop), age * 0.2f, FxColors.withAlpha(CORAL, 1 - pop));
            }
        }
    }

    private static final class Bite implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.FAMILIAR_BITE + SkillTimelines.FADE;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = CORAL;
            fx.lod = SkillFxHandlers.lod(distance);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, ModSounds.FAMILIAR_BITE, 0.7f, 1f + 0.1f * FxDraw.signed(fx.seed, 1));
                SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, 10), fx.x, fx.y, fx.z, 0.04f, 0.18f,
                        0.2f, 9, 0.06f, CORAL, 0.02f, Double.NaN);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            float t = FxCurves.window(age, 0, SkillTimelines.FAMILIAR_BITE);
            float fade = 1 - t;
            float open = FxCurves.easeOutExpo(FxCurves.window(age, 0, 2));
            // Deux crocs qui se referment : entaille en V.
            double s = 0.45 * open;
            draw.streak(fx.x - s, fx.y + s, fx.z, fx.x, fx.y, fx.z, 0.07f, FxColors.withAlpha(EMBER, fade), 0.8f);
            draw.streak(fx.x + s, fx.y + s, fx.z, fx.x, fx.y, fx.z, 0.07f, FxColors.withAlpha(EMBER, fade), 0.8f);
            draw.halo(fx.x, fx.y, fx.z, 0.35f * fade, FxColors.withAlpha(CORAL, 0.8f * fade));
        }
    }

    private static final class Down implements FxHandler {
        @Override
        public int durationTicks(FxInstance fx) {
            return SkillTimelines.FAMILIAR_DOWN + SkillTimelines.FADE;
        }

        @Override
        public void start(FxInstance fx, float distance) {
            fx.color = CORAL;
            fx.lod = SkillFxHandlers.lod(distance);
            fx.oy = HunterFx.ground(fx.x, fx.y + 0.5, fx.z);
        }

        @Override
        public void tick(FxInstance fx, int age) {
            if (FxSounds.cue(fx, 1, age, 0)) {
                FxSounds.play(fx.x, fx.y, fx.z, ModSounds.FAMILIAR_DOWN, 0.9f, 1f);
                SkillFxHandlers.sparks(fx.seed, 1, SkillFxHandlers.count(fx, 20), fx.x, fx.y + 0.5, fx.z, 0.05f, 0.2f,
                        0.5f, 18, 0.1f, BRASS, 0.035f, fx.oy);
                SkillFxHandlers.sparks(fx.seed, 2, SkillFxHandlers.count(fx, 12), fx.x, fx.y + 0.5, fx.z, 0.03f,
                        0.1f, 0.3f, 12, 0.07f, CORAL, 0.01f, fx.oy);
            }
            if (age < 20 && age % 3 == 0) {
                SkillFxHandlers.rise(FxParticles.PUFF, fx.seed + age, 2, 1, fx.x, fx.oy, fx.z, 0.4f, 0.03f, 24, 0.35f,
                        0x99404650);
            }
        }

        @Override
        public void render(FxInstance fx, float age, FxDraw draw) {
            float fade = 1 - FxCurves.window(age, 0, SkillTimelines.FAMILIAR_DOWN);
            draw.halo(fx.x, fx.oy + 0.4, fx.z, 0.8f * fade, FxColors.withAlpha(CORAL, 0.5f * fade));
            draw.groundCircle(fx.x, fx.oy, fx.z, 0.9f, age * 0.02f, FxDraw.CIRCLE_ENGINEER, 3, fade,
                    FxColors.withAlpha(RUST, 0.5f * fade));
        }
    }
}
