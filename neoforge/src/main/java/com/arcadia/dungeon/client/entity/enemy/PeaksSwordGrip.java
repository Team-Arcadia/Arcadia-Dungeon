package com.arcadia.dungeon.client.entity.enemy;

/**
 * Tenue de l'épée colossale du champion des cimes. Les bras du modèle sont rigides (pas de coude) : plutôt que de
 * régler trois rotations à la main par pose, chaque pose dit où est la main droite, où pointe la lame et combien la
 * main gauche tient la poignée (0 : libre, 1 : garde à deux mains) ; ce solveur en tire les rotations des deux bras
 * et de l'arme, pour que la poignée reste dans les deux poings quelle que soit la pose du buste.
 *
 * <p>Repère du buste : x négatif à sa droite, y négatif vers le haut, z négatif devant lui, en pixels du modèle,
 * origine au pivot du buste (les hanches). Repère de la racine : le même, origine au sol sous lui. Calcul pur, sans
 * allocation ; fil de rendu seulement.
 */
final class PeaksSwordGrip {

    /** Écart entre les deux mains le long de la poignée (main droite sous la garde, main gauche vers le pommeau). */
    static final float SEP = 9.5F;
    /** Longueur de la lame depuis la main droite jusqu'à la pointe. */
    static final float REACH = 54F;
    private static final float SHOULDER_X = 14F;
    private static final float SHOULDER_Y = -18F;
    private static final float ARM = 20F;
    private static final float SHRUG_IN = 3F;
    private static final float SHRUG_FORWARD = 3.5F;

    // Buste (repère racine).
    private final float[] body = new float[9];
    private float bodyX;
    private float bodyY;
    private float bodyZ;

    // État mélangé, repère du buste.
    private float gx;
    private float gy;
    private float gz;
    private float dx;
    private float dy;
    private float dz;
    private float ex;
    private float ey;
    private float ez;
    private float hands;
    private float lx;
    private float ly;
    private float lz;
    // Pointe imposée (repère du buste) et son poids : la lame vise ce point depuis la main, où qu'elle finisse.
    private float tipW;
    private float tx0;
    private float ty0;
    private float tz0;
    // Épée lâchée : elle garde sa place dans le repère racine, quoi que fassent le buste et le bras.
    private float lockW;
    private float lockX;
    private float lockY;
    private float lockZ;
    private float lockDx;
    private float lockDy;
    private float lockDz;
    // Bras droit libre (repère du buste) quand il a lâché l'épée.
    private float freeW;
    private float rfx;
    private float rfy;
    private float rfz;
    private float armDrop;

    // Résultat : rotations (x, y, z) des os.
    float armRX;
    float armRY;
    float armRZ;
    float armLX;
    float armLY;
    float armLZ;
    float weaponX;
    float weaponY;
    float weaponZ;
    /** Roulé des épaules (pixels, vers le centre et vers l'avant) à appliquer aux deux bras. */
    float shoulderIn;
    float shoulderForward;
    /** Décalage de l'arme dans le bras quand elle est figée (0 tant qu'elle est tenue). */
    float weaponMoveX;
    float weaponMoveY;
    float weaponMoveZ;
    /** Main droite et pointe de la lame après résolution, repère racine (effets, contrôles). */
    float handX;
    float handY;
    float handZ;
    float tipX;
    float tipY;
    float tipZ;
    /** Écart restant entre le poing gauche et la poignée, en pixels (0 : elle est dans la paume). */
    float leftGap;

    private final float[] armR = new float[9];
    private final float[] armL = new float[9];
    private final float[] tmp = new float[9];
    private final float[] local = new float[9];

    /** Pose du buste (pivot dans le repère racine, rotations de l'os) : à donner avant les clés. */
    void body(float x, float y, float z, float rx, float ry, float rz) {
        this.bodyX = x;
        this.bodyY = y;
        this.bodyZ = z;
        euler(rx, ry, rz, this.body);
    }

