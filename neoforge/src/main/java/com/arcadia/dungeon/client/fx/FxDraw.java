package com.arcadia.dungeon.client.fx;

import com.mojang.blaze3d.vertex.BufferBuilder;
import org.joml.Vector3f;

/**
 * Primitives d'effets, toutes en quads, coordonnées monde (la caméra est retirée ici). Deux familles :
 * cases de l'atlas (avec cœur blanchi) et motifs procéduraux du shader {@code fx} (flammes, arcs, boucliers,
 * cercles tracés, ondes, faisceaux). Les uv codent le motif : {@code u = local + 2 * mode},
 * {@code v = local + 2 * code}. Sans le shader, chaque motif retombe sur une case de l'atlas.
 * Aucune allocation : vecteurs de travail en champs. Mélange additif : le noir n'ajoute rien.
 */
public final class FxDraw {

    /** Plafond de segments d'un éclair ou d'une traînée. */
    public static final int MAX_SEGMENTS = 32;
    /** Plafond de quads par image, tous effets et particules confondus. */
    public static final int MAX_QUADS = 8192;

    // Motifs procéduraux (voir fx.fsh).
    public static final int FLAME = 1;
    public static final int ELECTRIC = 2;
    public static final int SHIELD_SACRED = 3;
    public static final int SHIELD_HEX = 4;
    public static final int CIRCLE_MAGE = 5;
    public static final int CIRCLE_GUARDIAN = 6;
    public static final int CIRCLE_ENGINEER = 7;
    public static final int SHOCKWAVE = 8;
    public static final int BEAM = 9;

    private BufferBuilder buffer;
    private boolean procedural;
    private double camX;
    private double camY;
    private double camZ;
    private final Vector3f left = new Vector3f();
    private final Vector3f up = new Vector3f();
    private int quads;
    // Repère d'un quad orienté et côtés des rubans (travail).
    private float ax;
    private float ay;
    private float az;
    private float bx;
    private float by;
    private float bz;
    private final FxDrawShapes shapes = new FxDrawShapes(this);

    void begin(BufferBuilder buffer, boolean procedural, double camX, double camY, double camZ, Vector3f cameraLeft,
               Vector3f cameraUp) {
        this.buffer = buffer;
        this.procedural = procedural;
        this.camX = camX;
        this.camY = camY;
        this.camZ = camZ;
        this.left.set(cameraLeft);
        this.up.set(cameraUp);
        this.quads = 0;
    }

    void end() {
        buffer = null;
    }

    int quads() {
        return quads;
    }

    Vector3f left() {
        return left;
    }

    Vector3f up() {
        return up;
    }

    boolean procedural() {
        return procedural;
    }

    public double cameraX() {
        return camX;
    }

    public double cameraY() {
        return camY;
    }

    public double cameraZ() {
        return camZ;
    }

    /** Distance au carré entre un point et la caméra. */
    public double cameraDistanceSqr(double x, double y, double z) {
        double dx = x - camX;
        double dy = y - camY;
        double dz = z - camZ;
        return dx * dx + dy * dy + dz * dz;
    }

    // ---------------------------------------------------------------- sprites face à la caméra

    /** Case de l'atlas face à la caméra ; {@code core} 0 à 1 : part de blanc au cœur. */
    public void sprite(double x, double y, double z, float size, float rotation, int cell, int argb, float core) {
        if (alphaZero(argb) || !room()) {
            return;
        }
        float h = size / 2;
        float cos = (float) Math.cos(rotation) * h;
        float sin = (float) Math.sin(rotation) * h;
        float px = left.x * cos + up.x * sin;
        float py = left.y * cos + up.y * sin;
        float pz = left.z * cos + up.z * sin;
        float qx = up.x * cos - left.x * sin;
        float qy = up.y * cos - left.y * sin;
        float qz = up.z * cos - left.z * sin;
        float cx = (float) (x - camX);
        float cy = (float) (y - camY);
        float cz = (float) (z - camZ);
        float c = code(core);
        float u0 = FxAtlas.u0(cell);
        float u1 = FxAtlas.u1(cell);
        float v0 = FxAtlas.v0(cell) + c;
        float v1 = FxAtlas.v1(cell) + c;
        vertex(cx - px - qx, cy - py - qy, cz - pz - qz, u1, v1, argb);
        vertex(cx - px + qx, cy - py + qy, cz - pz + qz, u1, v0, argb);
        vertex(cx + px + qx, cy + py + qy, cz + pz + qz, u0, v0, argb);
        vertex(cx + px - qx, cy + py - qy, cz + pz - qz, u0, v1, argb);
    }

