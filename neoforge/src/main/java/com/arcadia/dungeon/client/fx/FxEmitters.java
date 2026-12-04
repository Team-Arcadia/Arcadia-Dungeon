package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxEmitter;
import com.arcadia.dungeon.core.fx.FxImage;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxProp;
import net.minecraft.resources.ResourceLocation;

/**
 * Particules des émetteurs libres ({@link FxEmitter}) : lancées par {@link DataFx} depuis la forme de l'émetteur,
 * simulées au tick (gravité, frottement, rotation), dessinées par {@link FxMotifPass} avec leur image (case de
 * l'atlas ou motif peint, planche animée), leur taille, opacité et couleur sur la vie et leur mélange. Réserve fixe
 * de {@value #MAX} cases (la plus ancienne est remplacée), rien n'est alloué ; au-delà de {@value #FAR} blocs de la
 * caméra, rien n'est dessiné. Thread client seulement.
 */
final class FxEmitters {

    static final int MAX = 1024;
    private static final float FAR = 96;

    private static final double[] X = new double[MAX];
    private static final double[] Y = new double[MAX];
    private static final double[] Z = new double[MAX];
    private static final double[] PX = new double[MAX];
    private static final double[] PY = new double[MAX];
    private static final double[] PZ = new double[MAX];
    private static final float[] VX = new float[MAX];
    private static final float[] VY = new float[MAX];
    private static final float[] VZ = new float[MAX];
    private static final float[] AGE = new float[MAX];
    private static final float[] LIFE = new float[MAX];
    private static final float[] SIZE = new float[MAX];
    private static final float[] ANGLE = new float[MAX];
    private static final float[] SPIN = new float[MAX];
    private static final float[] GRAVITY = new float[MAX];
    private static final int[] COLOR = new int[MAX];
    private static final int[] FIRST = new int[MAX];
    private static final FxLayer[] LAYER = new FxLayer[MAX];
    private static final FxLibrary.Compiled[] SOURCE = new FxLibrary.Compiled[MAX];
    // Repère du lanceur au moment du lancer (direction du jet au sol).
    private static final float[] FX = new float[MAX];
    private static final float[] FZ = new float[MAX];

    private static int alive;
    private static int next;
    // Travail du lancer : direction tirée.
    private static float wx;
    private static float wy;
    private static float wz;

    private FxEmitters() {}

    static int count() {
        return alive;
    }

    static void clear() {
        for (int i = 0; i < MAX; i++) {
            LAYER[i] = null;
            SOURCE[i] = null;
        }
        alive = 0;
        next = 0;
    }

    /** Retire seulement les émetteurs sous la hauteur {@code y} (réserve de l'aperçu de l'Atelier). */
    static void clearBelow(double y) {
        for (int i = 0; i < MAX; i++) {
            if (LAYER[i] != null && Y[i] < y) {
                LAYER[i] = null;
                SOURCE[i] = null;
                alive--;
            }
        }
    }

