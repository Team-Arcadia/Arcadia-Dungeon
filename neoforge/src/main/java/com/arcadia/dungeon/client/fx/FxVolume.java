package com.arcadia.dungeon.client.fx;

/**
 * Volume des effets : ce qui ne doit jamais se réduire à un trait quand on le voit de profil. Sphère fresnel en
 * maillage (géométrie {@link FxSphere} en cache), plans croisés autour d'un axe (flammes, colonnes, pointes),
 * bande verticale des ondes de choc et « tranche » des disques plats vus de la tranche (cercles, marques au sol,
 * disques orientés : ellipse aplatie face à la caméra, de plus en plus visible à mesure que le disque se couche).
 * Additif, dans le lot du moteur {@code client.fx}, rien d'alloué.
 */
public final class FxVolume {

    /**
     * Comparaison avant/après : {@code la propriété système « fx.flat » du mod à true} coupe le volume ajouté ici (sphères, plans
     * croisés, bandes, tranches) pour retrouver le rendu plat d'avant. Faux en jeu.
     */
    static final boolean FLAT = Boolean.getBoolean("arcadia_dungeon" + ".fx.flat");
    /** En dessous de ce |cos| entre la normale et la vue, un disque reçoit sa tranche. */
    private static final float EDGE = 0.32f;
    /** Épaisseur apparente de la tranche, en part du rayon. */
    private static final float THICK = 0.16f;
    private static final int WALL_SEG = 24;
    private static final float[] COS = new float[WALL_SEG + 1];
    private static final float[] SIN = new float[WALL_SEG + 1];

    static {
        for (int i = 0; i <= WALL_SEG; i++) {
            COS[i] = (float) Math.cos(i * Math.PI * 2 / WALL_SEG);
            SIN[i] = (float) Math.sin(i * Math.PI * 2 / WALL_SEG);
        }
    }

    private FxVolume() {}

    /**
     * Sphère en volume : coque fresnel ({@code rim} au bord, {@code core} face à l'observateur), lisible sous tous
     * les angles. 96 quads.
     */
    public static void sphere(FxDraw d, double x, double y, double z, float radius, int rim, int core) {
        if (FLAT || radius <= 0 || ((rim | core) >>> 24) == 0) {
            return;
        }
        float u = (FxAtlas.u0(FxAtlas.HALO) + FxAtlas.u1(FxAtlas.HALO)) / 2;
        float v = (FxAtlas.v0(FxAtlas.HALO) + FxAtlas.v1(FxAtlas.HALO)) / 2 + FxDraw.code(0.35f);
        float cx = (float) (x - d.cameraX());
        float cy = (float) (y - d.cameraY());
        float cz = (float) (z - d.cameraZ());
        float[] n = FxSphere.N;
        for (int q = 0; q < FxSphere.QUADS; q++) {
            if (!d.room()) {
                return;
            }
            for (int k = 0; k < 4; k++) {
                int o = q * 12 + k * 3;
                float px = cx + n[o] * radius;
                float py = cy + n[o + 1] * radius;
                float pz = cz + n[o + 2] * radius;
                float len = (float) Math.sqrt(px * px + py * py + pz * pz);
                float facing = len < 1e-5f ? 1 : -(n[o] * px + n[o + 1] * py + n[o + 2] * pz) / len;
                d.vertex(px, py, pz, u, v, FxDraw.mix(core, rim, FxSphere.rim(facing)));
            }
        }
    }

    /**
     * {@code planes} plans croisés le long de l'axe a→b (flamme, colonne, pointe) : un volume vu de côté, une étoile
     * vue dans l'axe. Case {@code cell} de l'atlas étirée (u en travers, v le long).
     */
    public static void crossed(FxDraw d, double ax, double ay, double az, double bx, double by, double bz, float width,
                               int planes, int cell, int argb, float core) {
        float dx = (float) (bx - ax);
        float dy = (float) (by - ay);
        float dz = (float) (bz - az);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (FLAT || len < 1e-5f || (argb >>> 24) == 0) {
            return;
        }
        dx /= len;
        dy /= len;
        dz /= len;
        // Repère (p, q) perpendiculaire à l'axe.
        boolean steep = Math.abs(dy) >= 0.9f;
        float px = steep ? dy : -dz;
        float py = steep ? -dx : 0;
        float pz = steep ? 0 : dx;
        float pl = (float) Math.sqrt(px * px + py * py + pz * pz);
        px /= pl;
        py /= pl;
        pz /= pl;
        float qx = dy * pz - dz * py;
        float qy = dz * px - dx * pz;
        float qz = dx * py - dy * px;
        float h = width / 2;
        float c = FxDraw.code(core);
        float u0 = FxAtlas.u0(cell);
        float u1 = FxAtlas.u1(cell);
        float v0 = FxAtlas.v0(cell) + c;
        float v1 = FxAtlas.v1(cell) + c;
        float sx0 = (float) (ax - d.cameraX());
        float sy0 = (float) (ay - d.cameraY());
        float sz0 = (float) (az - d.cameraZ());
        float sx1 = (float) (bx - d.cameraX());
        float sy1 = (float) (by - d.cameraY());
        float sz1 = (float) (bz - d.cameraZ());
        for (int k = 0; k < planes; k++) {
            if (!d.room()) {
                return;
            }
            double a = Math.PI * k / planes;
            float cs = (float) Math.cos(a) * h;
            float sn = (float) Math.sin(a) * h;
            float wx = px * cs + qx * sn;
            float wy = py * cs + qy * sn;
            float wz = pz * cs + qz * sn;
            d.vertex(sx0 - wx, sy0 - wy, sz0 - wz, u0, v1, argb);
            d.vertex(sx0 + wx, sy0 + wy, sz0 + wz, u1, v1, argb);
            d.vertex(sx1 + wx, sy1 + wy, sz1 + wz, u1, v0, argb);
            d.vertex(sx1 - wx, sy1 - wy, sz1 - wz, u0, v0, argb);
        }
    }