    /** Pose de départ : main droite, direction de la lame, tenue de la main gauche, bras gauche libre. */
    void start(float gx, float gy, float gz, float dx, float dy, float dz, float hands) {
        this.gx = gx;
        this.gy = gy;
        this.gz = gz;
        this.dx = dx;
        this.dy = dy;
        this.dz = dz;
        this.hands = hands;
        this.ex = 0;
        this.ey = 1;
        this.ez = 0;
        this.lx = 0.12F;
        this.ly = 1;
        this.lz = -0.1F;
        this.tipW = 0;
        this.lockW = 0;
        this.freeW = 0;
        this.armDrop = 0;
    }

    /** Glisse vers une clé du repère du buste, du poids {@code w}. */
    void key(float w, float gx, float gy, float gz, float dx, float dy, float dz, float hands) {
        if (w <= 0) {
            return;
        }
        this.gx += (gx - this.gx) * w;
        this.gy += (gy - this.gy) * w;
        this.gz += (gz - this.gz) * w;
        this.dx += (dx - this.dx) * w;
        this.dy += (dy - this.dy) * w;
        this.dz += (dz - this.dz) * w;
        this.hands += (hands - this.hands) * w;
        this.tipW *= 1 - Math.min(1, w);
    }

    /**
     * Glisse vers une clé dont la pointe est fixée dans le repère racine (épée posée ou plantée : la pointe ne
     * bouge pas quand le buste respire, se penche ou s'affaisse) ; la main reste donnée dans le repère du buste.
     */
    void keyTip(float w, float gx, float gy, float gz, float tx, float ty, float tz, float hands) {
        if (w <= 0) {
            return;
        }
        float x = tx - this.bodyX;
        float y = ty - this.bodyY;
        float z = tz - this.bodyZ;
        float[] b = this.body;
        float bx = b[0] * x + b[3] * y + b[6] * z - gx;
        float by = b[1] * x + b[4] * y + b[7] * z - gy;
        float bz = b[2] * x + b[5] * y + b[8] * z - gz;
        float n = (float) Math.sqrt(bx * bx + by * by + bz * bz);
        if (n < 1.0E-4F) {
            return;
        }
        float before = this.tipW;
        key(w, gx, gy, gz, bx / n, by / n, bz / n, hands);
        float mix = before <= 1.0E-4F ? 1 : Math.min(1, w);
        this.tx0 += (bx + gx - this.tx0) * mix;
        this.ty0 += (by + gy - this.ty0) * mix;
        this.tz0 += (bz + gz - this.tz0) * mix;
        this.tipW = before + (1 - before) * Math.min(1, w);
    }

    /** Glisse vers une clé dont la lame est orientée dans le repère racine (main dans le repère du buste). */
    void keyDir(float w, float gx, float gy, float gz, float dx, float dy, float dz, float hands) {
        float[] b = this.body;
        key(w, gx, gy, gz, b[0] * dx + b[3] * dy + b[6] * dz, b[1] * dx + b[4] * dy + b[7] * dz,
                b[2] * dx + b[5] * dy + b[8] * dz, hands);
    }

    /** Sens du tranchant (repère du buste), du poids {@code w} : par défaut vers le bas. */
    void edge(float w, float x, float y, float z) {
        this.ex += (x - this.ex) * w;
        this.ey += (y - this.ey) * w;
        this.ez += (z - this.ez) * w;
    }

    /** Direction du bras gauche quand il ne tient pas l'épée (repère du buste), du poids {@code w}. */
    void left(float w, float x, float y, float z) {
        this.lx += (x - this.lx) * w;
        this.ly += (y - this.ly) * w;
        this.lz += (z - this.lz) * w;
    }

    /**
     * Fige l'épée dans le repère racine (main et direction de la lame relevées après un {@link #solve()}) : plantée,
     * elle ne suit plus ni le buste ni le bras, qui peuvent s'affaisser sans elle.
     */
    void lock(float w, float hx, float hy, float hz, float dx, float dy, float dz) {
        this.lockW = w;
        this.lockX = hx;
        this.lockY = hy;
        this.lockZ = hz;
        this.lockDx = dx;
        this.lockDy = dy;
        this.lockDz = dz;
    }

    /** Bras droit qui lâche l'épée et pend dans la direction donnée (repère du buste), du poids {@code w}. */
    void release(float w, float x, float y, float z) {
        this.freeW = w;
        this.rfx = x;
        this.rfy = y;
        this.rfz = z;
    }

