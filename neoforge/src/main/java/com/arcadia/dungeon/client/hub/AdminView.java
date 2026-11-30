package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.net.AdminState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Une section du menu d'administration (quêtes, joueurs, dialogues). Les champs de saisie sont suivis pour garder le
 * focus quand l'état reçu refait les widgets ; leur fond est peint avant les widgets.
 */
abstract class AdminView {

    protected final AdminPage page;
    protected int x;
    protected int y;
    protected int w;
    protected int h;
    private final List<EditBox> boxes = new ArrayList<>();
    private int focused = -1;

    AdminView(AdminPage page) {
        this.page = page;
    }

    final void layout(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        boxes.clear();
    }

    abstract void init(AdminState state);

    abstract void render(GuiGraphics g, AdminState state, int mouseX, int mouseY);

    boolean mouseClicked(double mouseX, double mouseY) {
        return false;
    }

    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return false;
    }

    protected Font font() {
        return page.font();
    }

    /** Champ sans bordure ; son fond est dessiné par {@link #fields}. */
    protected EditBox box(int bx, int by, int bw, String value, int max, Component hint, Consumer<String> responder) {
        EditBox box = new EditBox(font(), bx + 3, by + 3, bw - 6, Theme.BUTTON - 6, hint);
        box.setBordered(false);
        box.setMaxLength(max);
        box.setTextColor(Theme.TEXT);
        box.setValue(value);
        box.setHint(hint.copy().withColor(Theme.TEXT_FAINT));
        box.setResponder(responder);
        page.screen().add(box);
        boxes.add(box);
        return box;
    }

    /** Fond et filet des champs, avant les widgets. */
    protected void fields(GuiGraphics g) {
        for (EditBox box : boxes) {
            int bx = box.getX() - 3;
            int by = box.getY() - 3;
            int color = box.isFocused() ? Theme.COPPER : Theme.COPPER_FAINT;
            g.fill(bx, by, bx + box.getWidth() + 6, by + Theme.BUTTON, Theme.TRACK);
            g.fill(bx, by + Theme.BUTTON - 1, bx + box.getWidth() + 6, by + Theme.BUTTON, color);
        }
    }

    /** Libellé d'un champ, à gauche de sa case. */
    protected void label(GuiGraphics g, Component text, int lx, int ly, int lw) {
        com.arcadia.dungeon.client.ui.Draw.line(g, font(), text, lx, ly + 4, lw, Theme.TEXT_DIM);
    }

    boolean typing() {
        for (EditBox box : boxes) {
            if (box.isFocused()) {
                return true;
            }
        }
        return false;
    }

    void beforeRebuild() {
        focused = -1;
        for (int i = 0; i < boxes.size(); i++) {
            if (boxes.get(i).isFocused()) {
                focused = i;
            }
        }
    }

    void restoreFocus() {
        if (focused >= 0 && focused < boxes.size()) {
            EditBox box = boxes.get(focused);
            page.screen().setFocused(box);
            box.setFocused(true);
        }
    }
}
