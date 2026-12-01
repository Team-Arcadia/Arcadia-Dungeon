package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxSphere;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Lumières des têtes de sceptre dans le repère de l'objet (unités : pixels du modèle) : sprites tournés vers le point
 * de vue (et non seulement parallèles à l'écran : jamais vus par la tranche, en 1re comme en 3e personne), sphère en
 * volume (géométrie {@link FxSphere} en cache, fresnel), sprites posés dans un plan, rubans tournés vers la caméra
 * autour de leur axe, quadrilatères pleins (voile). Cases de l'atlas {@link FxAtlas}, pleine lumière, rien d'alloué.
 * La caméra est ramenée dans le repère courant par l'inverse de la pose (elle est à l'origine de la pose en main, au
 * sol et en 1re personne) ; l'axe haut de l'écran vient de {@link ScepterItemRenderer}. Vue orthographique
 * (interface) : axes fixes de l'écran.
 */
final class ScepterGlow {

    static final RenderType TYPE = RenderType.entityTranslucentEmissive(FxAtlas.TEXTURE);
    private static final float GRID = 4;

    private static final Matrix4f INV = new Matrix4f();
    private static final Vector3f P = new Vector3f();
    private static VertexConsumer vc;
    private static PoseStack.Pose pose;
    /** Vue orthographique (interface, vitrine à plat) : sprites parallèles à l'écran. */
    static boolean ortho;
    /** Position de la caméra dans le repère courant. */
    private static float camX;
    private static float camY;
    private static float camZ;
    /** Repère du sprite courant (gauche, haut, vers la caméra). */
    private static float fx;
    private static float fy;
    private static float fz;
    private static float gx;
    private static float gy;
    private static float gz;
    private static float hx;
    private static float hy;
    private static float hz;
    /** Axes de l'écran (gauche, haut) dans le repère courant, unitaires. */
    static float lx;
    static float ly;
    static float lz;
    static float ux;
    static float uy = 1;
    static float uz;
    /** Vers l'observateur (haut × gauche) : petits décalages qui fixent l'ordre des lueurs superposées. */
    static float tx;
    static float ty;
    static float tz = 1;

    private ScepterGlow() {}

    static void begin(PoseStack.Pose current, MultiBufferSource buffers) {
        pose = current;
        vc = buffers.getBuffer(TYPE);
        tx = uy * lz - uz * ly;
        ty = uz * lx - ux * lz;
        tz = ux * ly - uy * lx;
        if (!ortho) {
            current.pose().invert(INV);
            INV.transformPosition(P.set(0, 0, 0));
            camX = P.x;
            camY = P.y;
            camZ = P.z;
        }
    }

