package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxImage;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxProp;
import com.arcadia.dungeon.core.fx.FxShape;
import net.minecraft.resources.ResourceLocation;

/**
 * Formes en volume des effets en données ({@link FxShape}) : cube, cristal, anneau 3D, cylindre, cône, tornade, plan
 * croisé, répétés en cercle ou en ligne, tournés sur trois axes, qui jaillissent. Facettes ombrées (bord lumineux
 * face à l'œil, dessus plus clair) ; texture de l'atlas ou motif peint, répétée et qui défile, coupée là où elle se
 * répète. Sans image : lumière unie dans le lot additif. Champs de travail statiques (thread de rendu) : rien n'est
 * alloué par image.
 */
final class FxShapes {

    // Repère monde de la copie en cours : centre et axes locaux x, y, z (croissance comprise).
    private static double cx;
    private static double cy;
    private static double cz;
    private static final float[] AX = new float[9];
    // Coins monde d'une facette (a, b, c, d) et d'un morceau.
    private static final double[] W = new double[12];
    private static final double[] P = new double[12];
    private static final float[] CORNERS = new float[20];
    // Texture de la forme.
    private static boolean textured;
    private static boolean atlas;
    private static boolean additive;
    private static ResourceLocation texture;
    private static int cell;
    private static float tu0;
    private static float tv0;
    private static float tdu;
    private static float tdv;
    private static float offU;
    private static float offV;
    private static int argbBase;
    private static FxDraw out;
    /** Coins des six faces du cube (a, b en haut), demi-côtés unitaires. */
    private static final float[] CUBE = {
            1, 1, -1, 1, 1, 1, 1, -1, 1, 1, -1, -1,
            -1, 1, 1, -1, 1, -1, -1, -1, -1, -1, -1, 1,
            -1, 1, -1, 1, 1, -1, 1, 1, 1, -1, 1, 1,
            -1, -1, 1, 1, -1, 1, 1, -1, -1, -1, -1, -1,
            1, 1, 1, -1, 1, 1, -1, -1, 1, 1, -1, 1,
            -1, 1, -1, 1, 1, -1, 1, -1, -1, -1, -1, -1};

    private FxShapes() {}

    /**
     * Dessine toutes les copies d'un calque forme à {@code t} ticks de l'exemplaire. {@code (px, py, pz)} : position
     * du calque, {@code (hx, hz)} : son cap (regard du lanceur ou tangente de sa trajectoire).
     */
    static void draw(FxInstance fx, FxLibrary.Compiled compiled, FxLayer layer, float t, double px, double py,
                     double pz, float hx, float hz, int argb, FxDraw draw) {
        FxShape s = layer.shape;
        float size = layer.prop(FxProp.SIZE, t) * DataFxDraw.fit;
        float height = layer.prop(FxProp.HEIGHT, t);
        float r = size;
        float h = height != 0 ? Math.abs(height) / 2 : size;
        float tube = Math.max(0.02f, layer.prop(FxProp.WIDTH, t) / 2);
        texture(compiled, layer, t);
        offU = s.scrollU() * t / 20f;
        offV = s.scrollV() * t / 20f;
        argbBase = argb;
        out = draw;
        int n = Math.max(3, Math.round(s.sides() * Math.max(0.25f, Math.min(1, fx.lod))));
        float heading = layer.prop(FxProp.ROTATION, t);
        int count = s.count();
        for (int i = 0; i < count; i++) {
            float g = s.growth(t, layer.span(), i);
            if (g <= 1e-3f) {
                continue;
            }
            float around = 0;
            double ox = 0;
            double oz = 0;
            if (count > 1 && s.array.equals("circle")) {
                around = 360f * i / count;
                double a = Math.toRadians(around + heading);
                ox = Math.cos(a) * s.spacing();
                oz = Math.sin(a) * s.spacing();
            } else if (count > 1) {
                oz = s.spacing() * i;
            }
            // Décalage dans le repère du cap : x à droite (-hz, 0, hx), z devant (hx, 0, hz).
            cx = px - hz * ox + hx * oz;
            cy = py;
            cz = pz + hx * ox + hz * oz;
            axes(hx, hz, heading + around + s.spinY() * t, s.tiltX() + s.spinX() * t, s.tiltZ() + s.spinZ() * t,
                    g, AX, 0);
            form(s.form, n, s, r, h, tube, t);
        }
        out = null;
    }

