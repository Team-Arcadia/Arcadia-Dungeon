package com.arcadia.dungeon.client.atelier;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * Menus de l'Atelier : celui de la barre du haut qui est ouvert et le menu contextuel du clic droit, même rendu
 * (surface flottante, survol, raccourci à droite, séparateurs). Base de {@link AtelierOverlays}.
 */
abstract class AtelierMenus {

    static final int ROW = 12, SEP = 5;

    final AtelierScreen s;
    int openMenu = -1;
    List<AtelierUi.Item> ctx;
    private int ctxX, ctxY;

    AtelierMenus(AtelierScreen screen) {
        this.s = screen;
    }

    boolean menuOpen() {
        return openMenu >= 0 || ctx != null;
    }

    void closeMenus() {
        openMenu = -1;
        ctx = null;
    }

    void context(List<AtelierUi.Item> items, int x, int y) {
        openMenu = -1;
        ctx = items;
        ctxX = x;
        ctxY = y;
    }

    // ---------------------------------------------------------------- menus

    List<AtelierUi.Item> menuItems() {
        return ctx != null ? ctx : openMenu >= 0 && openMenu < s.act.menus().size()
                ? s.act.menus().get(openMenu).items() : null;
    }

    /** Rectangle du menu ouvert : {@code x, y, largeur, hauteur}. */
    int[] menuBox(List<AtelierUi.Item> items) {
        int w = 70, h = 6;
        for (AtelierUi.Item each : items) {
            String key = each.key().isEmpty() ? "" : AtelierKeys.label(each.key());
            w = Math.max(w, s.font().width(each.label()) + 18 + (key.isEmpty() ? 0 : s.font().width(key) + 14));
            h += each.isSeparator() ? SEP : ROW;
        }
        int x = ctx != null ? ctxX : s.bars.menuX(openMenu), y = ctx != null ? ctxY : AtelierTheme.MENU;
        return new int[] {Math.max(0, Math.min(x, s.width - w - 2)), Math.max(0, Math.min(y, s.height - h - 2)), w, h};
    }

    private int itemY(List<AtelierUi.Item> items, int index) {
        int y = 3;
        for (int i = 0; i < index; i++) {
            y += items.get(i).isSeparator() ? SEP : ROW;
        }
        return y;
    }

    int itemAt(List<AtelierUi.Item> items, int[] box, double mx, double my) {
        for (int i = 0; i < items.size() && mx >= box[0] && mx < box[0] + box[2]; i++) {
            int y = box[1] + itemY(items, i);
            if (!items.get(i).isSeparator() && my >= y && my < y + ROW) {
                return i;
            }
        }
        return -1;
    }

    /** Milieu du titre du menu qui contient l'entrée {@code label}, ou {@code null} (auto-test). */
    int[] menuFor(String label) {
        List<AtelierUi.Menu> all = s.act.menus();
        for (int i = 0; i < all.size(); i++) {
            for (AtelierUi.Item each : all.get(i).items()) {
                if (!each.isSeparator() && each.label().equals(label)) {
                    return new int[] {(s.bars.menuX(i) + s.bars.menuX(i + 1)) / 2, AtelierTheme.MENU / 2};
                }
            }
        }
        return null;
    }

    /** Milieu de l'entrée {@code label} du menu ouvert, ou {@code null} (auto-test). */
    int[] menuItemAt(String label) {
        List<AtelierUi.Item> items = menuItems();
        for (int i = 0; items != null && i < items.size(); i++) {
            if (!items.get(i).isSeparator() && items.get(i).label().equals(label)) {
                int[] box = menuBox(items);
                return new int[] {box[0] + box[2] / 2, box[1] + itemY(items, i) + ROW / 2};
            }
        }
        return null;
    }

    void menu(GuiGraphics g, List<AtelierUi.Item> items, int mx, int my) {
        Font font = s.font();
        int[] box = menuBox(items);
        AtelierUi.floating(g, box[0], box[1], box[2], box[3]);
        int over = itemAt(items, box, mx, my);
        for (int i = 0; i < items.size(); i++) {
            AtelierUi.Item each = items.get(i);
            int y = box[1] + itemY(items, i);
            if (each.isSeparator()) {
                g.fill(box[0] + 4, y + 2, box[0] + box[2] - 4, y + 3, AtelierTheme.SEPARATOR);
                continue;
            }
            float hover = s.ui.fades.get("item." + i + each.label(), over == i);
            AtelierUi.row(g, box[0] + 2, y, box[2] - 4, ROW, hover, false);
            g.drawString(font, each.label(), box[0] + 8, y + 2, AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT,
                    0.6f + 0.4f * hover), false);
            String key = each.key().isEmpty() ? "" : AtelierKeys.label(each.key());
            g.drawString(font, key, box[0] + box[2] - 8 - font.width(key), y + 2, AtelierTheme.TEXT_OFF, false);
        }
    }
}