    /** Sprite sans cœur blanc (compatibilité). */
    public void billboard(double x, double y, double z, float size, float rotation, int cell, int argb) {
        sprite(x, y, z, size, rotation, cell, argb, 0);
    }

    /** Halo lumineux doux à cœur blanc. */
    public void halo(double x, double y, double z, float size, int argb) {
        sprite(x, y, z, size, 0, FxAtlas.HALO, argb, 0.45f);
    }

    /** Éclat lumineux en étoile (cœur blanc) et reflet horizontal. */
    public void flare(double x, double y, double z, float size, float rotation, int argb) {
        sprite(x, y, z, size, rotation, FxAtlas.STAR, argb, 0.9f);
        sprite(x, y, z, size * 2.2f, 0, FxAtlas.FLARE, FxColors.withAlpha(argb, 0.7f), 0.6f);
        sprite(x, y, z, size * 0.9f, 0, FxAtlas.HALO, FxColors.withAlpha(argb, 0.8f), 0.7f);
    }

    /** Une des quatre runes de l'atlas, face à la caméra. */
    public void glyph(double x, double y, double z, float size, int glyph, int argb) {
        shapes.glyph(x, y, z, size, glyph, argb);
    }

    /**
     * Bouclier en bulle (fresnel au bord) face à la caméra ; {@code ripple} 0 à 1 : onde qui traverse.
     * {@code hex} : motif hexagonal (Ingénieur), sinon rayons sacrés (Gardien).
     */
    public void shield(double x, double y, double z, float radius, boolean hex, float ripple, int argb) {
        shapes.shield(x, y, z, radius, hex, ripple, argb);
    }

    /** Onde de choc épaisse face à la caméra (explosion en l'air). */
    public void shockSphere(double x, double y, double z, float radius, int argb, long seed) {
        shapes.shockSphere(x, y, z, radius, argb, seed);
    }

    // ---------------------------------------------------------------- quads à plat et orientés

    /** Quad horizontal d'une case de l'atlas, centré, tourné de {@code rotation} radians. */
    public void ground(double x, double y, double z, float radius, float rotation, int cell, int argb) {
        groundCore(x, y, z, radius, rotation, cell, argb, 0);
    }

    public void groundCore(double x, double y, double z, float radius, float rotation, int cell, int argb, float core) {
        disc(x, y, z, 0, 1, 0, radius, rotation, cell, argb, core);
    }

    /** Quad orienté de normale {@code (nx, ny, nz)} (une case de l'atlas) ; vu de profil, tranche ({@link FxVolume}). */
    public void disc(double x, double y, double z, float nx, float ny, float nz, float radius, float rotation, int cell,
                     int argb, float core) {
        basis(nx, ny, nz, rotation);
        float c = code(core);
        float u0 = FxAtlas.u0(cell);
        float v0 = FxAtlas.v0(cell) + c;
        float u1 = FxAtlas.u1(cell);
        float v1 = FxAtlas.v1(cell) + c;
        orientedQuad(x, y, z, radius, u0, v0, u1, v1, argb);
        FxVolume.edge(this, x, y, z, nx, ny, nz, radius, u0, v0, u1, v1, argb);
    }

    /**
     * Cercle magique tracé progressivement ({@code progress} 0 à 1), de normale donnée. Style : {@link #CIRCLE_MAGE},
     * {@link #CIRCLE_GUARDIAN} ou {@link #CIRCLE_ENGINEER} ; {@code variant} 0..3 change les runes.
     */
    public void circle(double x, double y, double z, float nx, float ny, float nz, float radius, float rotation,
                       int style, int variant, float progress, int argb) {
        if (!procedural) {
            int cell = style == CIRCLE_GUARDIAN ? FxAtlas.SACRED : style == CIRCLE_ENGINEER ? FxAtlas.GEAR : FxAtlas.RUNES;
            disc(x, y, z, nx, ny, nz, radius, rotation, cell, FxColors.withAlpha(argb, progress), 0.3f);
            return;
        }
        basis(nx, ny, nz, rotation);
        float u = 2f * style;
        float v = 2f * progressCode(variant, progress);
        orientedQuad(x, y, z, radius, u, v, u + 1, v + 1, argb);
        FxVolume.edge(this, x, y, z, nx, ny, nz, radius, u, v, u + 1, v + 1, argb);
    }

