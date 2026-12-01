package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxVolume;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import com.arcadia.dungeon.client.fx.mesh.FxMesh;
import com.arcadia.dungeon.mist.MistHall;
import com.arcadia.dungeon.mist.OrbTint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/**
 * Lumières de la salle et du sceptre (additif) : boule de cristal (verre, flamme vivante de sa teinte, halos, rayons à
 * l'allumage), puits de lumière de l'oculus et rais obliques de la coupole, poussière lumineuse, brume qui tourne entre
 * les colonnes, porte de lumière, constellations des dossiers ; partout, geste du sceptre ({@link MistGestureFx}) et
 * brume qui monte autour du joueur au départ. Rien d'alloué par image.
 */
final class MistHallFx implements FxEngine.Ambient {

    private static final int DUST = 90;
    private static final int WISPS = 56;
    private static final int BRASS = 0xFFE8C27A;
    private static final int PALE = 0xFFF4F2EC;
    /** Dossiers : x, y bas, z du plan, sens de la normale (axe z : ±1 ; axe x : 2), graine. */
    private static final float[][] BACKS = {
            {-7, 122.5f, -2.97f, 1, 11}, {0, 122.5f, -2.97f, 1, 12}, {7, 122.5f, -2.97f, 1, 13},
            {-7, 122.5f, 3.97f, -1, 21}, {0, 122.5f, 3.97f, -1, 22}, {7, 122.5f, 3.97f, -1, 23},
    };

    @Override
    public boolean active() {
        return MistSky.here() || MistGesture.any() || KeyDoor.testing() || MistCinematic.mode() == MistCinematic.Mode.COVER
                || MistCinematic.mode() == MistCinematic.Mode.REVEAL && MistCinematic.door();
    }

    @Override
    public void render(long gameTime, float partial, FxDraw d) {
        float time = gameTime + partial;
        KeyGestureFx.test(d, time);
        if (MistGesture.any()) {
            MistGestureFx.render(d, gameTime, partial);
        } else {
            KeyGestureFx.exit(d, time, partial);
        }
        if (MistCinematic.mode() == MistCinematic.Mode.COVER || MistCinematic.mode() == MistCinematic.Mode.LEAVE) {
            rising(d, time, MistCinematic.cover(partial));
        }
        if (!MistSky.here()) {
            return;
        }
        float ignite = MistCinematic.ignite(partial);
        orb(d, time, ignite, MistCinematic.tint());
        shafts(d, time);
        dust(d, time);
        wisps(d, time);
        door(d, time);
        constellations(d, time, ignite);
    }

