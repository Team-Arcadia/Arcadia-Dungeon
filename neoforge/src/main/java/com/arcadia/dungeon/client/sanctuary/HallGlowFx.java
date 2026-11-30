package com.arcadia.dungeon.client.sanctuary;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import com.arcadia.dungeon.client.fx.mesh.FxMesh;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;

/**
 * Lumières du lieu central (additif, dans le lot du moteur d'effets) : puits de lumière de l'oculus, lueur et anneaux
 * de l'astrolabe, moyeux des engrenages, tubes lumineux parcourus d'impulsions, vapeur des conduites, halo et attache
 * des cristaux flottants ; dans l'air, poussière dorée, lucioles arcaniques et brume basse ; puis les stands
 * ({@link HallStandsFx}). Budget : nombre de particules réglé par l'option vanilla « Particules », rien au-delà de
 * {@value #FAR} blocs de la caméra, pulsations adoucies par l'option « flashs réduits ». Rien d'alloué par image.
 */
final class HallGlowFx implements FxEngine.Ambient {

    static final int BRASS = 0xFFE8C27A;
    static final int ARCANE = 0xFFB48CFF;
    static final int CYAN = 0xFF7FE8FF;
    private static final int DUST = 70;
    private static final int FIREFLIES = 18;
    private static final int MIST = 26;
    private static final float FAR = 44;
    /** Cycle d'une bouffée de vapeur (ticks) ; elle dure {@value #PUFF}. */
    static final int STEAM_PERIOD = 150;
    static final int PUFF = 46;

    private static float budget = 1;

    @Override
    public boolean active() {
        return HallFrame.here();
    }

    @Override
    public void render(long gameTime, float partial, FxDraw d) {
        float time = gameTime + partial;
        ParticleStatus status = Minecraft.getInstance().options.particles().get();
        budget = status == ParticleStatus.ALL ? 1 : status == ParticleStatus.DECREASED ? 0.5f : 0.2f;
        shaft(d, time);
        if (!HallFrame.legacy()) {
            astrolabe(d, time);
        }
        gears(d, time);
        conduits(d, time);
        steam(d, gameTime, partial);
        crystals(d, time);
        dust(d, time);
        fireflies(d, time);
        mist(d, time);
        HallStandsFx.render(d, time);
    }

    /** 0..1 lent ; amplitude réduite avec l'option « flashs réduits ». */
    static float pulse(float phase) {
        float amp = FxConfig.reducedFlashes() ? 0.18f : 0.5f;
        return 0.5f + amp * (float) Math.sin(phase);
    }

    static int count(int base) {
        return Math.max(1, Math.round(base * budget));
    }

    static int hash(int x, int y, int z) {
        int h = x * 73856093 ^ y * 19349663 ^ z * 83492791;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        return (h ^ (h >>> 15)) & 0x7FFFFFFF;
    }

    static boolean far(FxDraw d, double x, double y, double z) {
        return d.cameraDistanceSqr(x, y, z) > FAR * FAR;
    }

    // ---------------------------------------------------------------- salle

    /** Puits de lumière de l'oculus jusqu'au bassin. */
    private static void shaft(FxDraw d, float time) {
        double x = HallFrame.x(HallFrame.CX);
        double z = HallFrame.z(HallFrame.CZ);
        float breathe = 0.85f + 0.15f * (float) Math.sin(time * 0.013);
        d.beam(x, HallFrame.y(HallFrame.CEILING + 3), z, x, HallFrame.y(HallFrame.FLOOR), z, 6.5f,
                FxEmit.alpha(0xFFFFF2DE, 0.09f * breathe));
        d.beam(x, HallFrame.y(HallFrame.CEILING + 3), z, x, HallFrame.y(HallFrame.FLOOR), z, 2.4f,
                FxEmit.alpha(0xFFE8F4FF, 0.08f * breathe));
        d.ground(x, HallFrame.y(HallFrame.FLOOR + 0.06), z, 6.2f, time * 0.002f, FxAtlas.HALO,
                FxEmit.alpha(0xFFFFE2B0, 0.16f * breathe));
    }

