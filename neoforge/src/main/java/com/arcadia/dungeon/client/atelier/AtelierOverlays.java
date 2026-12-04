package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.ui.UiSounds;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Tout ce qui flotte au-dessus de l'Atelier : menus déroulants et contextuels, fenêtre de choix, aide, palette de
 * commandes, écran des raccourcis, confirmation, historique d'annulation, notification et info-bulle. Une fenêtre
 * ouverte prend toutes les entrées ; ses boutons sont les seules zones cliquables de l'image.
 */
final class AtelierOverlays extends AtelierMenus {

    boolean help;
    private String popupTitle;
    private List<String> popupItems = List.of();
    private Consumer<String> popupPick;
    private int popupScroll;
    boolean paletteOn, keysOn, undoOn;
    private String query = "";
    private List<String> results = List.of();
    int paletteSel, keysScroll, undoScroll;
    private String capturing;
    private String confirmText, confirmButton;
    private Runnable confirmYes;
    private final AtelierNotices notices;

    AtelierOverlays(AtelierScreen screen) {
        super(screen);
        notices = new AtelierNotices(screen);
    }

    // ---------------------------------------------------------------- état

    boolean windowOpen() {
        return popupTitle != null || help || paletteOn || keysOn || undoOn || confirmYes != null;
    }

    /** Vrai si un menu ou une fenêtre prend les entrées (survols gelés dessous). */
    boolean blocking() {
        return menuOpen() || windowOpen();
    }

    void popup(String title, List<String> items, Consumer<String> pick) {
        popupTitle = title;
        popupItems = items;
        popupPick = pick;
        popupScroll = 0;
    }

    boolean popupOpen() {
        return popupTitle != null;
    }

    List<String> popupItems() {
        return popupItems;
    }

    /** Fenêtre de confirmation : {@code yes} n'est lancé que si l'utilisateur confirme. */
    void confirm(String text, String button, Runnable yes) {
        confirmText = text;
        confirmButton = button;
        confirmYes = yes;
    }

    boolean confirmOpen() {
        return confirmYes != null;
    }

    void answer(boolean yes) {
        Runnable action = confirmYes;
        confirmYes = null;
        if (yes && action != null) {
            action.run();
        }
    }

    void palette(boolean open) {
        closeMenus();
        paletteOn = open;
        query = "";
        paletteSel = 0;
        filter();
    }

    boolean paletteOpen() {
        return paletteOn;
    }

    List<String> paletteResults() {
        return results;
    }

    void keys(boolean open) {
        keysOn = open;
        capturing = null;
    }

    void undoList(boolean open) {
        undoOn = open;
        undoScroll = 0;
    }

    boolean undoListOpen() {
        return undoOn;
    }

    void toast(String text, int color) {
        notices.toast(text, color);
    }

    private void filter() {
        List<String> out = new ArrayList<>();
        String q = query.toLowerCase(Locale.ROOT);
        for (String id : s.act.ids()) {
            if (!id.equals("palette") && s.actionLabel(id).toLowerCase(Locale.ROOT).contains(q)) {
                out.add(id);
            }
        }
        results = out;
        paletteSel = Math.max(0, Math.min(paletteSel, out.size() - 1));
    }

    // ---------------------------------------------------------------- fenêtres

    /** Surface d'une fenêtre centrée, avec son titre ; rend {@code x, y}. */
    private int[] window(GuiGraphics g, int w, int h, String title) {
        int x = (s.width - w) / 2, y = Math.max(2, (s.height - h) / 2);
        AtelierUi.floating(g, x, y, w, h);
        g.drawString(s.font(), AtelierUi.fit(s.font(), title.toUpperCase(Locale.ROOT), w - 16), x + 8, y + 6,
                AtelierTheme.BRONZE, false);
        g.fill(x + 4, y + 17, x + w - 4, y + 18, AtelierTheme.SEPARATOR);
        return new int[] {x, y};
    }

    /** Rangées d'une liste de fenêtre ; rend l'indice survolé. Les rangées sont à {@code y + ligne × 12}. */
    private int rowOver(int x, int y, int w, int count, double mx, double my) {
        int line = (int) Math.floor((my - y) / ROW);
        return mx >= x && mx < x + w && line >= 0 && line < count ? line : -1;
    }