    /** Cercle magique au sol. */
    public void groundCircle(double x, double y, double z, float radius, float rotation, int style, int variant,
                             float progress, int argb) {
        circle(x, y + 0.03, z, 0, 1, 0, radius, rotation, style, variant, progress, argb);
    }

    /** Onde de choc au sol, épaisse et déchirée. */
    public void shockRing(double x, double y, double z, float radius, int argb) {
        shockRing(x, y, z, radius, argb, 0);
    }

    public void shockRing(double x, double y, double z, float radius, int argb, long seed) {
        // Bande verticale : l'onde garde une hauteur vue à hauteur d'œil.
        FxVolume.shockBand(this, x, y, z, radius, argb);
        if (!procedural) {
            ground(x, y + 0.02, z, radius, 0, FxAtlas.SHOCK, argb);
            return;
        }
        basis(0, 1, 0, 0);
        float u = 2f * SHOCKWAVE;
        float v = 2f * seedCode(seed);
        orientedQuad(x, y + 0.02, z, radius, u, v, u + 1, v + 1, argb);
        FxVolume.edge(this, x, y + 0.02, z, 0, 1, 0, radius, u, v, u + 1, v + 1, argb);
    }

    private void basis(float nx, float ny, float nz, float rotation) {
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
        // Premier axe : perpendiculaire à la normale (repère stable même à la verticale).
        float rx;
        float ry;
        float rz;
        if (Math.abs(ny) < 0.95f) {
            rx = nz;
            ry = 0;
            rz = -nx;
        } else {
            rx = 0;
            ry = -nz;
            rz = ny;
        }
        float rl = (float) Math.sqrt(rx * rx + ry * ry + rz * rz);
        rx /= rl;
        ry /= rl;
        rz /= rl;
        float sx = ny * rz - nz * ry;
        float sy = nz * rx - nx * rz;
        float sz = nx * ry - ny * rx;
        float cos = (float) Math.cos(rotation);
        float sin = (float) Math.sin(rotation);
        ax = rx * cos + sx * sin;
        ay = ry * cos + sy * sin;
        az = rz * cos + sz * sin;
        bx = sx * cos - rx * sin;
        by = sy * cos - ry * sin;
        bz = sz * cos - rz * sin;
    }

    private void orientedQuad(double x, double y, double z, float radius, float u0, float v0, float u1, float v1,
                              int argb) {
        if (alphaZero(argb) || !room()) {
            return;
        }
        float cx = (float) (x - camX);
        float cy = (float) (y - camY);
        float cz = (float) (z - camZ);
        float px = ax * radius;
        float py = ay * radius;
        float pz = az * radius;
        float qx = bx * radius;
        float qy = by * radius;
        float qz = bz * radius;
        vertex(cx - px - qx, cy - py - qy, cz - pz - qz, u0, v0, argb);
        vertex(cx - px + qx, cy - py + qy, cz - pz + qz, u0, v1, argb);
        vertex(cx + px + qx, cy + py + qy, cz + pz + qz, u1, v1, argb);
        vertex(cx + px - qx, cy + py - qy, cz + pz - qz, u1, v0, argb);
    }

    // ---------------------------------------------------------------- bandes face à la caméra

    /** Bande procédurale de {@code a} vers {@code b} (x en travers, y le long), tournée vers la caméra. */
    public void band(double x0, double y0, double z0, double x1, double y1, double z1, float width, int mode, int code,
                     int argb) {
        if (!procedural) {
            int cell = mode == FLAME ? FxAtlas.HALO : FxAtlas.STREAK;
            streakCell(x0, y0, z0, x1, y1, z1, mode == FLAME ? width * 0.8f : width, cell, argb, 0.5f);
            return;
        }
        if (alphaZero(argb) || !side(x0, y0, z0, x1, y1, z1, width)) {
            return;
        }
        float a0x = (float) (x0 - camX);
        float a0y = (float) (y0 - camY);
        float a0z = (float) (z0 - camZ);
        float b0x = (float) (x1 - camX);
        float b0y = (float) (y1 - camY);
        float b0z = (float) (z1 - camZ);
        float u = 2f * mode;
        float v = 2f * code;
        vertex(a0x - ax, a0y - ay, a0z - az, u, v, argb);
        vertex(a0x + ax, a0y + ay, a0z + az, u + 1, v, argb);
        vertex(b0x + ax, b0y + ay, b0z + az, u + 1, v + 1, argb);
        vertex(b0x - ax, b0y - ay, b0z - az, u, v + 1, argb);
    }

