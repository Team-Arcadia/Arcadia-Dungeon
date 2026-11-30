package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import com.arcadia.dungeon.net.RunHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;

import java.util.function.Supplier;

/**
 * Enregistre les effets des compétences ({@link GuardianFx}, {@link MageFx}, {@link EngineerFx}, {@link HunterFx} et
 * {@link FamiliarFx}, celles des talents dans {@link TalentSkillFx}), des
 * passifs ({@link PassiveFx}) et regroupe les émetteurs communs : gerbes d'étincelles, braises, débris de blocs.
 * Signature par classe : Gardien or et lumière sacrée lourde, Mage bleu éthéré et runique, Ingénieur vert
 * électrique, hexagones et arcs, Chasseur corail et braise, flèches et griffes. Durées et trois temps : {@link SkillTimelines}.
 */
public final class SkillFxHandlers {

    /** Tableau de travail partagé des rubans (le rendu est mono-fil). */
    static final double[] TRAIL = new double[(FxDraw.MAX_SEGMENTS + 1) * 3];

    private SkillFxHandlers() {}

    public static void register(Supplier<RunHud> hud) {
        GuardianFx.register();
        MageFx.register();
        EngineerFx.register();
        HunterFx.register();
        FamiliarFx.register();
        TalentSkillFx.register();
        WeaponFx.register();
        StaffChargeFx.register();
        PassiveFx.register(hud);
    }

    static void clear() {
        EngineerFx.clear();
        PassiveFx.clear();
        StaffChargeFx.clear();
    }

    static String id(String effect) {
        return ArcadiaDungeon.MOD_ID + ":" + effect;
    }

    static int color(String effect) {
        return 0xFF000000 | SkillTimelines.classColor(effect);
    }

    /** Détail selon la distance à la caméra : moins de particules au loin. */
    static float lod(float distance) {
        return distance < 20 ? 1 : distance < 40 ? 0.5f : 0.25f;
    }

    static int count(FxInstance fx, int base) {
        return Math.max(1, Math.round(base * fx.lod));
    }

    // ---------------------------------------------------------------- émetteurs (appelés au tick)

    /**
     * Gerbe d'étincelles dans toutes les directions, biais vers le haut {@code up} (0 à 1), vitesse en blocs
     * par tick ; rebondissent sur {@code floor} (NaN : aucun sol).
     */
    static void sparks(long seed, int salt, int count, double x, double y, double z, float speedMin, float speedMax,
                       float up, float life, float size, int argb, float gravity, double floor) {
        for (int i = 0; i < count; i++) {
            int k = salt * 1000 + i * 7;
            float a = FxDraw.unit(seed, k) * 6.2831855f;
            float e = FxDraw.signed(seed, k + 1) * (1 - up) + up * (0.35f + 0.65f * FxDraw.unit(seed, k + 2));
            float speed = speedMin + (speedMax - speedMin) * FxDraw.unit(seed, k + 3);
            float h = (float) Math.sqrt(Math.max(0, 1 - e * e));
            FxParticles.spawn(FxParticles.SPARK, x, y, z, (float) Math.cos(a) * h * speed, e * speed,
                    (float) Math.sin(a) * h * speed, life * (0.6f + 0.6f * FxDraw.unit(seed, k + 4)),
                    size * (0.6f + 0.6f * FxDraw.unit(seed, k + 5)), argb, 0.9f, gravity, floor);
        }
    }

    /** Particules d'un type donné qui montent doucement depuis un disque de rayon {@code radius}. */
    static void rise(int kind, long seed, int salt, int count, double x, double y, double z, float radius, float speed,
                     float life, float size, int argb) {
        for (int i = 0; i < count; i++) {
            int k = salt * 1000 + i * 5;
            float a = FxDraw.unit(seed, k) * 6.2831855f;
            float r = radius * (float) Math.sqrt(FxDraw.unit(seed, k + 1));
            FxParticles.spawn(kind, x + Math.cos(a) * r, y + FxDraw.unit(seed, k + 2) * 0.3, z + Math.sin(a) * r,
                    FxDraw.signed(seed, k + 3) * 0.01f, speed * (0.6f + 0.8f * FxDraw.unit(seed, k + 4)),
                    FxDraw.signed(seed, k + 2) * 0.01f, life * (0.7f + 0.6f * FxDraw.unit(seed, k + 1)),
                    size * (0.7f + 0.6f * FxDraw.unit(seed, k + 3)), argb, 0.97f, 0, Double.NaN);
        }
    }

    /** Particules lancées vers l'extérieur depuis un anneau (onde), à plat. */
    static void ringOut(int kind, long seed, int salt, int count, double x, double y, double z, float radius,
                        float speed, float life, float size, int argb) {
        for (int i = 0; i < count; i++) {
            int k = salt * 1000 + i * 3;
            float a = (i + FxDraw.unit(seed, k) * 0.5f) / count * 6.2831855f;
            float c = (float) Math.cos(a);
            float s = (float) Math.sin(a);
            FxParticles.spawn(kind, x + c * radius, y + 0.1, z + s * radius, c * speed, 0.02f + 0.04f * FxDraw.unit(seed, k + 1),
                    s * speed, life, size, argb, 0.88f, 0, Double.NaN);
        }
    }

    /** Débris du bloc sous le point (particules vanilla de bloc, projetées). */
    static void debris(long seed, int count, double x, double y, double z, float speed) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        BlockPos below = BlockPos.containing(x, y - 0.5, z);
        BlockState state = level.getBlockState(below);
        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        BlockParticleOption option = new BlockParticleOption(ParticleTypes.BLOCK, state);
        for (int i = 0; i < count; i++) {
            float a = FxDraw.unit(seed, 5000 + i) * 6.2831855f;
            float r = 0.3f + 0.7f * FxDraw.unit(seed, 5100 + i);
            level.addParticle(option, x + Math.cos(a) * r, y + 0.1, z + Math.sin(a) * r,
                    Math.cos(a) * speed * r, speed * (0.8 + FxDraw.unit(seed, 5200 + i)), Math.sin(a) * speed * r);
        }
    }

    /** Remplit {@link #TRAIL} d'une ligne droite de {@code from} à {@code to} (la tête est {@code to}). */
    static int line(double fx, double fy, double fz, double tx, double ty, double tz, int points) {
        int n = Math.min(points, FxDraw.MAX_SEGMENTS + 1);
        for (int i = 0; i < n; i++) {
            double t = 1 - (double) i / (n - 1);
            TRAIL[i * 3] = fx + (tx - fx) * t;
            TRAIL[i * 3 + 1] = fy + (ty - fy) * t;
            TRAIL[i * 3 + 2] = fz + (tz - fz) * t;
        }
        return n;
    }
}
