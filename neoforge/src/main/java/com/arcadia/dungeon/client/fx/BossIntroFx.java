package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.BossTimelines;
import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/**
 * Introduction mise en scène d'un boss ({@link BossTimelines#INTRO_STAGED}, version courte
 * {@link BossTimelines#INTRO_BRIEF}) : lance la caméra libre ({@link BossIntro#startStaged}) et joue les effets de
 * l'entrée du champion des Cimes, calés sur sa pose (fractions de la durée : il force sur l'épée à 0,35, l'arrache à
 * 0,52, rugit à 0,72). Roche qui se fend autour de la lame, gravats et poussière, onde courte à l'arrachage, filons
 * d'ambre qui s'allument au sol puis onde et colonne d'ambre au rugissement. Tout est au sol ou en volume (anneaux à
 * bande verticale, murets, colonne en ruban, sprites tournés vers la caméra) : rien ne se réduit à un trait vu par la
 * tranche. Les effets continuent si le joueur passe la caméra.
 */
final class BossIntroFx implements FxHandler {

    static final float STRAIN = 0.35F;
    static final float FREE = 0.52F;
    static final float ROAR = 0.72F;

    private final boolean brief;

    BossIntroFx(boolean brief) {
        this.brief = brief;
    }

    @Override
    public int durationTicks(FxInstance fx) {
        return brief ? BossTimelines.BRIEF_TICKS : BossTimelines.STAGED_TICKS;
    }

    private int at(float fraction) {
        return Math.round(durationTicks(null) * fraction);
    }

    /** Pied de la lame : devant lui, là où l'épée est plantée. */
    private static double swordX(FxInstance fx) {
        return fx.x - Mth.sin(fx.yaw * Mth.DEG_TO_RAD) * fx.aux;
    }

    private static double swordZ(FxInstance fx) {
        return fx.z + Mth.cos(fx.yaw * Mth.DEG_TO_RAD) * fx.aux;
    }

