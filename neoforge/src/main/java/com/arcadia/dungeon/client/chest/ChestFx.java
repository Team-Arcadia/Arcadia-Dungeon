package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxColors;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxHandler;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.FxParticles;
import com.arcadia.dungeon.client.fx.FxSounds;
import com.arcadia.dungeon.client.fx.FxVolume;
import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import com.arcadia.dungeon.client.fx.mesh.FxMesh;
import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.marker.ChestReveal;
import com.arcadia.dungeon.sound.ModSounds;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/**
 * Ouverture d'un coffre de donjon, vue par les joueurs proches de la partie (phase = {@link ChestReveal#OPENED} +
 * allure). Calée sur l'animation du modèle ({@link ChestModel}) : cercle de mécanisme sur la serrure et clic,
 * étincelles quand les loquets sautent, poussière quand le couvercle se lève, puis la lumière jaillit du fond selon
 * l'allure : halo et poussière dorée (commun) ; rayons et éclats de cristal bleus (rare) ; colonne de lumière,
 * anneaux qui montent et cercle au sol violets (épique) ; explosion de lumière dorée, rayons jusqu'au ciel et gerbe
 * d'étincelles (légendaire, boss), pièces et engrenages dessinés par le rendu du coffre. Le butin sort en arc : orbes
 * qui retombent devant le coffre. Sons composés depuis les existants. Flashs atténués par {@code reducedFlashes}.
 * Aucune allocation au rendu.
 */
final class ChestFx implements FxHandler {

    static final int DURATION = 130;
    private static final int FADE = 80;
    /** Haut du corps et avant du couvercle de chaque allure (blocs). */
    static final float[] TOP = {10 / 16F, 10 / 16F, 10 / 16F, 11 / 16F, 14 / 16F};
    static final float[] FRONT = {7 / 16F, 7 / 16F, 7 / 16F, 8 / 16F, 10 / 16F};
    private static final float[] COLUMN = {1.0F, 2.4F, 5.0F, 11F, 16F};
    private static final float[] WIDTH = {0.45F, 0.6F, 0.85F, 1.1F, 1.5F};
    private static final int ORB_START = (int) ChestModel.LID + 3;
    private static final float ORB_FLIGHT = 14F;

    private static ChestStyle style(FxInstance fx) {
        ChestStyle style = ChestStyle.byOrdinal(fx.phase & 7);
        return style == null ? ChestStyle.COMMON : style;
    }

    static int orbs(int rank) {
        return 1 + Math.min(rank, 3);
    }

    @Override
    public int durationTicks(FxInstance fx) {
        return DURATION;
    }

    @Override
    public void start(FxInstance fx, float distanceToCamera) {
        fx.color = style(fx).color();
        fx.lod = Mth.clamp(1.2F - distanceToCamera / 40F, 0.3F, 1F);
    }

