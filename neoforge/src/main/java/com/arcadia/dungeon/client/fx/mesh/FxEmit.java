package com.arcadia.dungeon.client.fx.mesh;

import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxInstance;
import com.arcadia.dungeon.client.fx.FxParticles;
import com.arcadia.dungeon.client.fx.FxSounds;
import com.arcadia.dungeon.client.fx.ScreenFx;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Couleurs, courbes et émetteurs des sorts d'essai : étincelles orange qui rebondissent, vapeur, éclats de laiton,
 * poussière et débris de blocs. Particules du moteur (plafonnées), nombre réduit au loin par {@code fx.lod}.
 */
public final class FxEmit {

    public static final int ARCANE = 0xFF6FA8FF;
    public static final int ARCANE_PALE = 0xFFB8D8FF;
    public static final int VIOLET = 0xFF9A86FF;
    public static final int SPARK = 0xFFFF9A3C;
    public static final int HOT = 0xFFFF5A1E;
    public static final int STEAM = 0x44B8C4D0;
    public static final int BRASS = 0xFFE8B84A;
    public static final int DUST = 0xFF8C7A62;
    public static final int METAL = 0xFFFFFFFF;
    public static final float TAU = 6.2831855f;

    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    private FxEmit() {}

    public static float clamp(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    /** Avancement de 0 à 1 entre {@code a} et {@code b}. */
    public static float span(float age, float a, float b) {
        return clamp((age - a) / (b - a));
    }

    public static float easeOut(float t) {
        float u = 1 - t;
        return 1 - u * u * u;
    }

    public static float easeIn(float t) {
        return t * t * t;
    }

    /** Dépassement à l'arrivée (ressort). */
    public static float back(float t) {
        float c = 2.2f;
        float u = t - 1;
        return 1 + (c + 1) * u * u * u + c * u * u;
    }

    public static int count(FxInstance fx, int base) {
        return Math.max(1, Math.round(base * fx.lod));
    }

    public static int alpha(int argb, float a) {
        int v = Math.round(clamp(a) * (argb >>> 24));
        return (argb & 0xFFFFFF) | v << 24;
    }

    /** Teinte de métal chauffé : rouge orangé à {@code heat} 1, blanc (texture seule) à 0. */
    public static int heated(float heat) {
        heat = clamp(heat);
        int g = Math.round(255 - heat * 150);
        int b = Math.round(255 - heat * 215);
        return 0xFFFF0000 | g << 8 | b;
    }

    public static float cameraDistance(double x, double y, double z) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        return (float) Math.sqrt(cam.distanceToSqr(x, y, z));
    }

    /** 0 tout près de la caméra (vue à la première personne du lanceur), 1 à partir de 4 blocs. */
    public static float nearFade(double x, double y, double z) {
        return clamp((cameraDistance(x, y, z) - 1.5f) / 2.5f);
    }

    public static void shake(float amount, double x, double y, double z) {
        ScreenFx.shake(amount, cameraDistance(x, y, z));
    }

    public static void sound(double x, double y, double z, SoundEvent sound, float volume, float pitch) {
        FxSounds.play(x, y, z, sound, volume, pitch);
    }

    /** Main du lanceur (ou un point derrière l'effet si on ne le voit pas) dans {@code out}. */
    public static void casterHand(FxInstance fx, double[] out) {
        ClientLevel level = Minecraft.getInstance().level;
        Player player = level != null && fx.casterId != null ? level.getPlayerByUUID(fx.casterId) : null;
        if (player != null) {
            float yaw = player.getYRot() * 0.017453292f;
            Vec3 look = player.getViewVector(1);
            out[0] = player.getX() + look.x * 0.6 - Math.cos(yaw) * 0.35;
            out[1] = player.getEyeY() - 0.35 + look.y * 0.6;
            out[2] = player.getZ() + look.z * 0.6 - Math.sin(yaw) * 0.35;
            return;
        }
        float yaw = fx.yaw * 0.017453292f;
        out[0] = fx.x + Math.sin(yaw) * 6;
        out[1] = fx.y + 1.4;
        out[2] = fx.z - Math.cos(yaw) * 6;
    }

    // ---------------------------------------------------------------- émetteurs

    /** Gerbe d'étincelles orange qui rebondissent sur {@code floor}. */
    public static void sparks(FxInstance fx, int salt, int base, double x, double y, double z, float speed, float up,
                       double floor) {
        int n = count(fx, base);
        long seed = fx.seed;
        for (int i = 0; i < n; i++) {
            int k = salt * 1000 + i * 7;
            float a = FxDraw.unit(seed, k) * TAU;
            float e = FxDraw.signed(seed, k + 1) * (1 - up) + up * (0.35f + 0.65f * FxDraw.unit(seed, k + 2));
            float v = speed * (0.4f + 0.8f * FxDraw.unit(seed, k + 3));
            float h = (float) Math.sqrt(Math.max(0, 1 - e * e));
            int color = FxDraw.unit(seed, k + 6) < 0.3f ? 0xFFFFE0A0 : SPARK;
            FxParticles.spawn(FxParticles.SPARK, x, y, z, (float) Math.cos(a) * h * v, e * v,
                    (float) Math.sin(a) * h * v, 10 + 14 * FxDraw.unit(seed, k + 4),
                    0.05f + 0.05f * FxDraw.unit(seed, k + 5), color, 0.92f, 0.045f, floor);
        }
    }