    /** Bras droit qui tombe de {@code y} pixels (repère du buste) : l'épée figée n'en bouge pas. */
    void armDrop(float y) {
        this.armDrop = y;
    }

    /** Calcule les rotations des bras et de l'arme. */
    void solve() {
        float n = (float) Math.sqrt(this.dx * this.dx + this.dy * this.dy + this.dz * this.dz);
        float ux = n < 1.0E-4F ? 0 : this.dx / n;
        float uy = n < 1.0E-4F ? 0 : this.dy / n;
        float uz = n < 1.0E-4F ? -1 : this.dz / n;
        float h = Math.max(0, Math.min(1, this.hands));
        // Main droite : sur la sphère de son épaule ; à deux mains, sur le cercle où la gauche atteint aussi la poignée.
        // À deux mains, les épaules roulent vers l'avant et se resserrent : sans coude, c'est ce qui laisse les
        // poings se rejoindre devant le buste et non dedans.
        this.shoulderIn = SHRUG_IN * h;
        this.shoulderForward = SHRUG_FORWARD * h;
        float sz = -this.shoulderForward;
        float sx = -SHOULDER_X + this.shoulderIn;
        float rx = 0;
        float ry = 0;
        float rz = 0;
        float lsx = SHOULDER_X - this.shoulderIn;
        for (int pass = this.tipW > 0 ? 4 : 1; pass > 0; pass--) {
            float px = this.gx - sx;
            float py = this.gy - SHOULDER_Y;
            float pz = this.gz - sz;
            float len = (float) Math.sqrt(px * px + py * py + pz * pz);
            float ax = sx + px / len * ARM;
            float ay = SHOULDER_Y + py / len * ARM;
            float az = sz + pz / len * ARM;
            if (h > 0) {
                // Centre de la sphère de la main gauche, ramenée à la main droite : épaule gauche + SEP le long de la lame.
                float cx = lsx + ux * SEP - sx;
                float cy = uy * SEP;
                float cz = uz * SEP;
                float dist = (float) Math.sqrt(cx * cx + cy * cy + cz * cz);
                float nx = cx / dist;
                float ny = cy / dist;
                float nz = cz / dist;
                float half = dist * 0.5F;
                float radius = (float) Math.sqrt(Math.max(1, ARM * ARM - half * half));
                float along = px * nx + py * ny + pz * nz;
                float qx = px - along * nx;
                float qy = py - along * ny;
                float qz = pz - along * nz;
                float ql = (float) Math.sqrt(qx * qx + qy * qy + qz * qz);
                if (ql > 1.0E-3F) {
                    float bx = sx + nx * half + qx / ql * radius;
                    float by = SHOULDER_Y + ny * half + qy / ql * radius;
                    float bz = sz + nz * half + qz / ql * radius;
                    ax += (bx - ax) * h;
                    ay += (by - ay) * h;
                    az += (bz - az) * h;
                }
            }
            aim(ax - sx, ay - SHOULDER_Y, az - sz, this.armR);
            // Poing droit réel : le pivot de l'arme, à (1, 20, 0) dans le bras.
            rx = sx + this.armR[0] + this.armR[1] * ARM;
            ry = SHOULDER_Y + this.armR[3] + this.armR[4] * ARM;
            rz = sz + this.armR[6] + this.armR[7] * ARM;
            if (this.tipW > 0) {
                // La lame vise la pointe imposée depuis le poing réel.
                float wx = this.tx0 - rx;
                float wy = this.ty0 - ry;
                float wz = this.tz0 - rz;
                float wl = (float) Math.sqrt(wx * wx + wy * wy + wz * wz);
                float mx = ux + (wx / wl - ux) * this.tipW;
                float my = uy + (wy / wl - uy) * this.tipW;
                float mz = uz + (wz / wl - uz) * this.tipW;
                float ml = (float) Math.sqrt(mx * mx + my * my + mz * mz);
                ux = mx / ml;
                uy = my / ml;
                uz = mz / ml;
            }
        }
        if (this.freeW > 0) {
            float fn = (float) Math.sqrt(this.rfx * this.rfx + this.rfy * this.rfy + this.rfz * this.rfz);
            float f = Math.min(1, this.freeW);
            aim((rx - sx) / ARM + (this.rfx / fn - (rx - sx) / ARM) * f, (ry - SHOULDER_Y) / ARM
                    + (this.rfy / fn - (ry - SHOULDER_Y) / ARM) * f, (rz - sz) / ARM + (this.rfz / fn - (rz - sz) / ARM) * f,
                    this.armR);
            rx = sx + this.armR[0] + this.armR[1] * ARM;
            ry = SHOULDER_Y + this.armR[3] + this.armR[4] * ARM;
            rz = sz + this.armR[6] + this.armR[7] * ARM;
        }
        // Bras gauche : vers la poignée côté pommeau, ou libre.
        float tx = rx - ux * SEP - lsx;
        float ty = ry - uy * SEP - SHOULDER_Y;
        float tz = rz - uz * SEP - sz;
        float tl = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
        float fl = (float) Math.sqrt(this.lx * this.lx + this.ly * this.ly + this.lz * this.lz);
        float mx = this.lx / fl + (tx / tl - this.lx / fl) * h;
        float my = this.ly / fl + (ty / tl - this.ly / fl) * h;
        float mz = this.lz / fl + (tz / tl - this.lz / fl) * h;
        aim(mx, my, mz, this.armL);
        float gapX = lsx + this.armL[1] * ARM - (rx - ux * SEP);
        float gapY = SHOULDER_Y + this.armL[4] * ARM - (ry - uy * SEP);
        float gapZ = sz + this.armL[7] * ARM - (rz - uz * SEP);
        this.leftGap = (float) Math.sqrt(gapX * gapX + gapY * gapY + gapZ * gapZ);
        float[] b = this.body;
        float edgeX = this.ex;
        float edgeY = this.ey;
        float edgeZ = this.ez;
        this.weaponMoveX = 0;
        this.weaponMoveY = 0;
        this.weaponMoveZ = 0;
        float hx = rx;
        float hy = ry;
        float hz = rz;
        if (this.lockW > 0) {
            float f = Math.min(1, this.lockW);
            float qx = b[0] * this.lockDx + b[3] * this.lockDy + b[6] * this.lockDz;
            float qy = b[1] * this.lockDx + b[4] * this.lockDy + b[7] * this.lockDz;
            float qz = b[2] * this.lockDx + b[5] * this.lockDy + b[8] * this.lockDz;
            ux += (qx - ux) * f;
            uy += (qy - uy) * f;
            uz += (qz - uz) * f;
            float ql = (float) Math.sqrt(ux * ux + uy * uy + uz * uz);
            ux /= ql;
            uy /= ql;
            uz /= ql;
            // Plantée : le plat de la lame face à lui.
            edgeX += (b[0] - edgeX) * f;
            edgeY += (b[1] - edgeY) * f;
            edgeZ += (b[2] - edgeZ) * f;
            float ox = this.lockX - this.bodyX;
            float oy = this.lockY - this.bodyY;
            float oz = this.lockZ - this.bodyZ;
            hx += (b[0] * ox + b[3] * oy + b[6] * oz - rx) * f;
            hy += (b[1] * ox + b[4] * oy + b[7] * oz - ry) * f;
            hz += (b[2] * ox + b[5] * oy + b[8] * oz - rz) * f;
            float[] m = this.armR;
            float ex0 = hx - rx;
            float ey0 = hy - ry - this.armDrop;
            float ez0 = hz - rz;
            this.weaponMoveX = m[0] * ex0 + m[3] * ey0 + m[6] * ez0;
            this.weaponMoveY = m[1] * ex0 + m[4] * ey0 + m[7] * ez0;
            this.weaponMoveZ = m[2] * ex0 + m[5] * ey0 + m[8] * ez0;
        }
        // Arme : son axe z local file vers le pommeau, son axe y porte le tranchant.
        float dot = edgeX * ux + edgeY * uy + edgeZ * uz;
        float vx = edgeX - dot * ux;
        float vy = edgeY - dot * uy;
        float vz = edgeZ - dot * uz;
        float vl = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
        if (vl < 1.0E-3F) {
            // Tranchant demandé dans l'axe de la lame : n'importe quelle perpendiculaire stable.
            vx = uy;
            vy = -ux;
            vz = 0;
            vl = (float) Math.sqrt(vx * vx + vy * vy);
            if (vl < 1.0E-3F) {
                vx = 1;
                vl = 1;
            }
        }
        vx /= vl;
        vy /= vl;
        vz /= vl;
        float[] w = this.tmp;
        // Colonnes : x = y × z, y = tranchant, z = -lame.
        w[0] = vy * -uz - vz * -uy;
        w[3] = vz * -ux - vx * -uz;
        w[6] = vx * -uy - vy * -ux;
        w[1] = vx;
        w[4] = vy;
        w[7] = vz;
        w[2] = -ux;
        w[5] = -uy;
        w[8] = -uz;
        float[] a = this.armR;
        float[] l = this.local;
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                l[r * 3 + c] = a[r] * w[c] + a[3 + r] * w[3 + c] + a[6 + r] * w[6 + c];
            }
        }
        this.armRX = eulerX(a);
        this.armRY = eulerY(a);
        this.armRZ = eulerZ(a);
        this.armLX = eulerX(this.armL);
        this.armLY = eulerY(this.armL);
        this.armLZ = eulerZ(this.armL);
        this.weaponX = eulerX(l);
        this.weaponY = eulerY(l);
        this.weaponZ = eulerZ(l);
        this.handX = this.bodyX + b[0] * hx + b[1] * hy + b[2] * hz;
        this.handY = this.bodyY + b[3] * hx + b[4] * hy + b[5] * hz;
        this.handZ = this.bodyZ + b[6] * hx + b[7] * hy + b[8] * hz;
        this.tipX = this.handX + (b[0] * ux + b[1] * uy + b[2] * uz) * REACH;
        this.tipY = this.handY + (b[3] * ux + b[4] * uy + b[5] * uz) * REACH;
        this.tipZ = this.handZ + (b[6] * ux + b[7] * uy + b[8] * uz) * REACH;
    }

    /** Rotation la plus courte qui amène le bras (pendu, +y) dans la direction donnée : aucune torsion parasite. */
    private static void aim(float x, float y, float z, float[] m) {
        float n = (float) Math.sqrt(x * x + y * y + z * z);
        x /= n;
        y /= n;
        z /= n;
        float s = (float) Math.sqrt(x * x + z * z);
        float kx = s < 1.0E-4F ? 1 : z / s;
        float kz = s < 1.0E-4F ? 0 : -x / s;
        float c = y;
        m[0] = c + (1 - c) * kx * kx;
        m[1] = -s * kz;
        m[2] = (1 - c) * kx * kz;
        m[3] = s * kz;
        m[4] = c;
        m[5] = -s * kx;
        m[6] = (1 - c) * kx * kz;
        m[7] = s * kx;
        m[8] = c + (1 - c) * kz * kz;
    }

    /** Matrice Rz·Ry·Rx, l'ordre des os du jeu. */
    private static void euler(float rx, float ry, float rz, float[] m) {
        float ca = (float) Math.cos(rx);
        float sa = (float) Math.sin(rx);
        float cb = (float) Math.cos(ry);
        float sb = (float) Math.sin(ry);
        float cc = (float) Math.cos(rz);
        float sc = (float) Math.sin(rz);
        m[0] = cc * cb;
        m[1] = cc * sb * sa - sc * ca;
        m[2] = cc * sb * ca + sc * sa;
        m[3] = sc * cb;
        m[4] = sc * sb * sa + cc * ca;
        m[5] = sc * sb * ca - cc * sa;
        m[6] = -sb;
        m[7] = cb * sa;
        m[8] = cb * ca;
    }

    private static float eulerX(float[] m) {
        return (float) Math.atan2(m[7], m[8]);
    }

    private static float eulerY(float[] m) {
        return (float) Math.asin(Math.max(-1, Math.min(1, -m[6])));
    }

    private static float eulerZ(float[] m) {
        return (float) Math.atan2(m[3], m[0]);
    }
}
