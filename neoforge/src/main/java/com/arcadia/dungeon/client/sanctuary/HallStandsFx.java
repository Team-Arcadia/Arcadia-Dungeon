package com.arcadia.dungeon.client.sanctuary;

import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxColors;
import com.arcadia.dungeon.client.fx.FxDraw;
import com.arcadia.dungeon.client.fx.mesh.FxEmit;
import com.arcadia.dungeon.core.sanctuary.NpcRole;

/**
 * Stands des personnages (additif) : carte holographique des donjons qui tourne devant la porte de cristal du maître
 * des donjons, nourrie par les projecteurs de ses tables ; cercle de talents lumineux au sol devant le maître des
 * classes, colonnes de lumière sous les armes des quatre classes, lueur des vitraux ; pièces qui scintillent sur le
 * comptoir du marchand ; et la lueur d'accueil d'un personnage quand on s'approche. Rien d'alloué par image.
 */
final class HallStandsFx {

    private static final int[] CLASSES = {FxColors.GUARDIAN, FxColors.MAGE, FxColors.ENGINEER, FxColors.HUNTER};
    private static final int HOLO = 0xFF8FD8FF;
    private static final int GOLD = 0xFFFFD070;
    private static final int[] ROLE = {0xFFB48CFF, 0xFFFFE6A0, 0xFFFFC860};
    /** Carte de la carte holographique : salles (u, v, taille) sur une grille de 7 × 7, et liaisons (indices). */
    private static final float[][] ROOMS = {
            {0, -2.6f, 0.5f}, {0, -1.3f, 0.36f}, {-1.3f, -1.3f, 0.3f}, {1.3f, -1.3f, 0.3f}, {0, 0, 0.42f},
            {-1.3f, 0, 0.3f}, {-2.3f, 0.3f, 0.28f}, {1.3f, 0, 0.36f}, {1.3f, 1.3f, 0.3f}, {0, 1.3f, 0.3f},
            {0, 2.5f, 0.55f}, {-1.3f, 1.4f, 0.26f}};
    private static final int[][] LINKS = {{0, 1}, {1, 2}, {1, 3}, {1, 4}, {4, 5}, {5, 6}, {4, 7}, {7, 8}, {4, 9},
            {9, 10}, {9, 11}};
    private static final double[] A = new double[3];
    private static final double[] B = new double[3];
    private static final double[] E1 = new double[3];
    private static final double[] E2 = new double[3];

    private HallStandsFx() {}

    static void render(FxDraw d, float time) {
        dungeonMaster(d, time);
        classMaster(d, time);
        merchant(d, time);
        for (int role = 0; role < ROLE.length; role++) {
            welcome(d, role, time);
        }
    }

    // ---------------------------------------------------------------- maître des donjons