    /** Vapeur qui monte d'un disque de rayon {@code radius}. */
    public static void steam(FxInstance fx, int salt, int base, double x, double y, double z, float radius, float rise,
                      float size) {
        int n = count(fx, base);
        long seed = fx.seed;
        for (int i = 0; i < n; i++) {
            int k = salt * 1000 + i * 5;
            float a = FxDraw.unit(seed, k) * TAU;
            float r = radius * (float) Math.sqrt(FxDraw.unit(seed, k + 1));
            FxParticles.spawn(FxParticles.PUFF, x + Math.cos(a) * r, y, z + Math.sin(a) * r,
                    (float) Math.cos(a) * 0.03f, rise * (0.6f + 0.7f * FxDraw.unit(seed, k + 2)),
                    (float) Math.sin(a) * 0.03f, 16 + 14 * FxDraw.unit(seed, k + 3),
                    size * (0.7f + 0.6f * FxDraw.unit(seed, k + 4)), STEAM, 0.9f, -0.004f, Double.NaN);
        }
    }

    /** Éclats de laiton (et rivets) projetés, qui retombent. */
    public static void shards(FxInstance fx, int salt, int base, double x, double y, double z, float speed, double floor) {
        int n = count(fx, base);
        long seed = fx.seed;
        for (int i = 0; i < n; i++) {
            int k = salt * 1000 + i * 11;
            float a = FxDraw.unit(seed, k) * TAU;
            float v = speed * (0.5f + 0.6f * FxDraw.unit(seed, k + 1));
            FxParticles.spawn(FxParticles.SHARD, x, y, z, (float) Math.cos(a) * v, 0.2f + 0.25f * FxDraw.unit(seed, k + 2),
                    (float) Math.sin(a) * v, 18 + 10 * FxDraw.unit(seed, k + 3), 0.16f, BRASS, 0.95f, 0.05f, floor);
        }
    }

    /** Anneau de poussière poussé vers l'extérieur. */
    public static void dustRing(FxInstance fx, int salt, int base, double x, double y, double z, float radius, float speed) {
        int n = count(fx, base);
        long seed = fx.seed;
        for (int i = 0; i < n; i++) {
            float a = (i + FxDraw.unit(seed, salt * 1000 + i) * 0.5f) / n * TAU;
            float c = (float) Math.cos(a);
            float s = (float) Math.sin(a);
            FxParticles.spawn(FxParticles.PUFF, x + c * radius, y + 0.15, z + s * radius, c * speed, 0.03f, s * speed,
                    18, 0.9f, DUST, 0.86f, 0, Double.NaN);
        }
    }

    /** Lueurs arcaniques qui montent. */
    public static void motes(FxInstance fx, int salt, int base, double x, double y, double z, float radius, int argb) {
        int n = count(fx, base);
        long seed = fx.seed;
        for (int i = 0; i < n; i++) {
            int k = salt * 1000 + i * 3;
            float a = FxDraw.unit(seed, k) * TAU;
            float r = radius * (float) Math.sqrt(FxDraw.unit(seed, k + 1));
            FxParticles.spawn(FxParticles.EMBER, x + Math.cos(a) * r, y + 0.05, z + Math.sin(a) * r, 0,
                    0.04f + 0.05f * FxDraw.unit(seed, k + 2), 0, 14 + 10 * FxDraw.unit(seed, k + 1), 0.18f, argb,
                    0.97f, 0, Double.NaN);
        }
    }

    /** Débris du bloc sous le point (particules vanilla de bloc). */
    public static void debris(FxInstance fx, int base, double x, double y, double z, float speed) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            return;
        }
        POS.set(x, y - 0.5, z);
        BlockState state = level.getBlockState(POS);
        if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE) {
            return;
        }
        BlockParticleOption option = new BlockParticleOption(ParticleTypes.BLOCK, state);
        int n = count(fx, base);
        for (int i = 0; i < n; i++) {
            float a = FxDraw.unit(fx.seed, 5000 + i) * TAU;
            float r = 0.3f + 0.7f * FxDraw.unit(fx.seed, 5100 + i);
            level.addParticle(option, x + Math.cos(a) * r, y + 0.1, z + Math.sin(a) * r,
                    Math.cos(a) * speed * r, speed * (0.8 + FxDraw.unit(fx.seed, 5200 + i)), Math.sin(a) * speed * r);
        }
    }
}