    /**
     * Quad libre de quatre coins du monde (a, b, c, d dans l'ordre), texturé d'une part de case de l'atlas : u de
     * {@code uA} à {@code uB} de a vers b, v de {@code vA} à {@code vB} de a vers d (fractions de la case). Sert aux
     * maillages (anneaux, murs d'onde, sphères) construits par quads : une tranche fixe de la case {@link
     * FxAtlas#HALO} ({@code vA == vB == 0.5}) donne un profil lumineux continu le long d'une bande.
     */
    public void quad(double ax, double ay, double az, double bx, double by, double bz, double cx, double cy,
                     double cz, double dx, double dy, double dz, int cell, float uA, float uB, float vA, float vB,
                     int argb, float core) {
        if (alphaZero(argb) || !room()) {
            return;
        }
        float c = code(core);
        float u0 = FxAtlas.u0(cell);
        float uw = FxAtlas.u1(cell) - u0;
        float v0 = FxAtlas.v0(cell);
        float vw = FxAtlas.v1(cell) - v0;
        float ua = u0 + uw * uA;
        float ub = u0 + uw * uB;
        float va = v0 + vw * vA + c;
        float vb = v0 + vw * vB + c;
        vertex((float) (ax - camX), (float) (ay - camY), (float) (az - camZ), ua, va, argb);
        vertex((float) (bx - camX), (float) (by - camY), (float) (bz - camZ), ub, va, argb);
        vertex((float) (cx - camX), (float) (cy - camY), (float) (cz - camZ), ub, vb, argb);
        vertex((float) (dx - camX), (float) (dy - camY), (float) (dz - camZ), ua, vb, argb);
    }

    /** Faisceau d'énergie à stries qui défilent. */
    public void beam(double x0, double y0, double z0, double x1, double y1, double z1, float width, int argb) {
        band(x0, y0, z0, x1, y1, z1, width, BEAM, 0, argb);
    }

    /** Colonne de flammes (ou de lumière) verticale, de la base vers le haut. */
    public void column(double x, double y, double z, float width, float height, int mode, long seed, int argb) {
        band(x, y, z, x, y + height, z, width, mode, seedCode(seed), argb);
    }

    /** Trait fin étiré (étincelle, traînée courte) : case « traînée », cœur blanc. */
    public void streak(double x0, double y0, double z0, double x1, double y1, double z1, float width, int argb,
                       float core) {
        streakCell(x0, y0, z0, x1, y1, z1, width, FxAtlas.STREAK, argb, core);
    }

    void streakCell(double x0, double y0, double z0, double x1, double y1, double z1, float width, int cell,
                            int argb, float core) {
        if (alphaZero(argb) || !side(x0, y0, z0, x1, y1, z1, width)) {
            return;
        }
        float a0x = (float) (x0 - camX);
        float a0y = (float) (y0 - camY);
        float a0z = (float) (z0 - camZ);
        float b0x = (float) (x1 - camX);
        float b0y = (float) (y1 - camY);
        float b0z = (float) (z1 - camZ);
        float c = code(core);
        float u0 = FxAtlas.u0(cell);
        float u1 = FxAtlas.u1(cell);
        float v0 = FxAtlas.v0(cell) + c;
        float v1 = FxAtlas.v1(cell) + c;
        // u le long du trait, v en travers.
        vertex(a0x - ax, a0y - ay, a0z - az, u0, v0, argb);
        vertex(a0x + ax, a0y + ay, a0z + az, u0, v1, argb);
        vertex(b0x + ax, b0y + ay, b0z + az, u1, v1, argb);
        vertex(b0x - ax, b0y - ay, b0z - az, u1, v0, argb);
    }