    /**
     * Bande verticale d'une onde de choc (cylindre bas) : brillante au pied, effacée vers le haut, adoucie près de la
     * caméra pour ne pas voiler l'écran vue de l'intérieur. 24 quads.
     */
    public static void wall(FxDraw d, double x, double y, double z, float radius, float height, int argb, float core) {
        if (FLAT || (argb >>> 24) == 0 || radius <= 0.05f || height <= 0.01f) {
            return;
        }
        for (int i = 0; i < WALL_SEG; i++) {
            double x0 = x + COS[i] * radius;
            double z0 = z + SIN[i] * radius;
            double x1 = x + COS[i + 1] * radius;
            double z1 = z + SIN[i + 1] * radius;
            double near = d.cameraDistanceSqr((x0 + x1) / 2, y + height / 2, (z0 + z1) / 2);
            int a = near < 36 ? FxColors.withAlpha(argb, (float) Math.max(0, (near - 4) / 32)) : argb;
            d.quad(x0, y, z0, x0, y + height, z0, x1, y + height, z1, x1, y, z1, FxAtlas.HALO, 0.5f, 1, 0.5f, 0.5f,
                    a, core);
        }
    }

    /** Bande d'une onde de choc au sol de rayon {@code radius} (hauteur selon le rayon, au plus 0,9 bloc). */
    static void shockBand(FxDraw d, double x, double y, double z, float radius, int argb) {
        wall(d, x, y, z, radius * 0.86f, Math.min(0.9f, 0.1f + radius * 0.1f), FxColors.withAlpha(argb, 0.5f), 0.4f);
    }

    /**
     * Tranche d'un disque de normale n et de rayon donné, texturé de {@code (u0, v0)..(u1, v1)} : vu de profil (|cos|
     * sous {@link #EDGE}) on ajoute la même image aplatie face à la caméra (ellipse d'épaisseur {@link #THICK} du
     * rayon), d'autant plus marquée que le disque se couche. Rien si la caméra est au-dessus du disque (elle verrait
     * un voile) ou de face.
     */
    static void edge(FxDraw d, double x, double y, double z, float nx, float ny, float nz, float radius, float u0,
                     float v0, float u1, float v1, int argb) {
        float ln = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (FLAT || radius <= 0 || ln < 1e-6f || (argb >>> 24) == 0) {
            return;
        }
        nx /= ln;
        ny /= ln;
        nz /= ln;
        float tx = (float) (d.cameraX() - x);
        float ty = (float) (d.cameraY() - y);
        float tz = (float) (d.cameraZ() - z);
        float dist2 = tx * tx + ty * ty + tz * tz;
        float along = tx * nx + ty * ny + tz * nz;
        if (dist2 < 1e-6f || dist2 - along * along < radius * radius * 1.3f) {
            return;
        }
        float facing = Math.abs(along) / (float) Math.sqrt(dist2);
        if (facing >= EDGE) {
            return;
        }
        float ax = ny * tz - nz * ty;
        float ay = nz * tx - nx * tz;
        float az = nx * ty - ny * tx;
        float al = (float) Math.sqrt(ax * ax + ay * ay + az * az);
        if (al < 1e-6f || !d.room()) {
            return;
        }
        float k = radius / al;
        ax *= k;
        ay *= k;
        az *= k;
        float h = radius * THICK;
        float hx = nx * h;
        float hy = ny * h;
        float hz = nz * h;
        int c = FxColors.withAlpha(argb, 0.85f * (1 - facing / EDGE));
        float cx = (float) (x - d.cameraX());
        float cy = (float) (y - d.cameraY());
        float cz = (float) (z - d.cameraZ());
        d.vertex(cx - ax - hx, cy - ay - hy, cz - az - hz, u0, v0, c);
        d.vertex(cx - ax + hx, cy - ay + hy, cz - az + hz, u0, v1, c);
        d.vertex(cx + ax + hx, cy + ay + hy, cz + az + hz, u1, v1, c);
        d.vertex(cx + ax - hx, cy + ay - hy, cz + az - hz, u1, v0, c);
    }
}
