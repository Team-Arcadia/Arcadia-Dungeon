package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxCurves;
import com.arcadia.dungeon.entity.enemy.EnemyEntity;
import com.arcadia.dungeon.entity.enemy.HazardEntity;
import com.arcadia.dungeon.entity.enemy.PeaksBannerEntity;
import com.arcadia.dungeon.entity.enemy.PeaksBulwarkEntity;
import com.arcadia.dungeon.entity.enemy.PeaksChampionEntity;
import com.arcadia.dungeon.entity.enemy.PeaksEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Effets propres aux Cimes : la roche et l'ambre. Alertes de rocher (viseur qui se resserre, fissures, poussière),
 * de roche qui surgit (fissures ambrées, colonne de lumière qui monte), de protection (muret de lumière ambrée en
 * volume), limite de l'éboulement du champion (mur de poussière en volume, cailloux qui tombent), morts en éclats de
 * pierre. Tout est en volume ou au sol : aucun quad dressé vu par la tranche. Sans allocation par image.
 */
final class PeaksFx {

    static final int AMBER = 0xFFFFB04A;
    static final int DUST = 0xFFC9B79A;
    static final int EMBER = 0xFFFF7A2E;
    /** Poussière en volume et en particules : sombre, le mélange additif l'éclaircit déjà beaucoup. */
    static final int HAZE = 0xFF4A4238;

    private PeaksFx() {}

    static boolean handles(int style) {
        return style == HazardEntity.ROCK || style == HazardEntity.RISE || style == HazardEntity.WARD;
    }

    static int color(int style) {
        return style == HazardEntity.ROCK ? DUST : AMBER;
    }

    // ---------------------------------------------------------------- zones

    static void hazard(HazardEntity hazard, float age, FxDraw draw) {
        int warn = hazard.warn();
        double x = hazard.getX();
        double y = hazard.getY() + 0.02;
        double z = hazard.getZ();
        float r = hazard.radius();
        long id = hazard.getId();
        float fill = FxCurves.window(age, 0, warn);
        float urgency = FxCurves.pulse(age, 9 - 6 * fill, 0.35F);
        switch (hazard.style()) {
            case HazardEntity.ROCK -> rock(hazard, age, warn, x, y, z, r, id, fill, urgency, draw);
            case HazardEntity.RISE -> {
                if (age >= warn + 6) {
                    return;
                }
                float out = age < warn ? 1 : 1 - (age - warn) / 6F;
                draw.groundCore(x, y, z, r * (0.5F + 0.7F * fill), id * 0.9F, FxAtlas.CRACKS,
                        FxColors.withAlpha(AMBER, (0.5F + 0.4F * urgency) * out), 0.7F);
                draw.groundCircle(x, y, z, r, age * 0.03F, FxDraw.CIRCLE_GUARDIAN, (int) (id & 3),
                        Math.min(1, fill * 1.6F), FxColors.withAlpha(AMBER, 0.9F * out));
                draw.shockRing(x, y, z, r * 1.05F, FxColors.withAlpha(EMBER, (0.3F + 0.3F * urgency) * out), id);
                // La lumière monte de la fissure : là où la roche va sortir.
                draw.column(x, y, z, r * 0.5F, 0.4F + 2.6F * FxCurves.easeInCubic(fill), FxDraw.BEAM, id,
                        FxColors.withAlpha(AMBER, 0.45F * out));
                FxVolume.wall(draw, x, y, z, r * 0.6F, 0.3F + 1.2F * fill, FxColors.withAlpha(AMBER, 0.35F * out), 0.5F);
            }
            default -> {
                // Protection : liseré ambré au sol et muret de lumière en volume tant qu'elle tient ; discret, pour
                // ne pas couvrir les alertes rouges.
                float left = hazard.life() - age;
                float on = Math.min(1, fill * 2) * Mth.clamp(left / 10F, 0, 1);
                float beat = FxCurves.pulse(age, 20, 0.4F);
                FxVolume.wall(draw, x, y, z, r * 0.99F, 0.12F, FxColors.withAlpha(EMBER, 0.5F * on), 0.4F);
                draw.ground(x, y + 0.01, z, r * 1.05F, 0, FxAtlas.HALO, FxColors.withAlpha(AMBER, 0.05F * on));
                FxVolume.wall(draw, x, y, z, r, 0.3F + 0.3F * beat, FxColors.withAlpha(AMBER, 0.07F * on), 0.15F);
            }
        }
    }

