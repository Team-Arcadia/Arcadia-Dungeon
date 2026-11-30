package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import com.arcadia.dungeon.client.fx.mesh.FxSolids;
import com.arcadia.dungeon.mist.MistHall;
import com.arcadia.dungeon.mist.OrbTint;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Le dehors de la salle : lueur voilée du ciel et reflets nacrés à l'horizon, grands rayons obliques, mer de nuages
 * infinie (trois couches de volutes qui dérivent autour de la caméra, traversées pendant la montée), et en pleine
 * géométrie : engrenages colossaux qui tournent lentement dans le ciel, cœur de cristal et anneaux de laiton de la
 * boule. Additif et sans allocation par image.
 */
final class MistWorldFx implements FxEngine.Ambient {

    private static final float[] LAYERS = {MistHall.MIST_LOW + 3, MistHall.MIST_LOW + 8.5f, MistHall.MIST_HIGH - 2};
    private static final int CELL = 22;
    private static final int SPAN = 8;
    private static final int[] NACRE = {0x1CFFD8E6, 0x1CCDEFF0, 0x1CE2DAFF, 0x18FFF0D0};
    private static final ResourceLocation CORE = ResourceLocation.withDefaultNamespace("block/quartz_block_bottom");
    private static final ResourceLocation CORE_DARK = ResourceLocation.withDefaultNamespace("block/crying_obsidian");
    /** Engrenages du ciel : x, y, z, rayon, dents, lacet (degrés), vitesse (degrés par tick). */
    private static final float[][] SKY_GEARS = {
            {-110, 214, -150, 46, 40, 34, 0.06f},
            {-40.5f, 214, -197, 28, 26, 34, -0.0986f},
            {170, 196, 80, 34, 32, -64, 0.05f},
            {60, 236, 180, 22, 22, 160, -0.09f},
    };
    /** Créé au premier dessin : construire ses tampons plus tôt chargerait {@code Sheets} trop tôt. */
    private static FxSolids solids;

    @Override
    public boolean active() {
        return MistSky.here();
    }

    @Override
    public void render(long gameTime, float partial, FxDraw d) {
        float time = gameTime + partial;
        double cx = d.cameraX();
        double cy = d.cameraY();
        double cz = d.cameraZ();
        sky(d, cx, cy, cz, time);
        sea(d, cx, cz, time);
        puffs(d, cx, cz, time);
    }

    /** Sommets de nuages en volume (volutes face à la caméra) qui émergent de la mer autour de l'île. */
    private static void puffs(FxDraw d, double cx, double cz, float time) {
        for (int k = 0; k < 70; k++) {
            int h = hash(k, 51, 13);
            double a = (h & 1023) / 1023.0 * Math.PI * 2 + time * 0.0004;
            double r = 34 + ((h >> 10) & 255) / 255.0 * 130;
            double x = Math.cos(a) * r;
            double z = Math.sin(a) * r;
            float size = 14 + ((h >> 18) & 15) * 1.6f;
            double y = MistHall.MIST_HIGH - 1 + ((h >> 22) & 7) * 0.7;
            d.sprite(x, y, z, size, (h & 255) * 0.03f + time * 0.0015f, FxAtlas.SMOKE,
                    FxEmit.alpha(0xFFF6F6FA, 0.22f), 0);
        }
    }

