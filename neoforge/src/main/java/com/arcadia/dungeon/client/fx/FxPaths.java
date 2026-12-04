package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxPath;

/**
 * Trajectoire d'un calque dans le monde ({@link FxPath}) : repère de l'effet (droite, haut, devant le lanceur), ou
 * tourné vers la cible et étiré jusqu'à elle quand le jeu en fournit une ({@link FxInstance#hasTarget}). Champs de
 * travail du thread de rendu et du tick client : rien n'est alloué.
 */
public final class FxPaths {

    /** Décalage du point de la courbe (blocs, monde), calculé par {@link #offset}. */
    static double ox;
    static double oy;
    static double oz;
    /** Cap horizontal de la tangente (normé), quand le calque s'oriente sur la courbe. */
    static float hx;
    static float hz;
    static boolean headed;
    private static final float[] P = new float[3];
    private static final float[] T = new float[3];
    private static final float[] S = new float[3];
    // Repère : devant f, droite r, haut u ; étirement de z.
    private static float ax, ay, az, rx, ry, rz, ux, uy, uz, stretch;

    private FxPaths() {}

    /** Décalage du calque sur sa trajectoire à {@code local} ticks de son exemplaire. */
    static void offset(FxInstance fx, FxLayer layer, float local) {
        FxPath path = layer.path;
        frame(fx, path);
        float u = path.progress(local, layer.span());
        path.sample(u, P);
        ox = rx * P[0] + ux * P[1] + ax * P[2] * stretch;
        oy = ry * P[0] + uy * P[1] + ay * P[2] * stretch;
        oz = rz * P[0] + uz * P[1] + az * P[2] * stretch;
        headed = false;
        if (path.orient) {
            path.tangent(u, T, S);
            float wx = rx * T[0] + ux * T[1] + ax * T[2] * stretch;
            float wz = rz * T[0] + uz * T[1] + az * T[2] * stretch;
            float len = (float) Math.sqrt(wx * wx + wz * wz);
            if (len > 1e-4f) {
                hx = wx / len;
                hz = wz / len;
                headed = true;
            }
        }
    }

    private static void frame(FxInstance fx, FxPath path) {
        stretch = 1;
        // Sans cible : devant le lanceur, à l'horizontale ; droite = (-dz, 0, dx).
        forward(fx.dx, fx.dz);
        if (path.target && fx.hasTarget) {
            float dx = (float) (fx.tx - fx.x);
            float dy = (float) (fx.ty - fx.y);
            float dz = (float) (fx.tz - fx.z);
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float flat = (float) Math.sqrt(dx * dx + dz * dz);
            if (len > 0.25f && flat > 0.05f) {
                ax = dx / len;
                ay = dy / len;
                az = dz / len;
                rx = -dz / flat;
                ry = 0;
                rz = dx / flat;
                // Haut = droite × devant (le haut du monde quand la cible est à l'horizontale).
                ux = ry * az - rz * ay;
                uy = rz * ax - rx * az;
                uz = rx * ay - ry * ax;
                if (uy < 0) {
                    ux = -ux;
                    uy = -uy;
                    uz = -uz;
                }
                float reach = path.reach();
                stretch = reach > 0.5f ? len / reach : 1;
            }
        }
    }

    private static void forward(float dx, float dz) {
        ax = dx;
        ay = 0;
        az = dz;
        rx = -dz;
        ry = 0;
        rz = dx;
        ux = 0;
        uy = 1;
        uz = 0;
    }

    /**
     * Point {@code i} de la trajectoire du calque dans le repère de l'aperçu de l'Atelier (lanceur tourné vers +z,
     * sans cible), en blocs depuis l'origine de l'effet : pour les poignées de l'éditeur.
     */
    public static void previewPoint(FxPath path, int i, float[] out) {
        // Droite du lanceur qui regarde +z : -x.
        out[0] = -path.x(i);
        out[1] = path.y(i);
        out[2] = path.z(i);
    }

    /** Point de la courbe à l'avancée {@code u}, même repère que {@link #previewPoint}. */
    public static void previewSample(FxPath path, float u, float[] out) {
        path.sample(u, out);
        out[0] = -out[0];
    }
}