    @Override
    public void tick(FxInstance fx, int age) {
        int rank = style(fx).tier();
        float top = TOP[rank];
        float front = FRONT[rank];
        float yaw = fx.yaw * Mth.DEG_TO_RAD;
        float fx0 = -Mth.sin(yaw);
        float fz0 = Mth.cos(yaw);
        double lx = fx.x + fx0 * (front + 0.1);
        double ly = fx.y + top - 0.18;
        double lz = fx.z + fz0 * (front + 0.1);
        double iy = fx.y + top;
        int color = fx.color;
        if (FxSounds.cue(fx, 1, age, 0)) {
            FxSounds.play(lx, ly, lz, SoundEvents.IRON_TRAPDOOR_OPEN, 0.55F, 1.6F);
            FxSounds.play(lx, ly, lz, ModSounds.SECRET_DOOR, 0.3F, 1.8F);
        }
        if (FxSounds.cue(fx, 2, age, (int) ChestModel.LATCH)) {
            FxSounds.play(lx, ly, lz, SoundEvents.LEVER_CLICK, 0.7F, 1.35F);
            FxEmit.sparks(fx, 1, 8 + rank * 3, lx, ly, lz, 0.18F, 0.4F, fx.y);
        }
        if (FxSounds.cue(fx, 3, age, (int) ChestModel.LID)) {
            FxSounds.play(fx.x, iy, fx.z, SoundEvents.CHEST_OPEN, 0.8F, 0.8F - 0.04F * rank);
            FxEmit.dustRing(fx, 2, rank == 0 ? 14 : 8, fx.x, fx.y, fx.z, 0.45F + 0.1F * rank, 0.06F);
        }
        if (FxSounds.cue(fx, 4, age, (int) ChestModel.LID + 2)) {
            reveal(fx, rank, iy, color);
        }
        // Butin en arc : traînée de braises derrière chaque orbe.
        int n = orbs(rank);
        for (int i = 0; i < n; i++) {
            float t = (age - ORB_START - i * 3) / ORB_FLIGHT;
            if (t >= 0 && t <= 1) {
                double px = orbX(fx, i, n, t, fx0, fz0);
                double pz = orbZ(fx, i, n, t, fx0, fz0);
                double py = orbY(fx, rank, t);
                FxParticles.spawn(FxParticles.EMBER, px, py, pz, 0, 0.01F, 0, 10, 0.09F,
                        FxColors.withAlpha(color, 0.9F), 0.9F, 0, Double.NaN);
            } else if (t > 1 && t - 1 < 1 / ORB_FLIGHT) {
                FxEmit.sparks(fx, 10 + i, 4, orbX(fx, i, n, 1, fx0, fz0), fx.y + 0.05, orbZ(fx, i, n, 1, fx0, fz0),
                        0.1F, 0.7F, fx.y);
            }
        }
        if (rank >= ChestStyle.LEGENDARY.tier() && FxSounds.cue(fx, 5, age, ORB_START + (int) ORB_FLIGHT)) {
            FxSounds.play(fx.x, fx.y, fx.z, ModSounds.COINS, 0.6F, 1.3F);
        }
        // Braises qui montent dans la lumière (rare et au-delà).
        if (rank >= 1 && age > ChestModel.LID && age < FADE && age % 2 == 0) {
            float a = FxDraw.signed(fx.seed, age) * Mth.PI;
            float r = 0.15F + 0.06F * rank;
            FxParticles.spawn(FxParticles.EMBER, fx.x + Mth.cos(a) * r, iy, fx.z + Mth.sin(a) * r, 0,
                    0.05F + 0.015F * rank, 0, 34, 0.06F + 0.012F * rank, FxColors.withAlpha(color, 0.9F), 0.985F,
                    -0.001F, Double.NaN);
        }
    }

