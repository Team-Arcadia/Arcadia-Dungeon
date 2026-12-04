package com.arcadia.dungeon.client.atelier;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

/**
 * Panneau « Réglages » de l'éditeur d'image : sections titrées et repliables (palette, retouches, sélection,
 * fichier PNG, taille de la texture), rangées « libellé + boutons − / + », curseur de tolérance, bascules, rangées
 * d'icônes. Le contenu défile à la molette quand il dépasse le panneau ; rien n'y est tronqué.
 */
final class AtelierImagePanel {

    private static final int ROW = 14, GAP = 2;
    /** Sections repliées (gardées pour la session). */
    private static final Set<String> FOLDED = new HashSet<>();
    private static int scroll;
    /** Curseur de tolérance tenu au bouton gauche. */
    private static boolean sliding;
    /** Bandeau visible du contenu : ce qui en sort n'est ni dessiné ni cliquable. */
    private static int clipTop, clipBottom;

    private AtelierImagePanel() {}

    /** Molette dans le panneau : défilement du contenu ; vrai si le panneau l'a pris. */
    static boolean scrolled(AtelierScreen s, double amount) {
        if (!(s.tab == 1 && s.image.on) || !s.inPanel(3)) {
            return false;
        }
        scroll = Math.max(0, scroll - (int) Math.signum(amount) * 20);
        return true;
    }

    static void draw(AtelierScreen s, GuiGraphics g) {
        if (!s.panel(g, 3)) {
            return;
        }
        int x = s.px[3] + 4, top = s.py[3] + AtelierTheme.HEAD + 3, w = s.pw[3] - 8, bottom = s.py[3] + s.ph[3] - 3;
        clipTop = top;
        clipBottom = bottom;
        int y = top - scroll;
        y = palette(s, g, x, y, w);
        y = adjust(s, g, x, y, w);
        y = select(s, g, x, y, w);
        y = files(s, g, x, y, w);
        y = size(s, g, x, y, w);
        // Contenu plus court que le panneau : on ramène le défilement.
        int over = y + scroll - bottom;
        scroll = Math.max(0, Math.min(scroll, over));
        if (over > 0) {
            // Barre de défilement fine à droite.
            int track = bottom - top, bar = Math.max(12, track * track / (track + over));
            int by = top + (track - bar) * scroll / Math.max(1, over);
            AtelierUi.soft(g, s.px[3] + s.pw[3] - 3, by, 2, bar, AtelierTheme.alpha(AtelierTheme.TEXT_DIM, 0.5f));
        }
    }

    private static boolean in(int y, int h) {
        return y >= clipTop && y + h <= clipBottom;
    }