    private static void astrolabe(FxDraw d, float time) {
        double x = HallFrame.x(HallFrame.CX);
        double y = HallFrame.y(HallFrame.ASTRO_Y);
        double z = HallFrame.z(HallFrame.CZ);
        float p = pulse(time * 0.05f);
        d.halo(x, y, z, 2.2f + 0.8f * p, FxEmit.alpha(ARCANE, 0.5f + 0.25f * p));
        d.halo(x, y, z, 0.9f, FxEmit.alpha(0xFFFFFFFF, 0.45f + 0.2f * p));
        d.halo(x, y, z, 7.5f, FxEmit.alpha(ARCANE, 0.1f + 0.05f * p));
        FxMesh.gyro(d, x, y, z, 2.95f, 0.03f, time * 0.006f, FxEmit.alpha(BRASS, 0.22f), 0.3f);
        FxMesh.rays(d, x, y, z, 4.2f, 9, 3 + (long) (time / 60), FxEmit.alpha(ARCANE, 0.05f + 0.04f * p));
        // Constellation qui tourne sur la bande : étoiles aux graduations.
        for (int k = 0; k < 12; k++) {
            double a = k * Math.PI / 6 - time * 0.0026;
            float tw = 0.5f + 0.5f * (float) Math.sin(time * 0.08 + k * 2.3);
            d.sprite(x + Math.cos(a) * 2.75, y, z + Math.sin(a) * 2.75, 0.16f + 0.1f * tw, 0, FxAtlas.STAR,
                    FxEmit.alpha(0xFFFFF0C8, 0.4f + 0.5f * tw), 0.7f);
        }
        // Filet de lumière du cœur au cristal du bassin.
        d.beam(x, y - 0.5, z, x, HallFrame.y(3.6), z, 0.35f, FxEmit.alpha(ARCANE, 0.3f + 0.2f * p));
    }

