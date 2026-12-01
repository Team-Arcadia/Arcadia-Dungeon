package com.arcadia.dungeon.client.decor;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxColors;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.core.dungeon.Atmosphere;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/**
 * Lueurs des décors (lot additif du moteur d'effets, sprites tournés vers la caméra : jamais un quad vu par la
 * tranche) : halo de la lanterne, braises qui montent et s'éteignent, nappes de brume froide qui dérivent, respiration
 * du filon ambré ; plus les particules d'ambiance autour du joueur quand le donjon en demande (poussière en bas, neige
 * poussée par le vent en haut). Positions calculées (graine, temps) : aucun état, aucune allocation par image.
 */
final class DecorGlow implements FxEngine.Ambient {

    static final int AMBER = 0xFFFFB04A;
    static final int MIST = 0xFFAFC0D6;
    static final int MAX_EMBERS = 40;
    static final int MAX_MIST = 24;
    static final int MAX_SITES = 24;
    static final int AMBIENT_PARTICLES = 70;
    /** Position calculée par {@link #ember} et {@link #veinSite} (fil de rendu seulement). */
    static final double[] POS = new double[3];

    @Override
    public boolean active() {
        return DecorClient.drawn > 0 || !Atmosphere.PARTICLES_NONE.equals(DecorClient.atmosphere.ambientParticles());
    }

    @Override
    public void render(long gameTime, float partial, FxDraw draw) {
        float time = (gameTime % 240000L) + partial;
        for (int k = 0; k < DecorClient.drawn; k++) {
            DecorClient.DecorStore s = DecorClient.DRAWN_STORE[k];
            int i = DecorClient.DRAWN[k];
            switch (s.kind[i]) {
                case DecorMesh.CHAIN -> lantern(s, i, time, draw);
                case DecorMesh.EMBERS -> embers(s, i, time, draw);
                case DecorMesh.MIST -> mist(s, i, time, draw);
                case DecorMesh.VEIN -> vein(s, i, time, draw);
                default -> {
                }
            }
        }
        ambient(time, draw);
    }

    static float hash(int n) {
        int h = n * 0x9E3779B1;
        h ^= h >>> 15;
        h *= 0x85EBCA6B;
        h ^= h >>> 13;
        return (h & 0xFFFFFF) / (float) 0x1000000;
    }

    private static int seed(DecorClient.DecorStore s, int i) {
        return s.x0[i] * 73 + s.y0[i] * 31 + s.z0[i] * 17;
    }

    // ---------------------------------------------------------------- lanterne

    private static void lantern(DecorClient.DecorStore s, int i, float time, FxDraw draw) {
        if (s.variant[i] != 1) {
            return;
        }
        double[] e = DecorMesh.chainEnd(s, i, time);
        float sc = s.scale[i];
        double y = e[1] - (0.24 + 0.31) * sc;
        float flicker = 0.85f + 0.15f * (float) Math.sin(time * 0.31 + i) * (float) Math.sin(time * 0.13);
        draw.halo(e[0], y, e[2], 2.2f * sc, FxColors.withAlpha(AMBER, 0.42f * flicker));
        draw.halo(e[0], y, e[2], 0.7f * sc, FxColors.withAlpha(0xFFFFE2A8, 0.7f * flicker));
    }

    // ---------------------------------------------------------------- braises

    static int emberCount(DecorClient.DecorStore s, int i) {
        int volume = (s.x1[i] - s.x0[i] + 1) * (s.y1[i] - s.y0[i] + 1) * (s.z1[i] - s.z0[i] + 1);
        int n = Math.max(12, Math.min(MAX_EMBERS, volume + volume / 3));
        return Math.max(2, Math.round(n * s.scale[i] * DecorClient.density()));
    }

    /** Vie de la braise {@code k} (0 : naissance, 1 : éteinte en haut), position dans {@link #POS}. */
    static float ember(DecorClient.DecorStore s, int i, int k, float time) {
        int seed = seed(s, i) + k * 7919;
        float period = 70 + 50 * hash(seed);
        float p = time / period + hash(seed + 1);
        p -= (float) Math.floor(p);
        if (p < 0.02f) {
            return 0;
        }
        double sx = s.x1[i] - s.x0[i] + 1;
        double sy = s.y1[i] - s.y0[i] + 1;
        double sz = s.z1[i] - s.z0[i] + 1;
        double swirl = Math.sin(time * 0.05 + k) * 0.35 * p;
        POS[0] = s.x0[i] + hash(seed + 2) * sx + swirl;
        POS[1] = s.y0[i] + p * sy * 1.1;
        POS[2] = s.z0[i] + hash(seed + 3) * sz + Math.cos(time * 0.043 + k) * 0.35 * p;
        return p;
    }