    /** Texture en vigueur : aucune (lumière unie), case de l'atlas, ou image d'un motif peint à cet instant. */
    private static void texture(FxLibrary.Compiled compiled, FxLayer layer, float t) {
        FxImage img = layer.image;
        textured = img != null;
        if (!textured) {
            return;
        }
        additive = img.additive();
        if (img.motif() >= 0) {
            atlas = false;
            texture = compiled.motif(img.motif());
            int f = img.frame(t, t / Math.max(1, layer.span()), 0);
            tdu = 1f / img.cols();
            tdv = 1f / img.rows();
            tu0 = (f % img.cols()) * tdu;
            tv0 = (f / img.cols()) * tdv;
            textured = texture != null;
        } else {
            cell = img.cell();
            // L'atlas additif va dans le lot des effets (bloom) ; en mélange normal, par la passe des motifs.
            atlas = additive;
            texture = FxAtlas.TEXTURE;
            tu0 = FxAtlas.u0(cell);
            tv0 = FxAtlas.v0(cell);
            tdu = FxAtlas.u1(cell) - tu0;
            tdv = FxAtlas.v1(cell) - tv0;
        }
    }

    /**
     * Axes locaux x, y, z d'une copie (neuf nombres écrits dans {@code out} dès {@code o}) : roulis (z), tangage
     * (x), puis cap (y), dans le repère du cap, mis à l'échelle.
     */
    static void axes(float hx, float hz, float yaw, float pitch, float roll, float scale, float[] out, int o) {
        double y = Math.toRadians(yaw);
        double p = Math.toRadians(pitch);
        double q = Math.toRadians(roll);
        float cyw = (float) Math.cos(y);
        float syw = (float) Math.sin(y);
        float cp = (float) Math.cos(p);
        float sp = (float) Math.sin(p);
        float cr = (float) Math.cos(q);
        float sr = (float) Math.sin(q);
        for (int k = 0; k < 3; k++) {
            float x = k == 0 ? 1 : 0;
            float yy = k == 1 ? 1 : 0;
            float z = k == 2 ? 1 : 0;
            // Roulis autour de z.
            float x1 = x * cr - yy * sr;
            float y1 = x * sr + yy * cr;
            // Tangage autour de x.
            float y2 = y1 * cp - z * sp;
            float z2 = y1 * sp + z * cp;
            // Cap autour de y.
            float x3 = x1 * cyw + z2 * syw;
            float z3 = -x1 * syw + z2 * cyw;
            // Repère du cap : droite (-hz, 0, hx), haut, devant (hx, 0, hz).
            out[o + k * 3] = (-hz * x3 + hx * z3) * scale;
            out[o + k * 3 + 1] = y2 * scale;
            out[o + k * 3 + 2] = (hx * x3 + hz * z3) * scale;
        }
    }

    /** Coin {@code c} (0 à 3) de la facette, en coordonnées locales. */
    private static void at(int c, float x, float y, float z) {
        W[c * 3] = cx + AX[0] * x + AX[3] * y + AX[6] * z;
        W[c * 3 + 1] = cy + AX[1] * x + AX[4] * y + AX[7] * z;
        W[c * 3 + 2] = cz + AX[2] * x + AX[5] * y + AX[8] * z;
    }

