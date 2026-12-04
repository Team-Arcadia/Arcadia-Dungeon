package com.arcadia.dungeon.client.atelier;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;

/**
 * Barres de l'Atelier : menus, onglets des documents ouverts, barre d'outils (outils du mode à gauche, sélecteur de
 * mode segmenté et « Publier » à droite) et barre d'état. Ce qui ne tient pas dans une barre est omis : l'action reste
 * au menu.
 */
final class AtelierBars {

    private static final int[] TOOL_ICONS = {AtelierIcons.MOVE, AtelierIcons.RESIZE, AtelierIcons.ROTATE,
            AtelierIcons.PIVOT};
    private static final int[] PAINT_ICONS = {AtelierIcons.PENCIL, AtelierIcons.ERASER, AtelierIcons.FILL,
            AtelierIcons.PIPETTE, AtelierIcons.LINE, AtelierIcons.RECT};
    /** Icônes des outils de l'éditeur d'image, dans l'ordre de {@link AtelierImage#TOOLS}. */
    private static final int[] IMAGE_ICONS = {AtelierIcons.BRUSH, AtelierIcons.PENCIL, AtelierIcons.ERASER,
            AtelierIcons.FILL, AtelierIcons.GRADIENT, AtelierIcons.LINE, AtelierIcons.RECT, AtelierIcons.ELLIPSE,
            AtelierIcons.PIPETTE, AtelierIcons.STAMP, AtelierIcons.SELECT_RECT, AtelierIcons.SELECT_ELLIPSE,
            AtelierIcons.LASSO, AtelierIcons.WAND, AtelierIcons.MOVE};

    private final AtelierScreen s;

    AtelierBars(AtelierScreen screen) {
        this.s = screen;
    }

    static String trim(double v) {
        String text = String.format(Locale.ROOT, "%.3f", v);
        return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
    }

    // ---------------------------------------------------------------- barre de menus

    int menuX(int index) {
        int x = 3;
        List<AtelierUi.Menu> all = s.act.menus();
        for (int i = 0; i < index && i < all.size(); i++) {
            x += s.font().width(all.get(i).title()) + 10;
        }
        return x;
    }

    /** Titre de menu sous la souris, ou -1. */
    int menuAt(double mx, double my) {
        int count = s.act.menus().size();
        for (int i = 0; my >= 0 && my < AtelierTheme.MENU && i < count; i++) {
            if (mx >= menuX(i) && mx < menuX(i + 1)) {
                return i;
            }
        }
        return -1;
    }

