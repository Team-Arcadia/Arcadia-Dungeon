package com.arcadia.dungeon.client.dialogue;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.core.dialogue.Expression;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * Dessin de la boîte de dialogue, commun à l'écran (dialogue des personnages) et à la scène d'intro de boss : grande
 * boîte de verre fumé en bas, double filet de laiton rivetée, cristaux aux coins, portrait animé dans un médaillon à
 * gauche qui dépasse au-dessus de la boîte, nom dans un cartouche de laiton, texte écrit lettre par lettre, flèche
 * de suite qui rebondit.
 */
final class DialogueBox {

    static final int BRASS = 0xFFC9A24A;
    static final int BRASS_LIGHT = 0xFFF2D58A;
    static final int BRASS_DARK = 0xFF6E5424;
    static final int CRYSTAL = 0xFF8FD8FF;
    static final int CRYSTAL_LIGHT = 0xFFE6F8FF;
    private static final int LINE = 11;

    /** Place de la boîte et du portrait pour un écran de {@code sw} x {@code sh}. */
    record Layout(int x, int y, int w, int h, int px, int py, int size, int textX, int textW) {
        static Layout of(int sw, int sh) {
            int w = Math.min(sw - 16, 460);
            int h = 76;
            int x = (sw - w) / 2;
            int y = sh - h - 10;
            int size = Portraits.SIZE * (sh >= 300 && w >= 300 ? 2 : 1);
            int px = x + 8;
            int py = y + h - 6 - size;
            int textX = px + size + 14;
            return new Layout(x, y, w, h, px, py, size, textX, x + w - 14 - textX);
        }
    }

    private DialogueBox() {}

    /** La boîte entière ; {@code open} de 0 à 1 à l'ouverture (glisse et fondu). */
    static void render(GuiGraphics g, Font font, Layout l, String speaker, Component name, Expression expression,
                       Typewriter text, long ms, float open, boolean more) {
        float a = Math.max(0.05f, open);
        g.pose().pushPose();
        g.pose().translate(0, (1 - open) * 14, 0);
        frame(g, l.x(), l.y(), l.w(), l.h(), speaker, a, ms);
        medallion(g, l, speaker, expression, text.speaking(ms), ms, a);
        cartouche(g, font, l.textX() - 4, l.y() - 7, name, speaker, a);
        int y = l.y() + 14;
        int bottom = l.y() + l.h() - 15;
        for (int i = 0; i < text.lines().size() && y + 8 <= bottom; i++) {
            String line = text.lines().get(i);
            int n = text.visible(i);
            if (n > 0) {
                g.drawString(font, line.substring(0, n), l.textX(), y, Theme.alpha(Theme.TEXT, a), true);
            }
            y += LINE;
        }
        if (text.done() && more) {
            float bounce = (float) Math.abs(Math.sin(ms / 180.0)) * 2.5f;
            int cx = l.x() + l.w() - 14;
            int cy = Math.round(l.y() + l.h() - 12 + bounce);
            Draw.diamond(g, cx + 1, cy + 1, 3, Theme.alpha(0xFF000000, 0.5f * a), true);
            Draw.diamond(g, cx, cy, 3, Theme.alpha(Theme.WARM, a), true);
            g.fill(cx - 1, cy - 1, cx, cy, Theme.alpha(0xFFFFFFFF, a));
        }
        g.pose().popPose();
    }

