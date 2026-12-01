package com.arcadia.dungeon.client.decor;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

import java.util.LinkedHashMap;

/**
 * Pièces pleines des décors, en vrai volume (pavés, prismes, tissu épais) : chaîne à maillons alternés et sa lanterne
 * ou son crochet, bannière qui flotte sous sa traverse de bronze, braises (petits cubes qui tournent), cristaux ambrés
 * du filon. Une seule texture ({@code textures/entity/decor/decor.png}, tools/models/generate_decor_textures.py), un
 * seul lot, tampons à nous ; repère local calculé à la main (aucune pile de poses, aucune allocation par image).
 */
final class DecorMesh {

    static final int CHAIN = 0;
    static final int BANNER = 1;
    static final int EMBERS = 2;
    static final int MIST = 3;
    static final int VEIN = 4;

    static final ResourceLocation TEXTURE = ArcadiaDungeon.id("textures/entity/decor/decor.png");
    private static final float T = 1 / 256f;
    // cases de matière (u0, v0) en pixels, 32 x 32
    static final int BRONZE = 0;
    static final int COPPER = 32;
    static final int IRON = 64;
    static final int CRYSTAL = 96;
    static final int CORE = 128;
    private static final int MIN_BLOCK_LIGHT = 9;

    private final MultiBufferSource.BufferSource buffers;
    private final RenderType type = RenderType.entityCutoutNoCull(TEXTURE);
    private VertexConsumer vc;
    private PoseStack.Pose pose;
    private Matrix4f mat;
    private ClientLevel level;
    private double camX;
    private double camY;
    private double camZ;
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();

    // repère local courant : origine (relative à la caméra) et axes
    private float ox, oy, oz, ax, ay, az, bx, by, bz, cx, cy, cz;
    private static final double[] END = new double[3];
    private final double[] seamX = new double[2];
    private final double[] seamY = new double[2];
    private final double[] seamZ = new double[2];
    private final DecorBanner banner = new DecorBanner();

    DecorMesh() {
        LinkedHashMap<RenderType, ByteBufferBuilder> fixed = new LinkedHashMap<>();
        fixed.put(type, new ByteBufferBuilder(1 << 17));
        buffers = MultiBufferSource.immediateWithBuffers(fixed, new ByteBufferBuilder(1 << 12));
    }

    void begin(PoseStack stack, ClientLevel level, double camX, double camY, double camZ) {
        this.pose = stack.last();
        this.mat = pose.pose();
        this.level = level;
        this.camX = camX;
        this.camY = camY;
        this.camZ = camZ;
        this.vc = buffers.getBuffer(type);
    }

    void end() {
        buffers.endBatch();
        vc = null;
        pose = null;
        level = null;
    }

    void draw(DecorClient.DecorStore s, int i, float time) {
        switch (s.kind[i]) {
            case CHAIN -> chain(s, i, time);
            case BANNER -> banner.draw(this, s, i, time);
            case EMBERS -> embers(s, i, time);
            case VEIN -> vein(s, i, time);
            default -> {
            }
        }
    }

    // ---------------------------------------------------------------- lumière

    int lightAt(double x, double y, double z) {
        probe.set(x, y, z);
        int world = LevelRenderer.getLightColor(level, probe);
        return LightTexture.pack(Math.max(LightTexture.block(world), MIN_BLOCK_LIGHT), LightTexture.sky(world));
    }

    // ---------------------------------------------------------------- chaîne

    /** Pas entre deux maillons. */
    static float pitch(float scale) {
        return 0.62f * scale;
    }

    /** Balancement lent de la chaîne : inclinaison (x, z) en radians. */
    static float swayX(DecorClient.DecorStore s, int i, float time) {
        return 0.035f * (float) Math.sin(time * 0.035 + seed(s, i));
    }

    static float swayZ(DecorClient.DecorStore s, int i, float time) {
        return 0.025f * (float) Math.sin(time * 0.027 + seed(s, i) * 1.7);
    }

    static float seed(DecorClient.DecorStore s, int i) {
        return (s.x0[i] * 73 + s.y0[i] * 31 + s.z0[i] * 17) % 628 / 100f;
    }