    private int popupH() {
        return Math.min(s.height - 40, 26 + Math.max(1, popupItems.size()) * ROW);
    }

    private int popupRows() {
        return Math.max(1, (popupH() - 26) / ROW);
    }

    /** Milieu d'une ligne de la fenêtre de choix, {@code null} si elle est fermée ou la ligne hors de vue. */
    int[] popupItemAt(String item) {
        int line = popupItems.indexOf(item) - popupScroll;
        if (popupTitle == null || line < 0 || line >= popupRows()) {
            return null;
        }
        return new int[] {s.width / 2, Math.max(2, (s.height - popupH()) / 2) + 22 + line * ROW + ROW / 2};
    }

    private void popupDraw(GuiGraphics g, int mx, int my) {
        Font font = s.font();
        int w = Math.min(220, s.width - 20), rows = popupRows();
        popupScroll = Math.max(0, Math.min(popupScroll, Math.max(0, popupItems.size() - rows)));
        int[] at = window(g, w, popupH(), popupTitle);
        if (popupItems.isEmpty()) {
            g.drawString(font, s.t("empty"), at[0] + 8, at[1] + 24, AtelierTheme.TEXT_OFF, false);
        }
        if (popupItems.size() > popupScroll + rows) {
            AtelierUi.right(g, font, s.t("more"), at[0] + w - 8, at[1] + 6, AtelierTheme.TEXT_OFF);
        }
        int over = rowOver(at[0], at[1] + 22, w, rows, mx, my);
        for (int line = 0; line < rows && popupScroll + line < popupItems.size(); line++) {
            int y = at[1] + 22 + line * ROW;
            AtelierUi.row(g, at[0] + 3, y, w - 6, ROW, s.ui.fades.get("popup." + line, over == line), false);
            g.drawString(font, AtelierUi.fit(font, popupItems.get(popupScroll + line), w - 18), at[0] + 9, y + 2,
                    AtelierTheme.TEXT, false);
        }
    }

    private int[] paletteBox() {
        int w = Math.min(260, s.width - 40);
        return new int[] {(s.width - w) / 2, Math.max(20, s.height / 6), w, Math.min(10, Math.max(1, (s.height - 80) / ROW))};
    }

    private void paletteDraw(GuiGraphics g, int mx, int my) {
        Font font = s.font();
        int[] b = paletteBox();
        int rows = Math.min(b[3], results.size());
        AtelierUi.floating(g, b[0], b[1], b[2], 26 + Math.max(1, rows) * ROW);
        AtelierUi.well(g, b[0] + 5, b[1] + 5, b[2] - 10, 16, 0, 1);
        AtelierIcons.draw(g, AtelierIcons.COMMAND, b[0] + 8, b[1] + 8, 10, AtelierTheme.TEXT_DIM);
        g.drawString(font, AtelierUi.fit(font, query + "_", b[2] - 34), b[0] + 22, b[1] + 9, AtelierTheme.TEXT, false);
        if (results.isEmpty()) {
            g.drawString(font, s.t("empty"), b[0] + 9, b[1] + 26, AtelierTheme.TEXT_OFF, false);
        }
        int first = Math.max(0, Math.min(paletteSel - b[3] + 1, results.size() - b[3]));
        int over = rowOver(b[0], b[1] + 24, b[2], rows, mx, my);
        for (int line = 0; line < rows; line++) {
            String id = results.get(first + line);
            int y = b[1] + 24 + line * ROW;
            AtelierUi.row(g, b[0] + 3, y, b[2] - 6, ROW, s.ui.fades.get("pal." + line, over == line),
                    first + line == paletteSel);
            String key = AtelierKeys.label(id);
            g.drawString(font, AtelierUi.fit(font, s.actionLabel(id), b[2] - 24 - font.width(key)), b[0] + 9, y + 2,
                    AtelierTheme.TEXT, false);
            g.drawString(font, key, b[0] + b[2] - 8 - font.width(key), y + 2, AtelierTheme.TEXT_OFF, false);
        }
    }

    int[] keysBox() {
        int w = Math.min(300, s.width - 30), h = Math.min(s.height - 30, 280);
        return new int[] {(s.width - w) / 2, Math.max(2, (s.height - h) / 2), w, h, Math.max(1, (h - 46) / ROW)};
    }

