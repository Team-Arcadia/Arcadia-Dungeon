package com.arcadia.dungeon.client.atelier;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Surfaces de l'Atelier qui se lisent sans se manier : la notification en bas de l'écran et la fenêtre d'aide.
 * {@link AtelierOverlays} décide quand les dessiner.
 */
final class AtelierNotices {

    private final AtelierScreen s;
    private String toast = "";
    private int toastColor;
    private long toastAt;

    AtelierNotices(AtelierScreen screen) {
        s = screen;
    }

    /** Affiche une notification ; elle s'efface seule. */
    void toast(String text, int color) {
        toast = text;
        toastColor = color;
        toastAt = Util.getMillis();
    }

    void toastDraw(GuiGraphics g) {
        long age = Util.getMillis() - toastAt;
        if (toast.isEmpty() || age > AtelierTheme.TOAST_MS) {
            return;
        }
        Font font = s.font();
        // Un long message passe à la ligne (trois lignes au plus) au lieu d'être coupé sur une seule.
        int max = Math.max(120, Math.min(s.width / 2, 360));
        java.util.List<net.minecraft.util.FormattedCharSequence> lines = font.split(
                net.minecraft.network.chat.Component.literal(toast), max - 24);
        int shown = Math.min(3, lines.size());
        int w = 24;
        for (int i = 0; i < shown; i++) {
            w = Math.max(w, font.width(lines.get(i)) + 26);
        }
        int h = 6 + shown * 10;
        int rise = Math.round(Math.max(0f, 1 - age / AtelierTheme.HOVER_MS) * 4);
        int x = s.width - w - 6, y = s.height - AtelierTheme.STATUS - 6 - h + rise;
        int r = toastColor >> 16 & 0xFF, gr = toastColor >> 8 & 0xFF, bl = toastColor & 0xFF;
        boolean bad = r > 200 && gr < 140, good = gr > 200 && r < 200 && bl < 200;
        AtelierUi.floating(g, x, y, w, h);
        AtelierIcons.draw(g, bad ? AtelierIcons.WARNING : good ? AtelierIcons.CHECK : AtelierIcons.INFO, x + 4, y + 3, 10,
                bad ? AtelierTheme.DANGER : good ? AtelierTheme.SUCCESS : AtelierTheme.AMBER);
        for (int i = 0; i < shown; i++) {
            g.drawString(font, lines.get(i), x + 18, y + 4 + i * 10, AtelierTheme.TEXT, false);
        }
    }

    void helpDraw(GuiGraphics g) {
        Font font = s.font();
        String[] lines = s.t("help.text").split("\n");
        int w = 0, h = 14 + lines.length * 10;
        for (String line : lines) {
            w = Math.max(w, font.width(line) + 20);
        }
        w = Math.min(w, s.width - 16);
        int x = (s.width - w) / 2, y = Math.max(2, (s.height - h) / 2);
        AtelierUi.floating(g, x, y, w, h);
        for (int i = 0; i < lines.length; i++) {
            g.drawString(font, AtelierUi.fit(font, lines[i], w - 20), x + 10, y + 8 + i * 10, i == 0
                    ? AtelierTheme.BRONZE : AtelierTheme.TEXT, false);
        }
    }
}