    /** Brume qui monte du sol autour du joueur pendant que l'écran se couvre. */
    private static void rising(FxDraw d, float time, float cover) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || cover <= 0) {
            return;
        }
        for (int k = 0; k < 28; k++) {
            int h = MistWorldFx.hash(k, 3, 9);
            double a = (h & 1023) / 1023.0 * Math.PI * 2 + time * 0.01;
            double r = 1.2 + ((h >> 10) & 7) * 0.45;
            float rise = ((time * 0.04f + (h & 63) / 63f) % 1f);
            double y = player.getY() + cover * (0.3 + rise * 2.6);
            d.sprite(player.getX() + Math.cos(a) * r, y, player.getZ() + Math.sin(a) * r, 2.6f + rise * 2,
                    (h & 255) * 0.03f + time * 0.01f, FxAtlas.SMOKE, FxEmit.alpha(PALE, 0.35f * cover * (1 - rise)), 0);
        }
    }

    // ---------------------------------------------------------------- salle

    private static void orb(FxDraw d, float time, float ignite, OrbTint tint) {
        double x = MistHall.ORB_X;
        double y = MistHall.ORB_Y;
        double z = MistHall.ORB_Z;
        boolean dark = tint == OrbTint.BLACK;
        int flame = dark ? 0xFF6A50A0 : tint.flame;
        float r = MistHall.ORB_RADIUS;
        d.shield(x, y, z, r, false, time * 0.02f, FxEmit.alpha(tint.rim, 0.22f + 0.2f * ignite));
        // Verre de la boule en vrai volume : liseré fresnel lisible sous tous les angles.
        FxVolume.sphere(d, x, y, z, r * 0.98f, FxEmit.alpha(tint.rim, 0.3f + 0.25f * ignite),
                FxEmit.alpha(flame, 0.04f * ignite));
        d.halo(x, y, z, r * (2.5f + 7f * ignite), FxEmit.alpha(dark ? tint.rim : flame, (dark ? 0.16f : 0.45f) * ignite));
        d.halo(x, y, z, r * 2.6f, FxEmit.alpha(flame, (dark ? 0.35f : 0.9f) * ignite));
        d.halo(x, y, z, r * 1.5f, FxEmit.alpha(dark ? 0xFF000000 | 0x2A1A40 : 0xFFFFFFFF, (dark ? 0.2f : 0.5f) * ignite));
        // Flamme vivante : langues qui montent du fond de la boule, oscillent et s'amincissent.
        for (int k = 0; k < 12; k++) {
            float life = (time * 0.022f + k / 12f) % 1f;
            float sway = (float) Math.sin(time * 0.11f + k * 2.1f) * 0.2f * (1 - life);
            double fy = y - 0.6 + life * 1.15;
            float size = (1.3f - life * 0.9f) * (0.4f + 0.6f * ignite);
            float a = (1 - life) * (dark ? 0.5f : 1f) * ignite;
            d.sprite(x + sway, fy, z + sway * 0.6f, size, time * 0.02f + k, FxAtlas.HALO, FxEmit.alpha(flame, a),
                    dark ? 0.1f : 0.45f);
            d.sprite(x + sway * 0.5f, fy, z, size * 0.45f, -time * 0.03f + k, FxAtlas.FLARE,
                    FxEmit.alpha(dark ? tint.rim : 0xFFFFFFFF, a * 0.5f), 0.8f);
        }
        if (dark) {
            // Teinte noire : contour clair d'une flamme d'encre (l'additif ne sait pas assombrir).
            for (int k = 0; k < 5; k++) {
                float life = (time * 0.018f + k / 5f) % 1f;
                d.sprite(x, y - 0.4 + life * 0.9, z, 0.7f - life * 0.4f, time * 0.03f + k, FxAtlas.RING,
                        FxEmit.alpha(tint.rim, 0.35f * (1 - life) * ignite), 0.2f);
            }
        }
        d.sprite(x, y - 0.1, z, 0.9f, time * 0.01f, FxAtlas.DOT, FxEmit.alpha(dark ? tint.rim : 0xFFFFFFFF,
                0.3f + 0.6f * ignite), 1);
        FxMesh.gyro(d, x, y, z, r * 1.25f, 0.035f, time * 0.012f, FxEmit.alpha(BRASS, 0.2f + 0.3f * ignite), 0.2f);
        if (ignite > 0.5f) {
            FxMesh.rays(d, x, y, z, r * 3.6f * ignite, 10, 7 + (long) (time / 40), FxEmit.alpha(flame, 0.12f * ignite));
        }
        // Reflet de la teinte sur le plateau de la table.
        d.disc(x, MistHall.FLOOR + 2.02, z, 0, 1, 0, 9, time * 0.002f, FxAtlas.HALO,
                FxEmit.alpha(dark ? tint.rim : flame, 0.14f * ignite), 0);
    }

    /** Puits de lumière de l'oculus jusqu'à la boule, rais obliques à travers le verre de la coupole. */
    private static void shafts(FxDraw d, float time) {
        float breathe = 0.85f + 0.15f * (float) Math.sin(time * 0.013);
        int top = MistHall.DOME_BASE + MistHall.DOME_H + 1;
        d.beam(MistHall.ORB_X, top, MistHall.ORB_Z, MistHall.ORB_X, MistHall.FLOOR + 2, MistHall.ORB_Z, 8,
                FxEmit.alpha(0xFFFFF6E6, 0.16f * breathe));
        d.beam(MistHall.ORB_X, top, MistHall.ORB_Z, MistHall.ORB_X, MistHall.FLOOR + 2, MistHall.ORB_Z, 3.2f,
                FxEmit.alpha(0xFFFFFFFF, 0.12f * breathe));
        for (int i = 0; i < 5; i++) {
            double a = i * 1.257 + 0.4;
            double sx = Math.cos(a) * 19;
            double sz = Math.sin(a) * 19;
            float pulse = 0.5f + 0.5f * (float) Math.sin(time * 0.009 + i * 1.9);
            d.beam(sx, MistHall.DOME_BASE + 9, sz, sx * 0.25 + 9, MistHall.FLOOR + 0.5, sz * 0.25 + 3, 4.5f,
                    FxEmit.alpha(0xFFF8F0E2, 0.05f + 0.05f * pulse));
        }
    }

    /** Poussière lumineuse qui flotte dans le hall. */
    private static void dust(FxDraw d, float time) {
        for (int k = 0; k < DUST; k++) {
            int h = MistWorldFx.hash(k, 17, 5);
            double a = (h & 1023) / 1023.0 * Math.PI * 2 + time * 0.0007 * ((h & 1) == 0 ? 1 : -1);
            double r = 3 + ((h >> 10) & 1023) / 1023.0 * 19;
            double y = MistHall.FLOOR + 1.5 + ((h >> 20) & 255) / 255.0 * 26 + Math.sin(time * 0.011 + k) * 0.8;
            double x = Math.cos(a) * r + Math.sin(time * 0.005 + k * 0.7) * 0.6;
            double z = Math.sin(a) * r;
            if (d.cameraDistanceSqr(x, y, z) > 48 * 48) {
                continue;
            }
            float tw = 0.5f + 0.5f * (float) Math.sin(time * 0.09 + k * 1.37);
            d.sprite(x, y, z, 0.07f + 0.08f * tw, 0, FxAtlas.DOT, FxEmit.alpha(0xFFFFF0D8, 0.25f + 0.45f * tw), 1);
        }
    }

    /** Brume basse qui circule entre les colonnes et déborde de la plate-forme. */
    private static void wisps(FxDraw d, float time) {
        for (int k = 0; k < WISPS; k++) {
            int h = MistWorldFx.hash(k, 29, 3);
            double a = (h & 1023) / 1023.0 * Math.PI * 2 + time * 0.0016;
            double r = 18 + ((h >> 10) & 15) * 0.8;
            double y = MistHall.FLOOR + 1 + ((h >> 14) & 3) * 0.45 + Math.sin(time * 0.01 + k) * 0.3;
            d.sprite(Math.cos(a) * r, y, Math.sin(a) * r, 5 + ((h >> 16) & 3), (h & 255) * 0.02f + time * 0.003f,
                    FxAtlas.SMOKE, FxEmit.alpha(PALE, 0.13f), 0);
        }
    }

    /** Porte de lumière : voile vertical lumineux dans l'arche, cœur blanc, étincelles qui montent. */
    private static void door(FxDraw d, float time) {
        double x = MistHall.DOOR_X + 0.5;
        double z0 = -MistHall.DOOR_HALF;
        double z1 = MistHall.DOOR_HALF + 1;
        double y0 = MistHall.FLOOR + 1;
        double y1 = MistHall.FLOOR + 1 + MistHall.DOOR_H;
        float pulse = 0.85f + 0.15f * (float) Math.sin(time * 0.05);
        d.quad(x, y0, z0, x, y0, z1, x, y1, z1, x, y1, z0, FxAtlas.HALO, 0, 1, 0, 1,
                FxEmit.alpha(0xFFFFF0D8, 0.8f * pulse), 0.4f);
        d.quad(x, y0, z0 + 0.6, x, y0, z1 - 0.6, x, y1 - 1, z1 - 0.6, x, y1 - 1, z0 + 0.6, FxAtlas.HALO, 0, 1, 0, 1,
                FxEmit.alpha(0xFFFFFFFF, 0.6f * pulse), 1);
        d.halo(x, MistHall.FLOOR + 4, (z0 + z1) / 2, 9, FxEmit.alpha(0xFFFFE8C8, 0.3f * pulse));
        for (int k = 0; k < 10; k++) {
            float life = (time * 0.015f + k / 10f) % 1f;
            double z = z0 + 0.3 + (MistWorldFx.hash(k, 41, 2) % 100) / 100.0 * (z1 - z0 - 0.6);
            d.sprite(x - 0.3, y0 + life * MistHall.DOOR_H, z, 0.12f, 0, FxAtlas.DOT,
                    FxEmit.alpha(0xFFFFF4E0, 0.8f * (1 - life)), 1);
        }
    }

    /** Constellations inventées sur les dossiers : étoiles qui scintillent reliées par des traits fins. */
    private static void constellations(FxDraw d, float time, float ignite) {
        for (float[] b : BACKS) {
            constellation(d, time, b[0], b[1], b[2], b[3], (int) b[4], 1, 2.6f, 0xFFB8E4FF, 0.35f + 0.5f * ignite);
        }
        constellation(d, time, MistHall.HIGH_X + 0.03f, MistHall.HIGH_Y + 1.2f, 0, 2, 31, 1, 5.2f, 0xFFC8B8FF,
                0.25f + 0.25f * ignite);
    }

    private static void constellation(FxDraw d, float time, float px, float py, float pz, float axis, int seed,
                                      float w, float hgt, int argb, float strength) {
        double lx = 0;
        double ly = 0;
        double lz = 0;
        for (int s = 0; s < 6; s++) {
            int h = MistWorldFx.hash(seed, s, 7);
            float u = 0.15f + (h & 255) / 255f * 0.7f * w;
            float v = 0.1f + s / 5f * (hgt - 0.2f) + ((h >> 8) & 15) / 60f;
            double x;
            double y = py + v;
            double z;
            if (axis == 2) {
                x = px;
                z = u;
            } else {
                x = px + u;
                z = pz;
            }
            float tw = 0.6f + 0.4f * (float) Math.sin(time * 0.07 + s * 1.9 + seed);
            d.sprite(x, y, z, 0.12f + 0.06f * tw, 0, FxAtlas.STAR, FxEmit.alpha(argb, strength * tw), 0.6f);
            if (s > 0) {
                d.beam(lx, ly, lz, x, y, z, 0.03f, FxEmit.alpha(argb, 0.35f * strength));
            }
            lx = x;
            ly = y;
            lz = z;
        }
    }
}