    /**
     * Lance {@code count} particules du calque depuis la position déjà placée ({@link DataFxDraw#place}), au temps
     * {@code local} de l'exemplaire, de couleur {@code argb}. Tirages pris dans la graine : rien n'est alloué.
     */
    static void emit(FxInstance fx, FxLibrary.Compiled compiled, FxLayer layer, int count, float local, int argb,
                     long seed, int salt) {
        FxEmitter e = layer.emitterOrDefault();
        FxImage image = layer.imageOrDefault();
        float size = layer.prop(FxProp.SIZE, local) * DataFxDraw.fit;
        float height = layer.prop(FxProp.HEIGHT, local);
        float width = Math.max(0.02f, layer.prop(FxProp.WIDTH, local));
        // Repère : devant f, droite r, haut.
        float fx0 = fx.dx;
        float fz0 = fx.dz;
        float rx = -fx.dz;
        float rz = fx.dx;
        double pitch = Math.toRadians(e.pitch());
        double yaw = Math.toRadians(e.yaw());
        float h = (float) Math.cos(pitch);
        float dx = (float) (fx0 * Math.cos(yaw) + rx * Math.sin(yaw)) * h;
        float dy = (float) Math.sin(pitch);
        float dz = (float) (fz0 * Math.cos(yaw) + rz * Math.sin(yaw)) * h;
        double cosSpread = Math.cos(Math.toRadians(e.spread()));
        boolean cone = e.shape().equals("cone");
        for (int k = 0; k < count; k++) {
            int n = salt * 37 + k * 23;
            float u1 = FxDraw.unit(seed, n);
            float u2 = FxDraw.unit(seed, n + 1);
            float u3 = FxDraw.unit(seed, n + 2);
            // Position dans la forme et direction vers l'extérieur (ox, oy, oz).
            float ox = 0;
            float oy = 0;
            float oz = 0;
            float ax = 0;
            float ay = 0;
            float az = 0;
            switch (e.shape()) {
                case "line" -> {
                    float t = (u1 * 2 - 1) * size;
                    ax = rx * t;
                    az = rz * t;
                    ox = rx * Math.signum(t);
                    oz = rz * Math.signum(t);
                }
                case "circle", "disc" -> {
                    double a = u1 * Math.PI * 2;
                    float c = (float) Math.cos(a);
                    float s = (float) Math.sin(a);
                    float r = e.shape().equals("circle") ? size : (float) Math.sqrt(u2) * size;
                    ox = fx0 * c + rx * s;
                    oz = fz0 * c + rz * s;
                    ax = ox * r;
                    az = oz * r;
                }
                case "sphere" -> {
                    float y = u1 * 2 - 1;
                    float ring = (float) Math.sqrt(Math.max(0, 1 - y * y));
                    double a = u2 * Math.PI * 2;
                    ox = ring * (float) Math.cos(a);
                    oy = y;
                    oz = ring * (float) Math.sin(a);
                    float r = (float) Math.cbrt(u3) * size;
                    ax = ox * r;
                    ay = oy * r;
                    az = oz * r;
                }
                case "box" -> {
                    float a = (u1 * 2 - 1) * size;
                    float b = (u2 * 2 - 1) * size;
                    ax = fx0 * a + rx * b;
                    az = fz0 * a + rz * b;
                    ay = height > 0 ? u3 * height : (u3 * 2 - 1) * size;
                    float len = (float) Math.sqrt(ax * ax + az * az);
                    if (len > 1e-4f) {
                        ox = ax / len;
                        oz = az / len;
                    }
                }
                default -> {
                }
            }
            direction(dx, dy, dz, cosSpread, cone,
                    FxDraw.unit(seed, n + 3), FxDraw.unit(seed, n + 4));
            float out = e.outward();
            float vx = wx + (ox - wx) * out;
            float vy = wy + (oy - wy) * out;
            float vz = wz + (oz - wz) * out;
            float len = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (len < 1e-4f) {
                vx = wx;
                vy = wy;
                vz = wz;
                len = 1;
            }
            float speed = layer.params.speed() * (1 + e.speedVar() * (FxDraw.unit(seed, n + 5) * 2 - 1)) / len;
            float life = layer.params.life() * (1 + e.lifeVar() * (FxDraw.unit(seed, n + 6) * 2 - 1));
            float scale = 1 + e.sizeVar() * (FxDraw.unit(seed, n + 7) * 2 - 1);
            float spin = e.spin() * (1 + e.spinVar() * (FxDraw.unit(seed, n + 8) * 2 - 1));
            float angle = e.spinVar() > 0 || e.spin() != 0 ? FxDraw.unit(seed, n + 9) * 360 : 0;
            int first = image.random() ? (int) (FxDraw.unit(seed, n + 10) * image.frames())
                    : image.motif() < 0 && image.sprite().equals("glyph") ? (int) (FxDraw.unit(seed, n + 10) * 4) : 0;
            spawn(compiled, layer, DataFxDraw.px + ax, DataFxDraw.py + ay, DataFxDraw.pz + az, vx * speed,
                    vy * speed, vz * speed, life, width * scale, angle, spin, argb, first, fx0, fz0);
        }
    }

