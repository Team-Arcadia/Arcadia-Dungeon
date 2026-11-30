package com.arcadia.dungeon.client.fx;

/**
 * Formes composées de {@link FxDraw} : rubans continus, éclairs ramifiés, runes, boucliers et ondes de choc en bulle. Mêmes règles que lui : aucune
 * allocation par image (le tableau des côtés est un champ), tout passe par les primitives de {@code FxDraw}.
 */
final class FxDrawShapes {

    private final FxDraw d;
    private final float[] sides = new float[(FxDraw.MAX_SEGMENTS + 1) * 3];

    FxDrawShapes(FxDraw draw) {
        this.d = draw;
    }

    /**
     * Ruban continu à travers des points {@code xyz} (3 valeurs par point, la tête d'abord) : largeur et couleur
     * passent de la tête à la queue. Les segments partagent leurs bords : aucun trou dans les virages.
     * {@code mode} 0 : dégradé doux de l'atlas, sinon motif procédural (u en travers, v le long).
     */
    void ribbon(double[] xyz, int points, float widthHead, float widthTail, int argbHead, int argbTail, int mode,
                       long seed) {
        int n = Math.min(points, FxDraw.MAX_SEGMENTS + 1);
        if (n < 2) {
            return;
        }
        if (mode != 0 && !d.procedural()) {
            mode = 0;
        }
        // Côtés par point : direction locale x vers la caméra.
        for (int i = 0; i < n; i++) {
            int a = Math.max(0, i - 1);
            int b = Math.min(n - 1, i + 1);
            float dx = (float) (xyz[a * 3] - xyz[b * 3]);
            float dy = (float) (xyz[a * 3 + 1] - xyz[b * 3 + 1]);
            float dz = (float) (xyz[a * 3 + 2] - xyz[b * 3 + 2]);
            float mx = (float) (d.cameraX() - xyz[i * 3]);
            float my = (float) (d.cameraY() - xyz[i * 3 + 1]);
            float mz = (float) (d.cameraZ() - xyz[i * 3 + 2]);
            float sx = dy * mz - dz * my;
            float sy = dz * mx - dx * mz;
            float sz = dx * my - dy * mx;
            float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            float t = (float) i / (n - 1);
            float k = len < 1e-6f ? 0 : (widthHead + (widthTail - widthHead) * t) / 2 / len;
            sides[i * 3] = sx * k;
            sides[i * 3 + 1] = sy * k;
            sides[i * 3 + 2] = sz * k;
        }
        int code = FxDraw.seedCode(seed);
        float uLeft = mode == 0 ? (FxAtlas.u0(FxAtlas.STREAK) + FxAtlas.u1(FxAtlas.STREAK)) / 2 : 2f * mode;
        float uRight = mode == 0 ? uLeft : 2f * mode + 1;
        for (int i = 0; i + 1 < n; i++) {
            if (!d.room()) {
                return;
            }
            float t0 = (float) i / (n - 1);
            float t1 = (float) (i + 1) / (n - 1);
            int c0 = FxDraw.mix(argbHead, argbTail, t0);
            int c1 = FxDraw.mix(argbHead, argbTail, t1);
            float p0x = (float) (xyz[i * 3] - d.cameraX());
            float p0y = (float) (xyz[i * 3 + 1] - d.cameraY());
            float p0z = (float) (xyz[i * 3 + 2] - d.cameraZ());
            float p1x = (float) (xyz[i * 3 + 3] - d.cameraX());
            float p1y = (float) (xyz[i * 3 + 4] - d.cameraY());
            float p1z = (float) (xyz[i * 3 + 5] - d.cameraZ());
            float s0x = sides[i * 3];
            float s0y = sides[i * 3 + 1];
            float s0z = sides[i * 3 + 2];
            float s1x = sides[i * 3 + 3];
            float s1y = sides[i * 3 + 4];
            float s1z = sides[i * 3 + 5];
            float va;
            float vb;
            float vLeft;
            float vRight;
            if (mode == 0) {
                vLeft = FxAtlas.v0(FxAtlas.STREAK) + FxDraw.code(0.6f);
                vRight = FxAtlas.v1(FxAtlas.STREAK) + FxDraw.code(0.6f);
                va = vb = 0;
            } else {
                vLeft = vRight = 0;
                va = 2f * code + t0;
                vb = 2f * code + t1;
            }
            if (mode == 0) {
                d.vertex(p0x - s0x, p0y - s0y, p0z - s0z, uLeft, vLeft, c0);
                d.vertex(p0x + s0x, p0y + s0y, p0z + s0z, uLeft, vRight, c0);
                d.vertex(p1x + s1x, p1y + s1y, p1z + s1z, uLeft, vRight, c1);
                d.vertex(p1x - s1x, p1y - s1y, p1z - s1z, uLeft, vLeft, c1);
            } else {
                d.vertex(p0x - s0x, p0y - s0y, p0z - s0z, uLeft, va, c0);
                d.vertex(p0x + s0x, p0y + s0y, p0z + s0z, uRight, va, c0);
                d.vertex(p1x + s1x, p1y + s1y, p1z + s1z, uRight, vb, c1);
                d.vertex(p1x - s1x, p1y - s1y, p1z - s1z, uLeft, vb, c1);
            }
        }
    }