    /** Lueur voilée haute, reflets nacrés autour de l'horizon, rayons qui tombent du ciel. */
    private static void sky(FxDraw d, double cx, double cy, double cz, float time) {
        double sx = cx + 150;
        double sy = cy + 120;
        double sz = cz - 190;
        d.halo(sx, sy, sz, 260, 0x40FFF7EA);
        d.halo(sx, sy, sz, 90, 0x50FFFFFF);
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + 0.3;
            d.halo(cx + Math.cos(a) * 260, cy - 8 + Math.sin(i * 1.7) * 10, cz + Math.sin(a) * 260, 300,
                    NACRE[i & 3]);
        }
        for (int i = 0; i < 6; i++) {
            double ex = MistHall.ORB_X + (i - 2.5) * 34 + Math.sin(time * 0.004 + i) * 6;
            double ez = MistHall.ORB_Z - 40 + (i % 3) * 30;
            float a = 0.05f + 0.03f * (float) Math.sin(time * 0.01 + i * 1.3);
            d.beam(sx * 0.4 + ex * 0.6, sy, sz * 0.4 + ez * 0.6, ex, MistHall.MIST_HIGH, ez, 26,
                    FxEmit.alpha(0xFFFFF4E4, a));
        }
    }

    /** Mer de nuages : grille de volutes horizontales autour de la caméra, atténuée vers le bord de la grille. */
    private static void sea(FxDraw d, double cx, double cz, float time) {
        double drift = time * 0.018;
        int gx = (int) Math.floor((cx - drift) / CELL);
        int gz = (int) Math.floor(cz / CELL);
        float far = CELL * (SPAN + 0.5f);
        for (int layer = 0; layer < LAYERS.length; layer++) {
            float y = LAYERS[layer];
            for (int i = -SPAN; i <= SPAN; i++) {
                for (int j = -SPAN; j <= SPAN; j++) {
                    int ix = gx + i;
                    int iz = gz + j;
                    int h = hash(ix, layer, iz);
                    double x = ix * CELL + drift + (h & 15) - 7.5;
                    double z = iz * CELL + ((h >> 4) & 15) - 7.5;
                    double dx = x - cx;
                    double dz = z - cz;
                    float dist = (float) Math.sqrt(dx * dx + dz * dz);
                    float fade = 1 - dist / far;
                    if (fade <= 0) {
                        continue;
                    }
                    float wob = (float) Math.sin(time * 0.01 + (h & 255)) * 0.6f;
                    float radius = 17 + ((h >> 8) & 7) + layer * 2;
                    float rot = (h & 1023) * 0.006f + time * 0.0006f * ((h & 1) == 0 ? 1 : -1);
                    float a = (0.16f + 0.06f * layer) * fade * Math.min(1, fade * 3);
                    d.disc(x, y + wob, z, 0, 1, 0, radius, rot, FxAtlas.SMOKE, FxEmit.alpha(0xFFF3F3F7, a), 0);
                }
            }
        }
    }

    static int hash(int x, int y, int z) {
        int h = x * 73856093 ^ y * 19349663 ^ z * 83492791;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        return (h ^ (h >>> 15)) & 0x7FFFFFFF;
    }

    // ---------------------------------------------------------------- géométrie pleine

    static void renderSolids(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || !MistSky.here()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = minecraft.level.getGameTime() + partial;
        Vec3 cam = event.getCamera().getPosition();
        if (solids == null) {
            solids = new FxSolids();
        }
        FxSolids s = solids;
        s.begin(event.getPoseStack(), minecraft.level, cam.x, cam.y, cam.z);
        int light = solids.glow();
        for (float[] g : SKY_GEARS) {
            solids.push(g[0], g[1], g[2]);
            solids.yaw(g[5]);
            solids.pitch(12);
            solids.gear(g[3], g[3] * 0.08f, (int) g[4], time * g[6], FxSolids.BRASS, 0xFF7A715E, light);
            solids.gear(g[3] * 0.55f, g[3] * 0.1f, (int) (g[4] * 0.6f), -time * g[6] * 1.5f, FxSolids.COPPER,
                    0xFF6E6656, light);
            solids.pop();
        }
        orb(time, light);
        solids.end();
    }

    /** Cœur de cristal à facettes dans la boule, deux anneaux d'engrenage de laiton qui tournent autour. */
    private static void orb(float time, int light) {
        OrbTint tint = MistCinematic.tint();
        float ignite = MistCinematic.ignite(0);
        boolean dark = tint == OrbTint.BLACK;
        int core = dark ? 0xFF1A1424 : mix(tint.flame, ignite);
        solids.push(MistHall.ORB_X, MistHall.ORB_Y, MistHall.ORB_Z);
        solids.yaw(time * 0.7f);
        solids.pitch(35.26f);
        solids.roll(45);
        float size = 0.42f + 0.03f * (float) Math.sin(time * 0.05);
        solids.box(0, 0, 0, size, size, size, dark ? CORE_DARK : CORE, core, light);
        solids.pop();
        solids.push(MistHall.ORB_X, MistHall.ORB_Y - 1.05, MistHall.ORB_Z);
        solids.pitch(90);
        solids.gear(0.95f, 0.08f, 28, time * 0.35f, FxSolids.BRASS, 0xFFE0C080, light);
        solids.pop();
        solids.push(MistHall.ORB_X, MistHall.ORB_Y, MistHall.ORB_Z);
        solids.yaw(time * 0.2f);
        solids.pitch(62);
        solids.gear(1.5f, 0.03f, 48, -time * 0.25f, FxSolids.BRASS, 0xFFD8B878, light);
        solids.pop();
        solids.push(MistHall.ORB_X, MistHall.ORB_Y - 1.55, MistHall.ORB_Z);
        solids.box(0, 0, 0, 0.9f, 0.12f, 0.9f, FxSolids.BRASS, 0xFFC8A060, light);
        solids.box(0, -0.3f, 0, 0.36f, 0.5f, 0.36f, FxSolids.DARK, 0xFF9090A0, light);
        solids.pop();
    }

    /** Teinte du cœur : couleur de la flamme, plus sombre tant que la boule n'est pas allumée. */
    private static int mix(int argb, float ignite) {
        float f = 0.35f + 0.65f * ignite;
        int r = Math.round(((argb >> 16) & 255) * f + 255 * (1 - f) * 0.25f);
        int g = Math.round(((argb >> 8) & 255) * f + 255 * (1 - f) * 0.25f);
        int b = Math.round((argb & 255) * f + 255 * (1 - f) * 0.3f);
        return 0xFF000000 | Math.min(255, r) << 16 | Math.min(255, g) << 8 | Math.min(255, b);
    }
}
