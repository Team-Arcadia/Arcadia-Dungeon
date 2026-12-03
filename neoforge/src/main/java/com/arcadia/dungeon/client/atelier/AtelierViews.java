package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.ui.DockLayout;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * Vue centrale scindée en 1 à 4 vues, chacune avec sa caméra et son mode d'affichage (perspective, face, côté,
 * dessus, ou l'image : la texture en grand en Peinture, la planche d'UV en Édition). La sélection reste celle du
 * document, commune à toutes. Une seule vue a la main : sa caméra est la caméra de l'écran ({@code s.camera}), ce qui
 * garde tel quel le code de la vue 3D ; un clic ou la molette dans une autre vue lui donne la main.
 */
final class AtelierViews {

    private static final String[] PRESET = {"front", "side", "top", "perspective"};

    private final AtelierScreen s;
    private final AtelierView.Camera[] cams = new AtelierView.Camera[4];
    private final String[] modes = {"perspective", "front", "side", "top"};
    private List<int[]> rects = List.of(new int[4]);
    int active;
    /** Vue qui montre l'image (ou la planche), ou -1. */
    int canvasSlot = -1;

    AtelierViews(AtelierScreen s) {
        this.s = s;
        for (int i = 0; i < 4; i++) {
            cams[i] = new AtelierView.Camera();
        }
    }

    int count() {
        return rects.size();
    }

    int[] rect(int slot) {
        return rects.get(slot).clone();
    }

    /** Mode d'une vue ; chaîne vide hors des quatre vues (auto-test, MCP). */
    String mode(int slot) {
        return slot < 0 || slot >= modes.length ? "" : modes[slot];
    }

    /** Rectangles du calcul de la disposition ; la vue qui a la main devient le rectangle de la vue de l'écran. */
    void layout(List<int[]> r, DockLayout d) {
        rects = r.isEmpty() ? List.of(new int[4]) : r;
        for (int i = 0; i < 4; i++) {
            modes[i] = d.viewMode(i);
        }
        if (active >= rects.size()) {
            activate(0);
        }
        canvasSlot = -1;
        if (s.tab != 2 && count() > 1) {
            for (int i = 0; i < count() && canvasSlot < 0; i++) {
                if ("image".equals(modes[i])) {
                    canvasSlot = i;
                }
            }
            if (canvasSlot >= 0 && s.tab == 1 && !s.image.on) {
                // Une vue « image » en Peinture : l'éditeur d'image est ouvert dans cette vue.
                s.image.on = true;
                AtelierLayers.ensure(s.doc);
            } else if (canvasSlot >= 0 && s.tab == 0) {
                s.uvt.on = true;
            }
        }
        if (canvasSlot < 0 && (s.tab == 1 && s.image.on || s.tab == 0 && s.uvt.on)) {
            canvasSlot = 0;
        }
        int[] a = rects.get(active);
        s.vx = a[0];
        s.vy = a[1];
        s.vw = a[2];
        s.vh = a[3];
    }

    /** Nouvelle grille ou nouveau préréglage : chaque vue reprend la cible de la vue principale et son mode. */
    void reset(DockLayout d) {
        activate(0);
        for (int i = 0; i < 4; i++) {
            modes[i] = d.viewMode(i);
        }
        for (int i = 1; i < 4; i++) {
            cams[i] = new AtelierView.Camera();
            cams[i].tx = s.camera.tx;
            cams[i].ty = s.camera.ty;
            cams[i].tz = s.camera.tz;
            cams[i].dist = s.camera.dist;
            apply(cams[i], modes[i]);
        }
    }

    /** Change le mode d'une vue : les vues 3D prennent l'orientation correspondante. */
    void mode(int slot, String mode) {
        modes[slot] = mode;
        apply(slot == active ? s.camera : cams[slot], mode);
    }

    private static void apply(AtelierView.Camera cam, String mode) {
        for (int i = 0; i < PRESET.length; i++) {
            if (PRESET[i].equals(mode)) {
                cam.preset(i);
            }
        }
    }

    /** Donne la main à une vue : la caméra de l'écran est rangée, celle de la vue est reprise. */
    void activate(int slot) {
        if (slot == active || slot < 0 || slot >= 4) {
            return;
        }
        cams[active].copyFrom(s.camera);
        s.camera.copyFrom(cams[slot]);
        active = slot;
        if (slot < rects.size()) {
            int[] a = rects.get(slot);
            s.vx = a[0];
            s.vy = a[1];
            s.vw = a[2];
            s.vh = a[3];
        }
    }

