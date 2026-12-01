package com.arcadia.dungeon.client.fx.mesh;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.FxVolume;

/**
 * Géométrie lumineuse en maillage pour les sorts d'essai (additive, dans le lot du moteur {@code client.fx}) :
 * anneaux épais en croix (lisibles de profil comme de face), murs d'onde de choc cylindriques, gyroscopes
 * d'anneaux, colonnes de lumière, pointes, traits qui convergent. Chaque bande prend une tranche fixe de la case
 * {@link FxAtlas#HALO} : profil lumineux continu, cœur blanc réglable. Tables de cosinus précalculées, rien d'alloué.
 */
public final class FxMesh {

    public static final int SEG = 48;
    private static final float[] COS = new float[SEG + 1];
    private static final float[] SIN = new float[SEG + 1];
    private static final float TAU = (float) (Math.PI * 2);

    static {
        for (int i = 0; i <= SEG; i++) {
            COS[i] = (float) Math.cos(i * TAU / SEG);
            SIN[i] = (float) Math.sin(i * TAU / SEG);
        }
    }

    // Repère du plan d'un anneau (travail, fil de rendu seulement).
    private static float rx;
    private static float ry;
    private static float rz;
    private static float sx;
    private static float sy;
    private static float sz;

    private FxMesh() {}