    /** Direction tirée autour de {@code d} : dans le cône de cosinus {@code cosMax}, ou sur son bord. */
    private static void direction(float dx, float dy, float dz, double cosMax, boolean edge, float u, float v) {
        double cos = edge ? cosMax : 1 - u * (1 - cosMax);
        double sin = Math.sqrt(Math.max(0, 1 - cos * cos));
        double phi = (edge ? u : v) * Math.PI * 2;
        // Base orthonormée autour de d.
        float tx;
        float ty;
        float tz;
        if (Math.abs(dy) < 0.9f) {
            tx = -dz;
            ty = 0;
            tz = dx;
        } else {
            tx = 0;
            ty = dz;
            tz = -dy;
        }
        float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
        tx /= tl;
        ty /= tl;
        tz /= tl;
        float bx = dy * tz - dz * ty;
        float by = dz * tx - dx * tz;
        float bz = dx * ty - dy * tx;
        float c = (float) (Math.cos(phi) * sin);
        float s = (float) (Math.sin(phi) * sin);
        wx = (float) (dx * cos) + tx * c + bx * s;
        wy = (float) (dy * cos) + ty * c + by * s;
        wz = (float) (dz * cos) + tz * c + bz * s;
    }

    private static void spawn(FxLibrary.Compiled source, FxLayer layer, double x, double y, double z, float vx,
                              float vy, float vz, float life, float size, float angle, float spin, int argb,
                              int first, float fx0, float fz0) {
        int i = next;
        next = (next + 1) % MAX;
        if (LAYER[i] == null) {
            alive++;
        }
        LAYER[i] = layer;
        SOURCE[i] = source;
        X[i] = PX[i] = x;
        Y[i] = PY[i] = y;
        Z[i] = PZ[i] = z;
        VX[i] = vx;
        VY[i] = vy;
        VZ[i] = vz;
        AGE[i] = 0;
        LIFE[i] = Math.max(1, life);
        SIZE[i] = size;
        ANGLE[i] = angle;
        SPIN[i] = spin;
        GRAVITY[i] = layer.params.gravity();
        COLOR[i] = argb;
        FIRST[i] = first;
        FX[i] = fx0;
        FZ[i] = fz0;
    }

    /** Un tick de simulation, {@code dt} &lt; 1 pendant un ralenti. */
    static void tick(float dt) {
        if (alive == 0) {
            return;
        }
        for (int i = 0; i < MAX; i++) {
            FxLayer layer = LAYER[i];
            if (layer == null) {
                continue;
            }
            AGE[i] += dt;
            if (AGE[i] >= LIFE[i]) {
                LAYER[i] = null;
                SOURCE[i] = null;
                alive--;
                continue;
            }
            PX[i] = X[i];
            PY[i] = Y[i];
            PZ[i] = Z[i];
            X[i] += VX[i] * dt;
            Y[i] += VY[i] * dt;
            Z[i] += VZ[i] * dt;
            float keep = 1 - layer.emitterOrDefault().drag();
            float drag = dt >= 1 ? keep : (float) Math.pow(keep, dt);
            VX[i] *= drag;
            VY[i] = VY[i] * drag - GRAVITY[i] * dt;
            VZ[i] *= drag;
        }
    }