    @Override
    public void start(FxInstance fx, float distance) {
        fx.lod = SkillFxHandlers.lod(distance);
        float height = 5;
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) {
            for (Entity entity : level.entitiesForRendering()) {
                if (entity.getUUID().equals(fx.casterId)) {
                    BossFxHandlers.sawBoss(entity);
                    height = entity.getBbHeight();
                    break;
                }
            }
        }
        // Distance de la lame au boss, gardée dans l'effet.
        fx.aux = height * 0.34F;
        BossIntro.startStaged(fx.casterId, fx.x, fx.y, fx.z, fx.yaw, height, brief);
    }

    @Override
    public void tick(FxInstance fx, int age) {
        double sx = swordX(fx);
        double sz = swordZ(fx);
        double floor = fx.y + 0.05;
        float d = (float) Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().distanceTo(
                new net.minecraft.world.phys.Vec3(fx.x, fx.y, fx.z));
        if (FxSounds.cue(fx, 1, age, 0)) {
            FxSounds.hostile(fx.x, fx.y, fx.z, ModSounds.PEAKS_ROCK_CRACK.get(), 0.9F, 0.5F);
        }
        int strain = at(STRAIN);
        int free = at(FREE);
        int roar = at(ROAR);
        if (age < strain && age % 6 == 0) {
            // Il dort : la roche fume autour de la lame, quelques braises montent.
            SkillFxHandlers.rise(FxParticles.PUFF, fx.seed + age, 3, 1, sx, fx.y, sz, 0.8F, 0.02F, 26, 0.4F, PeaksFx.HAZE);
            SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 4, 1, sx, fx.y, sz, 0.5F, 0.05F, 22, 0.1F, PeaksFx.AMBER);
        }
        if (FxSounds.cue(fx, 2, age, strain)) {
            FxSounds.hostile(sx, fx.y, sz, ModSounds.PEAKS_ROCK_CRACK.get(), 1.3F, 0.75F);
            FxSounds.hostile(sx, fx.y, sz, ModSounds.PEAKS_CHAMPION_SWORD.get(), 0.9F, 0.7F);
        }
        if (age >= strain && age < free && age % 3 == 0) {
            // Il force : la roche éclate par à-coups, de plus en plus fort.
            float force = (age - strain) / (float) Math.max(1, free - strain);
            SkillFxHandlers.debris(fx.seed + age, SkillFxHandlers.count(fx, 4 + Math.round(8 * force)), sx, fx.y + 0.2, sz,
                    0.2F + 0.25F * force);
            SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 5, 3, sx, fx.y, sz, 1.0F, 0.1F, 18, 0.14F, PeaksFx.AMBER);
            SkillFxHandlers.ringOut(FxParticles.PUFF, fx.seed + age, 6, 3, sx, fx.y + 0.1, sz, 0.6F, 0.06F, 24, 0.5F,
                    PeaksFx.HAZE);
            ScreenFx.shake(0.12F + 0.25F * force, d);
        }
        if (FxSounds.cue(fx, 3, age, free)) {
            // L'épée sort : gerbe de gravats, nuage de poussière, onde courte.
            FxSounds.hostile(sx, fx.y, sz, ModSounds.PEAKS_ROCK_IMPACT.get(), 1.4F, 0.8F);
            FxSounds.hostile(sx, fx.y, sz, ModSounds.PEAKS_CHAMPION_SWORD.get(), 1.3F, 1.0F);
            SkillFxHandlers.debris(fx.seed, SkillFxHandlers.count(fx, 50), sx, fx.y + 0.3, sz, 0.55F);
            SkillFxHandlers.rise(FxParticles.SHARD, fx.seed, 7, SkillFxHandlers.count(fx, 26), sx, fx.y + 0.2, sz, 1.2F,
                    0.16F, 26, 0.2F, PeaksFx.DUST);
            SkillFxHandlers.ringOut(FxParticles.PUFF, fx.seed, 8, SkillFxHandlers.count(fx, 26), sx, fx.y + 0.15, sz, 0.8F,
                    0.16F, 30, 0.7F, PeaksFx.HAZE);
            SkillFxHandlers.sparks(fx.seed, 9, SkillFxHandlers.count(fx, 60), sx, fx.y + 0.4, sz, 0.1F, 0.4F, 0.6F, 20,
                    0.12F, PeaksFx.AMBER, 0.04F, floor);
            ScreenFx.shake(0.6F, d);
            ScreenFx.kick(0, -2F, d);
            if (d < 32) {
                ScreenFx.shockwave(sx, fx.y + 0.6, sz, 6, 10, 0.6F);
            }
        }
        if (FxSounds.cue(fx, 4, age, roar)) {
            double chest = fx.y + fx.aux * 1.8;
            FxSounds.hostile(fx.x, fx.y, fx.z, ModSounds.PEAKS_CHAMPION_ROAR.get(), 1.8F, 0.85F);
            SkillFxHandlers.sparks(fx.seed, 10, SkillFxHandlers.count(fx, 120), fx.x, chest, fx.z, 0.15F, 0.6F, 0.4F, 24,
                    0.13F, PeaksFx.AMBER, 0.03F, floor);
            SkillFxHandlers.ringOut(FxParticles.PUFF, fx.seed, 11, SkillFxHandlers.count(fx, 30), fx.x, fx.y + 0.15, fx.z,
                    1.5F, 0.3F, 26, 0.6F, PeaksFx.HAZE);
            ScreenFx.shake(0.85F, d);
            ScreenFx.kickFov(0.1F);
            ScreenFx.vignette(PeaksFx.EMBER, 0.4F);
            if (d < 40) {
                ScreenFx.shockwave(fx.x, chest, fx.z, 12, 16, 0.9F);
            }
        }
        if (age > roar && age < roar + at(0.2F) && age % 2 == 0) {
            SkillFxHandlers.rise(FxParticles.EMBER, fx.seed + age, 12, SkillFxHandlers.count(fx, 5), fx.x, fx.y, fx.z,
                    3.5F, 0.12F, 26, 0.16F, PeaksFx.AMBER);
            ScreenFx.shake(0.3F, d);
        }
    }

    @Override
    public void render(FxInstance fx, float age, FxDraw draw) {
        float total = durationTicks(fx);
        float u = age / total;
        double sx = swordX(fx);
        double sz = swordZ(fx);
        double y = fx.y + 0.02;
        long id = fx.seed;
        float end = 1 - FxCurves.window(age, total * 0.88F, total);
        // La roche fendue autour de la lame : la fissure rougeoie de plus en plus, éclate à l'arrachage.
        float crack = FxCurves.smoothstep(0.02F, FREE, u);
        float burst = 1 - FxCurves.smoothstep(FREE, FREE + 0.2F, u);
        float glow = (0.25F + 0.55F * crack) * (u < FREE ? 1 : 0.35F + 0.65F * burst) * end;
        draw.groundCore(sx, y, sz, 1.1F + 1.4F * crack, id * 0.7F, FxAtlas.CRACKS, FxColors.withAlpha(PeaksFx.AMBER, glow),
                0.5F + 0.4F * crack);
        if (u >= STRAIN && u < FREE) {
            // Lumière qui sourd de la fente pendant qu'il force (muret d'ambre en volume, poussière au-dessus).
            float force = (u - STRAIN) / (FREE - STRAIN);
            FxVolume.wall(draw, sx, y, sz, 0.7F + 0.3F * force, 0.25F + 0.9F * force,
                    FxColors.withAlpha(PeaksFx.AMBER, 0.35F + 0.25F * force), 0.5F);
            FxVolume.wall(draw, sx, y, sz, 1.6F, 1.2F, FxColors.withAlpha(PeaksFx.HAZE, 0.08F * force), 0.05F);
        }
        float after = age - total * FREE;
        if (after >= 0 && after < 12) {
            // Onde courte de l'arrachage : anneau de poussière à bande verticale.
            float w = after / 12F;
            float r = 0.8F + 6.5F * FxCurves.easeOutCubic(w);
            draw.shockRing(sx, y, sz, r, FxColors.withAlpha(PeaksFx.DUST, 0.7F * (1 - w)), id);
            FxVolume.wall(draw, sx, y, sz, r, 0.5F * (1 - w), FxColors.withAlpha(PeaksFx.HAZE, 0.3F * (1 - w)), 0.2F);
            draw.halo(sx, fx.y + 0.8, sz, 2.5F * (1 - w), FxColors.withAlpha(PeaksFx.AMBER, 0.5F * (1 - w)));
        }
        // Les filons d'ambre s'allument dans le sol, de la lame vers l'arène, puis battent sous son rugissement.
        float veins = FxCurves.smoothstep(FREE, ROAR, u);
        if (veins > 0) {
            float beat = u >= ROAR ? FxCurves.pulse(age, 8, 0.6F) : 1;
            float a = veins * end * beat;
            draw.groundCore(fx.x, y + 0.01, fx.z, 2.5F + 5.5F * veins, id * 1.3F, FxAtlas.CRACKS,
                    FxColors.withAlpha(PeaksFx.AMBER, 0.6F * a), 0.6F);
            draw.groundCore(fx.x, y + 0.02, fx.z, 1.5F + 3F * veins, -id * 0.4F, FxAtlas.CRACKS,
                    FxColors.withAlpha(PeaksFx.EMBER, 0.45F * a), 0.8F);
            FxVolume.wall(draw, fx.x, y, fx.z, 2.5F + 5.5F * veins, 0.12F, FxColors.withAlpha(PeaksFx.AMBER, 0.3F * a), 0.4F);
        }
        float roared = age - total * ROAR;
        if (roared >= 0) {
            // Rugissement : onde d'ambre qui balaie l'arène, colonne de lumière qui retombe, cœur qui rayonne.
            double chest = fx.y + fx.aux * 1.8;
            if (roared < 16) {
                float w = roared / 16F;
                float r = 1 + 11 * FxCurves.easeOutCubic(w);
                draw.shockRing(fx.x, y, fx.z, r, FxColors.withAlpha(PeaksFx.AMBER, 0.85F * (1 - w)), id + 1);
                FxVolume.wall(draw, fx.x, y, fx.z, r, 0.9F * (1 - w), FxColors.withAlpha(PeaksFx.EMBER, 0.4F * (1 - w)), 0.3F);
            }
            float hold = (1 - FxCurves.window(roared, total * 0.1F, total * 0.26F)) * end;
            draw.column(fx.x, y, fx.z, 1.4F + 0.8F * hold, 3 + 5 * hold, FxDraw.BEAM, id, FxColors.withAlpha(PeaksFx.AMBER, 0.3F * hold));
            draw.halo(fx.x, chest, fx.z, fx.aux * (1.2F + 0.8F * hold), FxColors.withAlpha(PeaksFx.AMBER, 0.45F * hold));
        }
    }
}