    private static void embers(DecorClient.DecorStore s, int i, float time, FxDraw draw) {
        int n = emberCount(s, i);
        for (int k = 0; k < n; k++) {
            float life = ember(s, i, k, time);
            if (life <= 0) {
                continue;
            }
            float a = (1 - life) * 0.75f;
            draw.halo(POS[0], POS[1], POS[2], 0.55f * s.scale[i], FxColors.withAlpha(life < 0.5f ? AMBER : 0xFFFF6A28, a));
            draw.sprite(POS[0], POS[1], POS[2], 0.16f * s.scale[i], 0, FxAtlas.DOT, FxColors.withAlpha(0xFFFFD890, a), 0.8f);
        }
        // lueur basse du foyer
        double cx = (s.x0[i] + s.x1[i] + 1) * 0.5;
        double cz = (s.z0[i] + s.z1[i] + 1) * 0.5;
        float breathe = 0.8f + 0.2f * (float) Math.sin(time * 0.07 + i);
        draw.halo(cx, s.y0[i] + 0.3, cz, 2.2f * s.scale[i] * (s.x1[i] - s.x0[i] + 1) * 0.5f + 1,
                FxColors.withAlpha(0xFFFF7A2E, 0.22f * breathe));
    }

    // ---------------------------------------------------------------- brume

    private static void mist(DecorClient.DecorStore s, int i, float time, FxDraw draw) {
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double sx = s.x1[i] - s.x0[i] + 1;
        double sy = s.y1[i] - s.y0[i] + 1;
        double sz = s.z1[i] - s.z0[i] + 1;
        int area = (int) (sx * sz);
        int n = Math.max(4, Math.min(MAX_MIST, Math.round(area / 5f * DecorClient.density())));
        int seed = seed(s, i);
        for (int k = 0; k < n; k++) {
            int h = seed + k * 104729;
            double x = s.x0[i] + hash(h) * sx + Math.sin(time * 0.004 + k * 1.7) * 1.4;
            double z = s.z0[i] + hash(h + 1) * sz + Math.cos(time * 0.0033 + k * 2.3) * 1.4;
            double y = s.y0[i] + 0.35 + hash(h + 2) * Math.min(sy, 2.5) + Math.sin(time * 0.01 + k) * 0.15;
            float size = (3.2f + 2.6f * hash(h + 3)) * s.scale[i];
            double dx = x - cam.x;
            double dy = y - cam.y;
            double dz = z - cam.z;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            // jamais un voile sur l'écran : la nappe s'efface quand on y entre
            float near = (float) Math.max(0, Math.min(1, (d - size * 0.35) / 3.5));
            float breathe = 0.75f + 0.25f * (float) Math.sin(time * 0.02 + k * 0.9);
            float alpha = 0.2f * near * breathe;
            if (alpha > 0.004f) {
                draw.sprite(x, y, z, size, time * 0.0015f + k, FxAtlas.SMOKE, FxColors.withAlpha(MIST, alpha), 0);
            }
        }
    }

    // ---------------------------------------------------------------- filon

    static int veinSites(DecorClient.DecorStore s, int i) {
        int along = s.nx(i) != 0 ? s.z1[i] - s.z0[i] + 1 : s.x1[i] - s.x0[i] + 1;
        int high = s.y1[i] - s.y0[i] + 1;
        return Math.max(3, Math.min(MAX_SITES, Math.round(along * high * 0.7f)));
    }