    /** Repère (r, s) du plan de normale n, tourné de {@code rot} radians. */
    private static void plane(float nx, float ny, float nz, float rot) {
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-6f) {
            nx = 0;
            ny = 1;
            nz = 0;
            len = 1;
        }
        nx /= len;
        ny /= len;
        nz /= len;
        float ax;
        float ay;
        float az;
        if (Math.abs(ny) < 0.95f) {
            ax = nz;
            ay = 0;
            az = -nx;
        } else {
            ax = 1;
            ay = 0;
            az = 0;
        }
        float al = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= al;
        ay /= al;
        az /= al;
        float bx = ny * az - nz * ay;
        float by = nz * ax - nx * az;
        float bz = nx * ay - ny * ax;
        float c = (float) Math.cos(rot);
        float s = (float) Math.sin(rot);
        rx = ax * c + bx * s;
        ry = ay * c + by * s;
        rz = az * c + bz * s;
        sx = bx * c - ax * s;
        sy = by * c - ay * s;
        sz = bz * c - az * s;
    }

    /**
     * Anneau épais de normale n : une bande dans le plan et une bande le long de la normale (croix), d'un arc de
     * {@code from} à {@code to} (fractions du tour). {@code core} 0 à 1 : part de blanc.
     */
    public static void ring(FxDraw d, double x, double y, double z, float nx, float ny, float nz, float radius, float width,
                     float rot, float from, float to, int argb, float core) {
        if ((argb >>> 24) == 0 || radius <= 0) {
            return;
        }
        plane(nx, ny, nz, rot);
        float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        float ux = len > 1e-6f ? nx / len : 0;
        float uy = len > 1e-6f ? ny / len : 1;
        float uz = len > 1e-6f ? nz / len : 0;
        int i0 = Math.round(Math.max(0, from) * SEG);
        int i1 = Math.round(Math.min(1, to) * SEG);
        float hw = width / 2;
        float r0 = Math.max(0, radius - hw);
        float r1 = radius + hw;
        for (int i = i0; i < i1; i++) {
            float c0 = COS[i];
            float s0 = SIN[i];
            float c1 = COS[i + 1];
            float s1 = SIN[i + 1];
            float px0 = rx * c0 + sx * s0;
            float py0 = ry * c0 + sy * s0;
            float pz0 = rz * c0 + sz * s0;
            float px1 = rx * c1 + sx * s1;
            float py1 = ry * c1 + sy * s1;
            float pz1 = rz * c1 + sz * s1;
            d.quad(x + px0 * r0, y + py0 * r0, z + pz0 * r0, x + px0 * r1, y + py0 * r1, z + pz0 * r1,
                    x + px1 * r1, y + py1 * r1, z + pz1 * r1, x + px1 * r0, y + py1 * r0, z + pz1 * r0,
                    FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, core);
            d.quad(x + px0 * radius - ux * hw, y + py0 * radius - uy * hw, z + pz0 * radius - uz * hw,
                    x + px0 * radius + ux * hw, y + py0 * radius + uy * hw, z + pz0 * radius + uz * hw,
                    x + px1 * radius + ux * hw, y + py1 * radius + uy * hw, z + pz1 * radius + uz * hw,
                    x + px1 * radius - ux * hw, y + py1 * radius - uy * hw, z + pz1 * radius - uz * hw,
                    FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, core);
        }
    }

    /** Anneau horizontal complet. */
    public static void flatRing(FxDraw d, double x, double y, double z, float radius, float width, int argb, float core) {
        ring(d, x, y, z, 0, 1, 0, radius, width, 0, 0, 1, argb, core);
    }

    /**
     * Mur d'onde de choc : cylindre vertical de rayon donné, brillant au pied et qui s'efface vers le haut.
     */
    public static void wall(FxDraw d, double x, double y, double z, float radius, float height, int argb, float core) {
        if ((argb >>> 24) == 0 || radius <= 0 || height <= 0) {
            return;
        }
        for (int i = 0; i < SEG; i++) {
            double x0 = x + COS[i] * radius;
            double z0 = z + SIN[i] * radius;
            double x1 = x + COS[i + 1] * radius;
            double z1 = z + SIN[i + 1] * radius;
            // Effacé près de la caméra : vu de l'intérieur, le mur ne doit pas voiler l'écran.
            double near = d.cameraDistanceSqr((x0 + x1) / 2, y + height / 2, (z0 + z1) / 2);
            int a = near < 64 ? FxEmit.alpha(argb, (argb >>> 24) / 255f * (float) Math.max(0, (near - 9) / 55))
                    : argb;
            // u : 0,5 (cœur) au pied, 1 (bord transparent) au sommet ; v au milieu de la case.
            d.quad(x0, y, z0, x0, y + height, z0, x1, y + height, z1, x1, y, z1, FxAtlas.HALO, 0.5f, 1, 0.5f, 0.5f,
                    a, core);
        }
    }

    /** Gyroscope : trois anneaux qui tournent sur des axes différents autour d'un centre (cœur de sphère). */
    public static void gyro(FxDraw d, double x, double y, double z, float radius, float width, float spin, int argb,
                     float core) {
        ring(d, x, y, z, (float) Math.sin(spin), 0.35f, (float) Math.cos(spin), radius, width, spin, 0, 1, argb, core);
        ring(d, x, y, z, (float) Math.cos(spin * 0.7f), (float) Math.sin(spin * 0.7f), 0.4f, radius * 0.92f, width,
                -spin, 0, 1, argb, core);
        ring(d, x, y, z, 0.3f, (float) Math.cos(spin * 1.3f), (float) Math.sin(spin * 1.3f), radius * 0.84f, width,
                spin * 0.5f, 0, 1, argb, core);
    }

    /** Sphère d'énergie : coque en volume (fresnel), halos empilés, gyroscope et éclat central. */
    public static void orb(FxDraw d, double x, double y, double z, float radius, float spin, int argb, int rim) {
        d.halo(x, y, z, radius * 3.2f, FxEmit.alpha(argb, 0.35f * (argb >>> 24) / 255f));
        FxVolume.sphere(d, x, y, z, radius * 0.8f, FxEmit.alpha(rim, 0.75f * (argb >>> 24) / 255f),
                FxEmit.alpha(argb, 0.08f * (argb >>> 24) / 255f));
        d.halo(x, y, z, radius * 1.9f, argb);
        d.sprite(x, y, z, radius * 1.2f, spin, FxAtlas.DOT, 0xFFFFFFFF, 1);
        gyro(d, x, y, z, radius * 1.15f, radius * 0.12f, spin, rim, 0.6f);
    }

    /**
     * Colonne de lumière verticale : faisceau à stries, cœur blanc et deux plans croisés (volume vu de partout),
     * anneaux qui montent.
     */
    public static void pillar(FxDraw d, double x, double y, double z, float radius, float height, float age, int argb) {
        if ((argb >>> 24) == 0 || height <= 0) {
            return;
        }
        d.beam(x, y, z, x, y + height, z, radius * 2.4f, argb);
        d.beam(x, y, z, x, y + height, z, radius * 0.7f, FxEmit.alpha(0xFFFFFFFF, (argb >>> 24) / 255f));
        for (int k = 0; k < 2; k++) {
            float a = k * TAU / 4 + age * 0.02f;
            float cx = (float) Math.cos(a) * radius;
            float cz = (float) Math.sin(a) * radius;
            d.quad(x - cx, y, z - cz, x + cx, y, z + cz, x + cx, y + height, z + cz, x - cx, y + height, z - cz,
                    FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, 0.4f);
        }
        for (int k = 0; k < 4; k++) {
            float f = ((age * 0.04f + k * 0.25f) % 1f);
            flatRing(d, x, y + f * height, z, radius * (1.6f - f * 0.6f), radius * 0.25f,
                    FxEmit.alpha(argb, (1 - f) * (argb >>> 24) / 255f), 0.3f);
        }
    }

    /**
     * Pointe lumineuse (deux triangles croisés, perpendiculaires à l'axe quelle que soit sa direction, verticale
     * comprise) de la base vers la pointe.
     */
    public static void spike(FxDraw d, double bx, double by, double bz, double tx, double ty, double tz, float width,
                      int argb) {
        float dx = (float) (tx - bx);
        float dy = (float) (ty - by);
        float dz = (float) (tz - bz);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-5f) {
            return;
        }
        dx /= len;
        dy /= len;
        dz /= len;
        boolean steep = Math.abs(dy) >= 0.9f;
        float px = steep ? 1 : -dz;
        float py = 0;
        float pz = steep ? 0 : dx;
        float pl = (float) Math.sqrt(px * px + pz * pz);
        px /= pl;
        pz /= pl;
        float qx = dy * pz - dz * py;
        float qy = dz * px - dx * pz;
        float qz = dx * py - dy * px;
        float w = width / 2;
        d.quad(bx - px * w, by - py * w, bz - pz * w, bx + px * w, by + py * w, bz + pz * w, tx, ty, tz, tx, ty, tz,
                FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, 0.5f);
        d.quad(bx - qx * w, by - qy * w, bz - qz * w, bx + qx * w, by + qy * w, bz + qz * w, tx, ty, tz, tx, ty, tz,
                FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, 0.5f);
    }

    /**
     * Traits qui convergent vers un centre (charge) : {@code n} traits partis d'une sphère de rayon {@code radius},
     * chacun à sa phase, d'autant plus serrés que {@code t} (0 à 1) avance.
     */
    public static void converge(FxDraw d, double x, double y, double z, float radius, float age, float t, int n, long seed,
                         int argb) {
        for (int k = 0; k < n; k++) {
            float yaw = FxDraw.unit(seed, 300 + k) * TAU;
            float pitch = (FxDraw.unit(seed, 400 + k) - 0.3f) * 1.6f;
            float speed = 0.035f + 0.03f * FxDraw.unit(seed, 500 + k) + 0.03f * t;
            float f = (age * speed + FxDraw.unit(seed, 600 + k)) % 1f;
            float r0 = radius * (1 - f);
            float r1 = Math.max(0, r0 - radius * (0.12f + 0.25f * t));
            float cp = (float) Math.cos(pitch);
            float ux = (float) Math.cos(yaw) * cp;
            float uy = (float) Math.sin(pitch);
            float uz = (float) Math.sin(yaw) * cp;
            int a = FxEmit.alpha(argb, (argb >>> 24) / 255f * Math.min(1, f * 4) * (0.4f + 0.6f * t));
            d.streak(x + ux * r0, y + uy * r0, z + uz * r0, x + ux * r1, y + uy * r1, z + uz * r1,
                    0.08f + 0.1f * t, a, 0.7f);
        }
    }

    /** Rayons de lumière au sol qui partent du centre (fissures lumineuses en étoile). */
    public static void rays(FxDraw d, double x, double y, double z, float radius, int n, long seed, int argb) {
        for (int k = 0; k < n; k++) {
            float a = FxDraw.unit(seed, 700 + k) * TAU;
            float len = radius * (0.55f + 0.45f * FxDraw.unit(seed, 800 + k));
            float c = (float) Math.cos(a);
            float s = (float) Math.sin(a);
            float w = 0.18f + 0.2f * FxDraw.unit(seed, 900 + k);
            double y0 = y + 0.04;
            d.quad(x - s * w, y0, z + c * w, x + s * w, y0, z - c * w, x + c * len + s * w * 0.2f, y0,
                    z + s * len - c * w * 0.2f, x + c * len - s * w * 0.2f, y0, z + s * len + c * w * 0.2f,
                    FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, 0.5f);
            // Section croisée : le même rayon debout, lisible de profil.
            d.quad(x, y0 - w * 0.6f, z, x, y0 + w * 0.6f, z, x + c * len, y0 + w * 0.12f, z + s * len,
                    x + c * len, y0 - w * 0.12f, z + s * len, FxAtlas.HALO, 0, 1, 0.5f, 0.5f, argb, 0.5f);
        }
    }
}