    /** Le fond s'illumine : sons et gerbe propres à l'allure. */
    private static void reveal(FxInstance fx, int rank, double iy, int color) {
        switch (rank) {
            case 0 -> {
                FxSounds.play(fx.x, iy, fx.z, ModSounds.COINS, 0.45F, 1.25F);
                FxSounds.play(fx.x, iy, fx.z, SoundEvents.AMETHYST_BLOCK_CHIME, 0.5F, 1.2F);
                FxEmit.sparks(fx, 3, 12, fx.x, iy, fx.z, 0.12F, 0.8F, fx.y);
                FxEmit.motes(fx, 4, 6, fx.x, iy, fx.z, 0.3F, FxColors.withAlpha(color, 0.9F));
            }
            case 1 -> {
                FxSounds.play(fx.x, iy, fx.z, ModSounds.LOOT_RARE, 0.85F, 1.05F);
                FxSounds.play(fx.x, iy, fx.z, SoundEvents.AMETHYST_BLOCK_CHIME, 0.9F, 1.5F);
                shards(fx, 5, 16, iy, 0.16F, color);
            }
            case 2 -> {
                FxSounds.play(fx.x, iy, fx.z, ModSounds.LOOT_RARE, 0.95F, 0.82F);
                FxSounds.play(fx.x, iy, fx.z, SoundEvents.AMETHYST_CLUSTER_BREAK, 0.8F, 0.75F);
                shards(fx, 5, 18, iy, 0.18F, color);
                int glyphs = FxEmit.count(fx, 10);
                for (int i = 0; i < glyphs; i++) {
                    float a = i * FxEmit.TAU / glyphs;
                    FxParticles.spawn(FxParticles.GLYPH, fx.x + Mth.cos(a) * 0.9F, fx.y + 0.2, fx.z + Mth.sin(a) * 0.9F,
                            0, 0.03F + 0.01F * FxDraw.unit(fx.seed, i), 0, 45, 0.22F, FxColors.withAlpha(color, 0.9F),
                            0.98F, 0, Double.NaN);
                }
            }
            default -> {
                boolean boss = rank == ChestStyle.BOSS.tier();
                FxSounds.play(fx.x, iy, fx.z, ModSounds.LOOT_LEGENDARY, 1F, boss ? 0.85F : 1F);
                FxSounds.play(fx.x, iy, fx.z, ModSounds.COINS, 0.9F, 1F);
                FxSounds.play(fx.x, iy, fx.z, SoundEvents.AMETHYST_BLOCK_RESONATE, 0.9F, 1.1F);
                if (boss) {
                    FxSounds.play(fx.x, iy, fx.z, ModSounds.SECRET_DOOR, 0.5F, 0.7F);
                }
                int sparks = FxEmit.count(fx, boss ? 64 : 44);
                for (int i = 0; i < sparks; i++) {
                    float a = FxDraw.unit(fx.seed, i * 5) * FxEmit.TAU;
                    float up = 0.15F + 0.5F * FxDraw.unit(fx.seed, i * 5 + 1);
                    float v = 0.12F + 0.22F * FxDraw.unit(fx.seed, i * 5 + 2);
                    FxParticles.spawn(FxParticles.SPARK, fx.x, iy + 0.1, fx.z, Mth.cos(a) * v, up, Mth.sin(a) * v,
                            18 + 14 * FxDraw.unit(fx.seed, i * 5 + 3), 0.08F, i % 3 == 0 ? 0xFFFFF2C8 : color, 0.93F,
                            0.03F, fx.y);
                }
                shards(fx, 6, boss ? 20 : 12, iy, 0.2F, 0xFFFFE08A);
                FxEmit.shake(boss ? 0.35F : 0.2F, fx.x, fx.y, fx.z);
            }
        }
    }

    /** Éclats de cristal de la couleur de l'allure, projetés puis retombés. */
    private static void shards(FxInstance fx, int salt, int base, double iy, float speed, int color) {
        int n = FxEmit.count(fx, base);
        for (int i = 0; i < n; i++) {
            int k = salt * 1000 + i * 11;
            float a = FxDraw.unit(fx.seed, k) * FxEmit.TAU;
            float v = speed * (0.5F + 0.6F * FxDraw.unit(fx.seed, k + 1));
            FxParticles.spawn(FxParticles.SHARD, fx.x, iy, fx.z, Mth.cos(a) * v, 0.22F + 0.25F * FxDraw.unit(fx.seed, k + 2),
                    Mth.sin(a) * v, 22 + 12 * FxDraw.unit(fx.seed, k + 3), 0.14F, color, 0.95F, 0.045F, fx.y);
        }
    }

    // ---------------------------------------------------------------- orbes du butin (arc)

    private static float spread(int i, int n) {
        return (i - (n - 1) / 2F) * 0.55F;
    }

    private static float dist(int i) {
        return 1.0F + 0.22F * (i % 2) + 0.1F * i;
    }

    static double orbX(FxInstance fx, int i, int n, float t, float fx0, float fz0) {
        float s = spread(i, n);
        float dx = fx0 * Mth.cos(s) - fz0 * Mth.sin(s);
        return fx.x + dx * dist(i) * t;
    }

    static double orbZ(FxInstance fx, int i, int n, float t, float fx0, float fz0) {
        float s = spread(i, n);
        float dz = fz0 * Mth.cos(s) + fx0 * Mth.sin(s);
        return fx.z + dz * dist(i) * t;
    }

    static double orbY(FxInstance fx, int rank, float t) {
        float top = TOP[rank] + 0.1F;
        return fx.y + top * (1 - t) + 0.08F * t + 4F * (0.7F + 0.08F * rank) * t * (1 - t);
    }