    /** Bout de la chaîne (monde) : où pend la lanterne. */
    static double[] chainEnd(DecorClient.DecorStore s, int i, float time) {
        float tx = swayX(s, i, time);
        float tz = swayZ(s, i, time);
        float len = s.length[i];
        END[0] = s.x0[i] + 0.5 + Math.sin(tx) * len;
        END[1] = s.y0[i] + 1 - Math.cos(tx) * Math.cos(tz) * len;
        END[2] = s.z0[i] + 0.5 + Math.sin(tz) * len;
        return END;
    }

    private void chain(DecorClient.DecorStore s, int i, float time) {
        float sc = s.scale[i];
        float len = s.length[i];
        double topX = s.x0[i] + 0.5;
        double topY = s.y0[i] + 1;
        double topZ = s.z0[i] + 0.5;
        int light = lightAt(topX, topY - len * 0.5, topZ);
        float tx = swayX(s, i, time);
        float tz = swayZ(s, i, time);
        // direction vers le bas, inclinée par le balancement
        float dx = (float) Math.sin(tx);
        float dz = (float) Math.sin(tz);
        float dy = -(float) (Math.cos(tx) * Math.cos(tz));
        float dl = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        dx /= dl;
        dy /= dl;
        dz /= dl;
        // platine de fixation au plafond
        frame(topX, topY, topZ, 1, 0, 0, 0, 1, 0, 0, 0, 1);
        box(0, -0.05f, 0, 0.6f * sc, 0.1f, 0.6f * sc, BRONZE, 0xFFC8A070, light);
        box(0, -0.16f, 0, 0.22f * sc, 0.14f, 0.22f * sc, BRONZE, 0xFFB08860, light);
        float pitch = pitch(sc);
        float link = 0.92f * sc;
        int links = Math.max(1, Math.round((len - 0.2f) / pitch));
        float bar = 0.14f * sc;
        float wide = 0.58f * sc;
        for (int k = 0; k < links; k++) {
            float along = 0.2f + k * pitch + link / 2;
            // axe long b = -d ; axe a alterné à 90 degrés, rendu perpendiculaire à b
            float rx = k % 2 == 0 ? 1 : 0;
            float rz = k % 2 == 0 ? 0 : 1;
            float bxl = -dx;
            float byl = -dy;
            float bzl = -dz;
            float dot = rx * bxl + rz * bzl;
            float axl = rx - dot * bxl;
            float ayl = -dot * byl;
            float azl = rz - dot * bzl;
            float an = (float) Math.sqrt(axl * axl + ayl * ayl + azl * azl);
            axl /= an;
            ayl /= an;
            azl /= an;
            float cxl = ayl * bzl - azl * byl;
            float cyl = azl * bxl - axl * bzl;
            float czl = axl * byl - ayl * bxl;
            frame(topX + dx * along, topY + dy * along, topZ + dz * along, axl, ayl, azl, bxl, byl, bzl, cxl, cyl, czl);
            int tint = 0xFFC4B6A2;
            float side = wide / 2 - bar / 2;
            float inner = link - bar * 2.2f;
            box(-side, 0, 0, bar, inner, bar, IRON, tint, light);
            box(side, 0, 0, bar, inner, bar, IRON, tint, light);
            box(0, link / 2 - bar / 2, 0, wide - bar * 1.6f, bar, bar, IRON, tint, light);
            box(0, -link / 2 + bar / 2, 0, wide - bar * 1.6f, bar, bar, IRON, tint, light);
            // arrondis aux quatre coins
            float cxo = side - bar * 0.35f;
            float cyo = link / 2 - bar * 0.85f;
            box(-cxo, cyo, 0, bar * 1.1f, bar * 1.1f, bar * 0.95f, IRON, tint, light);
            box(cxo, cyo, 0, bar * 1.1f, bar * 1.1f, bar * 0.95f, IRON, tint, light);
            box(-cxo, -cyo, 0, bar * 1.1f, bar * 1.1f, bar * 0.95f, IRON, tint, light);
            box(cxo, -cyo, 0, bar * 1.1f, bar * 1.1f, bar * 0.95f, IRON, tint, light);
        }
        float endAlong = 0.2f + links * pitch + 0.1f * sc;
        double ex = topX + dx * endAlong;
        double ey = topY + dy * endAlong;
        double ez = topZ + dz * endAlong;
        frame(ex, ey, ez, 1, 0, 0, 0, 1, 0, 0, 0, 1);
        if (s.variant[i] == 1) {
            lantern(sc, light);
        } else {
            hook(sc, light);
        }
    }

