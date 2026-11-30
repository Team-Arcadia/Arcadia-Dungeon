package com.arcadia.dungeon.client.ui;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

import java.util.List;

/**
 * Primitives dessinées en code, partagées par les écrans et le HUD : verre fumé à filets cuivrés,
 * jauges, arcs (recharge circulaire), emblèmes de classe, texte replié ou coupé.
 */
public final class Draw {

    private static final int ARC_SEGMENTS = 48;

    private Draw() {}

    // ---------------------------------------------------------------- panneaux

    /** Verre fumé : fond translucide, reflet en haut, filet cuivré fin et coins mécaniques. */
    public static void glass(GuiGraphics g, int x, int y, int w, int h) {
        glass(g, x, y, w, h, Theme.GLASS, Theme.COPPER_DIM);
    }

    public static void glass(GuiGraphics g, int x, int y, int w, int h, int fill, int border) {
        if (w <= 2 || h <= 2) {
            return;
        }
        g.fill(x, y, x + w, y + h, fill);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 1 + Math.max(4, h / 3)), 0x12FFFFFF, 0x00FFFFFF);
        g.renderOutline(x, y, w, h, border);
        corners(g, x, y, w, h, Theme.alpha(Theme.COPPER, ((border >>> 24) / 255f) * 0.6f + 0.4f));
    }

    /** Petits coins cuivrés en L, 3 pixels. */
    public static void corners(GuiGraphics g, int x, int y, int w, int h, int color) {
        int s = Math.min(3, Math.min(w, h) / 4);
        if (s < 2) {
            return;
        }
        int r = x + w;
        int b = y + h;
        g.fill(x, y, x + s, y + 1, color);
        g.fill(x, y, x + 1, y + s, color);
        g.fill(r - s, y, r, y + 1, color);
        g.fill(r - 1, y, r, y + s, color);
        g.fill(x, b - 1, x + s, b, color);
        g.fill(x, b - s, x + 1, b, color);
        g.fill(r - s, b - 1, r, b, color);
        g.fill(r - 1, b - s, r, b, color);
    }

    /** Filet horizontal cuivré qui s'estompe aux deux bouts. */
    public static void hairline(GuiGraphics g, int x, int y, int w, int color) {
        if (w <= 0) {
            return;
        }
        int fade = Math.min(24, w / 4);
        int clear = color & 0x00FFFFFF;
        fillGradientH(g, x, y, x + fade, y + 1, clear, color);
        g.fill(x + fade, y, x + w - fade, y + 1, color);
        fillGradientH(g, x + w - fade, y, x + w, y + 1, color, clear);
    }

    /** Dégradé horizontal (GuiGraphics ne fait que le vertical). */
    public static void fillGradientH(GuiGraphics g, int x1, int y1, int x2, int y2, int left, int right) {
        if (x2 <= x1 || y2 <= y1) {
            return;
        }
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        vc.addVertex(m, x1, y1, 0).setColor(left);
        vc.addVertex(m, x1, y2, 0).setColor(left);
        vc.addVertex(m, x2, y2, 0).setColor(right);
        vc.addVertex(m, x2, y1, 0).setColor(right);
    }

    /** Fond plein écran : encre bleutée, plus sombre sur les bords. */
    public static void backdrop(GuiGraphics g, int w, int h, float alpha) {
        g.fillGradient(0, 0, w, h, Theme.alpha(Theme.INK_2, alpha), Theme.alpha(Theme.INK, alpha));
        int edge = Math.max(16, w / 8);
        fillGradientH(g, 0, 0, edge, h, Theme.alpha(0xFF000000, alpha * 0.5f), 0);
        fillGradientH(g, w - edge, 0, w, h, 0, Theme.alpha(0xFF000000, alpha * 0.5f));
    }

    // ---------------------------------------------------------------- jauges

    /**
     * Jauge stylée : piste sombre, remplissage dégradé, reflet, morceau perdu en clair
     * ({@code trail} supérieur à {@code fraction}), filet cuivré.
     */
    public static void gauge(GuiGraphics g, int x, int y, int w, int h, float fraction, float trail, int color) {
        if (w <= 2 || h <= 2) {
            return;
        }
        g.fill(x, y, x + w, y + h, Theme.TRACK);
        int inner = w - 2;
        int fill = Math.round(inner * Anim.clamp(fraction));
        int lost = Math.round(inner * Anim.clamp(trail));
        if (lost > fill) {
            g.fill(x + 1 + fill, y + 1, x + 1 + lost, y + h - 1, 0xC0FFF2D8);
        }
        if (fill > 0) {
            g.fillGradient(x + 1, y + 1, x + 1 + fill, y + h - 1, color, Theme.mix(color, 0xFF000000, 0.4f));
            g.fill(x + 1, y + 1, x + 1 + fill, y + 2, 0x40FFFFFF);
        }
        g.renderOutline(x, y, w, h, Theme.COPPER_DIM);
    }

    public static void gauge(GuiGraphics g, int x, int y, int w, int h, float fraction, int color) {
        gauge(g, x, y, w, h, fraction, fraction, color);
    }

    // ---------------------------------------------------------------- arcs

    /**
     * Anneau (ou disque si {@code inner} vaut 0) de {@code start} sur {@code sweep} radians, sens horaire
     * à l'écran, 0 en haut.
     */
    public static void arc(GuiGraphics g, float cx, float cy, float inner, float outer, float start, float sweep,
                           int color) {
        if (sweep <= 0 || outer <= 0) {
            return;
        }
        sweep = Math.min(sweep, (float) (Math.PI * 2));
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        int segments = Math.max(2, (int) Math.ceil(sweep / (Math.PI * 2) * ARC_SEGMENTS));
        for (int i = 0; i < segments; i++) {
            double a0 = start + sweep * i / segments - Math.PI / 2;
            double a1 = start + sweep * (i + 1) / segments - Math.PI / 2;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float ox0 = cx + c0 * outer, oy0 = cy + s0 * outer;
            float ox1 = cx + c1 * outer, oy1 = cy + s1 * outer;
            float ix0 = cx + c0 * inner, iy0 = cy + s0 * inner;
            float ix1 = cx + c1 * inner, iy1 = cy + s1 * inner;
            // Même sens de parcours que GuiGraphics.fill (aire signée négative à l'écran), sinon la face est éliminée.
            float area = (ox0 * iy0 - ix0 * oy0) + (ix0 * iy1 - ix1 * iy0) + (ix1 * oy1 - ox1 * iy1)
                    + (ox1 * oy0 - ox0 * oy1);
            if (area < 0) {
                quad(vc, m, ox0, oy0, ix0, iy0, ix1, iy1, ox1, oy1, color);
            } else {
                quad(vc, m, ox1, oy1, ix1, iy1, ix0, iy0, ox0, oy0, color);
            }
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float x1, float y1, float x2,
                             float y2, float x3, float y3, int color) {
        vc.addVertex(m, x0, y0, 0).setColor(color);
        vc.addVertex(m, x1, y1, 0).setColor(color);
        vc.addVertex(m, x2, y2, 0).setColor(color);
        vc.addVertex(m, x3, y3, 0).setColor(color);
    }

    /** Losange plein (vies) ou creux. */
    public static void diamond(GuiGraphics g, int cx, int cy, int r, int color, boolean filled) {
        for (int dy = -r; dy <= r; dy++) {
            int half = r - Math.abs(dy);
            if (filled || half == 0) {
                g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, color);
            } else {
                g.fill(cx - half, cy + dy, cx - half + 1, cy + dy + 1, color);
                g.fill(cx + half, cy + dy, cx + half + 1, cy + dy + 1, color);
            }
        }
    }

    // ---------------------------------------------------------------- emblèmes

    private static final String[] SHIELD = {
            "..XXXXXXX..", ".XXXXXXXXX.", ".XX.....XX.", ".XX..X..XX.", ".XX.XXX.XX.", ".XX..X..XX.",
            ".XXX...XXX.", "..XXX.XXX..", "...XXXXX...", "....XXX....", ".....X....."};
    private static final String[] STAR = {
            ".....X.....", ".....X.....", "....XXX....", "....X.X....", ".XXXX.XXXX.", "XX.......XX",
            ".XXXX.XXXX.", "....X.X....", "....XXX....", ".....X.....", ".....X....."};
    private static final String[] GEAR = {
            "....XXX....", ".X..XXX..X.", ".XXXXXXXXX.", "..XXX.XXX..", "XXXX...XXXX", "XXX.....XXX",
            "XXXX...XXXX", "..XXX.XXX..", ".XXXXXXXXX.", ".X..XXX..X.", "....XXX...."};
    private static final String[] PAW = {
            "..XX...XX..", ".XXXX.XXXX.", ".XXXX.XXXX.", "..XX...XX..", "X.........X", "XX..XXX..XX",
            "XX.XXXXX.XX", "..XXXXXXX..", "..XXXXXXX..", "...XXXXX...", "....XXX...."};
    private static final String[] RUNE = {
            ".....X.....", "....XXX....", "...XX.XX...", "..XX...XX..", ".XX.....XX.", "XX...X...XX",
            ".XX.....XX.", "..XX...XX..", "...XX.XX...", "....XXX....", ".....X....."};

    /** Taille d'un emblème en pixels de motif. */
    public static final int EMBLEM = 11;

    /** Emblème de classe dessiné en code : bouclier, étoile arcanique, engrenage, empreinte ; rune si inconnue. */
    public static void emblem(GuiGraphics g, String classId, int x, int y, int scale, int color) {
        String[] mask = classId == null ? RUNE : classId.endsWith(":guardian") ? SHIELD
                : classId.endsWith(":mage") ? STAR : classId.endsWith(":engineer") ? GEAR
                : classId.endsWith(":hunter") ? PAW : RUNE;
        int shadow = Theme.alpha(0xFF000000, ((color >>> 24) / 255f) * 0.6f);
        for (int pass = 0; pass < 2; pass++) {
            int ox = pass == 0 ? 1 : 0;
            int c = pass == 0 ? shadow : color;
            for (int row = 0; row < mask.length; row++) {
                String line = mask[row];
                int col = 0;
                while (col < line.length()) {
                    if (line.charAt(col) != 'X') {
                        col++;
                        continue;
                    }
                    int end = col;
                    while (end < line.length() && line.charAt(end) == 'X') {
                        end++;
                    }
                    g.fill(x + col * scale + ox, y + row * scale + ox, x + end * scale + ox, y + (row + 1) * scale + ox, c);
                    col = end;
                }
            }
        }
    }

    /** Portrait : cadre de verre teinté de la couleur de la classe, emblème centré. */
    public static void portrait(GuiGraphics g, String classId, int x, int y, int size, int color) {
        glass(g, x, y, size, size, Theme.GLASS_HI, Theme.alpha(color, 0.8f));
        g.fillGradient(x + 1, y + size / 2, x + size - 1, y + size - 1, 0, Theme.alpha(color, 0.25f));
        int scale = Math.max(1, (size - 6) / EMBLEM);
        int e = EMBLEM * scale;
        emblem(g, classId, x + (size - e) / 2, y + (size - e) / 2, scale, color);
    }

    // ---------------------------------------------------------------- texte

    /** Texte replié sur {@code w} ; s'arrête avant {@code maxY}. Rend la position sous le texte. */
    public static int wrapped(GuiGraphics g, Font font, Component text, int x, int y, int w, int color, int maxY) {
        List<FormattedCharSequence> lines = font.split(text, Math.max(10, w));
        for (FormattedCharSequence line : lines) {
            if (y + font.lineHeight > maxY) {
                break;
            }
            g.drawString(font, line, x, y, color, false);
            y += Theme.LINE;
        }
        return y;
    }

    /** Hauteur qu'occupera un texte replié. */
    public static int wrappedHeight(Font font, Component text, int w) {
        return font.split(text, Math.max(10, w)).size() * Theme.LINE;
    }

    /** Une ligne, coupée avec « … » si elle dépasse. */
    public static void line(GuiGraphics g, Font font, Component text, int x, int y, int w, int color) {
        g.drawString(font, fit(font, text, w), x, y, color, false);
    }

    public static void lineShadow(GuiGraphics g, Font font, Component text, int x, int y, int w, int color) {
        g.drawString(font, fit(font, text, w), x, y, color, true);
    }

    public static void centered(GuiGraphics g, Font font, Component text, int cx, int y, int w, int color) {
        FormattedCharSequence seq = fit(font, text, w);
        g.drawString(font, seq, cx - font.width(seq) / 2, y, color, false);
    }

    public static void right(GuiGraphics g, Font font, Component text, int rightX, int y, int color) {
        g.drawString(font, text, rightX - font.width(text), y, color, false);
    }

    /** Texte agrandi d'un facteur entier, centré sur {@code cx}. */
    public static void big(GuiGraphics g, Font font, Component text, int cx, int y, int scale, int color,
                           float alpha) {
        if (alpha <= 0.02f) {
            return;
        }
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, -font.width(text) / 2, 0, Theme.alpha(color, alpha), true);
        g.pose().popPose();
    }

    public static FormattedCharSequence fit(Font font, Component text, int w) {
        if (font.width(text) <= w) {
            return text.getVisualOrderText();
        }
        int ellipsis = font.width("…");
        String cut = font.plainSubstrByWidth(text.getString(), Math.max(0, w - ellipsis));
        return Component.literal(cut + "…").withStyle(text.getStyle()).getVisualOrderText();
    }

    /** {@code mm:ss}. */
    public static String time(long ticks) {
        long seconds = Math.max(0, ticks) / 20;
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }
}