    private static void form(String form, int n, FxShape s, float r, float h, float tube, float t) {
        float tu = s.tileU();
        float tv = s.tileV();
        switch (form) {
            case "cube" -> {
                // Six faces : coins a, b en haut (v croît vers le bas), u de a vers b.
                for (int f = 0; f < 6; f++) {
                    for (int c = 0; c < 4; c++) {
                        int o = f * 12 + c * 3;
                        at(c, CUBE[o] * r, CUBE[o + 1] * h, CUBE[o + 2] * r);
                    }
                    face(0, tu, 0, tv);
                }
            }
            case "crystal" -> {
                float girdle = h * 0.25f;
                for (int i = 0; i < n; i++) {
                    float c0 = cos(i, n);
                    float s0 = sin(i, n);
                    float c1 = cos(i + 1, n);
                    float s1 = sin(i + 1, n);
                    at(0, 0, h, 0);
                    at(1, 0, h, 0);
                    at(2, c1 * r, girdle, s1 * r);
                    at(3, c0 * r, girdle, s0 * r);
                    face(tu * i / n, tu * (i + 1) / n, 0, tv / 2);
                    at(0, c0 * r, girdle, s0 * r);
                    at(1, c1 * r, girdle, s1 * r);
                    at(2, 0, -h, 0);
                    at(3, 0, -h, 0);
                    face(tu * i / n, tu * (i + 1) / n, tv / 2, tv);
                }
            }
            case "torus" -> {
                int m = s.tube();
                for (int i = 0; i < n; i++) {
                    for (int j = 0; j < m; j++) {
                        torus(0, i, j, n, m, r, tube);
                        torus(1, i + 1, j, n, m, r, tube);
                        torus(2, i + 1, j + 1, n, m, r, tube);
                        torus(3, i, j + 1, n, m, r, tube);
                        face(tu * i / n, tu * (i + 1) / n, tv * j / m, tv * (j + 1) / m);
                    }
                }
            }
            case "cylinder", "cone" -> {
                boolean cone = form.equals("cone");
                for (int i = 0; i < n; i++) {
                    float c0 = cos(i, n);
                    float s0 = sin(i, n);
                    float c1 = cos(i + 1, n);
                    float s1 = sin(i + 1, n);
                    float top = cone ? 0 : r;
                    at(0, c0 * top, h, s0 * top);
                    at(1, c1 * top, h, s1 * top);
                    at(2, c1 * r, -h, s1 * r);
                    at(3, c0 * r, -h, s0 * r);
                    face(tu * i / n, tu * (i + 1) / n, 0, tv);
                }
            }
            case "tornado" -> {
                for (int k = 0; k < 4; k++) {
                    for (int i = 0; i < n; i++) {
                        tornado(0, k + 1, i, n, r, h, t);
                        tornado(1, k + 1, i + 1, n, r, h, t);
                        tornado(2, k, i + 1, n, r, h, t);
                        tornado(3, k, i, n, r, h, t);
                        face(tu * i / n, tu * (i + 1) / n, tv * (3 - k) / 4, tv * (4 - k) / 4);
                    }
                }
            }
            default -> {
                // Plan croisé : plans debout tournés de 180 / CROSS_PLANES degrés.
                for (int k = 0; k < FxShape.CROSS_PLANES; k++) {
                    float c = cos(k, 2 * FxShape.CROSS_PLANES);
                    float sn = sin(k, 2 * FxShape.CROSS_PLANES);
                    at(0, -c * r, h, -sn * r);
                    at(1, c * r, h, sn * r);
                    at(2, c * r, -h, sn * r);
                    at(3, -c * r, -h, -sn * r);
                    face(0, tu, 0, tv);
                }
            }
        }
    }

    private static float cos(int i, int n) {
        return (float) Math.cos(Math.PI * 2 * i / n);
    }

    private static float sin(int i, int n) {
        return (float) Math.sin(Math.PI * 2 * i / n);
    }

    private static void torus(int c, int i, int j, int n, int m, float r, float tube) {
        float ring = r + tube * cos(j, m);
        at(c, ring * cos(i, n), tube * sin(j, m), ring * sin(i, n));
    }

    /** Point de la tornade : entonnoir étroit en bas, étages tordus, centre qui ondule avec le temps. */
    private static void tornado(int c, int k, int i, int n, float r, float h, float t) {
        float f = k / 4f;
        float radius = r * (0.2f + 0.8f * (float) Math.pow(f, 1.4));
        double a = Math.PI * 2 * i / n + k * 0.55;
        float sway = r * 0.18f * f * (float) Math.sin(t * 0.25f + k * 1.3f);
        at(c, (float) Math.cos(a) * radius + sway, -h + 2 * h * f, (float) Math.sin(a) * radius);
    }