    /** Engrenages muraux : lueur chaude derrière le grand, éclat au moyeu. */
    private static void gears(FxDraw d, float time) {
        double y = HallFrame.y(HallFrame.WALL_GEAR_Y);
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                HallFrame.wall(sx, sz, HallFrame.BIG_H, HallFrame.WALL_GEAR_OFF + 0.1, HUB);
                if (far(d, HUB[0], y, HUB[2])) {
                    continue;
                }
                float p = pulse(time * 0.03f + sx * 1.7f + sz);
                d.halo(HUB[0], y, HUB[2], 6f, FxEmit.alpha(0xFFFFB060, 0.12f + 0.05f * p));
                d.halo(HUB[0] - sx * 0.25, y, HUB[2] - sz * 0.25, 1.1f, FxEmit.alpha(0xFFFFE0A0, 0.4f + 0.2f * p));
            }
        }
    }

    private static final double[] HUB = new double[3];

    /** Tubes lumineux entre les deux conduites de chaque pan, au ras du sol, parcourus d'impulsions. */
    private static void conduits(FxDraw d, float time) {
        double y = HallFrame.y(HallFrame.FLOOR + 1.1);
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                double ax = HallFrame.x(HallFrame.CX + sx * (HallFrame.PIPE_A - 0.2));
                double az = HallFrame.z(HallFrame.CZ + sz * (HallFrame.PIPE_B - 0.2));
                double bx = HallFrame.x(HallFrame.CX + sx * (HallFrame.PIPE_B - 0.2));
                double bz = HallFrame.z(HallFrame.CZ + sz * (HallFrame.PIPE_A - 0.2));
                if (far(d, (ax + bx) / 2, y, (az + bz) / 2)) {
                    continue;
                }
                d.beam(ax, y, az, bx, y, bz, 0.34f, FxEmit.alpha(CYAN, 0.32f));
                d.beam(ax, y, az, bx, y, bz, 0.1f, FxEmit.alpha(0xFFFFFFFF, 0.5f));
                for (int k = 0; k < 3; k++) {
                    float t = (time * 0.012f + k / 3f + (sx + 2 * sz) * 0.17f) % 1f;
                    if (t < 0) {
                        t += 1;
                    }
                    double px = ax + (bx - ax) * t;
                    double pz = az + (bz - az) * t;
                    d.sprite(px, y, pz, 0.55f, 0, FxAtlas.HALO, FxEmit.alpha(CYAN, 0.8f), 0.6f);
                }
            }
        }
    }

    /** Âge (ticks) de la bouffée de vapeur de la conduite {@code pipe} (0..7), ou -1 entre deux bouffées. */
    static int puffAge(int pipe, long gameTime) {
        long phase = hash(pipe, 7, 3) % STEAM_PERIOD;
        int age = (int) ((gameTime + phase) % STEAM_PERIOD);
        return age < PUFF ? age : -1;
    }

    /** Position de la conduite {@code pipe} (0..7) : x, z (monde) et direction vers la salle. */
    static void pipe(int pipe, double[] out) {
        int sx = (pipe & 1) == 0 ? -1 : 1;
        int sz = (pipe & 2) == 0 ? -1 : 1;
        int a = (pipe & 4) == 0 ? HallFrame.PIPE_A : HallFrame.PIPE_B;
        int b = (pipe & 4) == 0 ? HallFrame.PIPE_B : HallFrame.PIPE_A;
        double len = Math.sqrt(a * a + b * b);
        out[0] = HallFrame.x(HallFrame.CX + sx * a);
        out[1] = HallFrame.z(HallFrame.CZ + sz * b);
        out[2] = -sx * a / len;
        out[3] = -sz * b / len;
    }

    private static final double[] PIPE = new double[4];

    /** Vapeur : bouffée du volant à intervalles, filet continu de la bouche au sol. */
    private static void steam(FxDraw d, long gameTime, float partial) {
        float time = gameTime + partial;
        for (int i = 0; i < 8; i++) {
            pipe(i, PIPE);
            double x = PIPE[0];
            double z = PIPE[1];
            double floor = HallFrame.y(HallFrame.FLOOR);
            if (far(d, x, floor + 2, z)) {
                continue;
            }
            for (int k = 0; k < count(4); k++) {
                float life = (time * 0.01f + k / 4f + i * 0.13f) % 1f;
                int h = hash(i, k, 11);
                double ox = ((h & 255) / 255.0 - 0.5) * 0.5 + PIPE[2] * 0.5;
                double oz = (((h >> 8) & 255) / 255.0 - 0.5) * 0.5 + PIPE[3] * 0.5;
                d.sprite(x + ox, floor + 0.1 + life * 1.6, z + oz, 0.6f + life * 1.2f, h * 0.01f + time * 0.004f,
                        FxAtlas.SMOKE, FxEmit.alpha(0xFFEFF2F6, 0.34f * (1 - life)), 0);
            }
            int age = puffAge(i, gameTime);
            if (age < 0) {
                continue;
            }
            float t = (age + partial) / PUFF;
            double vx = x + PIPE[2] * 0.45;
            double vz = z + PIPE[3] * 0.45;
            double vy = floor + 2.9;
            for (int k = 0; k < count(12); k++) {
                float life = t - k * 0.045f;
                if (life <= 0 || life >= 1) {
                    continue;
                }
                int h = hash(i, k, (int) (gameTime / STEAM_PERIOD));
                double side = ((h & 255) / 255.0 - 0.5) * 0.6;
                double reach = 0.3 + life * 1.8;
                double px = vx + PIPE[2] * reach + PIPE[3] * side * life;
                double pz = vz + PIPE[3] * reach - PIPE[2] * side * life;
                d.sprite(px, vy + life * life * 2.2, pz, 0.7f + life * 2.4f, h * 0.02f + life, FxAtlas.SMOKE,
                        FxEmit.alpha(0xFFF6F8FA, 0.45f * (1 - life)), 0);
            }
        }
    }

    /** Cristaux flottants : halo qui pulse, attache de lumière vers l'ampoule du sol, éclats en orbite. */
    private static void crystals(FxDraw d, float time) {
        for (int k = 0; k < 8; k++) {
            double a = Math.toRadians(22.5 + 45 * k);
            double cx = HallFrame.x(HallFrame.CX + Math.cos(a) * HallFrame.CRYSTAL_R);
            double cz = HallFrame.z(HallFrame.CZ + Math.sin(a) * HallFrame.CRYSTAL_R);
            double cy = HallFrame.y(HallFrame.CRYSTAL_Y + Math.sin(time * 0.03 + k * 1.3) * 0.25);
            if (far(d, cx, cy, cz)) {
                continue;
            }
            float p = pulse(time * 0.04f + k * 0.9f);
            d.halo(cx, cy, cz, 1.6f + 0.7f * p, FxEmit.alpha(ARCANE, 0.35f + 0.25f * p));
            d.halo(cx, cy, cz, 0.6f, FxEmit.alpha(0xFFFFFFFF, 0.3f + 0.2f * p));
            d.beam(cx, cy - 0.55, cz, cx, HallFrame.y(HallFrame.FLOOR), cz, 0.05f,
                    FxEmit.alpha(ARCANE, 0.12f + 0.1f * p));
            for (int m = 0; m < count(3); m++) {
                double o = time * 0.03 + m * 2.09 + k;
                d.sprite(cx + Math.cos(o) * 0.75, cy + Math.sin(o * 1.3) * 0.3, cz + Math.sin(o) * 0.75, 0.09f, 0,
                        FxAtlas.DOT, FxEmit.alpha(0xFFE8D8FF, 0.7f), 1);
            }
        }
    }

    // ---------------------------------------------------------------- dans l'air

    /** Poussière dorée qui flotte dans la salle. */
    private static void dust(FxDraw d, float time) {
        int n = count(DUST);
        for (int k = 0; k < n; k++) {
            int h = hash(k, 17, 5);
            double a = (h & 1023) / 1023.0 * Math.PI * 2 + time * 0.0006 * ((h & 1) == 0 ? 1 : -1);
            double r = 1.5 + ((h >> 10) & 1023) / 1023.0 * 12;
            double x = HallFrame.x(HallFrame.CX + Math.cos(a) * r + Math.sin(time * 0.005 + k * 0.7) * 0.5);
            double z = HallFrame.z(HallFrame.CZ + Math.sin(a) * r);
            double y = HallFrame.y(1.5 + ((h >> 20) & 255) / 255.0 * 9.5 + Math.sin(time * 0.011 + k) * 0.6);
            if (far(d, x, y, z)) {
                continue;
            }
            float tw = 0.5f + 0.5f * (float) Math.sin(time * 0.09 + k * 1.37);
            d.sprite(x, y, z, 0.05f + 0.06f * tw, 0, FxAtlas.DOT, FxEmit.alpha(0xFFFFE2A0, 0.25f + 0.5f * tw), 1);
        }
    }

    /** Lucioles arcaniques : errent lentement, scintillent, laissent une courte traîne. */
    private static void fireflies(FxDraw d, float time) {
        int n = count(FIREFLIES);
        for (int k = 0; k < n; k++) {
            int h = hash(k, 23, 9);
            double a = (h & 1023) / 1023.0 * Math.PI * 2;
            double r = 4 + ((h >> 10) & 255) / 255.0 * 9;
            double bx = HallFrame.CX + Math.cos(a) * r;
            double bz = HallFrame.CZ + Math.sin(a) * r;
            double by = 2 + ((h >> 18) & 63) / 63.0 * 5;
            float w = 0.006f + ((h >> 4) & 7) * 0.001f;
            double x = HallFrame.x(bx + Math.sin(time * w + k) * 2.2 + Math.sin(time * w * 2.7 + k * 3) * 0.6);
            double y = HallFrame.y(by + Math.sin(time * w * 1.6 + k * 2) * 1.2);
            double z = HallFrame.z(bz + Math.cos(time * w * 1.3 + k * 5) * 2.2);
            if (far(d, x, y, z)) {
                continue;
            }
            int color = (h & 1) == 0 ? CYAN : ARCANE;
            float blink = Math.max(0, (float) Math.sin(time * 0.05 + k * 2.1)) * 0.7f + 0.3f;
            d.sprite(x, y, z, 0.5f, 0, FxAtlas.HALO, FxEmit.alpha(color, 0.45f * blink), 0.5f);
            d.sprite(x, y, z, 0.12f, 0, FxAtlas.DOT, FxEmit.alpha(0xFFFFFFFF, 0.9f * blink), 1);
        }
    }

    /**
     * Brume basse : nappes posées à plat au ras du dallage (vues de biais, elles restent fines), atténuées près de la
     * caméra pour ne jamais voiler la vue.
     */
    private static void mist(FxDraw d, float time) {
        int n = count(MIST);
        for (int k = 0; k < n; k++) {
            int h = hash(k, 29, 3);
            double a = (h & 1023) / 1023.0 * Math.PI * 2 + time * 0.0012;
            double r = 5.8 + ((h >> 10) & 15) * 0.45;
            double x = HallFrame.x(HallFrame.CX + Math.cos(a) * r);
            double z = HallFrame.z(HallFrame.CZ + Math.sin(a) * r);
            double y = HallFrame.y(HallFrame.FLOOR + 0.12 + ((h >> 14) & 3) * 0.06);
            if (far(d, x, y, z)) {
                continue;
            }
            float fade = FxEmit.clamp((FxEmit.cameraDistance(x, y, z) - 2.5f) / 4f);
            d.ground(x, y, z, 2.2f + ((h >> 16) & 3) * 0.4f, (h & 255) * 0.02f + time * 0.002f, FxAtlas.SMOKE,
                    FxEmit.alpha(0xFFD8D4F0, 0.07f * fade));
        }
    }
}