    // ---------------------------------------------------------------- dessin

    @Override
    public void render(FxInstance fx, float age, FxDraw draw) {
        int rank = style(fx).tier();
        int color = fx.color;
        float flash = FxConfig.reducedFlashes() ? FxConfig.REDUCED_FLASH_FACTOR : 1F;
        float fade = 1 - FxEmit.span(age, FADE, DURATION);
        float yaw = fx.yaw * Mth.DEG_TO_RAD;
        float fx0 = -Mth.sin(yaw);
        float fz0 = Mth.cos(yaw);
        double x = fx.x;
        double z = fx.z;
        double iy = fx.y + TOP[rank] - 0.04;
        // Serrure : cercle de mécanisme qui tourne et lueur du trou de serrure.
        float lock = 1 - FxEmit.span(age, ChestModel.LID, ChestModel.LID + 5);
        if (lock > 0) {
            double lx = x + fx0 * (FRONT[rank] + 0.12);
            double ly = fx.y + TOP[rank] - 0.18;
            double lz = z + fz0 * (FRONT[rank] + 0.12);
            draw.circle(lx, ly, lz, fx0, 0, fz0, 0.26F + 0.04F * rank, age * 0.35F, FxDraw.CIRCLE_ENGINEER,
                    (int) (fx.seed & 3), FxEmit.span(age, 0, 6), FxColors.withAlpha(color, 0.8F * lock));
            draw.halo(lx, ly, lz, 0.3F + 0.08F * Mth.sin(age * 1.3F), FxColors.withAlpha(color, 0.6F * lock * flash));
        }
        if (age < ChestModel.LID - 1) {
            return;
        }
        float grow = FxEmit.easeOut(FxEmit.span(age, ChestModel.LID, ChestModel.LID + 12));
        float open = FxEmit.span(age, ChestModel.LID, ChestModel.LID + 5);
        // Lumière qui jaillit du fond.
        draw.halo(x, iy + 0.15, z, (0.9F + 0.35F * rank) * open, FxColors.withAlpha(color, 0.55F * fade * flash));
        float height = COLUMN[rank] * grow;
        float pulse = 0.85F + 0.15F * Mth.sin(age * 0.3F);
        draw.column(x, iy, z, WIDTH[rank], height, FxDraw.BEAM, fx.seed,
                FxColors.withAlpha(color, (rank == 0 ? 0.3F : 0.5F) * fade * pulse));
        draw.column(x, iy, z, WIDTH[rank] * 0.3F, height * 0.95F, FxDraw.BEAM, fx.seed + 1,
                FxColors.withAlpha(FxDraw.mix(color, FxColors.WHITE, 0.55F), 0.55F * fade * flash));
        if (age < ChestModel.LID + 10) {
            float t = FxEmit.span(age, ChestModel.LID, ChestModel.LID + 10);
            draw.shockRing(x, fx.y + 0.03, z, 0.4F + (0.8F + 0.3F * rank) * FxEmit.easeOut(t),
                    FxColors.withAlpha(rank == 0 ? 0xFFB8A27E : color, 0.6F * (1 - t)), fx.seed);
        }
        if (rank >= 1) {
            rays(fx, draw, rank, age, grow, fade, iy, color);
        }
        if (rank >= 2) {
            draw.groundCircle(x, fx.y + 0.02, z, 1.1F + 0.25F * rank, age * 0.02F,
                    rank >= 3 ? FxDraw.CIRCLE_GUARDIAN : FxDraw.CIRCLE_MAGE, (int) (fx.seed & 3),
                    FxEmit.span(age, ChestModel.LID, ChestModel.LID + 14), FxColors.withAlpha(color, 0.75F * fade));
            for (int k = 0; k < 3; k++) {
                float f = ((age - ChestModel.LID) * 0.022F + k / 3F) % 1F;
                FxMesh.flatRing(draw, x, iy + f * height * 0.55F, z, 0.45F + f * (0.7F + 0.15F * rank), 0.07F,
                        FxColors.withAlpha(color, (1 - f) * 0.7F * fade * grow), 0.35F);
            }
        }
        if (rank >= 3) {
            float t = FxEmit.span(age, ChestModel.LID + 2, ChestModel.LID + 16);
            if (t > 0 && t < 1) {
                draw.shockSphere(x, iy + 0.3, z, 0.3F + (2.0F + 0.8F * (rank - 3)) * FxEmit.easeOut(t),
                        FxColors.withAlpha(color, 0.65F * (1 - t) * flash), fx.seed);
            }
            draw.ground(x, fx.y + 0.03, z, (2.2F + 0.8F * (rank - 3)) * grow, -age * 0.015F, FxAtlas.RAYS,
                    FxColors.withAlpha(color, 0.5F * fade));
            draw.flare(x, iy + height, z, (1.3F + 0.5F * (rank - 3)) * grow, age * 0.03F,
                    FxColors.withAlpha(color, 0.75F * fade * flash));
        }
        orbs(fx, draw, rank, age, fx0, fz0, color, fade);
    }