    private void keysDraw(GuiGraphics g, int mx, int my) {
        Font font = s.font();
        int[] b = keysBox();
        List<AtelierKeys.Def> defs = AtelierKeys.defs();
        window(g, b[2], b[3], s.t("keys"));
        keysScroll = Math.max(0, Math.min(keysScroll, Math.max(0, defs.size() - b[4])));
        int over = rowOver(b[0], b[1] + 22, b[2], b[4], mx, my);
        for (int line = 0; line < b[4] && keysScroll + line < defs.size(); line++) {
            AtelierKeys.Def def = defs.get(keysScroll + line);
            int y = b[1] + 22 + line * ROW;
            boolean waiting = def.id().equals(capturing);
            AtelierUi.row(g, b[0] + 3, y, b[2] - 6, ROW, s.ui.fades.get("keys." + line, over == line), waiting);
            int[] bound = AtelierKeys.binding(def);
            String clash = AtelierKeys.clash(def.id(), bound[0], bound[1]);
            String key = waiting ? s.t("keys.press") : bound[0] == 0 ? "—" : AtelierKeys.name(bound[0], bound[1]);
            g.drawString(font, AtelierUi.fit(font, s.actionLabel(def.id()), b[2] - 26 - font.width(key)), b[0] + 9, y + 2,
                    AtelierTheme.TEXT, false);
            g.drawString(font, key, b[0] + b[2] - 9 - font.width(key), y + 2, waiting || clash != null
                    ? AtelierTheme.AMBER : AtelierTheme.TEXT_DIM, false);
            if (clash != null && over == line) {
                s.ui.tip = Component.translatable(AtelierScreen.K + "keys.clash", s.actionLabel(clash)).getString();
            }
        }
        int by = b[1] + b[3] - 19;
        int x = s.ui.button(g, b[0] + 6, by, s.tr("keys.reset"), false, AtelierKeys::reset);
        if (x + s.font().width(s.t("menu.close")) + 8 <= b[0] + b[2] - 4) {
            s.ui.button(g, b[0] + b[2] - 6 - s.font().width(s.t("menu.close")) - 8, by, s.tr("menu.close"), false,
                    () -> keys(false));
        }
    }