    private static void rock(HazardEntity hazard, float age, int warn, double x, double y, double z, float r, long id,
                             float fill, float urgency, FxDraw draw) {
        if (age < warn && hazard.length() > 1) {
            // Éboulement : l'ombre du rocher (dessinée avec lui) porte l'alerte ; ici seulement un liseré rouge en
            // volume au ras du sol, un anneau de poussière qui se resserre et des fissures pâles, sans voile lumineux
            // (plusieurs impacts voisins ne doivent pas se fondre en une tache blanche).
            FxVolume.wall(draw, x, y, z, r, 0.06F + 0.1F * fill, FxColors.withAlpha(FxColors.DANGER,
                    0.25F + 0.35F * urgency * fill), 0.3F);
            draw.shockRing(x, y, z, r * (1.5F - 0.5F * fill), FxColors.withAlpha(DUST, 0.12F + 0.2F * urgency), id);
            draw.groundCore(x, y + 0.015, z, r * 0.85F, id * 0.7F, FxAtlas.CRACKS,
                    FxColors.withAlpha(DUST, 0.25F * fill), 0.2F);
            return;
        }
        if (age < warn) {
            // Viseur : le cercle se trace, un anneau se resserre sur le point de chute, les fissures apparaissent.
            draw.groundCircle(x, y, z, r, age * 0.02F, FxDraw.CIRCLE_GUARDIAN, (int) (id & 3), Math.min(1, fill * 2),
                    FxColors.withAlpha(FxColors.DANGER, 0.85F));
            draw.shockRing(x, y, z, r * (1.6F - 0.6F * fill), FxColors.withAlpha(DUST, 0.3F + 0.4F * urgency), id);
            draw.ground(x, y + 0.01, z, r * FxCurves.easeInCubic(fill) + 0.05F, 0, FxAtlas.HALO,
                    FxColors.withAlpha(FxColors.DANGER, 0.3F + 0.3F * urgency));
            draw.groundCore(x, y + 0.015, z, r * 0.9F, id * 0.7F, FxAtlas.CRACKS,
                    FxColors.withAlpha(DUST, 0.5F * fill), 0.4F);
            return;
        }
        float since = age - warn;
        if (since < 8) {
            // Impact : anneau de poussière en volume qui s'ouvre.
            float t = since / 8F;
            FxVolume.wall(draw, x, y, z, r * (0.5F + 0.9F * FxCurves.easeOutExpo(t)), 1.4F * (1 - t),
                    FxColors.withAlpha(HAZE, 0.9F * (1 - t)), 0.3F);
        }
        if (hazard.burning()) {
            float left = hazard.life() - age;
            float fade = Mth.clamp(left / 10F, 0, 1) * Mth.clamp(since / 4F, 0, 1);
            draw.groundCore(x, y + 0.01, z, r * 1.05F, id * 0.7F, FxAtlas.CRACKS,
                    FxColors.withAlpha(FxColors.DANGER, 0.8F * fade), 0.5F);
            draw.groundCircle(x, y, z, r, 0, FxDraw.CIRCLE_GUARDIAN, (int) (id & 3), 1,
                    FxColors.withAlpha(FxColors.DANGER, 0.55F * fade));
            FxVolume.wall(draw, x, y, z, r, 0.35F, FxColors.withAlpha(HAZE, 0.6F * fade), 0.2F);
        }
    }