    /** Note les quads des particules vivantes dans {@link FxMotifPass} (dessinés à son passage). */
    static void render(FxDraw draw, float partial, float timeScale) {
        if (alive == 0) {
            return;
        }
        double camX = draw.cameraX();
        double camY = draw.cameraY();
        double camZ = draw.cameraZ();
        float lx = draw.left().x;
        float ly = draw.left().y;
        float lz = draw.left().z;
        float upx = draw.up().x;
        float upy = draw.up().y;
        float upz = draw.up().z;
        float ap = partial * timeScale;
        for (int i = 0; i < MAX; i++) {
            FxLayer layer = LAYER[i];
            if (layer == null) {
                continue;
            }
            float x = (float) (PX[i] + (X[i] - PX[i]) * partial - camX);
            float y = (float) (PY[i] + (Y[i] - PY[i]) * partial - camY);
            float z = (float) (PZ[i] + (Z[i] - PZ[i]) * partial - camZ);
            if (x * x + y * y + z * z > FAR * FAR) {
                continue;
            }
            FxEmitter e = layer.emitterOrDefault();
            FxImage image = layer.imageOrDefault();
            float age = AGE[i] + ap;
            float t = Math.min(1, age / LIFE[i]);
            float fade = 1;
            if (e.fadeIn() > 0 && t < e.fadeIn()) {
                fade = t / e.fadeIn();
            }
            if (e.fadeOut() > 0 && t > 1 - e.fadeOut()) {
                fade = Math.min(fade, (1 - t) / e.fadeOut());
            }
            int argb = e.colorEnd() == 0 ? COLOR[i] : mix(COLOR[i], e.colorEnd(), t);
            argb = FxColors.withAlpha(argb, fade);
            if ((argb >>> 24) == 0) {
                continue;
            }
            float size = SIZE[i] * (1 + (e.sizeEnd() - 1) * t) * 0.5f;
            if (size <= 0.001f) {
                continue;
            }
            ResourceLocation texture;
            float u0;
            float v0;
            float du;
            float dv;
            if (image.motif() >= 0) {
                FxLibrary.Compiled source = SOURCE[i];
                texture = source == null ? null : source.motif(image.motif());
                if (texture == null) {
                    continue;
                }
                int f = image.frame(age, t, FIRST[i]);
                du = 1f / image.cols();
                dv = 1f / image.rows();
                u0 = (f % image.cols()) * du;
                v0 = (f / image.cols()) * dv;
            } else {
                texture = FxAtlas.TEXTURE;
                int cell = image.cell();
                u0 = FxAtlas.u0(cell);
                v0 = FxAtlas.v0(cell);
                du = FxAtlas.u1(cell) - u0;
                dv = FxAtlas.v1(cell) - v0;
                if (image.sprite().equals("glyph")) {
                    // Case de quatre runes : une par particule.
                    du /= 2;
                    dv /= 2;
                    u0 += (FIRST[i] & 1) * du;
                    v0 += (FIRST[i] >> 1 & 1) * dv;
                }
            }
            double rad = Math.toRadians(ANGLE[i] + SPIN[i] * age);
            float cos = (float) Math.cos(rad);
            float sin = (float) Math.sin(rad);
            switch (e.facing()) {
                case "velocity" -> {
                    float vx = VX[i];
                    float vy = VY[i];
                    float vz = VZ[i];
                    float speed = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
                    // Travers : vitesse × direction de la caméra.
                    float cx = vy * z - vz * y;
                    float cy = vz * x - vx * z;
                    float cz = vx * y - vy * x;
                    float cl = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                    if (speed > 1e-4f && cl > 1e-5f) {
                        float half = size + speed * e.stretch() * 0.5f;
                        float k = half / speed;
                        float w = size / cl;
                        FxMotifPass.add(texture, image.additive(), x, y, z, cx * w, cy * w, cz * w, vx * k, vy * k,
                                vz * k, u0, v0, u0 + du, v0 + dv, argb);
                        continue;
                    }
                    billboard(texture, image, x, y, z, -lx, -ly, -lz, upx, upy, upz, cos, sin, size, u0, v0, du, dv,
                            argb);
                }
                case "ground" -> {
                    float rx = -FZ[i];
                    float rz = FX[i];
                    billboard(texture, image, x, y + 0.02f, z, rx, 0, rz, -FX[i], 0, -FZ[i], cos, sin, size, u0, v0,
                            du, dv, argb);
                }
                default -> billboard(texture, image, x, y, z, -lx, -ly, -lz, upx, upy, upz, cos, sin, size, u0, v0,
                        du, dv, argb);
            }
        }
    }

    /** Quad tourné dans le plan (droite {@code r}, haut {@code h}), image à l'endroit. */
    private static void billboard(ResourceLocation texture, FxImage image, float x, float y, float z, float rx,
                                  float ry, float rz, float hx, float hy, float hz, float cos, float sin, float size,
                                  float u0, float v0, float du, float dv, int argb) {
        float ax = (rx * cos + hx * sin) * size;
        float ay = (ry * cos + hy * sin) * size;
        float az = (rz * cos + hz * sin) * size;
        float bx = (hx * cos - rx * sin) * size;
        float by = (hy * cos - ry * sin) * size;
        float bz = (hz * cos - rz * sin) * size;
        // b vers le bas : le haut de l'image (v0) reste en haut.
        FxMotifPass.add(texture, image.additive(), x, y, z, ax, ay, az, -bx, -by, -bz, u0, v0, u0 + du, v0 + dv,
                argb);
    }

    /** Mélange ARGB canal par canal. */
    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = a >>> shift & 0xFF;
            int cb = b >>> shift & 0xFF;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }
}