    private static void dungeonMaster(FxDraw d, float time) {
        int role = NpcRole.DUNGEON_MASTER.ordinal();
        HallFrame.stand(role, 0, 1.45, 6.05, A);
        if (HallGlowFx.far(d, A[0], A[1], A[2])) {
            return;
        }
        double cx = A[0];
        double cy = A[1];
        double cz = A[2];
        // Plan de la carte : penché de 25° vers l'arrière, face à la salle ; il tourne lentement sur lui-même.
        float fx = HallFrame.forwardX(role);
        float fz = HallFrame.forwardZ(role);
        double tilt = Math.toRadians(25);
        double nx = fx * Math.cos(tilt);
        double ny = Math.sin(tilt);
        double nz = fz * Math.cos(tilt);
        double spin = time * 0.004;
        // e1 : le long du mur (axe u) tourné dans le plan ; e2 = n × e1.
        double ux = fz;
        double uz = -fx;
        double vx = ny * uz - nz * 0;
        double vy = nz * ux - nx * uz;
        double vz = nx * 0 - ny * ux;
        double cos = Math.cos(spin);
        double sin = Math.sin(spin);
        E1[0] = ux * cos + vx * sin;
        E1[1] = vy * sin;
        E1[2] = uz * cos + vz * sin;
        E2[0] = -ux * sin + vx * cos;
        E2[1] = vy * cos;
        E2[2] = -uz * sin + vz * cos;
        float p = HallGlowFx.pulse(time * 0.06f);
        d.disc(cx, cy, cz, (float) nx, (float) ny, (float) nz, 2.05f, (float) -spin, FxAtlas.HALO,
                FxEmit.alpha(HOLO, 0.12f + 0.05f * p), 0);
        d.circle(cx, cy, cz, (float) nx, (float) ny, (float) nz, 2.0f, (float) -spin * 2, FxDraw.CIRCLE_MAGE, 2, 1,
                FxEmit.alpha(HOLO, 0.3f));
        d.disc(cx, cy, cz, (float) nx, (float) ny, (float) nz, 1.15f, (float) spin * 3, FxAtlas.GEAR,
                FxEmit.alpha(HOLO, 0.2f), 0.2f);
        float scale = 0.6f;
        for (int[] link : LINKS) {
            point(cx, cy, cz, ROOMS[link[0]][0] * scale, ROOMS[link[0]][1] * scale, A);
            point(cx, cy, cz, ROOMS[link[1]][0] * scale, ROOMS[link[1]][1] * scale, B);
            d.beam(A[0], A[1], A[2], B[0], B[1], B[2], 0.08f, FxEmit.alpha(HOLO, 0.9f));
        }
        // Salle en cours qui clignote, balayage qui parcourt la carte.
        int lit = (int) (time / 40) % ROOMS.length;
        float sweep = (time * 0.01f) % 1f;
        for (int i = 0; i < ROOMS.length; i++) {
            float[] r = ROOMS[i];
            float s = r[2] * scale;
            float u = r[0] * scale;
            float v = r[1] * scale;
            float near = 1 - Math.min(1, Math.abs(v / (2.8f * scale) * 0.5f + 0.5f - sweep) * 6);
            int color = i == 10 ? 0xFFFF8A70 : i == 0 ? 0xFF9CFFB0 : HOLO;
            float alpha = 0.7f + 0.3f * near + (i == lit ? 0.3f * p : 0);
            point(cx, cy, cz, u - s, v - s, A);
            double ax = A[0];
            double ay = A[1];
            double az = A[2];
            point(cx, cy, cz, u + s, v - s, B);
            double bx = B[0];
            double by = B[1];
            double bz = B[2];
            point(cx, cy, cz, u + s, v + s, A);
            point(cx, cy, cz, u - s, v + s, B);
            // Salle : fond pâle et contour net, comme un plan.
            d.quad(ax, ay, az, bx, by, bz, A[0], A[1], A[2], B[0], B[1], B[2], FxAtlas.HALO, 0.3f, 0.7f, 0.3f, 0.7f,
                    FxEmit.alpha(color, alpha * 0.35f), 0.2f);
            int edge = FxEmit.alpha(color, alpha);
            d.beam(ax, ay, az, bx, by, bz, 0.035f, edge);
            d.beam(bx, by, bz, A[0], A[1], A[2], 0.035f, edge);
            d.beam(A[0], A[1], A[2], B[0], B[1], B[2], 0.035f, edge);
            d.beam(B[0], B[1], B[2], ax, ay, az, 0.035f, edge);
        }
        point(cx, cy, cz, 0, (sweep - 0.5f) * 2 * 1.45f, A);
        point(cx, cy, cz, 1.5f, (sweep - 0.5f) * 2 * 1.45f, B);
        d.beam(A[0] * 2 - B[0], A[1] * 2 - B[1], A[2] * 2 - B[2], B[0], B[1], B[2], 0.06f,
                FxEmit.alpha(0xFFFFFFFF, 0.35f));
        // Projecteurs des tables : cônes de lumière vers le bord de la carte.
        for (int side = -1; side <= 1; side += 2) {
            HallFrame.stand(role, side * 2, 2, 3.95, A);
            d.halo(A[0], A[1], A[2], 0.7f, FxEmit.alpha(HOLO, 0.6f + 0.3f * p));
            point(cx, cy, cz, side * 1.2f, -0.6f, B);
            d.beam(A[0], A[1], A[2], B[0], B[1], B[2], 0.5f, FxEmit.alpha(HOLO, 0.09f + 0.04f * p));
            d.beam(A[0], A[1], A[2], B[0], B[1], B[2], 0.06f, FxEmit.alpha(HOLO, 0.35f));
        }
        d.halo(cx, cy, cz, 4.5f, FxEmit.alpha(HOLO, 0.08f + 0.04f * p));
    }