    /**
     * Éclair ramifié de forme fixée par {@code seed} : mêmes zigzags chez tous les joueurs ; chaque segment est
     * un arc électrique animé par le shader, avec un halo. {@code branches} ramifications au plus.
     */
    void lightning(double x0, double y0, double z0, double x1, double y1, double z1, long seed, int segments,
                          float jitter, float width, int argb, int branches) {
        int n = Math.max(1, Math.min(segments, FxDraw.MAX_SEGMENTS));
        double px = x0;
        double py = y0;
        double pz = z0;
        int made = 0;
        double len = Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0));
        for (int i = 1; i <= n; i++) {
            double t = (double) i / n;
            double qx = x0 + (x1 - x0) * t;
            double qy = y0 + (y1 - y0) * t;
            double qz = z0 + (z1 - z0) * t;
            if (i < n) {
                qx += FxDraw.signed(seed, i * 3) * jitter;
                qy += FxDraw.signed(seed, i * 3 + 1) * jitter;
                qz += FxDraw.signed(seed, i * 3 + 2) * jitter;
            }
            arcSegment(px, py, pz, qx, qy, qz, width, argb, seed + i);
            if (made < branches && i < n && FxDraw.signed(seed, 200 + i) > 0.2f) {
                made++;
                double bl = len * (0.18 + 0.15 * (FxDraw.signed(seed, 300 + i) + 1));
                double bx = qx + FxDraw.signed(seed, 400 + i) * bl;
                double by = qy + FxDraw.signed(seed, 500 + i) * bl * 0.6;
                double bz = qz + FxDraw.signed(seed, 600 + i) * bl;
                double sx = qx;
                double sy = qy;
                double sz = qz;
                int bn = 4;
                for (int k = 1; k <= bn; k++) {
                    double bt = (double) k / bn;
                    double ex = qx + (bx - qx) * bt + (k < bn ? FxDraw.signed(seed, 700 + i * 8 + k) * jitter * 0.6 : 0);
                    double ey = qy + (by - qy) * bt + (k < bn ? FxDraw.signed(seed, 800 + i * 8 + k) * jitter * 0.6 : 0);
                    double ez = qz + (bz - qz) * bt + (k < bn ? FxDraw.signed(seed, 900 + i * 8 + k) * jitter * 0.6 : 0);
                    arcSegment(sx, sy, sz, ex, ey, ez, width * 0.55f * (1 - (float) bt * 0.5f),
                            FxColors.withAlpha(argb, ((argb >>> 24) / 255f) * (1 - (float) bt * 0.6f)), seed + 50 + k);
                    sx = ex;
                    sy = ey;
                    sz = ez;
                }
            }
            px = qx;
            py = qy;
            pz = qz;
        }
    }

    private void arcSegment(double x0, double y0, double z0, double x1, double y1, double z1, float width, int argb,
                            long seed) {
        if (d.procedural()) {
            d.band(x0, y0, z0, x1, y1, z1, width * 3f, FxDraw.ELECTRIC, FxDraw.seedCode(seed), argb);
        } else {
            d.streakCell(x0, y0, z0, x1, y1, z1, width * 2.5f, FxAtlas.STREAK, argb, 0.8f);
        }
        d.streakCell(x0, y0, z0, x1, y1, z1, width * 0.6f, FxAtlas.STREAK, FxColors.withAlpha(FxColors.WHITE,
                (argb >>> 24) / 255f * 0.8f), 1);
    }

    /** Une des quatre runes de l'atlas, face à la caméra. */
    void glyph(double x, double y, double z, float size, int glyph, int argb) {
        if (FxDraw.alphaZero(argb) || !d.room()) {
            return;
        }
        float h = size / 2;
        float px = d.left().x * h;
        float py = d.left().y * h;
        float pz = d.left().z * h;
        float qx = d.up().x * h;
        float qy = d.up().y * h;
        float qz = d.up().z * h;
        float cx = (float) (x - d.cameraX());
        float cy = (float) (y - d.cameraY());
        float cz = (float) (z - d.cameraZ());
        float cu = FxAtlas.u0(FxAtlas.GLYPHS);
        float cv = FxAtlas.v0(FxAtlas.GLYPHS);
        float span = 0.125f;
        float u0 = cu + FxAtlas.glyphU(glyph) * 0.25f;
        float v0 = cv + FxAtlas.glyphV(glyph) * 0.25f;
        float u1 = u0 + span - 0.001f;
        float v1 = v0 + span - 0.001f;
        float c = FxDraw.code(0.5f);
        d.vertex(cx - px - qx, cy - py - qy, cz - pz - qz, u1, v1 + c, argb);
        d.vertex(cx - px + qx, cy - py + qy, cz - pz + qz, u1, v0 + c, argb);
        d.vertex(cx + px + qx, cy + py + qy, cz + pz + qz, u0, v0 + c, argb);
        d.vertex(cx + px - qx, cy + py - qy, cz + pz - qz, u0, v1 + c, argb);
    }

    /**
     * Bouclier en bulle (fresnel au bord) face à la caméra ; {@code ripple} 0 à 1 : onde qui traverse.
     * {@code hex} : motif hexagonal (Ingénieur), sinon rayons sacrés (Gardien).
     */
    void shield(double x, double y, double z, float radius, boolean hex, float ripple, int argb) {
        if (!d.procedural()) {
            d.sprite(x, y, z, radius * 2, 0, FxAtlas.RING, argb, 0.3f);
            d.sprite(x, y, z, radius * 2, 0, FxAtlas.HALO, FxColors.withAlpha(argb, 0.25f), 0);
            return;
        }
        proceduralSprite(x, y, z, radius * 2, hex ? FxDraw.SHIELD_HEX : FxDraw.SHIELD_SACRED, FxDraw.progressCode(0, ripple), argb);
    }

    /** Onde de choc épaisse face à la caméra (explosion en l'air). */
    void shockSphere(double x, double y, double z, float radius, int argb, long seed) {
        if (!d.procedural()) {
            d.sprite(x, y, z, radius * 2, 0, FxAtlas.SHOCK, argb, 0.4f);
            return;
        }
        proceduralSprite(x, y, z, radius * 2, FxDraw.SHOCKWAVE, FxDraw.seedCode(seed), argb);
    }

    void proceduralSprite(double x, double y, double z, float size, int mode, int code, int argb) {
        if (FxDraw.alphaZero(argb) || !d.room()) {
            return;
        }
        float h = size / 2;
        float px = d.left().x * h;
        float py = d.left().y * h;
        float pz = d.left().z * h;
        float qx = d.up().x * h;
        float qy = d.up().y * h;
        float qz = d.up().z * h;
        float cx = (float) (x - d.cameraX());
        float cy = (float) (y - d.cameraY());
        float cz = (float) (z - d.cameraZ());
        float u = 2f * mode;
        float v = 2f * code;
        d.vertex(cx - px - qx, cy - py - qy, cz - pz - qz, u + 1, v, argb);
        d.vertex(cx - px + qx, cy - py + qy, cz - pz + qz, u + 1, v + 1, argb);
        d.vertex(cx + px + qx, cy + py + qy, cz + pz + qz, u, v + 1, argb);
        d.vertex(cx + px - qx, cy + py - qy, cz + pz - qz, u, v, argb);
    }
}