    /** Rayons de lumière en éventail qui sortent du coffre et tournent lentement. */
    private static void rays(FxInstance fx, FxDraw draw, int rank, float age, float grow, float fade, double iy,
                             int color) {
        int n = 3 + rank * 2;
        float length = (1.1F + 0.55F * rank) * grow;
        for (int i = 0; i < n; i++) {
            float a = i * FxEmit.TAU / n + age * 0.012F + FxDraw.unit(fx.seed, i) * 0.4F;
            float lean = 0.45F + 0.25F * FxDraw.unit(fx.seed, i + 20);
            float shimmer = 0.55F + 0.45F * Mth.sin(age * 0.25F + i * 1.7F);
            FxMesh.spike(draw, fx.x, iy, fx.z, fx.x + Mth.cos(a) * length * lean, iy + length,
                    fx.z + Mth.sin(a) * length * lean, 0.16F + 0.03F * rank,
                    FxColors.withAlpha(color, 0.5F * fade * shimmer));
        }
    }

    /** Orbes du butin qui sortent en arc et retombent devant le coffre, éclat au sol à l'arrivée. */
    private static void orbs(FxInstance fx, FxDraw draw, int rank, float age, float fx0, float fz0, int color,
                             float fade) {
        int n = orbs(rank);
        for (int i = 0; i < n; i++) {
            float t = (age - ORB_START - i * 3) / ORB_FLIGHT;
            if (t < 0) {
                continue;
            }
            if (t <= 1) {
                for (int k = 2; k >= 0; k--) {
                    float tk = Math.max(0, t - k * 0.06F);
                    float s = 1 - k * 0.3F;
                    draw.halo(orbX(fx, i, n, tk, fx0, fz0), orbY(fx, rank, tk), orbZ(fx, i, n, tk, fx0, fz0),
                            0.32F * s, FxColors.withAlpha(color, 0.75F * s));
                }
                draw.sprite(orbX(fx, i, n, t, fx0, fz0), orbY(fx, rank, t), orbZ(fx, i, n, t, fx0, fz0), 0.2F,
                        age * 0.2F, FxAtlas.STAR, color, 0.7F);
                FxVolume.sphere(draw, orbX(fx, i, n, t, fx0, fz0), orbY(fx, rank, t), orbZ(fx, i, n, t, fx0, fz0),
                        0.09F, FxColors.withAlpha(color, 0.9F), FxColors.withAlpha(FxColors.WHITE, 0.45F));
            } else {
                float after = Math.min(1, (t - 1) * ORB_FLIGHT / 30F);
                double gx = orbX(fx, i, n, 1, fx0, fz0);
                double gz = orbZ(fx, i, n, 1, fx0, fz0);
                draw.ground(gx, fx.y + 0.02, gz, 0.45F * (1 - after * 0.5F), 0, FxAtlas.HALO,
                        FxColors.withAlpha(color, 0.7F * (1 - after) * fade));
                draw.sprite(gx, fx.y + 0.12 + 0.03 * Mth.sin(age * 0.3F + i), gz, 0.14F * (1 - after), age * 0.1F,
                        FxAtlas.STAR, FxColors.withAlpha(color, 1 - after), 0.6F);
            }
        }
    }
}