    /** Vue sous la souris, ou -1. */
    int at(double mx, double my) {
        for (int i = 0; i < rects.size(); i++) {
            int[] r = rects.get(i);
            if (mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]) {
                return i;
            }
        }
        return -1;
    }

    /** Vrai si un clic à cet endroit va à l'image : vue unique, ou vue de l'image sous la souris. */
    boolean canvasHit(double mx, double my) {
        return count() == 1 || canvasSlot >= 0 && at(mx, my) == canvasSlot;
    }

    /** Donne la main à la vue suivante (raccourci). */
    void next() {
        activate((active + 1) % count());
    }

    // ---------------------------------------------------------------- dessin

    void draw(GuiGraphics g, int mx, int my, float partial) {
        if (count() == 1) {
            if (canvasSlot == 0) {
                AtelierImageDraw.canvas(s, g, AtelierImageActions.canvas(s), s.tab == 1, mx, my, partial);
            } else {
                s.view.draw(g, mx, my, partial);
            }
            return;
        }
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < count(); i++) {
            if (i != active) {
                order.add(i);
            }
        }
        order.add(active);
        for (int i : order) {
            slot(g, i, mx, my, partial);
        }
        int[] a = rects.get(active);
        s.vx = a[0];
        s.vy = a[1];
        s.vw = a[2];
        s.vh = a[3];
        for (int i = 0; i < count(); i++) {
            label(g, i);
        }
    }

    private void slot(GuiGraphics g, int i, int mx, int my, float partial) {
        int[] r = rects.get(i);
        s.vx = r[0];
        s.vy = r[1];
        s.vw = r[2];
        s.vh = r[3];
        if (r[2] <= 0 || r[3] <= 0) {
            return;
        }
        boolean inside = at(mx, my) == i;
        int hx = inside ? mx : -9999, hy = inside ? my : -9999;
        if (i == canvasSlot) {
            AtelierImageDraw.canvas(s, g, AtelierImageActions.canvas(s), s.tab == 1, hx, hy, partial);
            return;
        }
        if (i == active) {
            s.view.draw(g, hx, hy, partial);
            return;
        }
        AtelierView.Camera keep = new AtelierView.Camera();
        keep.copyFrom(s.camera);
        s.camera.copyFrom(cams[i]);
        s.view.still = true;
        try {
            s.view.draw(g, hx, hy, partial);
        } finally {
            s.view.still = false;
            cams[i].copyFrom(s.camera);
            s.camera.copyFrom(keep);
        }
    }

    /** Nom du mode en haut à gauche de chaque vue (clic : choisir le mode) ; filet bleu autour de celle qui a la main. */
    private void label(GuiGraphics g, int i) {
        int[] r = rects.get(i);
        if (r[2] < 40 || r[3] < 20) {
            return;
        }
        if (i == active) {
            g.renderOutline(r[0], r[1], r[2], r[3], AtelierTheme.ARCANE_EDGE);
        }
        String text = s.t("viewmode." + (i == canvasSlot && s.tab == 0 ? "uv" : modes[i]));
        int w = Math.min(r[2] - 8, s.font().width(text) + 16), x = r[0] + 4, y = r[1] + 4;
        String name = "viewmode:" + i;
        float hover = s.ui.hover(name, x, y, w, 12);
        AtelierUi.control(g, x, y, w, 12, hover, i == active);
        g.drawString(s.font(), AtelierUi.fit(s.font(), text, w - 14), x + 4, y + 2, AtelierTheme.TEXT, false);
        AtelierIcons.draw(g, AtelierIcons.CHEVRON_DOWN, x + w - 10, y + 2, 8, AtelierTheme.TEXT_DIM);
        int slot = i;
        s.ui.hot(x, y, w, 12, name, () -> {
            activate(slot);
            List<AtelierUi.Item> items = new ArrayList<>();
            for (String m : DockLayout.VIEW_MODES) {
                if (!m.equals("image") || s.tab != 2) {
                    items.add(new AtelierUi.Item((m.equals(modes[slot]) ? "✔ " : "   ")
                            + s.t("viewmode." + (m.equals("image") && s.tab == 0 ? "uv" : m)),
                            () -> s.dock.viewMode(slot, m)));
                }
            }
            s.contextMenu(items);
        }, s.t("viewmode.tip"), "");
    }
}