    static void tickHazard(HazardEntity hazard) {
        int age = hazard.tickCount;
        int warn = hazard.warn();
        double x = hazard.getX();
        double y = hazard.getY();
        double z = hazard.getZ();
        float r = hazard.radius();
        long seed = hazard.getId() * 131L + age;
        if (hazard.style() == HazardEntity.ROCK) {
            if (age < warn && age % 4 == 0) {
                // Gravillons qui précèdent le rocher.
                SkillFxHandlers.rise(FxParticles.SHARD, seed, 1, 2, x, y + 5, z, r * 0.7F, -0.25F, 16, 0.1F, DUST);
            }
            float ceiling = hazard.length();
            if (ceiling > 1 && age < warn && age % 2 == 0) {
                // Éboulement : la poussière se détache du plafond et tombe en rideau, de plus en plus dense.
                float fill = age / (float) warn;
                int n = 1 + Math.round(2 * fill);
                SkillFxHandlers.rise(FxParticles.PUFF, seed, 8, n, x, y + ceiling - 0.3, z, r * 0.8F, -0.12F,
                        Math.round(ceiling * 4), 0.35F + 0.25F * fill, HAZE);
                SkillFxHandlers.rise(FxParticles.SHARD, seed, 9, 1, x, y + ceiling - 0.2, z, r * 0.6F, -0.3F,
                        Math.round(ceiling * 2.5F), 0.08F, DUST);
            }
            if (age == warn) {
                SkillFxHandlers.debris(seed, Math.round(8 + r * 6), x, y, z, 0.35F);
                SkillFxHandlers.ringOut(FxParticles.PUFF, seed, 2, Math.round(6 + r * 2), x, y + 0.1, z, r * 0.6F, 0.12F,
                        22, 0.3F, HAZE);
                Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                ScreenFx.shake(0.2F + 0.08F * r, (float) camera.distanceTo(hazard.position()));
            }
            if (hazard.burning() && age > warn && age % 5 == 0) {
                SkillFxHandlers.rise(FxParticles.PUFF, seed, 3, 2, x, y, z, r, 0.03F, 20, 0.35F, HAZE);
            }
        } else if (hazard.style() == HazardEntity.RISE) {
            if (age < warn && age % 2 == 0) {
                SkillFxHandlers.rise(FxParticles.EMBER, seed, 4, 2, x, y, z, r * 0.8F, 0.08F, 16, 0.14F, AMBER);
            }
            if (age == warn) {
                SkillFxHandlers.debris(seed, 14, x, y, z, 0.4F);
                SkillFxHandlers.ringOut(FxParticles.PUFF, seed, 5, 12, x, y + 0.1, z, r * 0.5F, 0.1F, 20, 0.45F, HAZE);
            }
        } else if (age % 6 == 0 && age < hazard.life() - 6) {
            SkillFxHandlers.rise(FxParticles.EMBER, seed, 6, 2, x, y, z, r, 0.04F, 24, 0.12F, AMBER);
        }
    }

    // ---------------------------------------------------------------- ennemis

    static void tickEnemy(EnemyEntity enemy, long gameTime) {
        if (enemy instanceof PeaksChampionEntity champion && champion.safeRadius() > 0 && champion.isAlive()
                && gameTime % 3 == 0) {
            // Cailloux et poussière qui tombent le long de la limite de l'éboulement.
            BlockPos c = champion.arenaCenter();
            float r = champion.safeRadius() + 0.5F;
            for (int i = 0; i < 3; i++) {
                float a = FxDraw.unit(gameTime, 40 + i) * Mth.TWO_PI;
                double x = c.getX() + 0.5 + Mth.cos(a) * r;
                double z = c.getZ() + 0.5 + Mth.sin(a) * r;
                FxParticles.spawn(i == 0 ? FxParticles.PUFF : FxParticles.SHARD, x, c.getY() + 5 + 2 * i, z, 0,
                        -0.3F, 0, 22, i == 0 ? 0.5F : 0.14F, i == 0 ? HAZE : DUST, 0.98F, 0.02F, c.getY() + 0.05);
            }
        }
    }

