package com.arcadia.dungeon.core.anim;

/**
 * Outils de rotation du moteur d'animation. Les clés restent des angles d'Euler par canal, dans l'ordre des os du
 * jeu (matrice Rz·Ry·Rx, x le plus intérieur) ; matrices et quaternions ne servent qu'à l'édition (cinématique
 * inverse, plus court chemin), puis on revient aux angles « au plus près » des précédents pour qu'une valeur ne
 * saute jamais. Matrices 3×3 rangées par lignes dans un tableau de 9. Aucune allocation.
 */
public final class AnimMath {

    public static final double DEG = Math.PI / 180.0;

    private AnimMath() {}

    /** Matrice Rz·Ry·Rx (radians). */
    public static void euler(double rx, double ry, double rz, double[] m) {
        double ca = Math.cos(rx), sa = Math.sin(rx), cb = Math.cos(ry), sb = Math.sin(ry);
        double cc = Math.cos(rz), sc = Math.sin(rz);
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

    /** Angle ramené par tours entiers au plus près de {@code near} (radians). */
    public static double unwrap(double angle, double near) {
        return angle + Math.rint((near - angle) / (2 * Math.PI)) * 2 * Math.PI;
    }

    /**
     * Angles d'Euler (radians) de la matrice, choisis au plus près de {@code prev} : les deux solutions sont
     * comparées, chaque angle est déroulé par tours entiers ; au blocage de cardan (y à ±90°) x garde son ancienne
     * valeur et z prend le reste. {@code out} peut être {@code prev}.
     */
    public static void nearestEuler(double[] m, double[] prev, double[] out) {
        double px = prev[0], py = prev[1], pz = prev[2];
        double sy = Math.max(-1, Math.min(1, -m[6]));
        if (Math.abs(sy) > 1 - 1.0e-9) {
            // Blocage : à y = +90°, m1 = sin(x − z) et m4 = cos(x − z) ; à −90°, m1 = −sin(x + z), m4 = cos(x + z).
            double z = sy > 0 ? px - Math.atan2(m[1], m[4]) : Math.atan2(-m[1], m[4]) - px;
            out[0] = px;
            out[1] = unwrap(sy > 0 ? Math.PI / 2 : -Math.PI / 2, py);
            out[2] = unwrap(z, pz);
            return;
        }
        double y1 = Math.asin(sy);
        double x1 = unwrap(Math.atan2(m[7], m[8]), px);
        double z1 = unwrap(Math.atan2(m[3], m[0]), pz);
        double y2 = unwrap(Math.PI - y1, py);
        double x2 = unwrap(x1 + Math.PI, px);
        double z2 = unwrap(z1 + Math.PI, pz);
        y1 = unwrap(y1, py);
        double d1 = Math.abs(x1 - px) + Math.abs(y1 - py) + Math.abs(z1 - pz);
        double d2 = Math.abs(x2 - px) + Math.abs(y2 - py) + Math.abs(z2 - pz);
        boolean first = d1 <= d2;
        out[0] = first ? x1 : x2;
        out[1] = first ? y1 : y2;
        out[2] = first ? z1 : z2;
    }

    /** Plus grand écart entre deux matrices. */
    public static double distance(double[] a, double[] b) {
        double d = 0;
        for (int i = 0; i < 9; i++) {
            d = Math.max(d, Math.abs(a[i] - b[i]));
        }
        return d;
    }

    /** {@code out = a·b} ; {@code out} distinct de a et b. */
    public static void mul(double[] a, double[] b, double[] out) {
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                out[r * 3 + c] = a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c];
            }
        }
    }

    /** {@code out = aᵀ·b} (a inverse d'une rotation) ; {@code out} distinct de a et b. */
    public static void mulTransposed(double[] a, double[] b, double[] out) {
        for (int r = 0; r < 3; r++) {
            for (int c = 0; c < 3; c++) {
                out[r * 3 + c] = a[r] * b[c] + a[3 + r] * b[3 + c] + a[6 + r] * b[6 + c];
            }
        }
    }

    /**
     * Rotation la plus courte (sans torsion) qui amène la direction {@code (fx, fy, fz)} sur {@code (tx, ty, tz)} ;
     * les deux sont normalisées ici. Directions opposées : demi-tour autour d'un axe perpendiculaire.
     */
    public static void aim(double fx, double fy, double fz, double tx, double ty, double tz, double[] m) {
        double fn = Math.sqrt(fx * fx + fy * fy + fz * fz), tn = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (fn < 1.0e-9 || tn < 1.0e-9) {
            identity(m);
            return;
        }
        fx /= fn;
        fy /= fn;
        fz /= fn;
        tx /= tn;
        ty /= tn;
        tz /= tn;
        double kx = fy * tz - fz * ty, ky = fz * tx - fx * tz, kz = fx * ty - fy * tx;
        double s = Math.sqrt(kx * kx + ky * ky + kz * kz);
        double c = fx * tx + fy * ty + fz * tz;
        if (s < 1.0e-9) {
            if (c > 0) {
                identity(m);
                return;
            }
            if (Math.abs(fx) < 0.9) {
                kx = 0;
                ky = -fz;
                kz = fy;
            } else {
                kx = fz;
                ky = 0;
                kz = -fx;
            }
            double n = Math.sqrt(kx * kx + ky * ky + kz * kz);
            kx /= n;
            ky /= n;
            kz /= n;
            s = 0;
            c = -1;
        } else {
            kx /= s;
            ky /= s;
            kz /= s;
        }
        double v = 1 - c;
        m[0] = c + v * kx * kx;
        m[1] = v * kx * ky - s * kz;
        m[2] = v * kx * kz + s * ky;
        m[3] = v * kx * ky + s * kz;
        m[4] = c + v * ky * ky;
        m[5] = v * ky * kz - s * kx;
        m[6] = v * kx * kz - s * ky;
        m[7] = v * ky * kz + s * kx;
        m[8] = c + v * kz * kz;
    }

    public static void identity(double[] m) {
        m[0] = m[4] = m[8] = 1;
        m[1] = m[2] = m[3] = m[5] = m[6] = m[7] = 0;
    }

    /** Quaternion (x, y, z, w) de la rotation Rz·Ry·Rx (radians). */
    public static void quat(double rx, double ry, double rz, double[] q) {
        double cx = Math.cos(rx / 2), sx = Math.sin(rx / 2), cy = Math.cos(ry / 2), sy = Math.sin(ry / 2);
        double cz = Math.cos(rz / 2), sz = Math.sin(rz / 2);
        q[0] = sx * cy * cz - cx * sy * sz;
        q[1] = cx * sy * cz + sx * cy * sz;
        q[2] = cx * cy * sz - sx * sy * cz;
        q[3] = cx * cy * cz + sx * sy * sz;
    }

    /** Interpolation sphérique par le plus court chemin ; {@code out} peut être a ou b. */
    public static void slerp(double[] a, double[] b, double t, double[] out) {
        double dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2] + a[3] * b[3];
        double sign = dot < 0 ? -1 : 1;
        dot = Math.abs(dot);
        double wa, wb;
        if (dot > 0.9995) {
            wa = 1 - t;
            wb = t;
        } else {
            double angle = Math.acos(dot), sin = Math.sin(angle);
            wa = Math.sin((1 - t) * angle) / sin;
            wb = Math.sin(t * angle) / sin;
        }
        wb *= sign;
        double x = a[0] * wa + b[0] * wb, y = a[1] * wa + b[1] * wb, z = a[2] * wa + b[2] * wb;
        double w = a[3] * wa + b[3] * wb;
        double n = Math.sqrt(x * x + y * y + z * z + w * w);
        out[0] = x / n;
        out[1] = y / n;
        out[2] = z / n;
        out[3] = w / n;
    }

    /** Matrice d'un quaternion unitaire. */
    public static void matrix(double[] q, double[] m) {
        double x = q[0], y = q[1], z = q[2], w = q[3];
        m[0] = 1 - 2 * (y * y + z * z);
        m[1] = 2 * (x * y - z * w);
        m[2] = 2 * (x * z + y * w);
        m[3] = 2 * (x * y + z * w);
        m[4] = 1 - 2 * (x * x + z * z);
        m[5] = 2 * (y * z - x * w);
        m[6] = 2 * (x * z - y * w);
        m[7] = 2 * (y * z + x * w);
        m[8] = 1 - 2 * (x * x + y * y);
    }
}