    /** Point du plan de la carte (coordonnées u, v dans le plan) écrit dans {@code out}. */
    private static void point(double cx, double cy, double cz, float u, float v, double[] out) {
        out[0] = cx + E1[0] * u + E2[0] * v;
        out[1] = cy + E1[1] * u + E2[1] * v;
        out[2] = cz + E1[2] * u + E2[2] * v;
    }

    // ---------------------------------------------------------------- maître des classes

    private static void classMaster(FxDraw d, float time) {
        int role = NpcRole.CLASS_MASTER.ordinal();
        HallFrame.stand(role, 0, 6.3, HallFrame.FLOOR + 0.04, A);
        if (HallGlowFx.far(d, A[0], A[1], A[2])) {
            return;
        }
        double cx = A[0];
        double cy = A[1];
        double cz = A[2];
        // Cercle de talents : couleur qui passe d'une classe à l'autre, douze nœuds qui s'allument en vague.
        float cycle = time * 0.004f;
        int from = (int) cycle & 3;
        int color = FxDraw.mix(CLASSES[from], CLASSES[(from + 1) & 3], cycle - (int) cycle);
        d.groundCircle(cx, cy, cz, 2.3f, time * 0.004f, FxDraw.CIRCLE_ENGINEER, 1, 1, FxEmit.alpha(color, 0.6f));
        d.ground(cx, cy, cz, 2.9f, 0, FxAtlas.HALO, FxEmit.alpha(color, 0.18f));
        double lx = 0;
        double lz = 0;
        for (int k = 0; k <= 12; k++) {
            double a = (k % 12) * Math.PI / 6 - time * 0.003;
            double x = cx + Math.cos(a) * 1.65;
            double z = cz + Math.sin(a) * 1.65;
            if (k > 0) {
                d.beam(lx, cy + 0.02, lz, x, cy + 0.02, z, 0.06f, FxEmit.alpha(color, 0.6f));
            }
            lx = x;
            lz = z;
            if (k == 12) {
                break;
            }
            float wave = (float) Math.max(0, Math.sin(time * 0.05 - k * 0.52));
            int node = CLASSES[k / 3];
            d.sprite(x, cy + 0.15, z, 0.5f + 0.35f * wave, 0, FxAtlas.STAR, FxEmit.alpha(node, 0.6f + 0.4f * wave),
                    0.6f);
            d.sprite(x, cy + 0.12, z, 1.0f, 0, FxAtlas.HALO, FxEmit.alpha(node, 0.25f + 0.3f * wave), 0.3f);
        }
        d.sprite(cx, cy + 0.15, cz, 0.6f, time * 0.01f, FxAtlas.SACRED, FxEmit.alpha(color, 0.5f), 0.4f);
        // Socles : colonne de lumière à la couleur de la classe, motes qui montent vers l'arme.
        for (int k = 0; k < CLASSES.length; k++) {
            float[] ped = HallSolids.PEDESTALS[k];
            HallFrame.stand(role, ped[0], ped[1], 3.0, A);
            float p = HallGlowFx.pulse(time * 0.05f + k * 1.6f);
            d.halo(A[0], A[1] + 0.75, A[2], 1.3f + 0.4f * p, FxEmit.alpha(CLASSES[k], 0.35f + 0.2f * p));
            d.beam(A[0], A[1], A[2], A[0], A[1] + 1.5, A[2], 0.45f, FxEmit.alpha(CLASSES[k], 0.12f + 0.06f * p));
            d.ground(A[0], A[1] + 0.02, A[2], 0.5f, time * 0.02f, FxAtlas.RING, FxEmit.alpha(CLASSES[k], 0.6f));
            for (int m = 0; m < HallGlowFx.count(3); m++) {
                float life = (time * 0.015f + m / 3f + k * 0.21f) % 1f;
                double o = m * 2.1 + k;
                d.sprite(A[0] + Math.cos(o) * 0.22, A[1] + life * 1.3, A[2] + Math.sin(o) * 0.22, 0.08f, 0,
                        FxAtlas.DOT, FxEmit.alpha(CLASSES[k], 0.9f * (1 - life)), 1);
            }
            // Vitrail de la classe : lueur dans le mur.
            HallFrame.stand(role, -3 + k * 2, 0.6, 5.5, B);
            d.halo(B[0], B[1], B[2], 3.2f, FxEmit.alpha(CLASSES[k], 0.14f + 0.06f * p));
        }
    }

