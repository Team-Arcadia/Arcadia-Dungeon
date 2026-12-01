package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.fragment.FragmentClient;
import com.arcadia.dungeon.client.fragment.FragmentScreen;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.net.FragmentState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Codex des fragments de récit, dans l'onglet Quêtes : par donjon, les fragments dans l'ordre du récit ; ceux lus par le
 * joueur se relisent d'un clic, les autres restent « ??? » ; compte « 3 / 8 » et jauge par donjon. Deux colonnes de
 * cartes, une seule sur écran étroit ; molette pour défiler.
 */
final class CodexView {

    private static final int AMBER = 0xFFFFB347;
    private static final int CARD_H = 22;
    private static final int GAP = 4;
    private static final int SECTION = 18;
    private static final int MAX_ZONES = 128;
    private static final Component EMPTY = Component.translatable("arcadia_dungeon.codex.empty");
    private static final Component HIDDEN = Component.translatable("arcadia_dungeon.codex.hidden");
    private static final Component HINT = Component.translatable("arcadia_dungeon.codex.hint");

    private final int[] zones = new int[MAX_ZONES * 4];
    private final FragmentState.Entry[] zoneEntries = new FragmentState.Entry[MAX_ZONES];
    private int zoneCount;
    private final Anim.Smooth smooth = new Anim.Smooth(Theme.FAST);
    private float scroll;
    private int max;

    void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mouseX, int mouseY) {
        zoneCount = 0;
        FragmentState state = FragmentClient.state();
        if (state.dungeons().isEmpty()) {
            Draw.centered(g, font, EMPTY, x + w / 2, y + h / 2 - 4, w, Theme.TEXT_DIM);
            return;
        }
        Draw.line(g, font, HINT, x, y + h - 9, w, Theme.TEXT_FAINT);
        int bottom = y + h - 14;
        g.enableScissor(x, y, x + w, bottom);
        int top = y - Math.round(smooth.update(scroll));
        int cy = top;
        for (FragmentState.Dungeon dungeon : state.dungeons()) {
            cy = dungeon(g, font, state, dungeon, x, cy, w, y, bottom, mouseX, mouseY) + 8;
        }
        g.disableScissor();
        max = Math.max(0, cy - top - (bottom - y));
        scroll = Math.min(scroll, max);
    }

    private int dungeon(GuiGraphics g, Font font, FragmentState state, FragmentState.Dungeon dungeon, int x, int y,
                        int w, int clipTop, int clipBottom, int mouseX, int mouseY) {
        int found = state.found(dungeon.id());
        Component count = Component.translatable("arcadia_dungeon.codex.count", found, dungeon.total());
        Draw.diamond(g, x + 3, y + 4, 3, found == dungeon.total() ? AMBER : Theme.COPPER, true);
        Draw.lineShadow(g, font, FragmentClient.dungeonName(dungeon.id()), x + 10, y, w / 2, Theme.WARM);
        int countW = font.width(count);
        Draw.right(g, font, count, x + w, y, found == dungeon.total() ? AMBER : Theme.TEXT_DIM);
        int gx = x + 10 + Math.min(w / 2, font.width(FragmentClient.dungeonName(dungeon.id()))) + 10;
        Draw.gauge(g, gx, y + 2, Math.max(10, x + w - countW - 8 - gx), 5,
                dungeon.total() == 0 ? 0 : found / (float) dungeon.total(), AMBER);
        y += SECTION;
        int columns = w < 360 ? 1 : 2;
        int cw = (w - GAP * (columns - 1)) / columns;
        for (int order = 1; order <= dungeon.total(); order++) {
            FragmentState.Entry entry = entryOf(state, dungeon.id(), order);
            int col = (order - 1) % columns;
            int row = (order - 1) / columns;
            int cx = x + col * (cw + GAP);
            int cy = y + row * (CARD_H + GAP);
            if (cy + CARD_H >= clipTop && cy <= clipBottom) {
                card(g, font, entry, order, cx, cy, cw, clipTop, clipBottom, mouseX, mouseY);
            }
        }
        int rows = (dungeon.total() + columns - 1) / columns;
        return y + rows * (CARD_H + GAP);
    }

    private static FragmentState.Entry entryOf(FragmentState state, String dungeon, int order) {
        for (FragmentState.Entry entry : state.entries()) {
            if (entry.order() == order && entry.dungeon().equals(dungeon)) {
                return entry;
            }
        }
        return null;
    }

    private void card(GuiGraphics g, Font font, FragmentState.Entry entry, int order, int cx, int cy, int cw,
                      int clipTop, int clipBottom, int mouseX, int mouseY) {
        boolean known = entry != null;
        boolean hover = known && mouseX >= cx && mouseX < cx + cw && mouseY >= cy && mouseY < cy + CARD_H
                && mouseY >= clipTop && mouseY < clipBottom;
        Draw.glass(g, cx, cy, cw, CARD_H, known ? (hover ? Theme.alpha(AMBER, 0.16f) : Theme.GLASS_HI) : Theme.GLASS,
                Theme.alpha(known ? AMBER : Theme.COPPER, known ? (hover ? 0.9f : 0.5f) : 0.25f));
        // Médaillon du rang : losange ambré plein si lu, creux sinon.
        int mx = cx + 11;
        int my = cy + CARD_H / 2;
        Draw.diamond(g, mx, my, 7, known ? Theme.alpha(AMBER, 0.85f) : Theme.alpha(Theme.COPPER, 0.35f), known);
        Component number = Component.literal(Integer.toString(order));
        g.drawString(font, number, mx - font.width(number) / 2 + 1, my - 3, known ? 0xFF1A1208 : Theme.TEXT_FAINT, false);
        Component title = known ? Component.translatable(entry.title()) : HIDDEN;
        Draw.line(g, font, title, cx + 24, cy + 7, cw - 30, known ? (hover ? Theme.TEXT : Theme.WARM) : Theme.TEXT_FAINT);
        if (known && zoneCount < MAX_ZONES) {
            int at = zoneCount * 4;
            zones[at] = cx;
            zones[at + 1] = Math.max(cy, clipTop);
            zones[at + 2] = cw;
            zones[at + 3] = Math.min(cy + CARD_H, clipBottom) - zones[at + 1];
            zoneEntries[zoneCount++] = entry;
        }
    }

    boolean mouseClicked(double mx, double my) {
        for (int i = 0; i < zoneCount; i++) {
            int at = i * 4;
            if (mx >= zones[at] && mx < zones[at] + zones[at + 2] && my >= zones[at + 1]
                    && my < zones[at + 1] + zones[at + 3]) {
                UiSounds.page();
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.setScreen(new FragmentScreen(zoneEntries[i], 0, minecraft.screen));
                return true;
            }
        }
        return false;
    }

    boolean mouseScrolled(double amount) {
        if (max <= 0) {
            return false;
        }
        scroll = (float) Math.max(0, Math.min(max, scroll - amount * 16));
        return true;
    }
}