    /** Repère tourné vers la caméra au point {@code (x, y, z)} (dans {@code f}, {@code g}, {@code h}). */
    private static void face(float x, float y, float z) {
        fx = lx;
        fy = ly;
        fz = lz;
        gx = ux;
        gy = uy;
        gz = uz;
        hx = tx;
        hy = ty;
        hz = tz;
        if (ortho) {
            return;
        }
        float dx = camX - x;
        float dy = camY - y;
        float dz = camZ - z;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-4f) {
            return;
        }
        dx /= len;
        dy /= len;
        dz /= len;
        // Gauche = vers la caméra x haut de l'écran ; haut = gauche x vers la caméra.
        float ax = dy * uz - dz * uy;
        float ay = dz * ux - dx * uz;
        float az = dx * uy - dy * ux;
        float al = Mth.sqrt(ax * ax + ay * ay + az * az);
        if (al < 1e-3f) {
            return;
        }
        fx = ax / al;
        fy = ay / al;
        fz = az / al;
        gx = fy * dz - fz * dy;
        gy = fz * dx - fx * dz;
        gz = fx * dy - fy * dx;
        hx = dx;
        hy = dy;
        hz = dz;
    }

    /** Sprite face à la caméra avancé de {@code depth} vers l'observateur. */
    static void front(float x, float y, float z, float depth, float w, float h, float rot, int cell, int argb) {
        face(x, y, z);
        billboard(x + hx * depth, y + hy * depth, z + hz * depth, w, h, rot, cell, argb);
    }

    /**
     * Sphère en volume de rayon {@code r} : coque fresnel ({@code rim} au bord, {@code core} face à l'observateur),
     * lisible sous tous les angles (96 quads).
     */
    static void sphere(float x, float y, float z, float r, int rim, int core) {
        if (r <= 0 || ((rim | core) >>> 24) == 0) {
            return;
        }
        float[] n = FxSphere.N;
        for (int o = 0; o < n.length; o += 3) {
            float px = x + n[o] * r;
            float py = y + n[o + 1] * r;
            float pz = z + n[o + 2] * r;
            float facing;
            if (ortho) {
                facing = n[o] * tx + n[o + 1] * ty + n[o + 2] * tz;
            } else {
                float dx = camX - px;
                float dy = camY - py;
                float dz = camZ - pz;
                float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                facing = len < 1e-4f ? 1 : (n[o] * dx + n[o + 1] * dy + n[o + 2] * dz) / len;
            }
            vertex(px, py, pz, 0.125f, 0.125f, blend(core, rim, FxSphere.rim(facing)));
        }
    }

    /**
     * Ruban de {@code (x0, y0, z0)} à {@code (x1, y1, z1)} tourné vers la caméra autour de son axe (liseré, bord
     * lumineux), profil doux de la case halo en travers.
     */
    static void strip(float x0, float y0, float z0, float x1, float y1, float z1, float width, int argb) {
        if ((argb >>> 24) == 0) {
            return;
        }
        float dx = x1 - x0;
        float dy = y1 - y0;
        float dz = z1 - z0;
        face((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2);
        float sx = dy * hz - dz * hy;
        float sy = dz * hx - dx * hz;
        float sz = dx * hy - dy * hx;
        float len = Mth.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1e-5f) {
            return;
        }
        float k = width / 2 / len;
        sx *= k;
        sy *= k;
        sz *= k;
        vertex(x0 - sx, y0 - sy, z0 - sz, 0.002f, 0.125f, argb);
        vertex(x0 + sx, y0 + sy, z0 + sz, 0.248f, 0.125f, argb);
        vertex(x1 + sx, y1 + sy, z1 + sz, 0.248f, 0.125f, argb);
        vertex(x1 - sx, y1 - sy, z1 - sz, 0.002f, 0.125f, argb);
    }

    /** |cos| entre la normale {@code n} (unitaire) d'un plan au point donné et la direction de la caméra (1 : de face). */
    static float facing(float x, float y, float z, float nx, float ny, float nz) {
        face(x, y, z);
        return Math.abs(nx * hx + ny * hy + nz * hz);
    }

    /** Mélange ARGB (alpha compris) de {@code a} vers {@code b}. */
    private static int blend(int a, int b, float t) {
        float k = Mth.clamp(t, 0, 1);
        int al = Math.round(Mth.lerp(k, a >>> 24, b >>> 24));
        return al << 24 | mix(a, b, k);
    }

    /** Sprite face à la caméra centré en {@code (x, y, z)}, largeur {@code w}, hauteur {@code h}, tourné de {@code rot}. */
    static void billboard(float x, float y, float z, float w, float h, float rot, int cell, int argb) {
        if ((argb >>> 24) == 0 || w <= 0) {
            return;
        }
        face(x, y, z);
        float c = Mth.cos(rot);
        float s = Mth.sin(rot);
        float ax = (fx * c + gx * s) * w / 2;
        float ay = (fy * c + gy * s) * w / 2;
        float az = (fz * c + gz * s) * w / 2;
        float bx = (gx * c - fx * s) * h / 2;
        float by = (gy * c - fy * s) * h / 2;
        float bz = (gz * c - fz * s) * h / 2;
        spriteQuad(x, y, z, ax, ay, az, bx, by, bz, cell, argb);
    }

    /** Sprite posé dans le plan des demi-axes {@code a} et {@code b} (sans élimination des faces arrière). */
    static void planar(float x, float y, float z, float ax, float ay, float az, float bx, float by, float bz, int cell,
                       int argb) {
        if ((argb >>> 24) == 0) {
            return;
        }
        spriteQuad(x, y, z, ax, ay, az, bx, by, bz, cell, argb);
    }

    private static void spriteQuad(float x, float y, float z, float ax, float ay, float az, float bx, float by,
                                   float bz, int cell, int argb) {
        float u0 = (cell % 4) / GRID + 0.002f;
        float u1 = (cell % 4 + 1) / GRID - 0.002f;
        float v0 = (cell / 4) / GRID + 0.002f;
        float v1 = (cell / 4 + 1) / GRID - 0.002f;
        vertex(x - ax - bx, y - ay - by, z - az - bz, u0, v1, argb);
        vertex(x + ax - bx, y + ay - by, z + az - bz, u1, v1, argb);
        vertex(x + ax + bx, y + ay + by, z + az + bz, u1, v0, argb);
        vertex(x - ax + bx, y - ay + by, z - az + bz, u0, v0, argb);
    }

    /** Quadrilatère plein (cœur uni de la case halo), visible des deux côtés. */
    static void flat(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz,
                     float dx, float dy, float dz, int argb) {
        if ((argb >>> 24) == 0) {
            return;
        }
        float u = 0.125f;
        float v = 0.125f;
        vertex(ax, ay, az, u, v, argb);
        vertex(bx, by, bz, u, v, argb);
        vertex(cx, cy, cz, u, v, argb);
        vertex(dx, dy, dz, u, v, argb);
    }

    private static void vertex(float x, float y, float z, float u, float v, int argb) {
        vc.addVertex(pose, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }

    /** Couleur {@code rgb} à l'opacité {@code a} (bornée). */
    static int alpha(int rgb, float a) {
        return Math.round(255 * Mth.clamp(a, 0, 1)) << 24 | (rgb & 0xFFFFFF);
    }

    /** Mélange de deux couleurs (canaux RVB). */
    static int mix(int a, int b, float t) {
        float k = Mth.clamp(t, 0, 1);
        int r = Math.round(Mth.lerp(k, a >> 16 & 255, b >> 16 & 255));
        int g = Math.round(Mth.lerp(k, a >> 8 & 255, b >> 8 & 255));
        int bl = Math.round(Mth.lerp(k, a & 255, b & 255));
        return r << 16 | g << 8 | bl;
    }
}