    // ---------------------------------------------------------------- marchand

    private static void merchant(FxDraw d, float time) {
        int role = NpcRole.MERCHANT.ordinal();
        HallFrame.stand(role, 0, 4, 2.2, A);
        if (HallGlowFx.far(d, A[0], A[1], A[2])) {
            return;
        }
        d.halo(A[0], A[1] + 0.3, A[2], 3.4f, FxEmit.alpha(0xFFFFC870, 0.12f));
        // Pièces qui scintillent sur le comptoir, sur les plateaux et sur la pile d'or du fond.
        for (int k = 0; k < 10; k++) {
            int h = HallGlowFx.hash(k, 41, 7);
            float tw = (float) Math.sin(time * 0.07 + k * 2.4);
            if (tw < 0.55f) {
                continue;
            }
            float a = (tw - 0.55f) / 0.45f;
            double u;
            double v;
            double y;
            if (k < 5) {
                u = 0.9 + ((h & 63) - 32) / 200.0;
                v = 4.1 + (((h >> 6) & 63) - 32) / 200.0;
                y = 2.05 + ((h >> 12) & 7) * 0.03;
            } else if (k < 7) {
                u = k == 5 ? -1.43 : -0.57;
                v = 4;
                y = 2.42;
            } else {
                u = 3 + (((h >> 6) & 63) - 32) / 70.0;
                v = 1.55;
                y = 2.2 + (h & 63) / 63.0 * 1.6;
            }
            HallFrame.stand(role, u, v, y, B);
            d.sprite(B[0], B[1], B[2], 0.18f + 0.22f * a, time * 0.02f, FxAtlas.STAR, FxEmit.alpha(GOLD, a), 0.9f);
        }
        // Une pièce de lumière monte du comptoir de temps en temps.
        float life = (time * 0.008f) % 1f;
        HallFrame.stand(role, 0.9, 4.1, 2.1 + life * 1.4, B);
        d.sprite(B[0], B[1], B[2], 0.22f, time * 0.1f, FxAtlas.GEAR, FxEmit.alpha(GOLD, 0.7f * (1 - life)), 0.5f);
        HallFrame.stand(role, -1, 4, 2.65, B);
        d.halo(B[0], B[1], B[2], 0.9f, FxEmit.alpha(0xFFFFE0A0, 0.22f));
    }

    // ---------------------------------------------------------------- accueil

    /** Lueur d'un personnage quand on s'approche : onde au sol et halo à sa couleur, puis présence douce. */
    private static void welcome(FxDraw d, int role, float time) {
        float near = HallClient.nearness(role);
        float age = HallClient.welcomeAge(role, time);
        if (near <= 0 && age > 50) {
            return;
        }
        double x = HallFrame.spotX(role);
        double y = HallFrame.spotY(role);
        double z = HallFrame.spotZ(role);
        int color = ROLE[role];
        if (near > 0) {
            d.ground(x, y + 0.04, z, 1.4f, time * 0.01f, FxAtlas.RING, FxEmit.alpha(color, 0.35f * near));
            d.halo(x, y + 1.1, z, 2.4f, FxEmit.alpha(color, 0.12f * near));
        }
        if (age <= 50) {
            float t = age / 50f;
            float fade = (1 - t) * (com.arcadia.dungeon.client.fx.FxConfig.reducedFlashes() ? 0.4f : 1f);
            d.ground(x, y + 0.05, z, 0.6f + t * 2.6f, 0, FxAtlas.RING, FxEmit.alpha(color, 0.8f * fade));
            d.halo(x, y + 1.2, z, 2.6f + t * 1.5f, FxEmit.alpha(color, 0.35f * fade));
            for (int k = 0; k < 8; k++) {
                double a = k * Math.PI / 4 + time * 0.02;
                d.sprite(x + Math.cos(a) * 0.7, y + 0.3 + t * 2.2, z + Math.sin(a) * 0.7, 0.14f, 0, FxAtlas.DOT,
                        FxEmit.alpha(color, 0.9f * fade), 1);
            }
        }
    }
}
