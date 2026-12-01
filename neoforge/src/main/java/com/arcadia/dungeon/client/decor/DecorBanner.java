package com.arcadia.dungeon.client.decor;

/**
 * Grande bannière de tissu : traverse de bronze à fleurons sous le point, tissu épais (deux faces décalées et ourlets
 * sur les bords, jamais une tranche vue de profil) qui flotte (vagues qui descendent le long du tissu, plus amples vers
 * le bas), héraldique de la planche selon {@code variant}, bas effiloché (découpe de la texture). Grille de sommets
 * dans des tableaux gardés (aucune allocation par image).
 */
final class DecorBanner {

    private static final int COLS = 8;
    private static final int MAX_ROWS = 40;
    private static final float T = 1 / 256f;
    private static final float THICK = 0.055f;

    // grille : position (relative à la caméra) de la ligne médiane du tissu et normale
    private final float[] gx = new float[(COLS + 1) * (MAX_ROWS + 1)];
    private final float[] gy = new float[gx.length];
    private final float[] gz = new float[gx.length];
    private final float[] nx = new float[gx.length];
    private final float[] ny = new float[gx.length];
    private final float[] nz = new float[gx.length];

    void draw(DecorMesh m, DecorClient.DecorStore s, int i, float time) {
        float sc = s.scale[i];
        float h = Math.max(1, s.length[i]);
        float w = 2 * sc;
        int fx = s.nx(i);
        int fz = s.nz(i);
        // droite vue de face
        float rx = fz;
        float rz = -fx;
        double topX = s.x0[i] + 0.5;
        double topY = s.y0[i] + 1;
        double topZ = s.z0[i] + 0.5;
        int light = m.lightAt(topX + fx * 0.6, topY - h * 0.4, topZ + fz * 0.6);
        float seed = DecorMesh.seed(s, i);

        // traverse, fleurons, attache
        m.frame(topX, topY, topZ, rx, 0, rz, 0, 1, 0, fx, 0, fz);
        int bronze = 0xFFD2A266;
        m.box(0, -0.08f, 0, 0.12f, 0.16f, 0.12f, DecorMesh.BRONZE, bronze, light);
        m.box(0, -0.24f, 0, w + 0.36f, 0.13f, 0.13f, DecorMesh.BRONZE, bronze, light);
        for (int side = -1; side <= 1; side += 2) {
            float ex = side * (w / 2 + 0.24f);
            m.box(ex, -0.24f, 0, 0.17f, 0.2f, 0.17f, DecorMesh.BRONZE, bronze, light);
            m.box(ex + side * 0.1f, -0.24f, 0, 0.08f, 0.1f, 0.08f, DecorMesh.BRONZE, 0xFFE8C080, light);
        }

        int rows = Math.max(6, Math.min(MAX_ROWS, Math.round(h * 2.5f)));
        float amp = Math.min(0.5f, 0.16f + 0.05f * h) * (0.8f + 0.2f * sc);
        float top = -0.3f;
        float sway = 0.06f * (float) Math.sin(time * 0.045 + seed);
        float ox = (float) (topX - m.camX());
        float oy = (float) (topY - m.camY());
        float oz = (float) (topZ - m.camZ());
        for (int r = 0; r <= rows; r++) {
            float v = (float) r / rows;
            float fall = (float) Math.pow(v, 1.15);
            for (int c = 0; c <= COLS; c++) {
                float u = (float) c / COLS;
                double wave = Math.sin(v * h * 1.05 - time * 0.11 + seed) * 0.7
                        + Math.sin(u * 3.1 + v * h * 0.55 - time * 0.075 + seed * 2) * 0.3;
                float out = amp * fall * (float) wave;
                float lat = sway * v;
                int g = r * (COLS + 1) + c;
                float lx = (u - 0.5f) * w + lat;
                gx[g] = ox + rx * lx + fx * out;
                gy[g] = oy + top - v * h;
                gz[g] = oz + rz * lx + fz * out;
            }
        }
        // normales : produit des tangentes (différences finies)
        for (int r = 0; r <= rows; r++) {
            for (int c = 0; c <= COLS; c++) {
                int g = r * (COLS + 1) + c;
                int gl = r * (COLS + 1) + Math.max(0, c - 1);
                int gr = r * (COLS + 1) + Math.min(COLS, c + 1);
                int gu = Math.max(0, r - 1) * (COLS + 1) + c;
                int gd = Math.min(rows, r + 1) * (COLS + 1) + c;
                float ux = gx[gr] - gx[gl];
                float uy = gy[gr] - gy[gl];
                float uz = gz[gr] - gz[gl];
                float vx = gx[gd] - gx[gu];
                float vy = gy[gd] - gy[gu];
                float vz = gz[gd] - gz[gu];
                float qx = vy * uz - vz * uy;
                float qy = vz * ux - vx * uz;
                float qz = vx * uy - vy * ux;
                float ql = (float) Math.sqrt(qx * qx + qy * qy + qz * qz);
                if (ql < 1e-6f) {
                    qx = fx;
                    qy = 0;
                    qz = fz;
                    ql = 1;
                }
                // orientée vers le côté visible
                float sign = qx * fx + qz * fz < 0 ? -1 : 1;
                nx[g] = qx / ql * sign;
                ny[g] = qy / ql * sign;
                nz[g] = qz / ql * sign;
            }
        }
        int variant = s.variant[i] & 7;
        float u0 = variant * 32 * T;
        float uw = 32 * T;
        float vh = 96 * T;
        float half = THICK / 2;
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < COLS; c++) {
                int a = r * (COLS + 1) + c;
                int b = a + COLS + 1;
                float ua = u0 + uw * c / COLS;
                float ub = u0 + uw * (c + 1) / COLS;
                float va = vh * r / rows;
                float vb = vh * (r + 1) / rows;
                // face avant (côté visible)
                face(m, a, b, b + 1, a + 1, half, ua, va, ua, vb, ub, vb, ub, va, light, 1);
                // face arrière, image en miroir pour qu'elle se lise du dos
                float ma = u0 + uw - (ua - u0);
                float mb = u0 + uw - (ub - u0);
                face(m, a + 1, b + 1, b, a, -half, mb, va, mb, vb, ma, vb, ma, va, light, -1);
            }
        }
        // ourlets des bords et du haut : bande qui relie les deux faces (tissu uni)
        float cu0 = variant * 32 * T;
        float cv0 = 160 * T;
        float cu1 = cu0 + 4 * T;
        float cv1 = cv0 + 32 * T;
        for (int r = 0; r < rows; r++) {
            if ((float) (r + 1) / rows > 0.88f) {
                break;
            }
            for (int edge = 0; edge <= COLS; edge += COLS) {
                int a = r * (COLS + 1) + edge;
                int b = a + COLS + 1;
                float sx = edge == 0 ? -rx : rx;
                float sz = edge == 0 ? -rz : rz;
                m.world(gx[a] + nx[a] * half, gy[a] + ny[a] * half, gz[a] + nz[a] * half, cu0, cv0, sx, 0, sz, -1, light);
                m.world(gx[b] + nx[b] * half, gy[b] + ny[b] * half, gz[b] + nz[b] * half, cu0, cv1, sx, 0, sz, -1, light);
                m.world(gx[b] - nx[b] * half, gy[b] - ny[b] * half, gz[b] - nz[b] * half, cu1, cv1, sx, 0, sz, -1, light);
                m.world(gx[a] - nx[a] * half, gy[a] - ny[a] * half, gz[a] - nz[a] * half, cu1, cv0, sx, 0, sz, -1, light);
            }
        }
        for (int c = 0; c < COLS; c++) {
            int a = c;
            int b = c + 1;
            m.world(gx[a] + nx[a] * half, gy[a], gz[a] + nz[a] * half, cu0, cv0, 0, 1, 0, -1, light);
            m.world(gx[b] + nx[b] * half, gy[b], gz[b] + nz[b] * half, cu0, cv1, 0, 1, 0, -1, light);
            m.world(gx[b] - nx[b] * half, gy[b], gz[b] - nz[b] * half, cu1, cv1, 0, 1, 0, -1, light);
            m.world(gx[a] - nx[a] * half, gy[a], gz[a] - nz[a] * half, cu1, cv0, 0, 1, 0, -1, light);
        }
    }

    private void face(DecorMesh m, int a, int b, int c, int d, float off, float ua, float va, float ub, float vb,
                      float uc, float vc, float ud, float vd, int light, int side) {
        vertex(m, a, off, ua, va, light, side);
        vertex(m, b, off, ub, vb, light, side);
        vertex(m, c, off, uc, vc, light, side);
        vertex(m, d, off, ud, vd, light, side);
    }

    private void vertex(DecorMesh m, int g, float off, float u, float v, int light, int side) {
        m.world(gx[g] + nx[g] * off, gy[g] + ny[g] * off, gz[g] + nz[g] * off, u, v, nx[g] * side, ny[g] * side,
                nz[g] * side, -1, light);
    }
}