    /** Point d'une grappe de cristaux sur la paroi (dans {@link #POS}). */
    static void veinSite(DecorClient.DecorStore s, int i, int k) {
        int nx = s.nx(i);
        int nz = s.nz(i);
        int seed = seed(s, i) + k * 7193;
        // grille jitterée : les grappes se répartissent sur toute la plaque
        int along = nx != 0 ? s.z1[i] - s.z0[i] + 1 : s.x1[i] - s.x0[i] + 1;
        int high = s.y1[i] - s.y0[i] + 1;
        // le long de la paroi dans l'ordre (les veines relient les voisines), hauteur en filon sinueux
        double u = (k + 0.15 + 0.7 * hash(seed)) / veinSites(s, i) * along;
        // deux filons parallèles (sites pairs et impairs), sinueux et lents
        int vein = k & 1;
        double wave = (vein == 0 ? 0.62 : 0.32) + 0.14 * Math.sin(k * 0.22 + vein * 1.9 + seed(s, i) % 7)
                + 0.06 * (hash(seed + 1) - 0.5);
        double v = 0.2 + wave * (high - 0.4);
        if (nx != 0) {
            POS[0] = nx > 0 ? s.x0[i] : s.x1[i] + 1;
            POS[2] = s.z0[i] + u;
        } else {
            POS[2] = nz > 0 ? s.z0[i] : s.z1[i] + 1;
            POS[0] = s.x0[i] + u;
        }
        POS[1] = s.y0[i] + v;
    }

    private static void vein(DecorClient.DecorStore s, int i, float time, FxDraw draw) {
        int n = veinSites(s, i);
        float sc = s.scale[i];
        for (int k = 0; k < n; k++) {
            veinSite(s, i, k);
            float pulse = DecorMesh.pulse(time, k * 0.8f);
            double x = POS[0] + s.nx(i) * 0.3 * sc;
            double z = POS[2] + s.nz(i) * 0.3 * sc;
            draw.halo(x, POS[1], z, 2.0f * sc, FxColors.withAlpha(AMBER, 0.55f * pulse * pulse * pulse));
            if (k % 3 == 0) {
                draw.halo(x, POS[1], z, 4.0f * sc, FxColors.withAlpha(0xFFFF9A30, 0.16f * pulse * pulse));
            }
        }
    }

    // ---------------------------------------------------------------- ambiance autour du joueur

    private static void ambient(float time, FxDraw draw) {
        Atmosphere a = DecorClient.atmosphere;
        if (Atmosphere.PARTICLES_NONE.equals(a.ambientParticles())) {
            return;
        }
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float alt = DecorClient.altitude(cam.y);
        boolean snow = Atmosphere.PARTICLES_SNOW.equals(a.ambientParticles()) && alt > 0.45f;
        int n = Math.round(AMBIENT_PARTICLES * DecorClient.density());
        float box = 18;
        for (int k = 0; k < n; k++) {
            int h = k * 48271 + 17;
            double px;
            double py;
            double pz;
            float size;
            int color;
            if (snow) {
                px = hash(h) * box + time * 0.09 + Math.sin(time * 0.03 + k) * 0.4;
                py = hash(h + 1) * box - time * (0.05 + 0.03 * hash(h + 4));
                pz = hash(h + 2) * box + time * 0.03;
                size = 0.11f + 0.08f * hash(h + 3);
                color = FxColors.withAlpha(0xFFE8F0FF, 0.55f + 0.35f * alt);
            } else {
                px = hash(h) * box + Math.sin(time * 0.006 + k) * 1.5;
                py = hash(h + 1) * box + Math.sin(time * 0.009 + k * 1.3) * 0.8 + time * 0.002;
                pz = hash(h + 2) * box + Math.cos(time * 0.005 + k) * 1.5;
                size = 0.06f + 0.04f * hash(h + 3);
                color = FxColors.withAlpha(0xFFD8BE94, 0.28f);
            }
            double x = wrap(px, cam.x, box);
            double y = wrap(py, cam.y, box);
            double z = wrap(pz, cam.z, box);
            // effacées au bord du volume (aucun saut visible au recyclage)
            double edge = Math.min(Math.min(box / 2 - Math.abs(x - cam.x), box / 2 - Math.abs(y - cam.y)),
                    box / 2 - Math.abs(z - cam.z));
            float fade = (float) Math.max(0, Math.min(1, edge / 2.5));
            draw.sprite(x, y, z, size, 0, FxAtlas.DOT, FxColors.withAlpha(color, (color >>> 24) / 255f * fade), 0.3f);
        }
    }

    /** Ramène {@code p} dans la boîte de côté {@code box} centrée sur {@code center}. */
    private static double wrap(double p, double center, double box) {
        double lo = center - box / 2;
        return p - Math.floor((p - lo) / box) * box;
    }
}
