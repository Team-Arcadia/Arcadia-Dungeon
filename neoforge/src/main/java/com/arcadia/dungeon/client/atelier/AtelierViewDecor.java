package com.arcadia.dungeon.client.atelier;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Décor de la vue 3D de l'Atelier : le sol (quadrillage, cercles, axes, silhouette d'un joueur pour l'échelle)
 * et le repère d'axes cliquable en bas à droite.
 */
final class AtelierViewDecor {

    private final AtelierScreen s;
    private final AtelierView.Camera camera;

    AtelierViewDecor(AtelierScreen screen) {
        this.s = screen;
        this.camera = screen.camera;
    }

    /** Segment du sol dont l'opacité décroît avec la distance au centre. */
    private void ground(GuiGraphics g, double x0, double z0, double x1, double z1, float width, int color, float base) {
        for (int i = 0; i < 4; i++) {
            double ax = x0 + (x1 - x0) * i / 4, az = z0 + (z1 - z0) * i / 4;
            double bx = x0 + (x1 - x0) * (i + 1) / 4, bz = z0 + (z1 - z0) * (i + 1) / 4;
            float fade = (float) Math.max(0, 1 - Math.hypot((ax + bx) / 2, (az + bz) / 2) / 60);
            AtelierView.line3(g, camera, ax, 0, az, bx, 0, bz, width, AtelierTheme.alpha(color | 0xFF000000, base * fade));
        }
    }

    /** Sol : quadrillage fin sur le bloc central, grandes lignes autour, disque sous le modèle, axes à l'origine. */
    void grid(GuiGraphics g) {
        boolean light = s.background == 2;
        int ink = light ? 0x101820 : AtelierTheme.BRONZE;
        float k = light ? 2f : s.background == 1 ? 1.6f : 1f;
        for (int i = -8; i <= 8; i += 2) {
            float a = i == 0 ? 0.30f : 0.10f;
            ground(g, i, -8, i, 8, 0.5f, ink, a * k);
            ground(g, -8, i, 8, i, 0.5f, ink, a * k);
        }
        for (int i = -40; i <= 40; i += 16) {
            ground(g, i, -40, i, 40, 0.6f, ink, 0.16f * k);
            ground(g, -40, i, 40, i, 0.6f, ink, 0.16f * k);
        }
        for (int r = 7; r <= 14; r += 7) {
            for (int i = 0; i < 24; i++) {
                double a0 = Math.PI * 2 * i / 24, a1 = Math.PI * 2 * (i + 1) / 24;
                AtelierView.line3(g, camera, Math.cos(a0) * r, 0, Math.sin(a0) * r, Math.cos(a1) * r, 0, Math.sin(a1) * r,
                        0.8f, AtelierTheme.alpha(ink | 0xFF000000, (r == 14 ? 0.16f : 0.08f) * k));
            }
        }
        for (int a = 0; a < 3; a++) {
            AtelierView.line3(g, camera, 0, 0, 0, a == 0 ? 16 : 0, a == 1 ? 16 : 0, a == 2 ? 16 : 0, 1.4f,
                    AtelierTheme.alpha(AtelierTheme.AXIS[a], 0.8f));
        }
        if (s.player) {
            // Silhouette d'un joueur (32 pixels de haut) pour l'échelle, à droite du modèle.
            int c = light ? 0x50203040 : 0x409AA3B5;
            box(g, 28, 24, -4, 8, 8, 8, c);
            box(g, 28, 12, -2, 8, 12, 4, c);
            box(g, 24, 12, -2, 4, 12, 4, c);
            box(g, 36, 12, -2, 4, 12, 4, c);
            box(g, 28, 0, -2, 4, 12, 4, c);
            box(g, 32, 0, -2, 4, 12, 4, c);
        }
    }

    private void box(GuiGraphics g, double x, double y, double z, double w, double h, double d, int color) {
        for (int i = 0; i < 4; i++) {
            double a = x + (i & 1) * w, b = z + (i >> 1) * d;
            AtelierView.line3(g, camera, a, y, b, a, y + h, b, 0.7f, color);
            double yy = y + (i & 1) * h, zz = z + (i >> 1) * d;
            AtelierView.line3(g, camera, x, yy, zz, x + w, yy, zz, 0.7f, color);
            double xx = x + (i & 1) * w, y2 = y + (i >> 1) * h;
            AtelierView.line3(g, camera, xx, y2, z, xx, y2, z + d, 0.7f, color);
        }
    }

    /** Repère d'axes en bas à droite : une boule par axe, cliquable pour regarder le long de cet axe. */
    void compass(GuiGraphics g) {
        int cx = s.vx + s.vw - 24, cy = s.vy + s.vh - 24;
        double tx = camera.tx * 16, ty = camera.ty * 16, tz = camera.tz * 16;
        float[] o = camera.project(tx, ty, tz);
        if (o == null || s.vw < 90 || s.vh < 70) {
            return;
        }
        float[][] ends = new float[3][];
        double longest = 0.001;
        for (int a = 0; a < 3; a++) {
            float[] p = camera.project(tx + (a == 0 ? 4 : 0), ty + (a == 1 ? 4 : 0), tz + (a == 2 ? 4 : 0));
            if (p == null) {
                return;
            }
            ends[a] = new float[] {p[0] - o[0], p[1] - o[1]};
            longest = Math.max(longest, Math.hypot(ends[a][0], ends[a][1]));
        }
        AtelierUi.soft(g, cx - 20, cy - 20, 40, 40, AtelierTheme.alpha(AtelierTheme.INK, 0.45f));
        String[] letters = {"X", "Y", "Z"};
        for (int a = 0; a < 3; a++) {
            int ex = cx + (int) Math.round(ends[a][0] / longest * 13), ey = cy + (int) Math.round(ends[a][1] / longest * 13);
            String name = "axis:" + a;
            float hover = s.ui.hover(name, ex - 4, ey - 4, 9, 9);
            int color = AtelierTheme.mix(AtelierTheme.AXIS[a], AtelierTheme.AMBER, hover);
            AtelierView.line(g, cx, cy, ex, ey, 1.5f, AtelierTheme.alpha(color, 0.85f));
            g.fill(ex - 2, ey - 4, ex + 3, ey + 5, color);
            g.fill(ex - 4, ey - 2, ex + 5, ey + 3, color);
            g.fill(ex - 3, ey - 3, ex + 4, ey + 4, color);
            g.pose().pushPose();
            g.pose().translate(ex - 1.5f, ey - 2.5f, 0);
            g.pose().scale(0.75f, 0.75f, 1);
            g.drawString(s.font(), letters[a], 0, 0, AtelierTheme.INK, false);
            g.pose().popPose();
            int view = a == 0 ? 1 : a == 1 ? 2 : 0;
            s.ui.hot(ex - 4, ey - 4, 9, 9, name, () -> camera.preset(view), s.t("view." + view), "view." + view);
        }
    }
}