    void menuBar(GuiGraphics g, int mx, int my) {
        Font font = s.font();
        int h = AtelierTheme.MENU;
        g.fill(0, 0, s.width, h, AtelierTheme.HEADER);
        List<AtelierUi.Menu> all = s.act.menus();
        int over = s.over.windowOpen() ? -1 : menuAt(mx, my);
        if (s.over.openMenu >= 0 && over >= 0) {
            // Un menu ouvert suit la souris d'un titre à l'autre.
            s.over.openMenu = over;
        }
        for (int i = 0; i < all.size(); i++) {
            int x = menuX(i), w = menuX(i + 1) - x;
            float hover = s.ui.fades.get("menu." + i, i == over);
            if (i == s.over.openMenu) {
                AtelierUi.soft(g, x, 1, w, h - 2, AtelierTheme.ARCANE_SOFT);
            } else if (hover > 0.01f) {
                AtelierUi.soft(g, x, 1, w, h - 2, AtelierTheme.alpha(AtelierTheme.CONTROL_HOVER, hover));
            }
            g.drawString(font, all.get(i).title(), x + 5, (h - 7) / 2, i == s.over.openMenu || hover > 0.5f
                    ? AtelierTheme.TEXT : AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, 0.5f), false);
        }
        String title = Component.translatable(AtelierScreen.K + "header", s.doc.id).getString();
        int tx = (s.width - font.width(title)) / 2;
        if (tx > menuX(all.size()) + 8) {
            g.drawString(font, title, tx, (h - 7) / 2, AtelierTheme.TEXT_OFF, false);
        }
    }

    // ---------------------------------------------------------------- onglets de documents

    /** Un onglet par document ouvert (pastille ambre s'il est modifié, croix), puis « + » pour l'accueil. */
    void tabs(GuiGraphics g) {
        Font font = s.font();
        int y = AtelierTheme.MENU, h = AtelierTheme.TABS;
        g.fill(0, y, s.width, y + h, AtelierTheme.INK_LOW);
        int x = 2;
        for (AtelierDoc doc : List.copyOf(AtelierTabs.open())) {
            boolean active = doc == s.doc;
            String name = AtelierUi.fit(font, doc.id, 96);
            int w = font.width(name) + 22 + (doc.dirty ? 8 : 0);
            if (x + w > s.width - 20) {
                break;
            }
            String id = "tab:" + doc.id;
            float hover = s.ui.hover(id, x, y + 1, w, h - 1);
            if (active) {
                AtelierUi.soft(g, x, y + 1, w, h - 1, AtelierTheme.HEADER);
                g.fill(x + 1, y + 1, x + w - 1, y + 2, AtelierTheme.ARCANE);
            } else if (hover > 0.01f) {
                AtelierUi.soft(g, x, y + 1, w, h - 1, AtelierTheme.alpha(AtelierTheme.CONTROL_HOVER, hover));
            }
            int tx = x + 5;
            if (doc.dirty) {
                // Pastille « non enregistré ».
                AtelierUi.soft(g, tx, y + 6, 4, 4, AtelierTheme.AMBER);
                tx += 8;
            }
            g.drawString(font, name, tx, y + 4, active ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM, false);
            s.ui.hot(x, y + 1, w, h - 1, id, () -> s.act.switchTo(doc), name.equals(doc.id) ? null : doc.id, "");
            String close = "tab.close:" + doc.id;
            float over = s.ui.hover(close, x + w - 13, y + 3, 10, 10);
            AtelierIcons.draw(g, AtelierIcons.CLOSE, x + w - 12, y + 4, 8, AtelierTheme.mix(AtelierTheme.TEXT_OFF,
                    AtelierTheme.DANGER, over));
            s.ui.hot(x + w - 13, y + 3, 10, 10, close, () -> s.act.closeTab(doc), s.t("menu.close"), "");
            x += w + 2;
        }
        s.ui.iconButton(g, x + 1, y + 2, 12, AtelierIcons.PLUS, s.t("menu.models"), false, () -> s.act.run("menu.models"));
    }

    // ---------------------------------------------------------------- barre d'outils

    void toolbar(GuiGraphics g) {
        Font font = s.font();
        int y = AtelierTheme.MENU + AtelierTheme.TABS, h = AtelierTheme.TOOLS;
        g.fill(0, y, s.width, y + h, AtelierTheme.HEADER);
        g.fill(0, y + h - 1, s.width, y + h, AtelierTheme.SEPARATOR);
        // À droite : « Publier » (seul bouton plein), précédé du sélecteur de mode segmenté.
        String publish = s.t(AtelierFxTry.motifDoc(s.doc) ? "fx.motif.apply" : s.tab == 2 ? "anim.publish"
                : s.tab == AtelierFx.TAB ? s.fx.act.on() ? "act.publish" : "fx.publish" : "publish");
        int pw = font.width(publish) + 12, right = s.width - 4 - pw;
        AtelierUi.primary(g, right, y + 2, pw, 16, s.ui.hover(publish, right, y + 2, pw, 16));
        g.drawString(font, publish, right + 6, y + 6, AtelierTheme.ON_GOLD, false);
        s.ui.hot(right, y + 2, pw, 16, publish, () -> s.act.run("publish"), publish, "publish");
        right -= 6;
        String[] modes = {s.t("tab.model"), s.t("tab.paint"), s.t("tab.anim"), s.t("tab.fx")};
        for (int i = modes.length - 1; i >= 0; i--) {
            int mode = i, w = font.width(modes[i]) + 10;
            right -= w;
            AtelierUi.control(g, right, y + 2, w, 16, s.ui.hover(modes[i], right, y + 2, w, 16), s.tab == i);
            g.drawString(font, modes[i], right + 5, y + 6, s.tab == i ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM,
                    false);
            s.ui.hot(right, y + 2, w, 16, modes[i], () -> s.tab(mode), null, "");
        }
        s.ui.flowStart(4, y + 2, right - 6);
        s.ui.flowIcon(g, 0, AtelierIcons.UNDO, s.tr("undo"), false, () -> s.act.run("undo"));
        s.ui.flowIcon(g, 0, AtelierIcons.REDO, s.tr("redo"), false, () -> s.act.run("redo"));
        if (s.tab == 0) {
            for (int i = 0; i < 4; i++) {
                int t = i;
                s.ui.flowIcon(g, i == 0 ? 8 : 0, TOOL_ICONS[i], s.tr("tool." + i), s.tool == i, () -> s.tool = t);
            }
            s.ui.flowIcon(g, 8, s.prefs.space == 1 ? AtelierIcons.LOCAL : AtelierIcons.GLOBE, s.tr("space"),
                    s.prefs.space == 1, () -> s.act.run("space"));
            s.ui.flowIcon(g, 0, AtelierIcons.MIRROR, s.tr("mirror"), s.doc.mirrorX, () -> s.act.run("mirror"));
            if (s.uvt.on) {
                uvTools(g);
            } else {
                for (int i = 0; i < AtelierScreen.STEPS.length; i++) {
                    int st = i;
                    s.ui.flow(g, i == 0 ? 8 : 0, Component.literal(trim(AtelierScreen.STEPS[i])), s.step == i,
                            () -> s.step = st);
                }
                s.ui.flow(g, 8, s.tr("uv.mode"), false, () -> s.act.run("uv.mode"));
            }
        } else if (s.tab == 2) {
            s.ui.flowStart(s.ui.flowX() + 8, y + 2, right - 6);
            s.anim.toolbar(g);
        } else if (s.tab == AtelierFx.TAB) {
            s.fx.toolbar(g);
        } else if (s.image.on) {
            imageTools(g);
        } else {
            AtelierPaint paint = s.paint;
            for (int i = 0; i < AtelierPaint.TOOLS.length; i++) {
                int t = i;
                s.ui.flowIcon(g, i == 0 ? 8 : 0, PAINT_ICONS[i], s.tr("paint." + AtelierPaint.TOOLS[i]),
                        paint.tool == i, () -> paint.tool = t);
            }
            s.ui.flowIcon(g, 8, AtelierIcons.MIRROR, s.tr("mirror"), paint.mirror, () -> s.act.run("mirror"));
            s.ui.flow(g, 8, Component.translatable(AtelierScreen.K + "paint.size", paint.size), false,
                    () -> paint.size = paint.size >= AtelierPaint.MAX_SIZE ? 1 : nextSize(paint));
            s.ui.flow(g, 8, s.tr("image.mode"), false, () -> s.act.run("image.mode"));
            s.ui.flow(g, 0, Component.translatable(AtelierScreen.K + "paint.opacity", Math.round(paint.opacity * 100)),
                    false, () -> paint.opacity = paint.opacity <= 0.26f ? 1f : paint.opacity - 0.25f);
        }
    }

    private static int nextSize(AtelierPaint paint) {
        paint.stepSize(1);
        return paint.size;
    }

    /** Barre d'outils de l'éditeur d'image : outils, taille, opacité, tolérance, retour à la peinture 3D. */
    private void imageTools(GuiGraphics g) {
        AtelierImage im = s.image;
        AtelierPaint paint = s.paint;
        for (int i = 0; i < AtelierImage.TOOLS.length; i++) {
            int t = i;
            // Groupes : peinture, formes, prélèvement, sélection.
            int gap = i == 0 ? 8 : i == AtelierImage.LINE || i == AtelierImage.PIPETTE || i == AtelierImage.SEL_RECT ? 5 : 0;
            s.ui.flowIcon(g, gap, IMAGE_ICONS[i], s.tr("img.tool." + AtelierImage.TOOLS[i]), im.tool == i,
                    () -> im.tool = t);
        }
        s.ui.flowIcon(g, 8, AtelierIcons.FRAME, s.tr("img.zoom_fit"), false, () -> s.act.run("img.zoom_fit"));
        s.ui.flow(g, 8, Component.translatable(AtelierScreen.K + "paint.size", paint.size), false,
                () -> paint.size = paint.size >= AtelierPaint.MAX_SIZE ? 1 : nextSize(paint));
        s.ui.flow(g, 0, Component.translatable(AtelierScreen.K + "paint.opacity", Math.round(paint.opacity * 100)),
                false, () -> paint.opacity = paint.opacity <= 0.26f ? 1f : paint.opacity - 0.25f);
        s.ui.flow(g, 0, Component.translatable(AtelierScreen.K + "img.tolerance_value", im.tolerance), false,
                () -> s.act.run("img.tolerance"));
        s.ui.flow(g, 8, s.tr("image.back"), true, () -> s.act.run("image.mode"));
    }

    /** Barre d'outils du dépliage UV : gestes sur les faces choisies. */
    void uvTools(GuiGraphics g) {
        String[] ids = {"uv.rotate_cw", "uv.rotate_ccw", "uv.flip_h", "uv.flip_v", "uv.snap", "uv.lock", "uv.box",
                "uv.density", "uv.unwrap"};
        int[] icons = {AtelierIcons.ROTATE, AtelierIcons.UNDO, AtelierIcons.MIRROR, AtelierIcons.FLIP_V,
                AtelierIcons.MAGNET, AtelierIcons.LOCK, AtelierIcons.CUBE, AtelierIcons.GRID, AtelierIcons.UNWRAP};
        for (int i = 0; i < ids.length; i++) {
            String id = ids[i];
            s.ui.flowIcon(g, i == 0 ? 8 : i == 4 || i == 6 ? 5 : 0, icons[i], s.tr(id), false, () -> s.act.run(id));
        }
        s.ui.flowIcon(g, 8, AtelierIcons.IMAGE, s.tr("uv.move_pixels"), s.uvt.movePixels, () -> s.act.run("uv.move_pixels"));
        s.ui.flowIcon(g, 0, AtelierIcons.TEXTURE, s.tr("uv.checker"), AtelierView.checker, () -> s.act.run("uv.checker"));
        s.ui.flowIcon(g, 0, AtelierIcons.FRAME, s.tr("img.zoom_fit"), false, () -> s.act.run("img.zoom_fit"));
        s.ui.flow(g, 8, s.tr("uv.back"), true, () -> s.act.run("uv.mode"));
    }

    // ---------------------------------------------------------------- barre d'état

    private Component animName() {
        return s.preview.label();
    }

    /**
     * Barre d'état : nom du modèle, aperçu animé, puis le dernier message (quelques secondes) ou les aides de touches
     * du mode ; à droite l'historique d'annulation (nombre d'étapes) et les images par seconde.
     */
    void status(GuiGraphics g) {
        Font font = s.font();
        AtelierPreview preview = s.preview;
        int y = s.height - AtelierTheme.STATUS;
        g.fill(0, y, s.width, s.height, AtelierTheme.HEADER);
        g.fill(0, y, s.width, y + 1, AtelierTheme.SEPARATOR);
        AtelierIcons.draw(g, AtelierIcons.CUBE, 4, y + 3, 10, AtelierTheme.BRONZE);
        String id = AtelierUi.fit(font, s.doc.id, Math.max(30, s.width / 6));
        g.drawString(font, id, 17, y + 5, AtelierTheme.TEXT_DIM, false);
        int x = s.ui.button(g, 23 + font.width(id), y + 1, s.tr("preview"), preview.active(),
                () -> s.act.run("preview"));
        if (preview.active() && !preview.anims.isEmpty()) {
            int count = preview.anims.size();
            x = s.ui.iconButton(g, x, y + 1, 14, AtelierIcons.CHEVRON_LEFT, s.t("anim.prev"), false,
                    () -> preview.play((preview.anim + count - 1) % count));
            x = s.ui.button(g, x + 1, y + 1, animName(), true, () -> preview.play((preview.anim + 1) % count));
            x = s.ui.iconButton(g, x, y + 1, 14, AtelierIcons.CHEVRON_RIGHT, s.t("anim.next"), false,
                    () -> preview.play((preview.anim + 1) % count));
            x = s.ui.iconButton(g, x, y + 1, 14, preview.paused ? AtelierIcons.PLAY : AtelierIcons.PAUSE,
                    s.t(preview.paused ? "play" : "pause"), preview.paused, () -> preview.paused = !preview.paused);
            x = s.ui.button(g, x + 1, y + 1, Component.translatable(AtelierScreen.K + "speed", trim(preview.speed)),
                    false, () -> preview.speed = preview.speed >= 2f ? 0.25f : preview.speed * 2);
        }
        String fps = Component.translatable(AtelierScreen.K + "fps", Minecraft.getInstance().getFps()).getString();
        int steps = s.tab == 2 ? s.anim.undoSize() : s.doc.undoSize();
        int right = s.width - 6 - font.width(fps);
        g.drawString(font, fps, right, y + 5, AtelierTheme.TEXT_OFF, false);
        String count = String.valueOf(steps);
        right -= 8 + font.width(count);
        g.drawString(font, count, right, y + 5, AtelierTheme.TEXT_DIM, false);
        right -= 16;
        s.ui.iconButton(g, right, y + 1, 14, AtelierIcons.HISTORY, s.t("undo_list"), s.over.undoListOpen(),
                () -> s.act.run("undo_list"));
        boolean fresh = !s.status.isEmpty() && s.ticks - s.statusAt < 160;
        String text = fresh ? s.status : s.t("hint." + s.tab);
        int room = right - x - 14;
        while (!fresh && font.width(text) > room && text.contains("    ")) {
            // Aide du mode : les indices qui ne tiennent pas sont retirés en entier, jamais coupés au milieu.
            text = text.substring(0, text.lastIndexOf("    "));
        }
        if (room > 30) {
            if (font.width(text) > room && s.mouseY >= y && s.mouseX >= x + 8 && s.mouseX < right - 6) {
                s.ui.tip = text;
            }
            g.drawString(font, AtelierUi.fit(font, text, room), x + 8, y + 5, fresh ? s.statusColor
                    : AtelierTheme.TEXT_DIM, false);
        }
    }
}