    private void lantern(float sc, int light) {
        int bronze = 0xFFD0A060;
        box(0, -0.06f * sc, 0, 0.16f * sc, 0.12f * sc, 0.16f * sc, BRONZE, bronze, light);
        box(0, -0.18f * sc, 0, 0.62f * sc, 0.1f * sc, 0.62f * sc, BRONZE, bronze, light);
        box(0, -0.12f * sc, 0, 0.36f * sc, 0.08f * sc, 0.36f * sc, BRONZE, bronze, light);
        float post = 0.07f * sc;
        float h = 0.62f * sc;
        float r = 0.26f * sc;
        for (int k = 0; k < 4; k++) {
            float px = (k & 1) == 0 ? -r : r;
            float pz = (k & 2) == 0 ? -r : r;
            box(px, -0.23f * sc - h / 2, pz, post, h, post, BRONZE, bronze, light);
        }
        box(0, -0.26f * sc - h, 0, 0.66f * sc, 0.1f * sc, 0.66f * sc, BRONZE, bronze, light);
        box(0, -0.34f * sc - h, 0, 0.3f * sc, 0.08f * sc, 0.3f * sc, BRONZE, bronze, light);
        // cœur d'ambre en pleine lumière, verre ambré autour
        box(0, -0.23f * sc - h / 2, 0, 0.24f * sc, 0.3f * sc, 0.24f * sc, CORE, 0xFFFFE0A0, LightTexture.FULL_BRIGHT);
        box(0, -0.23f * sc - h / 2, 0, 0.42f * sc, 0.5f * sc, 0.42f * sc, CRYSTAL, 0xFFFFB050, LightTexture.FULL_BRIGHT);
    }

    private void hook(float sc, int light) {
        int bronze = 0xFFC09060;
        float b = 0.11f * sc;
        box(0, -0.25f * sc, 0, b, 0.5f * sc, b, BRONZE, bronze, light);
        box(0.12f * sc, -0.5f * sc, 0, 0.34f * sc, b, b, BRONZE, bronze, light);
        box(0.27f * sc, -0.4f * sc, 0, b, 0.26f * sc, b, BRONZE, bronze, light);
        box(0.27f * sc, -0.24f * sc, 0, b * 0.7f, 0.12f * sc, b * 0.7f, BRONZE, bronze, light);
    }

    // ---------------------------------------------------------------- braises

    private void embers(DecorClient.DecorStore s, int i, float time) {
        int n = DecorGlow.emberCount(s, i);
        for (int k = 0; k < n; k++) {
            float life = DecorGlow.ember(s, i, k, time);
            if (life <= 0) {
                continue;
            }
            double[] e = DecorGlow.POS;
            float size = 0.11f * s.scale[i] * (1.2f - life);
            float spin = time * 0.15f + k * 1.3f;
            float cs = (float) Math.cos(spin);
            float sn = (float) Math.sin(spin);
            float ct = (float) Math.cos(spin * 0.7f);
            float st = (float) Math.sin(spin * 0.7f);
            frame(e[0], e[1], e[2], cs, 0, sn, -sn * st, ct, cs * st, -sn * ct, -st, cs * ct);
            int color = life < 0.45f ? 0xFFFFC060 : life < 0.75f ? 0xFFFF8030 : 0xFFB04020;
            box(0, 0, 0, size, size, size, CORE, color, LightTexture.FULL_BRIGHT);
        }
    }

    // ---------------------------------------------------------------- filon

    /** Respiration du filon (0,7 à 1), vague qui le parcourt. */
    static float pulse(float time, float phase) {
        return 0.55f + 0.45f * (0.5f + 0.5f * (float) Math.sin(time * 0.055 - phase));
    }

