package com.arcadia.dungeon.client.mist;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

/**
 * Pose de la caméra pendant le voyage (lue par le mixin de {@code Camera}). Le vol suit une spline de Catmull-Rom
 * passant par des clés (temps, position, point visé) : sous la mer de nuages, percée au-dessus, orbite large autour
 * du palais, plongée vers la porte, travelling dans le hall jusqu'à la boule. Rien d'alloué : sortie dans un tableau.
 */
final class MistCamera {

    /** Clés du vol : t, x, y, z, visée x, y, z. */
    private static final float[][] KEYS = {
            {0, -84, 84, 112, -24, 112, 34},
            {36, -70, 103, 92, -10, 124, 14},
            {72, -56, 138, 68, 0, 150, 0},
            {112, -16, 154, 94, 0, 154, 0},
            {148, 34, 152, 86, 0, 152, 0},
            {180, 64, 142, 44, 0, 138, 0},
            {204, 47, 127, 6, 0, 125, 0.5f},
            {226, 30, 124.8f, 0.5f, 0, 124.6f, 0.5f},
            {250, 12.5f, 124.6f, 0.9f, 0.5f, 124.6f, 0.5f},
            {274, 5.6f, 125.1f, 2.6f, 0.5f, 124.6f, 0.5f},
            {300, 4.2f, 125.3f, 3.4f, 0.5f, 124.6f, 0.5f},
    };
    private static final double[] P = new double[3];
    private static final int THIRD_PERSON_HOLD = 28;
    /** La clé, vue extérieure : on voit la porte s'ouvrir avant que la caméra ne parte vers elle. */
    private static final int DOOR_HOLD = 12;
    private static final double[] L = new double[3];

    private MistCamera() {}

    /** Remplit {@code out} (x, y, z, yaw, pitch) ; faux si la caméra n'est pas pilotée. */
    static boolean pose(float partial, double[] out) {
        if (!MistCinematic.drivesCamera()) {
            return false;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return false;
        }
        float t = MistCinematic.age(partial);
        boolean door = MistCinematic.door();
        if ((MistCinematic.mode() == MistCinematic.Mode.COVER || MistCinematic.mode() == MistCinematic.Mode.LEAVE)
                && t < (door ? DOOR_HOLD : THIRD_PERSON_HOLD)
                && !Minecraft.getInstance().options.getCameraType().isFirstPerson()) {
            // Vue extérieure : on garde la caméra du joueur tant que le geste (sceptre planté) se voit, la bascule
            // vers l'œil se fait sous la brume.
            return false;
        }
        float yaw = MistCinematic.savedYaw();
        float pitch = MistCinematic.savedPitch();
        double ex = Mth.lerp(partial, player.xo, player.getX());
        double ey = Mth.lerp(partial, player.yo, player.getY()) + player.getEyeHeight();
        double ez = Mth.lerp(partial, player.zo, player.getZ());
        if (door && MistCinematic.mode() != MistCinematic.Mode.FLIGHT) {
            throughDoor(t, ex, ey, ez, yaw, pitch, out);
            return true;
        }
        switch (MistCinematic.mode()) {
            case COVER -> {
                float s = MistCinematic.smooth(t / 40f);
                set(out, ex, ey + 0.7 * s, ez, yaw, Mth.lerp(s, pitch, pitch - 14));
            }
            case LEAVE -> {
                float s = MistCinematic.smooth(t / 40f);
                set(out, ex, ey + 2.4 * s, ez, yaw + 10 * s, Mth.lerp(s, pitch, 62));
            }
            case REVEAL -> {
                float s = MistCinematic.smooth(t / 44f);
                set(out, ex, ey + 10 * (1 - s), ez, yaw, Mth.lerp(s, 72, pitch));
            }
            case FLIGHT -> {
                spline(t);
                double dx = L[0] - P[0];
                double dy = L[1] - P[1];
                double dz = L[2] - P[2];
                float fy = (float) Math.toDegrees(Math.atan2(-dx, dz));
                float fp = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
                set(out, P[0], P[1], P[2], fy, fp);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    /**
     * La clé : la caméra avance par la porte de lumière ouverte devant le joueur (départ), ou sort de la porte de
     * sortie derrière lui jusqu'à ses yeux (retour), regard à l'horizontale le temps du passage.
     */
    private static void throughDoor(float t, double ex, double ey, double ez, float yaw, float pitch, double[] out) {
        float yawRad = yaw * Mth.DEG_TO_RAD;
        if (MistCinematic.mode() == MistCinematic.Mode.REVEAL) {
            float s = MistCinematic.smooth(t / 36f);
            float back = (KeyGestureFx.EXIT_DIST + 3.2f) * (1 - s);
            set(out, KeyGestureFx.doorX(ex, yawRad, -back), ey + 0.25 * (1 - s), KeyGestureFx.doorZ(ez, yawRad, -back),
                    yaw, Mth.lerp(s, 4, pitch));
            return;
        }
        float s = MistCinematic.smooth((t - 10) / 26f);
        float level = MistCinematic.smooth((t - 4) / 12f);
        float dist = (KeyGestureFx.DOOR_DIST + 1.6f) * s;
        set(out, KeyGestureFx.doorX(ex, yawRad, dist), ey + 0.3 * s, KeyGestureFx.doorZ(ez, yawRad, dist), yaw,
                Mth.lerp(level, pitch, 4));
    }

    private static void set(double[] out, double x, double y, double z, float yaw, float pitch) {
        out[0] = x;
        out[1] = y;
        out[2] = z;
        out[3] = yaw;
        out[4] = pitch;
    }

    private static void spline(float t) {
        int n = KEYS.length;
        int i = 0;
        while (i < n - 2 && t > KEYS[i + 1][0]) {
            i++;
        }
        float t0 = KEYS[i][0];
        float t1 = KEYS[i + 1][0];
        float u = Mth.clamp((t - t0) / (t1 - t0), 0, 1);
        // Douceur aux deux bouts du vol seulement.
        if (i == 0) {
            u = u * u * (2 - u) * 0.5f + u * 0.5f;
        }
        float[] a = KEYS[Math.max(0, i - 1)];
        float[] b = KEYS[i];
        float[] c = KEYS[i + 1];
        float[] d = KEYS[Math.min(n - 1, i + 2)];
        for (int k = 0; k < 3; k++) {
            P[k] = catmull(a[1 + k], b[1 + k], c[1 + k], d[1 + k], u);
            L[k] = catmull(a[4 + k], b[4 + k], c[4 + k], d[4 + k], u);
        }
    }

    private static double catmull(float p0, float p1, float p2, float p3, float u) {
        float u2 = u * u;
        float u3 = u2 * u;
        return 0.5 * (2 * p1 + (-p0 + p2) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u2 + (-p0 + 3 * p1 - 3 * p2 + p3) * u3);
    }
}