    /** En-tête de section (chevron, titre) ; rend l'ordonnée suivante et dit par {@code open} si elle est dépliée. */
    private static int header(AtelierScreen s, GuiGraphics g, String id, int x, int y, int w, boolean[] open) {
        String name = "img.section." + id;
        float hover = s.ui.hover(name, x, y, w, ROW);
        boolean folded = FOLDED.contains(id);
        open[0] = !folded;
        if (!in(y, ROW + 1)) {
            return y + ROW + 4;
        }
        if (hover > 0.01f) {
            AtelierUi.soft(g, x, y, w, ROW, AtelierTheme.alpha(AtelierTheme.CONTROL_HOVER, hover));
        }
        AtelierIcons.draw(g, folded ? AtelierIcons.CHEVRON_RIGHT : AtelierIcons.CHEVRON_DOWN, x + 1, y + 3, 8,
                AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, hover));
        g.drawString(s.font(), s.t(name), x + 12, y + 3, AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT,
                0.6f + 0.4f * hover), false);
        g.fill(x, y + ROW, x + w, y + ROW + 1, AtelierTheme.SEPARATOR);
        s.ui.hot(x, y, w, ROW, name, () -> {
            if (!FOLDED.remove(id)) {
                FOLDED.add(id);
            }
        }, null, "");
        return y + ROW + 4;
    }

    /** Palette (trois rangées au plus), puis extraire, enregistrer, importer en icônes. */
    private static int palette(AtelierScreen s, GuiGraphics g, int x, int y, int w) {
        boolean[] open = new boolean[1];
        y = header(s, g, "palette", x, y, w, open);
        if (!open[0]) {
            return y;
        }
        AtelierImage im = s.image;
        int sw = 11, perRow = Math.max(1, (w + 1) / (sw + 1));
        int shown = Math.min(im.palette.length, perRow * 3);
        for (int i = 0; i < shown; i++) {
            int c = im.palette[i], sx = x + i % perRow * (sw + 1), sy = y + i / perRow * (sw + 1);
            if (!in(sy - 1, sw + 2)) {
                continue;
            }
            AtelierUi.soft(g, sx, sy, sw, sw, c);
            if ((c & 0xFFFFFF) == (s.paint.color & 0xFFFFFF)) {
                g.renderOutline(sx - 1, sy - 1, sw + 2, sw + 2, AtelierTheme.AMBER);
            }
            s.ui.hot(sx, sy, sw, sw, "pal:" + i, () -> s.paint.color(c), String.format("#%06x", c & 0xFFFFFF), "");
        }
        y += (shown + perRow - 1) / perRow * (sw + 1) + 3;
        int bx = x;
        String[] ids = {"img.palette_extract", "img.palette_save", "img.palette_load"};
        int[] icons = {AtelierIcons.PIPETTE, AtelierIcons.CHECK, AtelierIcons.IMPORT};
        for (int i = 0; i < ids.length && in(y, 16); i++) {
            String id = ids[i];
            bx = s.ui.iconButton(g, bx, y, 16, icons[i], s.actionLabel(id), false, () -> s.act.run(id)) + 1;
        }
        return y + 16 + 6;
    }

    /** Teinte, saturation, luminosité, contraste en rangées « − / + », puis quatre retouches sur deux colonnes. */
    private static int adjust(AtelierScreen s, GuiGraphics g, int x, int y, int w) {
        boolean[] open = new boolean[1];
        y = header(s, g, "adjust", x, y, w, open);
        if (!open[0]) {
            return y;
        }
        String[][] rows = {{"hue", "img.hue_down", "img.hue_up"}, {"sat", "img.sat_down", "img.sat_up"},
                {"light", "img.light_down", "img.light_up"}, {"contrast", "img.contrast_down", "img.contrast_up"}};
        for (String[] r : rows) {
            if (!in(y, ROW)) {
                y += ROW + GAP;
                continue;
            }
            g.drawString(s.font(), s.t("img.row." + r[0]), x + 2, y + 3, AtelierTheme.TEXT_DIM, false);
            int bx = x + w - 2 * ROW - GAP;
            s.ui.iconButton(g, bx, y, ROW, AtelierIcons.MINUS, s.actionLabel(r[1]), false, () -> s.act.run(r[1]));
            s.ui.iconButton(g, bx + ROW + GAP, y, ROW, AtelierIcons.PLUS, s.actionLabel(r[2]), false,
                    () -> s.act.run(r[2]));
            y += ROW + GAP;
        }
        y += 2;
        String[] ids = {"img.replace", "img.outline", "img.dither", "img.noise"};
        int cw = (w - GAP) / 2;
        for (int i = 0; i < ids.length; i++) {
            String id = ids[i];
            int bx = x + i % 2 * (cw + GAP), by = y + i / 2 * (ROW + GAP);
            button(s, g, bx, by, cw, s.t("img.short." + id.substring(4)), s.actionLabel(id), id);
        }
        return y + 2 * (ROW + GAP) + 4;
    }

    /** Curseur de tolérance (0 à 128), bascules contiguë, symétrie, îles d'UV. */
    private static int select(AtelierScreen s, GuiGraphics g, int x, int y, int w) {
        boolean[] open = new boolean[1];
        y = header(s, g, "select", x, y, w, open);
        if (!open[0]) {
            return y;
        }
        AtelierImage im = s.image;
        Font font = s.font();
        String label = s.t("img.tolerance"), value = String.valueOf(im.tolerance);
        if (!in(y, 25)) {
            y += 25;
            y = toggle(s, g, x, y, w, "img.contiguous", im.contiguous);
            y = toggle(s, g, x, y, w, "img.symmetry", im.symmetryV);
            y = toggle(s, g, x, y, w, "img.radial", s.paint.radial > 1);
            y = toggle(s, g, x, y, w, "img.islands", im.showIslands);
            return y + 4;
        }
        g.drawString(font, label, x + 2, y + 1, AtelierTheme.TEXT_DIM, false);
        g.drawString(font, value, x + w - font.width(value) - 2, y + 1, AtelierTheme.TEXT, false);
        y += 11;
        int tx = x + 4, tw = w - 8, ty = y + 4;
        boolean down = GLFW.glfwGetMouseButton(net.minecraft.client.Minecraft.getInstance().getWindow().getWindow(),
                GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        sliding &= down;
        if (sliding) {
            im.tolerance = Math.round(128f * Math.max(0, Math.min(tw, s.mouseX() - tx)) / tw);
        }
        float hover = sliding ? 1 : s.ui.hover("img.tolerance.slider", x, y, w, 10);
        AtelierUi.soft(g, tx, ty, tw, 3, AtelierTheme.WELL);
        int knob = tx + Math.round(tw * im.tolerance / 128f);
        AtelierUi.soft(g, tx, ty, knob - tx, 3, AtelierTheme.ARCANE);
        AtelierUi.soft(g, knob - 3, ty - 3, 6, 9, AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, hover));
        s.ui.hot(x, y, w, 10, "img.tolerance.slider", () -> {
            sliding = true;
            im.tolerance = Math.round(128f * Math.max(0, Math.min(tw, s.mouseX() - tx)) / tw);
        }, s.actionLabel("img.tolerance"), "");
        y += 14;
        y = toggle(s, g, x, y, w, "img.contiguous", im.contiguous);
        y = toggle(s, g, x, y, w, "img.symmetry", im.symmetryV);
        y = toggle(s, g, x, y, w, "img.radial", s.paint.radial > 1);
        y = toggle(s, g, x, y, w, "img.islands", im.showIslands);
        return y + 4;
    }

    /** Importer, importer en calque, exporter : rangées pleine largeur avec icône. */
    private static int files(AtelierScreen s, GuiGraphics g, int x, int y, int w) {
        boolean[] open = new boolean[1];
        y = header(s, g, "file", x, y, w, open);
        if (!open[0]) {
            return y;
        }
        String[] ids = {"img.import_png", "img.import_layer", "img.export_png"};
        int[] icons = {AtelierIcons.IMPORT, AtelierIcons.IMAGE, AtelierIcons.PUBLISH};
        for (int i = 0; i < ids.length; i++) {
            y = wide(s, g, x, y, w, icons[i], ids[i]);
        }
        return y + 4;
    }

    private static int size(AtelierScreen s, GuiGraphics g, int x, int y, int w) {
        boolean[] open = new boolean[1];
        y = header(s, g, "size", x, y, w, open);
        if (!open[0]) {
            return y;
        }
        String dims = s.doc.width() + " × " + s.doc.height() + " px";
        if (in(y, 10)) {
            g.drawString(s.font(), dims, x + 2, y + 1, AtelierTheme.TEXT_DIM, false);
        }
        y += 12;
        String[] ids = {"img.resize_up", "img.resize_down", "img.canvas_up"};
        int[] icons = {AtelierIcons.SCALE, AtelierIcons.MINUS, AtelierIcons.FRAME};
        for (int i = 0; i < ids.length; i++) {
            y = wide(s, g, x, y, w, icons[i], ids[i]);
        }
        return y + 4;
    }

    private static int wide(AtelierScreen s, GuiGraphics g, int x, int y, int w, int icon, String id) {
        if (!in(y, ROW)) {
            return y + ROW + GAP;
        }
        String label = s.actionLabel(id);
        float hover = s.ui.hover(id, x, y, w, ROW);
        AtelierUi.control(g, x, y, w, ROW, hover, false);
        AtelierIcons.draw(g, icon, x + 3, y + 2, 10, AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, hover));
        g.drawString(s.font(), AtelierUi.fit(s.font(), label, w - 20), x + 16, y + 3, AtelierTheme.TEXT, false);
        s.ui.hot(x, y, w, ROW, id, () -> s.act.run(id), label, id);
        return y + ROW + GAP;
    }

    private static void button(AtelierScreen s, GuiGraphics g, int x, int y, int w, String text, String tip, String id) {
        if (!in(y, ROW)) {
            return;
        }
        float hover = s.ui.hover(id, x, y, w, ROW);
        AtelierUi.control(g, x, y, w, ROW, hover, false);
        String shown = AtelierUi.fit(s.font(), text, w - 6);
        g.drawString(s.font(), shown, x + (w - s.font().width(shown)) / 2, y + 3, AtelierTheme.TEXT, false);
        s.ui.hot(x, y, w, ROW, id, () -> s.act.run(id), tip, id);
    }

    /** Bascule : libellé à gauche, interrupteur à droite (bleu arcane quand elle est mise). */
    private static int toggle(AtelierScreen s, GuiGraphics g, int x, int y, int w, String id, boolean on) {
        if (!in(y, ROW)) {
            return y + ROW;
        }
        float hover = s.ui.hover(id, x, y, w, ROW - 1);
        String label = s.actionLabel(id);
        g.drawString(s.font(), AtelierUi.fit(s.font(), label, w - 26), x + 2, y + 3,
                AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, Math.max(hover, on ? 1 : 0)), false);
        int sx = x + w - 18, sy = y + 3;
        AtelierUi.soft(g, sx, sy, 16, 8, on ? AtelierTheme.ARCANE : AtelierTheme.CONTROL_HOVER);
        AtelierUi.soft(g, on ? sx + 9 : sx + 1, sy + 1, 6, 6, on ? AtelierTheme.TEXT
                : AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, hover));
        s.ui.hot(x, y, w, ROW - 1, id, () -> s.act.run(id), label, id);
        return y + ROW;
    }
}