    /** Calcule le demi-côté d'une bande ({@code ax..az}) et réserve un quad ; faux si dégénérée ou plein. */
    private boolean side(double x0, double y0, double z0, double x1, double y1, double z1, float width) {
        float sx0 = (float) (x0 - camX);
        float sy0 = (float) (y0 - camY);
        float sz0 = (float) (z0 - camZ);
        float dx = (float) (x1 - x0);
        float dy = (float) (y1 - y0);
        float dz = (float) (z1 - z0);
        float mx = -(sx0 + dx / 2);
        float my = -(sy0 + dy / 2);
        float mz = -(sz0 + dz / 2);
        float sx = dy * mz - dz * my;
        float sy = dz * mx - dx * mz;
        float sz = dx * my - dy * mx;
        float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        if (len < 1e-6f || !room()) {
            return false;
        }
        float k = width / 2 / len;
        ax = sx * k;
        ay = sy * k;
        az = sz * k;
        return true;
    }

    /**
     * Ruban continu à travers des points {@code xyz} (3 valeurs par point, la tête d'abord) : largeur et couleur
     * passent de la tête à la queue. Voir {@link FxDrawShapes#ribbon}.
     */
    public void ribbon(double[] xyz, int points, float widthHead, float widthTail, int argbHead, int argbTail, int mode,
                       long seed) {
        shapes.ribbon(xyz, points, widthHead, widthTail, argbHead, argbTail, mode, seed);
    }

    /** Ancienne traînée : ruban qui s'affine et s'efface vers la queue. */
    public void trail(double[] xyz, int points, float width, int argb) {
        ribbon(xyz, points, width, width * 0.2f, argb, FxColors.withAlpha(argb, 0), 0, 0);
    }

    /**
     * Éclair ramifié de forme fixée par {@code seed} : mêmes zigzags chez tous les joueurs. Voir
     * {@link FxDrawShapes#lightning}.
     */
    public void lightning(double x0, double y0, double z0, double x1, double y1, double z1, long seed, int segments,
                          float jitter, float width, int argb, int branches) {
        shapes.lightning(x0, y0, z0, x1, y1, z1, seed, segments, jitter, width, argb, branches);
    }

    /** Ancienne signature : éclair sans ramification. */
    public void lightning(double x0, double y0, double z0, double x1, double y1, double z1, long seed, int segments,
                          float jitter, float width, int argb) {
        lightning(x0, y0, z0, x1, y1, z1, seed, segments, jitter, width, argb, 0);
    }

    // ---------------------------------------------------------------- outils

    /** Nombre pseudo-aléatoire stable dans [-1, 1] pour (graine, indice). */
    public static float signed(long seed, int index) {
        long z = seed + 0x9E3779B97F4A7C15L * (index + 1);
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= z >>> 31;
        return ((z >>> 40) / (float) (1L << 24)) * 2 - 1;
    }

    /** Nombre stable dans [0, 1]. */
    public static float unit(long seed, int index) {
        return (signed(seed, index) + 1) * 0.5f;
    }

    /** Mélange linéaire de deux couleurs ARGB. */
    public static int mix(int a, int b, float t) {
        if (t <= 0) {
            return a;
        }
        if (t >= 1) {
            return b;
        }
        int aa = a >>> 24;
        int ar = a >> 16 & 0xFF;
        int ag = a >> 8 & 0xFF;
        int ab = a & 0xFF;
        return (Math.round(aa + ((b >>> 24) - aa) * t) << 24) | (Math.round(ar + ((b >> 16 & 0xFF) - ar) * t) << 16)
                | (Math.round(ag + ((b >> 8 & 0xFF) - ag) * t) << 8) | Math.round(ab + ((b & 0xFF) - ab) * t);
    }

    static int progressCode(int variant, float progress) {
        return (variant & 3) * 64 + Math.round(Math.max(0, Math.min(1, progress)) * 63);
    }

    static int seedCode(long seed) {
        return (int) ((seed ^ seed >>> 17) & 0xFF);
    }

    /** Décalage de v qui code la part de blanc d'une case de l'atlas. */
    static float code(float core) {
        return 2f * Math.round(Math.max(0, Math.min(1, core)) * 255);
    }

    static boolean alphaZero(int argb) {
        return (argb >>> 24) == 0;
    }

    boolean room() {
        if (buffer == null || quads >= MAX_QUADS) {
            return false;
        }
        quads++;
        return true;
    }

    void vertex(float x, float y, float z, float u, float v, int argb) {
        buffer.addVertex(x, y, z).setUv(u, v).setColor(argb);
    }
}