    private void confirmDraw(GuiGraphics g) {
        Font font = s.font();
        int w = Math.min(260, s.width - 30);
        List<FormattedCharSequence> lines = font.split(Component.literal(confirmText), w - 20);
        int h = 46 + lines.size() * 10;
        int[] at = window(g, w, h, s.t("confirm.title"));
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), at[0] + 10, at[1] + 23 + i * 10, AtelierTheme.TEXT, false);
        }
        String no = s.t("cancel"), yes = AtelierUi.fit(font, confirmButton, w - 40 - font.width(no));
        int by = at[1] + h - 20, yw = font.width(yes) + 12, nw = font.width(no) + 12;
        int yx = at[0] + w - 8 - yw, nx = yx - 4 - nw;
        float hover = s.ui.hover("confirm:yes", yx, by, yw, 14);
        AtelierUi.danger(g, yx, by, yw, 14, hover);
        g.drawString(font, yes, yx + 6, by + 3, AtelierTheme.mix(AtelierTheme.TEXT, 0xFFFFC8C2, hover), false);
        s.ui.hot(yx, by, yw, 14, "confirm:yes", () -> answer(true), null, "");
        AtelierUi.control(g, nx, by, nw, 14, s.ui.hover("confirm:no", nx, by, nw, 14), false);
        g.drawString(font, no, nx + 6, by + 3, AtelierTheme.TEXT, false);
        s.ui.hot(nx, by, nw, 14, "confirm:no", () -> answer(false), null, "");
    }

    int undoCount() {
        return s.tab == 2 ? s.anim.undoSize() : s.doc.undoSize();
    }

    int[] undoBox() {
        int rows = Math.max(1, Math.min(undoCount(), Math.max(1, (s.height - 70) / ROW)));
        int w = Math.min(200, s.width - 30), h = 26 + rows * ROW;
        return new int[] {(s.width - w) / 2, Math.max(2, (s.height - h) / 2), w, h, rows};
    }

    private void undoDraw(GuiGraphics g, int mx, int my) {
        Font font = s.font();
        int[] b = undoBox();
        int count = undoCount();
        List<String> labels = s.tab == 2 ? List.of() : s.doc.undoLabels();
        window(g, b[2], b[3], s.t("undo_list"));
        undoScroll = Math.max(0, Math.min(undoScroll, Math.max(0, count - b[4])));
        if (count == 0) {
            g.drawString(font, s.t("status.nothing"), b[0] + 9, b[1] + 24, AtelierTheme.TEXT_OFF, false);
        }
        int over = rowOver(b[0], b[1] + 22, b[2], Math.min(b[4], count), mx, my);
        for (int line = 0; line < b[4] && undoScroll + line < count; line++) {
            int index = undoScroll + line, y = b[1] + 22 + line * ROW;
            // Tout ce qui est au-dessus de la rangée survolée sera annulé avec elle.
            AtelierUi.row(g, b[0] + 3, y, b[2] - 6, ROW, s.ui.fades.get("undo." + line, over >= 0 && line <= over), false);
            String label = index < labels.size() && !labels.get(index).isEmpty() ? labels.get(index)
                    : Component.translatable(AtelierScreen.K + "undo_step", count - index).getString();
            g.drawString(font, AtelierUi.fit(font, label, b[2] - 18), b[0] + 9, y + 2, AtelierTheme.TEXT, false);
        }
    }

    /** Invite de saisie d'un nom : titre, nom tapé, Entrée valide, Échap annule. */
    void askDraw(GuiGraphics g) {
        if (s.editing != AtelierScreen.ASK) {
            return;
        }
        Font font = s.font();
        int w = 220, h = 40, x = (s.width - w) / 2, y = (s.height - h) / 2;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        AtelierUi.soft(g, x - 1, y - 1, w + 2, h + 2, AtelierTheme.BRONZE);
        AtelierUi.soft(g, x, y, w, h, AtelierTheme.PANEL);
        AtelierUi.text(g, font, AtelierUi.fit(font, s.askTitle, w - 12), x + 6, y + 6, AtelierTheme.TEXT_DIM);
        AtelierUi.well(g, x + 6, y + 19, w - 12, 15, 0, 1);
        AtelierUi.text(g, font, AtelierUi.fit(font, s.buffer + "_", w - 20), x + 10, y + 23, AtelierTheme.TEXT);
        g.pose().popPose();
    }

    void draw(GuiGraphics g, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        notices.toastDraw(g);
        if (windowOpen()) {
            s.ui.hots.clear();
            s.ui.tip = null;
            s.ui.overlay = true;
            g.fill(0, 0, s.width, s.height, 0x66000000);
            if (confirmYes != null) {
                confirmDraw(g);
            } else if (keysOn) {
                keysDraw(g, mx, my);
            } else if (paletteOn) {
                paletteDraw(g, mx, my);
            } else if (undoOn) {
                undoDraw(g, mx, my);
            } else if (popupTitle != null) {
                popupDraw(g, mx, my);
            } else {
                notices.helpDraw(g);
            }
        } else if (menuItems() != null) {
            menu(g, menuItems(), mx, my);
        }
        g.pose().popPose();
        s.ui.tooltip(g, mx, my);
    }

    // ---------------------------------------------------------------- entrées

    private boolean runHot(double mx, double my) {
        AtelierWidgets.Hot hot = s.ui.at(mx, my);
        if (hot != null) {
            UiSounds.click(1f);
            hot.action().run();
        }
        return hot != null;
    }

    /** Clic : pris par la fenêtre ou le menu ouvert, ou par un titre de la barre de menus. */
    boolean click(double mx, double my, int button) {
        if (confirmYes != null) {
            runHot(mx, my);
        } else if (keysOn) {
            int[] b = keysBox();
            int line = rowOver(b[0], b[1] + 22, b[2], b[4], mx, my);
            boolean inside = mx >= b[0] && mx < b[0] + b[2] && my >= b[1] && my < b[1] + b[3];
            if (!runHot(mx, my) && line >= 0 && keysScroll + line < AtelierKeys.defs().size()) {
                capturing = AtelierKeys.defs().get(keysScroll + line).id();
            } else if (!inside) {
                keys(false);
            }
        } else if (paletteOn) {
            int[] b = paletteBox();
            int first = Math.max(0, Math.min(paletteSel - b[3] + 1, results.size() - b[3]));
            int line = rowOver(b[0], b[1] + 24, b[2], Math.min(b[3], results.size()), mx, my);
            paletteOn = false;
            if (line >= 0) {
                s.act.run(results.get(first + line));
            }
        } else if (undoOn) {
            int[] b = undoBox();
            int line = rowOver(b[0], b[1] + 22, b[2], Math.min(b[4], undoCount()), mx, my);
            undoOn = false;
            for (int i = 0; line >= 0 && i <= undoScroll + line; i++) {
                if (!(s.tab == 2 ? s.anim.undo() : s.doc.undo())) {
                    break;
                }
            }
            if (line >= 0) {
                s.say("undone", AtelierTheme.TEXT_DIM);
            }
        } else if (popupTitle != null) {
            int w = Math.min(220, s.width - 20), x = (s.width - w) / 2;
            int line = rowOver(x, Math.max(2, (s.height - popupH()) / 2) + 22, w, popupRows(), mx, my);
            Consumer<String> pick = popupPick;
            List<String> items = popupItems;
            popupTitle = null;
            if (line >= 0 && popupScroll + line < items.size()) {
                pick.accept(items.get(popupScroll + line));
            }
        } else if (help) {
            help = false;
        } else if (ctx != null || openMenu >= 0 && s.bars.menuAt(mx, my) < 0) {
            // Menu ouvert : le clic choisit une entrée, ou le referme.
            List<AtelierUi.Item> items = menuItems();
            int index = items == null ? -1 : itemAt(items, menuBox(items), mx, my);
            closeMenus();
            if (index >= 0) {
                UiSounds.click(1f);
                items.get(index).action().run();
            }
        } else if (button == 0 && s.bars.menuAt(mx, my) >= 0) {
            int title = s.bars.menuAt(mx, my);
            openMenu = openMenu == title ? -1 : title;
        } else {
            return false;
        }
        return true;
    }

    /** Touche : prise si une fenêtre ou un menu est ouvert (Échap referme). */
    boolean key(int key, int mods) {
        boolean escape = key == GLFW.GLFW_KEY_ESCAPE, enter = key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER;
        if (capturing != null) {
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                AtelierKeys.bind(capturing, 0, 0);
            } else if (key >= GLFW.GLFW_KEY_LEFT_SHIFT && key <= GLFW.GLFW_KEY_RIGHT_SUPER) {
                return true;
            } else if (!escape) {
                AtelierKeys.bind(capturing, key, mods);
            }
            capturing = null;
        } else if (confirmYes != null) {
            if (escape || enter) {
                answer(enter);
            }
        } else if (paletteOn) {
            if (escape) {
                paletteOn = false;
            } else if (enter) {
                paletteOn = false;
                if (paletteSel < results.size()) {
                    s.act.run(results.get(paletteSel));
                }
            } else if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
                paletteSel = Math.max(0, Math.min(results.size() - 1, paletteSel + (key == GLFW.GLFW_KEY_UP ? -1 : 1)));
            } else if (key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) {
                query = query.substring(0, query.length() - 1);
                filter();
            }
        } else if (help) {
            help = false;
        } else if (blocking()) {
            if (escape) {
                keysOn = false;
                undoOn = false;
                popupTitle = null;
                closeMenus();
            }
        } else {
            return false;
        }
        return true;
    }

    boolean typed(char c) {
        if (paletteOn && c >= ' ' && query.length() < 32 && confirmYes == null) {
            query += c;
            paletteSel = 0;
            filter();
        }
        return blocking();
    }

    boolean scrolled(double sy) {
        int step = (int) Math.signum(sy) * 3;
        if (keysOn) {
            keysScroll -= step;
        } else if (undoOn) {
            undoScroll -= step;
        } else if (popupTitle != null) {
            popupScroll -= step;
        } else if (paletteOn) {
            paletteSel = Math.max(0, Math.min(results.size() - 1, paletteSel - (int) Math.signum(sy)));
        }
        return blocking();
    }
}
