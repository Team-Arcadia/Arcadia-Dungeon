package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import com.arcadia.dungeon.client.fx.mesh.FxMesh;
import net.minecraft.util.Mth;

/**
 * Lumières du monde du geste de la lanterne (version A), en plus du cercle au sol et de la brume qui rampe
 * ({@link MistGestureFx#circle}, {@link MistGestureFx#creep}) : brume qui monte de la fleur ouverte, lueur de la
 * boule, éclat net au plein ; à la relâche (coupole refermée d'un coup sec) onde de choc, anneau et rayons au sol,
 * brume qui jaillit en gerbe. Teinte de la boule. Rien d'alloué.
 */
final class LanternGestureFx {

    private LanternGestureFx() {}

    static void render(FxDraw d, float time, float fade, float flashes) {
        int phase = MistGestureFx.phase;
        float p = MistGestureFx.p;
        int crystal = MistGestureFx.crystal;
        boolean release = phase == MistGesture.RELEASE;
        float open = release ? Math.max(0, 1 - MistGestureFx.age / MistGesture.IMPACT) : MistGesture.smooth((p - 0.1f) / 0.75f);
        // Brume qui coule vers le haut depuis la fleur ouverte (au-dessus de la tête du sceptre).
        double hx = MistGestureFx.tipX + MistGestureFx.axisX * 0.3 * open;
        double hy = MistGestureFx.tipY + MistGestureFx.axisY * 0.3 * open;
        double hz = MistGestureFx.tipZ + MistGestureFx.axisZ * 0.3 * open;
        float up = open * fade;
        if (up > 0.01f) {
            for (int k = 0; k < 14; k++) {
                int h = MistWorldFx.hash(k, 13, 77);
                float u = (h & 1023) / 1023f;
                float v = ((h >> 10) & 1023) / 1023f;
                float f = (time * (0.018f + 0.01f * v) + u) % 1f;
                float a = u * Mth.TWO_PI + time * 0.02f + f * 2;
                float r = 0.15f + 0.9f * f * (0.5f + v);
                d.sprite(hx + Mth.cos(a) * r, hy + 0.2 + f * (2.6 + 1.6 * v), hz + Mth.sin(a) * r, 0.5f + 1.6f * f,
                        (h & 255) * 0.02f + time * 0.01f, FxAtlas.SMOKE,
                        FxEmit.alpha(MistGestureFx.PALE, 0.3f * Mth.sin(f * Mth.PI) * up), 0);
            }
            if (!MistGestureFx.firstPerson) {
                d.halo(hx, hy, hz, 0.6f + 1.6f * p, FxEmit.alpha(crystal, 0.18f + 0.3f * p * fade));
            }
        }
        // Plein : arrêt net, éclat (anneau au sol qui claque, trait bref le long du lanceur).
        float held = MistGestureFx.held;
        float lock = !release && held > 0 ? Math.max(0, 1 - held / 8) : 0;
        if (lock > 0) {
            float a = lock * flashes * fade;
            FxMesh.flatRing(d, MistGestureFx.ax, MistGestureFx.ay + 0.05, MistGestureFx.az,
                    MistGestureFx.CIRCLE * (1 + 0.3f * (1 - lock)), 0.14f, FxEmit.alpha(crystal, 0.85f * a), 0.6f);
            if (!MistGestureFx.firstPerson) {
                d.flare(hx, hy, hz, 1.8f * a, time * 0.02f, FxEmit.alpha(MistGestureFx.PALE, 0.7f * a));
            }
        }
        if (release) {
            release(d, time, flashes, crystal);
        }
    }

    /** Coupole refermée : onde de choc depuis le pied, anneau, rayons, gerbe de brume. */
    private static void release(FxDraw d, float time, float flashes, int crystal) {
        float r = MistGestureFx.age - MistGesture.IMPACT;
        if (r < 0) {
            return;
        }
        double ax = MistGestureFx.ax;
        double ay = MistGestureFx.ay;
        double az = MistGestureFx.az;
        float k = FxEmit.easeOut(Mth.clamp(r / 12, 0, 1));
        if (r < 14) {
            float out = 1 - r / 14;
            d.shockRing(MistGestureFx.footX, ay + 0.04, MistGestureFx.footZ, 0.6f + 9 * k,
                    FxEmit.alpha(MistGestureFx.PALE, 0.9f * out), 7);
            FxMesh.flatRing(d, ax, ay + 0.06, az, MistGestureFx.CIRCLE + 3.5f * k, 0.25f * out,
                    FxEmit.alpha(crystal, out), 0.6f);
            FxMesh.wall(d, ax, ay, az, MistGestureFx.CIRCLE * (1 + 0.5f * k), 1.2f * out,
                    FxEmit.alpha(crystal, 0.5f * out), 0.5f);
            FxMesh.rays(d, MistGestureFx.footX, ay, MistGestureFx.footZ, MistGestureFx.CIRCLE * 1.4f, 10, 23,
                    FxEmit.alpha(MistGestureFx.PALE, 0.7f * out));
            d.flare(MistGestureFx.footX, ay + 0.2, MistGestureFx.footZ, 1.0f * out * flashes, 0,
                    FxEmit.alpha(MistGestureFx.PALE, 0.4f * out * flashes));
        }
        // La brume jaillit : gerbe qui monte et retombe autour du lanceur.
        float end = 1 - MistGesture.smooth((MistGestureFx.age - 24) / 18f);
        for (int n = 0; n < 16; n++) {
            int h = MistWorldFx.hash(n, 29, 3);
            float u = (h & 1023) / 1023f;
            float v = ((h >> 10) & 1023) / 1023f;
            float t = Mth.clamp((r - v * 4) / 22, 0, 1);
            if (t <= 0) {
                continue;
            }
            float a = u * Mth.TWO_PI;
            float rad = 0.4f + (1.4f + 1.8f * v) * FxEmit.easeOut(t);
            float hgt = (2.2f + 2.4f * u) * 4 * t * (1 - t) + 0.3f * t;
            d.sprite(ax + Mth.cos(a) * rad, ay + 0.2 + hgt, az + Mth.sin(a) * rad, 1.0f + 2.0f * t,
                    (h & 255) * 0.03f + time * 0.006f, FxAtlas.SMOKE,
                    FxEmit.alpha(crystal, 0.2f * (1 - t * 0.7f) * end), 0);
        }
    }
}