    /**
     * Facette des coins {@code W} : couleur ombrée, puis dessinée unie, ou texturée en morceaux coupés aux bords
     * de répétition (u de a vers b sur {@code [u0, u1]}, v de a vers d sur {@code [v0, v1]}, en répétitions).
     */
    private static void face(float u0, float u1, float v0, float v1) {
        int argb = shade();
        if ((argb >>> 24) == 0) {
            return;
        }
        if (!textured) {
            out.quad(W[0], W[1], W[2], W[3], W[4], W[5], W[6], W[7], W[8], W[9], W[10], W[11], FxAtlas.HALO, 0.5f,
                    0.5f, 0.5f, 0.5f, argb, 0);
            return;
        }
        float ua = u0 + offU;
        float ub = u1 + offU;
        float va = v0 + offV;
        float vb = v1 + offV;
        float spanU = ub - ua;
        float spanV = vb - va;
        int pieces = 0;
        for (float s = ua; s < ub - 1e-4f && pieces < 24; ) {
            float ku = (float) Math.floor(s + 1e-5f);
            float e = Math.min(ub, ku + 1);
            for (float q = va; q < vb - 1e-4f && pieces < 24; pieces++) {
                float kv = (float) Math.floor(q + 1e-5f);
                float f = Math.min(vb, kv + 1);
                piece((s - ua) / spanU, (e - ua) / spanU, (q - va) / spanV, (f - va) / spanV, s - ku, e - ku,
                        q - kv, f - kv, argb);
                q = f;
            }
            s = e;
        }
    }

    /** Morceau de facette : fractions de la facette, coordonnées dans une répétition de la texture. */
    private static void piece(float fu0, float fu1, float fv0, float fv1, float su0, float su1, float sv0, float sv1,
                              int argb) {
        lerp(0, fu0, fv0);
        lerp(1, fu1, fv0);
        lerp(2, fu1, fv1);
        lerp(3, fu0, fv1);
        if (atlas) {
            out.quad(P[0], P[1], P[2], P[3], P[4], P[5], P[6], P[7], P[8], P[9], P[10], P[11], cell, su0, su1, sv0,
                    sv1, argb, 0);
            return;
        }
        for (int c = 0; c < 4; c++) {
            CORNERS[c * 5] = (float) (P[c * 3] - out.cameraX());
            CORNERS[c * 5 + 1] = (float) (P[c * 3 + 1] - out.cameraY());
            CORNERS[c * 5 + 2] = (float) (P[c * 3 + 2] - out.cameraZ());
            CORNERS[c * 5 + 3] = tu0 + tdu * (c == 0 || c == 3 ? su0 : su1);
            CORNERS[c * 5 + 4] = tv0 + tdv * (c < 2 ? sv0 : sv1);
        }
        FxMotifPass.corners(texture, additive, CORNERS, argb);
    }

    /** Point de la facette aux fractions (u le long de a→b, v le long de a→d), bilinéaire. */
    private static void lerp(int c, float fu, float fv) {
        for (int k = 0; k < 3; k++) {
            double a = W[k];
            double b = W[3 + k];
            double cc = W[6 + k];
            double d = W[9 + k];
            double top = a + (b - a) * fu;
            double bottom = d + (cc - d) * fu;
            P[c * 3 + k] = top + (bottom - top) * fv;
        }
    }

    /**
     * Couleur ombrée de la facette : normale par les diagonales (facettes en pointe comprises), bord lumineux là où
     * la facette fuit le regard, dessus plus clair.
     */
    private static int shade() {
        double ex = W[6] - W[0];
        double ey = W[7] - W[1];
        double ez = W[8] - W[2];
        double fx = W[9] - W[3];
        double fy = W[10] - W[4];
        double fz = W[11] - W[5];
        double nx = ey * fz - ez * fy;
        double ny = ez * fx - ex * fz;
        double nz = ex * fy - ey * fx;
        double len = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (len < 1e-9) {
            return argbBase;
        }
        nx /= len;
        ny /= len;
        nz /= len;
        double mx = (W[0] + W[6]) / 2 - out.cameraX();
        double my = (W[1] + W[7]) / 2 - out.cameraY();
        double mz = (W[2] + W[8]) / 2 - out.cameraZ();
        double dist = Math.sqrt(mx * mx + my * my + mz * mz);
        double facing = dist < 1e-6 ? 1 : Math.abs(nx * mx + ny * my + nz * mz) / dist;
        double rim = 1 - facing;
        double light = textured ? 0.62 + 0.38 * rim + 0.12 * Math.abs(ny)
                : 0.22 + 0.6 * rim * rim + 0.25 * Math.max(0, ny);
        float k = (float) Math.min(1, light);
        int a = argbBase >>> 24;
        int rr = Math.round((argbBase >> 16 & 0xFF) * k);
        int gg = Math.round((argbBase >> 8 & 0xFF) * k);
        int bb = Math.round((argbBase & 0xFF) * k);
        // En mélange normal, l'ombre garde son opacité ; en lumière (additif), elle s'éteint.
        return a << 24 | rr << 16 | gg << 8 | bb;
    }
}
