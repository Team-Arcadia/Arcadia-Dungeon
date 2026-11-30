package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiSounds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Liste à lignes du menu d'administration : libellé, étiquette à droite et liseré de couleur ; survol, ligne choisie,
 * molette. Le rang défilé est gardé d'un rendu à l'autre ; les lignes sont refaites à la réception d'un état.
 */
final class AdminList {

    static final int ROW = 13;

    record Row(Component label, Component tag, int accent) {}

    private final List<Row> rows = new ArrayList<>();
    private int scroll;
    private int selected = -1;
    private int x;
    private int y;
    private int w;
    private int h;

    void set(List<Row> values) {
        rows.clear();
        rows.addAll(values);
        scroll = Math.max(0, Math.min(scroll, rows.size() - 1));
    }

    void select(int index) {
        selected = index;
    }

    int selected() {
        return selected;
    }

    int size() {
        return rows.size();
    }

    /** Fait défiler pour montrer la ligne choisie. */
    void reveal() {
        int visible = Math.max(1, h / ROW);
        if (selected >= 0 && (selected < scroll || selected >= scroll + visible)) {
            scroll = Math.max(0, selected - visible / 2);
        }
    }

    void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        int visible = Math.max(1, h / ROW);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() - visible)));
        for (int i = scroll; i < rows.size() && i < scroll + visible; i++) {
            Row row = rows.get(i);
            int ry = y + (i - scroll) * ROW;
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= ry && mouseY < ry + ROW - 1;
            if (i == selected) {
                g.fill(x, ry, x + w, ry + ROW - 1, Theme.alpha(row.accent(), 0.22f));
            } else if (hover) {
                g.fill(x, ry, x + w, ry + ROW - 1, Theme.alpha(Theme.GLASS_HI, 0.9f));
            }
            g.fill(x, ry + 2, x + 2, ry + ROW - 3, row.accent());
            int tagW = row.tag() == null ? 0 : font.width(row.tag()) + 6;
            Draw.line(g, font, row.label(), x + 6, ry + 2, w - 10 - tagW,
                    i == selected ? Theme.WARM : hover ? Theme.TEXT : Theme.TEXT_DIM);
            if (row.tag() != null) {
                Draw.right(g, font, row.tag(), x + w - 3, ry + 2, Theme.TEXT_FAINT);
            }
        }
        if (rows.size() > visible) {
            int track = h - 2;
            int bar = Math.max(8, track * visible / rows.size());
            int top = y + 1 + (track - bar) * scroll / Math.max(1, rows.size() - visible);
            g.fill(x + w + 2, y + 1, x + w + 3, y + 1 + track, Theme.TRACK);
            g.fill(x + w + 2, top, x + w + 3, top + bar, Theme.COPPER_DIM);
        }
    }

    /** Rang cliqué, -1 hors des lignes. */
    int click(double mouseX, double mouseY) {
        if (mouseX < x || mouseX >= x + w || mouseY < y || mouseY >= y + h) {
            return -1;
        }
        int index = scroll + (int) ((mouseY - y) / ROW);
        if (index < 0 || index >= rows.size()) {
            return -1;
        }
        UiSounds.click(1.1f);
        return index;
    }

    boolean scroll(double mouseX, double mouseY, double amount) {
        if (mouseX < x || mouseX >= x + w + 4 || mouseY < y || mouseY >= y + h) {
            return false;
        }
        scroll = Math.max(0, scroll - (int) Math.signum(amount) * 2);
        return true;
    }
}
