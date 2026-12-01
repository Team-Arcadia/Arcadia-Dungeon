package com.arcadia.dungeon.client.mist;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;

/**
 * Retard du sceptre (boule, chaînette) derrière le mouvement de son porteur : un ressort amorti par porteur, en repère
 * du monde, tiré à l'opposé de la vitesse (marche, course, saut) et du balayage du regard. Au plus {@value #SLOTS}
 * porteurs suivis, cases réutilisées, rien d'alloué. Résultat (blocs) dans {@link #x}, {@link #y}, {@link #z}.
 */
final class ScepterSway {

    private static final int SLOTS = 8;
    /** Pulsation (rad/s) et amortissement du ressort ; gain du retard (blocs par bloc/tick). */
    private static final float OMEGA = 9;
    private static final float DAMPING = 0.32f;
    private static final float GAIN = 0.55f;
    private static final float LOOK_GAIN = 0.35f;
    private static final float MAX = 0.18f;

    private static final int[] IDS = new int[SLOTS];
    private static final long[] STAMP = new long[SLOTS];
    private static final float[] PX = new float[SLOTS];
    private static final float[] PY = new float[SLOTS];
    private static final float[] PZ = new float[SLOTS];
    private static final float[] VX = new float[SLOTS];
    private static final float[] VY = new float[SLOTS];
    private static final float[] VZ = new float[SLOTS];
    static final Quaternionf Q = new Quaternionf();

    static float x;
    static float y;
    static float z;

    private ScepterSway() {}

    /** Avance le ressort du porteur (une fois par image) et en donne le décalage. */
    static void update(LivingEntity holder, float partial) {
        int s = slot(holder.getId());
        long now = System.nanoTime();
        float dt = STAMP[s] == 0 ? 0 : Math.min(0.1f, (now - STAMP[s]) / 1e9f);
        if (dt > 0.002f || STAMP[s] == 0) {
            STAMP[s] = now;
            float tx = -(float) (holder.getX() - holder.xo) * GAIN;
            float ty = -(float) (holder.getY() - holder.yo) * GAIN * 0.6f;
            float tz = -(float) (holder.getZ() - holder.zo) * GAIN;
            // Balayage du regard : le bout du sceptre traîne derrière la rotation.
            float yaw = Mth.wrapDegrees(holder.getYRot() - holder.yRotO) * Mth.DEG_TO_RAD;
            float pitch = (holder.getXRot() - holder.xRotO) * Mth.DEG_TO_RAD;
            float ry = holder.getYRot() * Mth.DEG_TO_RAD;
            tx += Mth.cos(ry) * yaw * LOOK_GAIN;
            tz += Mth.sin(ry) * yaw * LOOK_GAIN;
            ty += pitch * LOOK_GAIN * 0.6f;
            float steps = Math.max(1, (float) Math.ceil(dt / 0.01f));
            float h = dt / steps;
            for (int i = 0; i < steps; i++) {
                VX[s] += (OMEGA * OMEGA * (tx - PX[s]) - 2 * DAMPING * OMEGA * VX[s]) * h;
                VY[s] += (OMEGA * OMEGA * (ty - PY[s]) - 2 * DAMPING * OMEGA * VY[s]) * h;
                VZ[s] += (OMEGA * OMEGA * (tz - PZ[s]) - 2 * DAMPING * OMEGA * VZ[s]) * h;
                PX[s] = Mth.clamp(PX[s] + VX[s] * h, -MAX, MAX);
                PY[s] = Mth.clamp(PY[s] + VY[s] * h, -MAX, MAX);
                PZ[s] = Mth.clamp(PZ[s] + VZ[s] * h, -MAX, MAX);
            }
        }
        x = PX[s];
        y = PY[s];
        z = PZ[s];
    }

    private static int slot(int id) {
        int oldest = 0;
        for (int s = 0; s < SLOTS; s++) {
            if (IDS[s] == id && STAMP[s] != 0) {
                return s;
            }
            if (STAMP[s] < STAMP[oldest]) {
                oldest = s;
            }
        }
        IDS[oldest] = id;
        STAMP[oldest] = 0;
        PX[oldest] = PY[oldest] = PZ[oldest] = 0;
        VX[oldest] = VY[oldest] = VZ[oldest] = 0;
        return oldest;
    }
}