    private void vein(DecorClient.DecorStore s, int i, float time) {
        int sites = DecorGlow.veinSites(s, i);
        float sc = s.scale[i];
        int nx = s.nx(i);
        int nz = s.nz(i);
        // axe droit le long de la paroi
        float rx = nz;
        float rz = -nx;
        for (int k = 0; k < sites; k++) {
            DecorGlow.veinSite(s, i, k);
            double[] b = DecorGlow.POS;
            float pulse = pulse(time, k * 0.8f);
            int g = (int) (150 + 105 * pulse);
            int tint = 0xFF000000 | 255 << 16 | g << 8 | (int) (60 + 60 * pulse);
            double sx = b[0];
            double sy = b[1];
            double sz = b[2];
            int vein = k & 1;
            if (k > 1) {
                // veine lumineuse en relief qui relie les grappes voisines le long de la paroi
                float dx = (float) (sx - seamX[vein]);
                float dy = (float) (sy - seamY[vein]);
                float dz = (float) (sz - seamZ[vein]);
                float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d > 0.05f && d < 2.2f * sc) {
                    float ux = dx / d;
                    float uy = dy / d;
                    float uz = dz / d;
                    frame((sx + seamX[vein]) / 2 + nx * 0.03, (sy + seamY[vein]) / 2, (sz + seamZ[vein]) / 2 + nz * 0.03,
                            nx, 0, nz,
                            ux, uy, uz, uy * nz, uz * nx - ux * nz, -uy * nx);
                    box(0, 0, 0, 0.05f, d + 0.04f, 0.05f + 0.03f * pulse, CORE, tint, LightTexture.FULL_BRIGHT);
                }
            }
            seamX[vein] = sx;
            seamY[vein] = sy;
            seamZ[vein] = sz;
            // gangue de roche sombre au pied de la grappe
            frame(b[0], b[1], b[2], rx, 0, rz, 0, 1, 0, nx, 0, nz);
            int light = lightAt(b[0] + nx * 0.5, b[1], b[2] + nz * 0.5);
            box(0, 0, 0.04f, 0.5f * sc, 0.34f * sc, 0.1f, IRON, 0xFF5A5450, light);
            for (int c = 0; c < 3; c++) {
                float h1 = DecorGlow.hash(k * 7 + c * 3 + 1);
                float h2 = DecorGlow.hash(k * 11 + c * 5 + 2);
                float h3 = DecorGlow.hash(k * 13 + c * 7 + 3);
                float tilt = (h1 - 0.5f) * 1.1f;
                float tiltV = (h2 - 0.5f) * 0.9f;
                // axe du cristal : normale inclinée vers la droite et le haut
                float kx = nx + rx * tilt;
                float ky = tiltV;
                float kz = nz + rz * tilt;
                float kl = (float) Math.sqrt(kx * kx + ky * ky + kz * kz);
                float len = (0.28f + 0.5f * h3) * sc * (c == 0 ? 1.25f : 0.85f);
                float rad = (0.06f + 0.05f * h2) * sc * (c == 0 ? 1.3f : 1f);
                double px = b[0] + rx * (h1 - 0.5f) * 0.3f * sc;
                double py = b[1] + (h3 - 0.5f) * 0.22f * sc;
                double pz = b[2] + rz * (h1 - 0.5f) * 0.3f * sc;
                crystal(px, py, pz, kx / kl, ky / kl, kz / kl, len, rad, tint);
            }
        }
    }

    /** Prisme à quatre pans et pointe pyramidale, posé en {@code (x, y, z)} le long de l'axe {@code k}. */
    private void crystal(double x, double y, double z, float kx, float ky, float kz, float len, float rad, int tint) {
        // repère : b = axe, a et c perpendiculaires
        float axl = Math.abs(ky) < 0.9f ? -kz : 1;
        float ayl = 0;
        float azl = Math.abs(ky) < 0.9f ? kx : 0;
        float an = (float) Math.sqrt(axl * axl + azl * azl);
        axl /= an;
        azl /= an;
        float cxl = ayl * kz - azl * ky;
        float cyl = azl * kx - axl * kz;
        float czl = axl * ky - ayl * kx;
        frame(x, y, z, axl, ayl, azl, kx, ky, kz, cxl, cyl, czl);
        float body = len * 0.72f;
        int light = LightTexture.FULL_BRIGHT;
        // quatre pans
        for (int f = 0; f < 4; f++) {
            float a0 = (float) (Math.PI / 2 * f);
            float a1 = a0 + (float) (Math.PI / 2);
            float x0 = (float) Math.cos(a0) * rad;
            float z0 = (float) Math.sin(a0) * rad;
            float x1 = (float) Math.cos(a1) * rad;
            float z1 = (float) Math.sin(a1) * rad;
            float mx = (x0 + x1) / 2;
            float mz = (z0 + z1) / 2;
            float ml = (float) Math.sqrt(mx * mx + mz * mz);
            quad(x0, -0.05f, z0, x0, body, z0, x1, body, z1, x1, -0.05f, z1, mx / ml, 0.15f, mz / ml,
                    CRYSTAL, tint, light);
            // pointe
            quad(x0, body, z0, 0, len, 0, 0, len, 0, x1, body, z1, mx / ml, 0.6f, mz / ml, CORE, tint, light);
        }
    }

    // ---------------------------------------------------------------- primitives

    void frame(double x, double y, double z, float ax, float ay, float az, float bx, float by, float bz, float cx,
               float cy, float cz) {
        this.ox = (float) (x - camX);
        this.oy = (float) (y - camY);
        this.oz = (float) (z - camZ);
        this.ax = ax;
        this.ay = ay;
        this.az = az;
        this.bx = bx;
        this.by = by;
        this.bz = bz;
        this.cx = cx;
        this.cy = cy;
        this.cz = cz;
    }

    /** Pavé centré en {@code (x, y, z)} du repère, tailles le long des axes a, b, c, case de matière {@code cell}. */
    void box(float x, float y, float z, float sx, float sy, float sz, int cell, int argb, int light) {
        float hx = sx / 2;
        float hy = sy / 2;
        float hz = sz / 2;
        // dessus, dessous
        quad(x - hx, y + hy, z - hz, x - hx, y + hy, z + hz, x + hx, y + hy, z + hz, x + hx, y + hy, z - hz, 0, 1, 0,
                cell, argb, light);
        quad(x - hx, y - hy, z + hz, x - hx, y - hy, z - hz, x + hx, y - hy, z - hz, x + hx, y - hy, z + hz, 0, -1, 0,
                cell, argb, light);
        quad(x + hx, y + hy, z - hz, x + hx, y - hy, z - hz, x - hx, y - hy, z - hz, x - hx, y + hy, z - hz, 0, 0, -1,
                cell, argb, light);
        quad(x - hx, y + hy, z + hz, x - hx, y - hy, z + hz, x + hx, y - hy, z + hz, x + hx, y + hy, z + hz, 0, 0, 1,
                cell, argb, light);
        quad(x - hx, y + hy, z - hz, x - hx, y - hy, z - hz, x - hx, y - hy, z + hz, x - hx, y + hy, z + hz, -1, 0, 0,
                cell, argb, light);
        quad(x + hx, y + hy, z + hz, x + hx, y - hy, z + hz, x + hx, y - hy, z - hz, x + hx, y + hy, z - hz, 1, 0, 0,
                cell, argb, light);
    }

    /** Quad du repère local (sens a, b, c), normale locale, case de matière. */
    void quad(float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3,
              float y3, float z3, float nx, float ny, float nz, int cell, int argb, int light) {
        float u0 = cell * T;
        float u1 = (cell + 32) * T;
        float v0 = 128 * T;
        float v1 = 160 * T;
        float wx = ax * nx + bx * ny + cx * nz;
        float wy = ay * nx + by * ny + cy * nz;
        float wz = az * nx + bz * ny + cz * nz;
        local(x0, y0, z0, u0, v0, wx, wy, wz, argb, light);
        local(x1, y1, z1, u0, v1, wx, wy, wz, argb, light);
        local(x2, y2, z2, u1, v1, wx, wy, wz, argb, light);
        local(x3, y3, z3, u1, v0, wx, wy, wz, argb, light);
    }

    private void local(float x, float y, float z, float u, float v, float nx, float ny, float nz, int argb, int light) {
        world(ox + ax * x + bx * y + cx * z, oy + ay * x + by * y + cy * z, oz + az * x + bz * y + cz * z, u, v, nx, ny,
                nz, argb, light);
    }

    /** Sommet en coordonnées relatives à la caméra. */
    void world(float x, float y, float z, float u, float v, float nx, float ny, float nz, int argb, int light) {
        vc.addVertex(mat, x, y, z).setColor(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }

    float camX() {
        return (float) camX;
    }

    float camY() {
        return (float) camY;
    }

    float camZ() {
        return (float) camZ;
    }
}
