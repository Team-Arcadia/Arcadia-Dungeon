package com.arcadia.dungeon.client.atelier;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Planche zoomable d'une texture dans un rectangle de l'écran : zoom par paliers entiers (jusqu'à {@value #MAX}×) vers
 * le curseur, déplacement, grille de pixels, case visée. Les paliers entiers gardent chaque pixel de texture aligné
 * sur l'écran : ce que l'on voit sous le curseur est exactement le pixel peint.
 */
final class AtelierCanvas {

    static final float MAX = 64;
    /** Paliers au-delà de « tout voir » ; en dessous, la planche tient dans son rectangle. */
    private static final float[] STEPS = {0.25f, 0.5f, 1, 2, 3, 4, 6, 8, 12, 16, 24, 32, 48, 64};

    /** 0 : toute la texture dans le rectangle ; sinon le zoom (pixels d'écran par pixel de texture). */
    float zoom;
    /** Position du pixel (0, 0) de la texture par rapport au coin du rectangle, quand zoom > 0. */
    int offX, offY;
    int rx, ry, rw, rh, tw, th;

    void place(int x, int y, int w, int h, int textureW, int textureH) {
        if (textureW != tw || textureH != th) {
            zoom = 0;
        }
        rx = x;
        ry = y;
        rw = w;
        rh = h;
        tw = textureW;
        th = textureH;
    }

    /** Cadrage du « tout voir » : un rectangle de texture {@code u0, v0, u1, v1}, ou {@code null} pour toute la texture. */
    private int[] focus;

    /** Cadre le « tout voir » sur ce rectangle de texture (bornes ramenées dans la texture), ou sur toute la texture. */
    void focus(int[] rect) {
        // La marge peut déborder de la texture : le contenu reste centré même près d'un bord.
        if (rect != null && (rect[2] <= Math.max(0, rect[0]) || rect[3] <= Math.max(0, rect[1])
                || rect[0] >= tw || rect[1] >= th)) {
            rect = null;
        }
        focus = rect;
    }

    int[] focusRect() {
        return focus;
    }

    private int fw() {
        return focus == null ? tw : focus[2] - focus[0];
    }

    private int fh() {
        return focus == null ? th : focus[3] - focus[1];
    }

    /** Zoom « tout voir » : entier dès qu'il dépasse 1, pour que chaque pixel garde la même taille à l'écran. */
    float fit() {
        float f = Math.max(0.01f, Math.min(MAX / 2, Math.min((float) rw / fw(), (float) rh / fh())));
        return f >= 1 ? (float) Math.floor(f) : f;
    }

    float scale() {
        return zoom <= 0 ? fit() : zoom;
    }

    /** {@code x, y, zoom} : coin du pixel (0, 0) à l'écran et zoom. */
    float[] box() {
        if (zoom > 0) {
            return new float[] {rx + offX, ry + offY, zoom};
        }
        // Tout voir : planche centrée dans son rectangle.
        float f = fit();
        int u0 = focus == null ? 0 : focus[0], v0 = focus == null ? 0 : focus[1];
        float x = rx + Math.round((rw - fw() * f) / 2 - u0 * f), y = ry + Math.round((rh - fh() * f) / 2 - v0 * f);
        return new float[] {x, y, f};
    }

    boolean inside(double mx, double my) {
        return mx >= rx && my >= ry && mx < rx + rw && my < ry + rh;
    }

    /** Pixel de texture sous ce point, ou {@code null} hors de l'image ou du rectangle. */
    int[] pixel(double mx, double my) {
        if (!inside(mx, my)) {
            return null;
        }
        float[] b = box();
        int x = (int) Math.floor((mx - b[0]) / b[2]), y = (int) Math.floor((my - b[1]) / b[2]);
        return x >= 0 && y >= 0 && x < tw && y < th ? new int[] {x, y} : null;
    }

    /** Molette : palier suivant ou précédent, le pixel sous le curseur reste sous le curseur. */
    void zoomAt(double mx, double my, double amount) {
        float[] b = box();
        float now = b[2], next = now;
        if (amount > 0) {
            for (float step : STEPS) {
                if (step > now + 1e-4f) {
                    next = step;
                    break;
                }
            }
        } else {
            next = 0;
            for (int i = STEPS.length - 1; i >= 0; i--) {
                if (STEPS[i] < now - 1e-4f) {
                    next = STEPS[i];
                    break;
                }
            }
            if (next <= fit()) {
                zoom = 0;
                return;
            }
        }
        double tx = (mx - b[0]) / now, ty = (my - b[1]) / now;
        zoom = next;
        offX = (int) Math.round(mx - rx - tx * next);
        offY = (int) Math.round(my - ry - ty * next);
        clamp();
    }

    /** Zoom donné ({@code z} ≤ 0 : tout voir), centré sur le pixel {@code cx, cy}. */
    void zoomTo(float z, int cx, int cy) {
        zoom = z <= fit() ? 0 : Math.min(MAX, z);
        if (zoom > 0) {
            offX = Math.round(rw / 2f - (cx + 0.5f) * zoom);
            offY = Math.round(rh / 2f - (cy + 0.5f) * zoom);
            clamp();
        }
    }

    /**
     * Zoome sur le rectangle de texture {@code u0, v0, u1, v1}, avec une marge, centré (sans vide inutile au bord de la
     * texture) ; {@code null} : toute la texture. La molette et le déplacement gardent accès au reste.
     */
    void frame(double[] rect) {
        zoom = 0;
        if (rect == null) {
            return;
        }
        double m = Math.max(2, Math.max(rect[2] - rect[0], rect[3] - rect[1]) / 16);
        // Marge non bornée à la texture : le contenu reste centré même collé à un bord.
        double u0 = rect[0] - m, v0 = rect[1] - m, u1 = rect[2] + m, v1 = rect[3] + m;
        float z = (float) Math.min(MAX / 2, Math.min(rw / (u1 - u0), rh / (v1 - v0)));
        z = z >= 1 ? (float) Math.floor(z) : z;
        if (z <= fit()) {
            return;
        }
        zoom = z;
        offX = (int) Math.round(rw / 2.0 - (u0 + u1) / 2 * z);
        offY = (int) Math.round(rh / 2.0 - (v0 + v1) / 2 * z);
    }

    void pan(double dx, double dy) {
        if (zoom > 0) {
            offX += (int) Math.round(dx);
            offY += (int) Math.round(dy);
            clamp();
        }
    }

    /** Garde au moins un quart du rectangle couvert par l'image. */
    private void clamp() {
        int w = Math.round(tw * zoom), h = Math.round(th * zoom);
        offX = Math.max(-w + rw / 4, Math.min(rw - rw / 4, offX));
        offY = Math.max(-h + rh / 4, Math.min(rh - rh / 4, offY));
    }

    private static final net.minecraft.resources.ResourceLocation CHECKER =
            com.arcadia.dungeon.ArcadiaDungeon.id("atelier/checker");
    private static boolean checkerReady;

    /** Texture du damier (cases de 8 px, deux tons), créée au premier dessin et gardée par le gestionnaire. */
    private static net.minecraft.resources.ResourceLocation checker() {
        if (!checkerReady) {
            checkerReady = true;
            com.mojang.blaze3d.platform.NativeImage image = new com.mojang.blaze3d.platform.NativeImage(16, 16, false);
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    // Couleurs 0xFF1A1E27 et 0xFF232835, dans l'ordre ABGR de l'image.
                    image.setPixelRGBA(x, y, (x / 8 + y / 8 & 1) == 0 ? 0xFF271E1A : 0xFF352823);
                }
            }
            net.minecraft.client.Minecraft.getInstance().getTextureManager().register(CHECKER,
                    new net.minecraft.client.renderer.texture.DynamicTexture(image));
        }
        return CHECKER;
    }

    /** Dessine la partie visible de la texture, puis la grille de pixels à partir de 8×. */
    void draw(GuiGraphics g, boolean grid) {
        float[] b = box();
        float z = b[2];
        g.enableScissor(rx, ry, rx + rw, ry + rh);
        // Damier sous les pixels transparents : une texture de 16 px répétée, un seul rectangle par image.
        // Seulement sous la planche : autour, le fond de la vue reste uni.
        int cx0 = Math.max(rx, Math.round(b[0])), cy0 = Math.max(ry, Math.round(b[1]));
        int cx1 = Math.min(rx + rw, Math.round(b[0] + tw * z)), cy1 = Math.min(ry + rh, Math.round(b[1] + th * z));
        if (cx1 > cx0 && cy1 > cy0) {
            g.blit(checker(), cx0, cy0, 0f, 0f, cx1 - cx0, cy1 - cy0, 16, 16);
        }
        if (zoom <= 0 && focus == null) {
            g.blit(AtelierView.TEXTURE, Math.round(b[0]), Math.round(b[1]), Math.round(tw * z), Math.round(th * z), 0f, 0f,
                    tw, th, tw, th);
        } else {
            int x0 = Math.max(0, (int) Math.floor((rx - b[0]) / z)), y0 = Math.max(0, (int) Math.floor((ry - b[1]) / z));
            int x1 = Math.min(tw, (int) Math.ceil((rx + rw - b[0]) / z)), y1 = Math.min(th, (int) Math.ceil((ry + rh - b[1]) / z));
            if (x1 > x0 && y1 > y0) {
                g.blit(AtelierView.TEXTURE, Math.round(b[0] + x0 * z), Math.round(b[1] + y0 * z), Math.round((x1 - x0) * z),
                        Math.round((y1 - y0) * z), x0, y0, x1 - x0, y1 - y0, tw, th);
                if (grid && z >= 8) {
                    int line = AtelierTheme.alpha(0xFF000000, 0.35f);
                    int gx0 = x0, gy0 = y0, gx1 = x1, gy1 = y1;
                    // Toutes les lignes de la grille en un seul lot de sommets.
                    g.drawManaged(() -> {
                        for (int x = gx0; x <= gx1; x++) {
                            int sx = Math.round(b[0] + x * z);
                            g.fill(sx, Math.round(b[1] + gy0 * z), sx + 1, Math.round(b[1] + gy1 * z), line);
                        }
                        for (int y = gy0; y <= gy1; y++) {
                            int sy = Math.round(b[1] + y * z);
                            g.fill(Math.round(b[0] + gx0 * z), sy, Math.round(b[0] + gx1 * z), sy + 1, line);
                        }
                    });
                }
            }
        }
        g.disableScissor();
    }

    /** Contour des pixels qu'un pinceau de {@code size} poserait au pixel visé. */
    void brush(GuiGraphics g, int[] p, int size, int color) {
        if (p == null) {
            return;
        }
        float[] b = box();
        int x0 = p[0] - (size - 1) / 2, y0 = p[1] - (size - 1) / 2;
        g.enableScissor(rx, ry, rx + rw, ry + rh);
        g.renderOutline(Math.round(b[0] + x0 * b[2]) - 1, Math.round(b[1] + y0 * b[2]) - 1,
                Math.max(1, Math.round(size * b[2])) + 2, Math.max(1, Math.round(size * b[2])) + 2, color);
        g.disableScissor();
    }

    /** Rectangle de texture {@code u0, v0, u1, v1} vers l'écran {@code x, y, w, h}. */
    int[] screen(double u0, double v0, double u1, double v1) {
        float[] b = box();
        int x = Math.round(b[0] + (float) u0 * b[2]), y = Math.round(b[1] + (float) v0 * b[2]);
        return new int[] {x, y, Math.max(1, Math.round(b[0] + (float) u1 * b[2]) - x),
                Math.max(1, Math.round(b[1] + (float) v1 * b[2]) - y)};
    }
}
