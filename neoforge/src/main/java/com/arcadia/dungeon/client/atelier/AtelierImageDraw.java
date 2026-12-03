package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.image.Layer;
import com.arcadia.dungeon.core.image.Layers;
import com.arcadia.dungeon.core.image.Mask;
import com.arcadia.dungeon.core.model.UvLayout;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/**
 * Dessin des vues agrandies de l'Atelier (éditeur d'image et dépliage UV) : planche en grand avec grille de pixels,
 * îles d'UV et leur nom au survol, sélection, aperçu des formes, loupe du pixel visé, aperçu 3D réduit ; panneau des
 * calques et panneau des réglages.
 */
final class AtelierImageDraw {

    private AtelierImageDraw() {}

    /** Coins de l'aperçu 3D réduit : {@code x, y, w, h} dans la vue. */
    static int[] inset(AtelierScreen s) {
        if (s.views.count() > 1) {
            // Vue scindée : les autres vues montrent déjà le modèle, pas d'aperçu réduit.
            return new int[] {s.vx, s.vy, 0, 0};
        }
        int w = Math.max(80, Math.min(s.vw / 3, 220)), h = Math.max(60, Math.min(s.vh / 3, 170));
        return new int[] {s.vx + s.vw - w - 6, s.vy + s.vh - h - 6, w, h};
    }

    /** Planche en grand dans la vue, puis l'aperçu 3D réduit dans son coin. */
    static void canvas(AtelierScreen s, GuiGraphics g, AtelierCanvas c, boolean image, int mx, int my, float partial) {
        AtelierDoc doc = s.doc;
        c.place(s.vx, s.vy, s.vw, s.vh, doc.width(), doc.height());
        if (!image) {
            s.uvt.frame();
        }
        g.fill(s.vx, s.vy, s.vx + s.vw, s.vy + s.vh, AtelierTheme.INK);
        c.draw(g, true);
        int[] in = inset(s);
        boolean overInset = mx >= in[0] && my >= in[1] && mx < in[0] + in[2] && my < in[1] + in[3];
        // Pixel visé : seulement sur la planche, pas sous l'aperçu 3D réduit.
        int[] p = overInset ? null : c.pixel(mx, my);
        g.enableScissor(c.rx, c.ry, c.rx + c.rw, c.ry + c.rh);
        // Mesuré : un contour par île (quatre traits, ~400 îles) coûtait la moitié de l'image, chaque trait vidant
        // son lot de sommets. Tous les traits de la planche partent maintenant en un seul lot.
        g.drawManaged(() -> overlays(s, g, c, image, p, mx, my));
        g.disableScissor();
        AtelierUvPixels.overlay(s, g, c);
        if (image && p != null) {
            c.brush(g, p, s.image.tool == AtelierImage.PENCIL ? 1 : s.paint.size, AtelierTheme.AMBER);
        }
        // Aperçu 3D réduit, mis à jour en direct.
        int[] r = inset(s);
        int vx = s.vx, vy = s.vy, vw = s.vw, vh = s.vh;
        if (r[2] > 0) {
            AtelierUi.well(g, r[0] - 1, r[1] - 1, r[2] + 2, r[3] + 2, 0, 0);
            s.vx = r[0];
            s.vy = r[1];
            s.vw = r[2];
            s.vh = r[3];
            try {
                s.view.draw(g, -9999, -9999, partial);
            } finally {
                s.vx = vx;
                s.vy = vy;
                s.vw = vw;
                s.vh = vh;
            }
        }
        Font font = s.font();
        String info = Math.round(c.scale() * 100) + " %" + (p == null ? "" : String.format(Locale.ROOT,
                "  ·  %d, %d  ·  #%06x", p[0], p[1], doc.pixels()[p[1] * doc.width() + p[0]] & 0xFFFFFF));
        AtelierUi.soft(g, s.vx + 4, s.vy + s.vh - 16, font.width(info) + 8, 12, AtelierTheme.alpha(AtelierTheme.PANEL, 0.85f));
        g.drawString(font, info, s.vx + 8, s.vy + s.vh - 14, AtelierTheme.TEXT, false);
        if (p != null && c.scale() < 8 && !s.over.blocking()) {
            // Loupe dans un coin de la vue, du côté opposé au curseur : elle ne cache jamais le pixel visé ni son
            // voisinage, et au-delà de 8× les pixels sont déjà assez grands pour s'en passer.
            int size = 58, lx = s.vx + 6, ly = s.vy + s.vh - 22 - size;
            if (mx < s.vx + s.vw / 3 && my > s.vy + s.vh / 2) {
                ly = s.vy + 6;
            }
            loupe(s, g, lx + 2, ly + 2, p[0], p[1]);
        }
    }