    static void enemy(EnemyEntity enemy, long gameTime, float partial, FxDraw draw) {
        float t = gameTime + partial;
        if (enemy instanceof PeaksChampionEntity champion && champion.isAlive()) {
            float safe = champion.safeRadius();
            if (safe > 0) {
                BlockPos c = champion.arenaCenter();
                double x = c.getX() + 0.5;
                double y = c.getY() + 0.02;
                double z = c.getZ() + 0.5;
                float pulse = FxCurves.pulse(t, 40, 0.5F);
                // La limite : deux liserés au sol (rouge dehors, ambre dedans) et un voile de poussière en volume.
                FxVolume.wall(draw, x, y, z, safe + 0.2F, 0.14F, FxColors.withAlpha(FxColors.DANGER, 0.55F + 0.2F * pulse), 0.4F);
                FxVolume.wall(draw, x, y, z, safe, 0.1F, FxColors.withAlpha(AMBER, 0.5F), 0.4F);
                FxVolume.wall(draw, x, y, z, safe + 0.1F, 1.8F, FxColors.withAlpha(HAZE, 0.07F + 0.03F * pulse), 0.05F);
            }
            if (champion.exposed()) {
                // Fenêtre de contre-attaque : son cœur à nu rayonne.
                double h = champion.getY() + champion.getBbHeight() * 0.55;
                draw.halo(champion.getX(), h, champion.getZ(), 2.2F * champion.getScale(),
                        FxColors.withAlpha(AMBER, 0.35F + 0.25F * FxCurves.pulse(t, 12, 0.5F)));
            }
        } else if (enemy instanceof PeaksBannerEntity banner && banner.isAlive()) {
            // Le cristal du fleuron : halo qui bat au rythme des battements.
            float beat = FxCurves.pulse(t, 40, 0.3F);
            double h = banner.getY() + banner.getBbHeight() * 0.98;
            draw.halo(banner.getX(), h, banner.getZ(), 0.9F + 0.5F * beat, FxColors.withAlpha(AMBER, 0.35F + 0.3F * beat));
            FxVolume.sphere(draw, banner.getX(), h, banner.getZ(), 0.16F, FxColors.withAlpha(AMBER, 0.8F),
                    FxColors.withAlpha(FxColors.WHITE, 0.4F));
        } else if (enemy instanceof PeaksBulwarkEntity bulwark && bulwark.isAlive() && bulwark.shielded()
                && bulwark.hurtTime > 0) {
            // Coup amorti par le pavois : éclat ambré devant lui.
            float yaw = bulwark.yBodyRot * Mth.DEG_TO_RAD;
            draw.halo(bulwark.getX() - Mth.sin(yaw) * 0.7, bulwark.getY() + 1.1, bulwark.getZ() + Mth.cos(yaw) * 0.7,
                    1.2F, FxColors.withAlpha(AMBER, 0.5F * bulwark.hurtTime / 10F));
        }
    }

    /** Mort : la statue éclate en pierre et en poussière ; le boss y ajoute une colonne d'ambre et une secousse. */
    static void dying(PeaksEntity enemy) {
        long seed = enemy.getId() * 7919L;
        double x = enemy.getX();
        double y = enemy.getY();
        double z = enemy.getZ();
        float w = enemy.getBbWidth();
        float h = enemy.getBbHeight();
        boolean boss = enemy instanceof PeaksChampionEntity;
        SkillFxHandlers.debris(seed, boss ? 60 : Math.round(10 + w * 10), x, y + h * 0.4, z, boss ? 0.6F : 0.3F);
        SkillFxHandlers.rise(FxParticles.SHARD, seed, 2, boss ? 40 : 10, x, y + 0.3, z, w, 0.1F, 26, 0.22F, DUST);
        SkillFxHandlers.ringOut(FxParticles.PUFF, seed, 3, boss ? 30 : 8, x, y + 0.2, z, w * 0.6F, 0.1F, 26, 0.6F, HAZE);
        SkillFxHandlers.sparks(seed, 1, boss ? 140 : 24, x, y + h * 0.55, z, 0.1F, 0.45F, 0.5F, 22, 0.12F, AMBER, 0.04F,
                y + 0.05);
        EnemyFx.burst(x, y, z, w + (boss ? 3 : 0.6F), AMBER);
        if (boss) {
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            ScreenFx.shake(0.9F, (float) camera.distanceTo(enemy.position()));
        }
    }

    /** Agonie du boss : entre la chute à genoux et la dislocation, l'ambre s'échappe par bouffées. */
    static void dyingTick(PeaksChampionEntity boss) {
        if (boss.deathTime > 1 && boss.deathTime % 6 == 0) {
            long seed = boss.getId() * 97L + boss.deathTime;
            double y = boss.getY() + boss.getBbHeight() * 0.5;
            SkillFxHandlers.sparks(seed, 7, 24, boss.getX(), y, boss.getZ(), 0.08F, 0.3F, 0.6F, 20, 0.12F, AMBER, 0.04F,
                    boss.getY() + 0.05);
            SkillFxHandlers.debris(seed, 10, boss.getX(), boss.getY() + 1, boss.getZ(), 0.3F);
        }
        if (boss.deathTime == boss.deathLength() * 2 / 5) {
            EnemyFx.burst(boss.getX(), boss.getY(), boss.getZ(), boss.getBbWidth() + 4, AMBER);
            Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            ScreenFx.shake(1.2F, (float) camera.distanceTo(boss.position()));
        }
    }
}