    /** Cadre laiton et cristal. */
    static void frame(GuiGraphics g, int x, int y, int w, int h, String speaker, float a, long ms) {
        int accent = Portraits.color(speaker);
        g.fill(x + 3, y + 4, x + w + 3, y + h + 4, Theme.alpha(0xFF000000, 0.35f * a));
        g.fillGradient(x, y, x + w, y + h, Theme.alpha(0xF2151C2A, a), Theme.alpha(0xF2070A11, a));
        g.fillGradient(x + 1, y + 1, x + w - 1, y + h / 3, Theme.alpha(0x16FFFFFF, a), 0);
        Draw.fillGradientH(g, x + 1, y + h - 22, x + w / 2, y + h - 1, Theme.alpha(accent, 0.07f * a), 0);
        // double filet de laiton
        g.renderOutline(x, y, w, h, Theme.alpha(BRASS, a));
        g.renderOutline(x + 2, y + 2, w - 4, h - 4, Theme.alpha(BRASS_DARK, 0.9f * a));
        g.fill(x + 1, y + 1, x + w - 1, y + 2, Theme.alpha(BRASS_LIGHT, 0.35f * a));
        Draw.hairline(g, x + 24, y + 3, w - 48, Theme.alpha(accent, 0.5f * a));
        // rivets
        for (int rx = x + 18; rx < x + w - 14; rx += 28) {
            rivet(g, rx, y + h - 1, a);
        }
        // cristaux des coins, qui pulsent doucement
        float pulse = 0.75f + 0.25f * (float) Math.sin(ms / 600.0);
        crystal(g, x, y, a, pulse);
        crystal(g, x + w - 1, y, a, pulse);
        crystal(g, x, y + h - 1, a, pulse);
        crystal(g, x + w - 1, y + h - 1, a, pulse);
    }

    static void rivet(GuiGraphics g, int x, int y, float a) {
        g.fill(x - 1, y - 1, x + 1, y + 1, Theme.alpha(BRASS_LIGHT, a));
        g.fill(x, y, x + 1, y + 1, Theme.alpha(BRASS_DARK, a));
    }

    /** Cristal serti : losange laiton, cœur bleuté. */
    static void crystal(GuiGraphics g, int cx, int cy, float a, float pulse) {
        Draw.diamond(g, cx, cy, 5, Theme.alpha(BRASS_DARK, a), true);
        Draw.diamond(g, cx, cy, 4, Theme.alpha(BRASS, a), true);
        Draw.diamond(g, cx, cy, 2, Theme.alpha(CRYSTAL, a * pulse), true);
        g.fill(cx - 1, cy - 1, cx, cy, Theme.alpha(CRYSTAL_LIGHT, a));
    }

    private static void medallion(GuiGraphics g, Layout l, String speaker, Expression expression, boolean talking,
                                  long ms, float a) {
        int x = l.px();
        int y = l.py();
        int s = l.size();
        g.fill(x - 3, y - 3, x + s + 3, y + s + 3, Theme.alpha(BRASS_DARK, a));
        g.fill(x - 2, y - 2, x + s + 2, y + s + 2, Theme.alpha(BRASS, a));
        g.fill(x - 1, y - 1, x + s + 1, y + s + 1, Theme.alpha(0xFF0B0E16, a));
        g.fill(x - 2, y - 2, x + s + 2, y - 1, Theme.alpha(BRASS_LIGHT, a));
        Portraits.draw(g, speaker, expression, talking, x, y, s, ms, a);
        // reflet du verre
        g.fillGradient(x, y, x + s, y + s / 4, Theme.alpha(0x14FFFFFF, a), 0);
        float pulse = 0.75f + 0.25f * (float) Math.sin(ms / 600.0);
        crystal(g, x + s / 2, y - 2, a, pulse);
        rivet(g, x - 2, y + s / 2, a);
        rivet(g, x + s + 1, y + s / 2, a);
    }

    /** Cartouche de laiton portant le nom. */
    private static void cartouche(GuiGraphics g, Font font, int x, int y, Component name, String speaker, float a) {
        int w = font.width(name) + 20;
        int h = 14;
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, Theme.alpha(BRASS_DARK, a));
        g.fillGradient(x, y, x + w, y + h, Theme.alpha(0xFF4A3618, a), Theme.alpha(0xFF221808, a));
        g.renderOutline(x, y, w, h, Theme.alpha(BRASS, a));
        g.fill(x + 1, y + 1, x + w - 1, y + 2, Theme.alpha(BRASS_LIGHT, 0.5f * a));
        Draw.diamond(g, x + 5, y + h / 2, 2, Theme.alpha(Portraits.color(speaker), a), true);
        Draw.diamond(g, x + w - 6, y + h / 2, 2, Theme.alpha(Portraits.color(speaker), a), true);
        g.drawString(font, name, x + 10, y + 3, Theme.alpha(Theme.WARM, a), true);
    }
}