    /** Îles d'UV (survolée éclairée), sélection et aperçu des formes : de simples rectangles, dessinés en un lot. */
    private static void overlays(AtelierScreen s, GuiGraphics g, AtelierCanvas c, boolean image, int[] p, int mx, int my) {
        if (!image || s.image.showIslands) {
            UvLayout.Island hover = p == null ? null : s.uvt.at(p[0] + 0.5, p[1] + 0.5);
            for (UvLayout.Island i : s.uvt.islands()) {
                int[] r = c.screen(i.u0(), i.v0(), i.u1(), i.v1());
                if (i == hover || hover != null && AtelierUvTools.key(i).equals(AtelierUvTools.key(hover))) {
                    g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], AtelierTheme.alpha(AtelierTheme.ARCANE, 0.18f));
                }
                g.renderOutline(r[0], r[1], r[2], r[3], AtelierTheme.alpha(AtelierTheme.ARCANE_SOFT, image ? 0.6f : 0.9f));
            }
            if (hover != null && c.inside(mx, my)) {
                s.ui.tip = s.uvt.describe(hover);
            }
        }
        if (image) {
            selection(s, g, c);
            preview(s, g, c, mx, my);
        }
    }

    /** Peinture dans la vue 3D : loupe du pixel de texture visé sous le curseur. */
    static void hoverLoupe(AtelierScreen s, GuiGraphics g, int mx, int my) {
        if (s.tab != 1 || s.image.on || !s.inView(mx, my) || s.drag != 0 && s.drag != AtelierScreen.PAINT) {
            return;
        }
        AtelierMesh.Hit hit = s.view.pick(mx, my);
        if (hit != null) {
            int[] p = s.side.stroke.texel(hit);
            loupe(s, g, mx + 14, my + 14, p[0], p[1]);
            String at = p[0] + ", " + p[1];
            g.drawString(s.font(), at, Math.min(mx + 14, s.width - 60), Math.min(my + 14, s.height - 64) + 56,
                    AtelierTheme.TEXT, true);
        }
    }

    // Contour de la sélection gardé d'une image à l'autre : refait seulement quand la sélection change.
    private static Mask edgeMask;
    private static int edgeVersion;
    /** Segments {@code ligne, début, fin} : bords haut et bas (horizontaux), gauche et droit (verticaux). */
    private static int[][] edges = new int[4][0];

    /**
     * Bords de la sélection réunis en segments : une ligne droite de cent pixels fait un segment, pas cent. Indices
     * 0 haut, 1 bas, 2 gauche, 3 droit ; chaque segment tient trois entiers (rangée ou colonne du pixel sélectionné,
     * premier pixel, pixel après le dernier).
     */
    private static int[][] edges(Mask m) {
        if (m == edgeMask && m.version() == edgeVersion) {
            return edges;
        }
        java.util.List<java.util.stream.IntStream.Builder> out = java.util.List.of(java.util.stream.IntStream.builder(),
                java.util.stream.IntStream.builder(), java.util.stream.IntStream.builder(),
                java.util.stream.IntStream.builder());
        for (int side = 0; side < 4; side++) {
            boolean horizontal = side < 2;
            int lines = horizontal ? m.height : m.width, length = horizontal ? m.width : m.height;
            int d = side % 2 == 0 ? -1 : 1;
            for (int line = 0; line < lines; line++) {
                int start = -1;
                for (int i = 0; i <= length; i++) {
                    boolean edge = i < length && (horizontal ? m.contains(i, line) && !m.contains(i, line + d)
                            : m.contains(line, i) && !m.contains(line + d, i));
                    if (edge && start < 0) {
                        start = i;
                    } else if (!edge && start >= 0) {
                        out.get(side).add(line);
                        out.get(side).add(start);
                        out.get(side).add(i);
                        start = -1;
                    }
                }
            }
        }
        edges = new int[][] {out.get(0).build().toArray(), out.get(1).build().toArray(), out.get(2).build().toArray(),
                out.get(3).build().toArray()};
        edgeMask = m;
        edgeVersion = m.version();
        return edges;
    }

    /** Contour de la sélection (bords entre pixels dedans et dehors, partie visible seulement). */
    private static void selection(AtelierScreen s, GuiGraphics g, AtelierCanvas c) {
        Mask m = s.image.mask;
        if (m == null || m.empty()) {
            return;
        }
        float[] b = c.box();
        float z = b[2];
        int x0 = Math.max(0, (int) ((c.rx - b[0]) / z)), y0 = Math.max(0, (int) ((c.ry - b[1]) / z));
        int x1 = Math.min(m.width, (int) Math.ceil((c.rx + c.rw - b[0]) / z) + 1);
        int y1 = Math.min(m.height, (int) Math.ceil((c.ry + c.rh - b[1]) / z) + 1);
        int color = (System.currentTimeMillis() / 300 & 1) == 0 ? 0xFFFFFFFF : AtelierTheme.AMBER;
        int[][] all = edges(m);
        for (int side = 0; side < 4; side++) {
            boolean horizontal = side < 2;
            int[] e = all[side];
            int lo = horizontal ? y0 : x0, hi = horizontal ? y1 : x1, from = horizontal ? x0 : y0, to = horizontal ? x1 : y1;
            for (int i = 0; i < e.length; i += 3) {
                if (e[i] < lo || e[i] >= hi || e[i + 2] <= from || e[i + 1] >= to) {
                    continue;
                }
                // Trait d'un pixel d'écran, du côté intérieur du pixel sélectionné.
                int near = Math.round(b[horizontal ? 1 : 0] + (e[i] + (side % 2)) * z) - side % 2;
                int a0 = Math.round(b[horizontal ? 0 : 1] + Math.max(from, e[i + 1]) * z);
                int a1 = Math.round(b[horizontal ? 0 : 1] + Math.min(to, e[i + 2]) * z);
                if (horizontal) {
                    g.fill(a0, near, a1, near + 1, color);
                } else {
                    g.fill(near, a0, near + 1, a1, color);
                }
            }
        }
    }

    /** Cadre d'une sélection en cours (rectangle, ellipse) et tracé du lasso. */
    private static void preview(AtelierScreen s, GuiGraphics g, AtelierCanvas c, int mx, int my) {
        AtelierImage im = s.image;
        if (s.drag != AtelierImage.DRAG) {
            return;
        }
        // L'outil du geste, figé à l'appui : un raccourci tapé pendant le glisser ne change pas l'aperçu.
        int tool = im.gestureTool();
        if (tool == AtelierImage.SEL_RECT || tool == AtelierImage.SEL_ELLIPSE) {
            int[] r = c.screen(Math.min(im.startX, im.lastX), Math.min(im.startY, im.lastY),
                    Math.max(im.startX, im.lastX) + 1, Math.max(im.startY, im.lastY) + 1);
            g.renderOutline(r[0], r[1], r[2], r[3], AtelierTheme.AMBER);
        } else if (tool == AtelierImage.LASSO) {
            for (int[] q : im.lasso) {
                int[] r = c.screen(q[0], q[1], q[0] + 1, q[1] + 1);
                g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], AtelierTheme.alpha(AtelierTheme.AMBER, 0.7f));
            }
        }
    }

    /** Loupe : 9 × 9 pixels autour du pixel visé, agrandis, le pixel visé entouré. */
    static void loupe(AtelierScreen s, GuiGraphics g, int x, int y, int px, int py) {
        AtelierDoc doc = s.doc;
        int cell = 6, n = 9, size = cell * n;
        x = Math.min(x, s.width - size - 4);
        y = Math.min(y, s.height - size - 4);
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        AtelierUi.soft(g, x - 2, y - 2, size + 4, size + 4, AtelierTheme.BRONZE);
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int tx = px + i - n / 2, ty = py + j - n / 2;
                int c = tx < 0 || ty < 0 || tx >= doc.width() || ty >= doc.height() ? 0xFF000000
                        : doc.pixels()[ty * doc.width() + tx];
                g.fill(x + i * cell, y + j * cell, x + (i + 1) * cell, y + (j + 1) * cell,
                        c >>> 24 == 0 ? ((i + j & 1) == 0 ? 0xFF1A1E27 : 0xFF232835) : c | 0xFF000000);
            }
        }
        g.renderOutline(x + n / 2 * cell - 1, y + n / 2 * cell - 1, cell + 2, cell + 2, 0xFFFFFFFF);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- panneaux

    /** Panneau des calques (bas à gauche) : liste du haut vers le bas, puis boutons. */
    static void layers(AtelierScreen s, GuiGraphics g) {
        if (!s.panel(g, 1)) {
            return;
        }
        Font font = s.font();
        AtelierImage im = s.image;
        int x = s.px[1] + 4, y = s.py[1] + AtelierTheme.HEAD + 4, w = s.pw[1] - 8, bottom = s.py[1] + s.ph[1] - 4;
        Layers layers = s.doc.layers;
        int count = layers == null ? 1 : layers.size();
        for (int k = count - 1; k >= 0 && y + 14 <= bottom - 34; k--) {
            int index = k;
            Layer l = layers == null ? null : layers.get(k);
            boolean active = layers == null || layers.active() == k;
            AtelierUi.row(g, x, y, w, 14, s.ui.hover("layer:" + k, x, y, w, 14), active);
            boolean visible = l == null || l.visible;
            g.drawString(font, visible ? "◉" : "○", x + 3, y + 3, visible ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM, false);
            s.ui.hot(x, y, 12, 14, "layer.eye:" + k, () -> {
                im.layerSelect(index);
                im.layerSet(null, null, !im.layers().current().visible, null);
            }, s.t("img.layer_hide"), "");
            String meta = l == null ? "" : s.t("img.blend." + l.blend.id()) + " " + Math.round(l.opacity * 100) + "%"
                    + (l.alphaLock ? " α" : "");
            int metaW = font.width(meta);
            g.drawString(font, AtelierUi.fit(font, l == null ? s.t("img.background") : im.layerLabel(l.name), w - 20 - metaW), x + 14,
                    y + 3, AtelierTheme.TEXT, false);
            g.drawString(font, meta, x + w - metaW - 3, y + 3, AtelierTheme.TEXT_DIM, false);
            s.ui.hot(x + 12, y, w - 12, 14, "layer:" + k, () -> im.layerSelect(index), null, "");
            y += 15;
        }
        layerButtons(s, g, x, bottom - 32, w, bottom, layers);
    }

    /** Groupes de boutons des calques : ajouter / supprimer, ordre et fusion, réglages du calque actif. */
    private static final String[][] LAYER_IDS = {{"img.layer_add", "img.layer_delete"},
            {"img.layer_up", "img.layer_down", "img.layer_merge"},
            {"img.layer_blend", "img.layer_opacity_down", "img.layer_opacity_up", "img.alpha_lock"}};
    private static final int[][] LAYER_ICONS = {{AtelierIcons.PLUS, AtelierIcons.TRASH},
            {AtelierIcons.CHEVRON_UP, AtelierIcons.CHEVRON_DOWN, AtelierIcons.MERGE_DOWN},
            {AtelierIcons.BLEND, AtelierIcons.OPACITY_DOWN, AtelierIcons.OPACITY_UP, AtelierIcons.ALPHA_LOCK}};

    private static void layerButtons(AtelierScreen s, GuiGraphics g, int x, int y, int w, int bottom, Layers layers) {
        int size = 15, bx = x, by = y;
        int count = layers == null ? 1 : layers.size(), active = layers == null ? 0 : layers.active();
        Layer l = layers == null ? null : layers.current();
        for (int gi = 0; gi < LAYER_IDS.length; gi++) {
            int gw = LAYER_IDS[gi].length * (size + 1) - 1;
            if (bx > x && bx + gw > x + w) {
                bx = x;
                by += size + 2;
            }
            if (by + size > bottom + 1) {
                return;
            }
            for (int i = 0; i < LAYER_IDS[gi].length; i++) {
                String id = LAYER_IDS[gi][i];
                boolean enabled = switch (id) {
                    case "img.layer_delete" -> count > 1;
                    case "img.layer_up" -> active < count - 1;
                    case "img.layer_down", "img.layer_merge" -> active > 0;
                    case "img.layer_opacity_down" -> l != null && l.opacity > 0.001f;
                    case "img.layer_opacity_up" -> l != null && l.opacity < 0.999f;
                    default -> true;
                };
                boolean on = "img.alpha_lock".equals(id) && l != null && l.alphaLock;
                float hover = enabled ? s.ui.hover(id, bx, by, size, size) : 0;
                AtelierUi.ghost(g, bx, by, size, size, hover, on);
                int tint = !enabled ? AtelierTheme.TEXT_FAINT : on ? AtelierTheme.ARCANE
                        : AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, hover);
                AtelierIcons.draw(g, LAYER_ICONS[gi][i], bx + 1, by + 1, size - 2, tint);
                s.ui.hot(bx, by, size, size, id, enabled ? () -> s.act.run(id) : () -> {}, s.actionLabel(id)
                        + (enabled ? "" : " — " + s.t("img.layer_unavailable")), id);
                s.ui.tipAbove(id, bx, y);
                bx += size + 1;
            }
            // Séparateur entre deux groupes.
            if (gi < LAYER_IDS.length - 1) {
                g.fill(bx + 2, by + 3, bx + 3, by + size - 3, AtelierTheme.alpha(AtelierTheme.TEXT_FAINT, 0.5f));
                bx += 5;
            }
        }
    }

    static Component title(AtelierScreen s, int index, String fallback) {
        return s.tr(index == 1 ? "panel.layers" : index == 3 ? "panel.adjust" : fallback);
    }
}
