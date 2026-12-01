package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.client.gear.GearUi;
import com.arcadia.dungeon.client.ui.Anim;
import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.core.gear.Rarity;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * Dessin de l'écran de butin d'un coffre, DA « Magie et mécanique » : cadre de laiton à rivets et cristaux de la couleur
 * du coffre, halo et rayons par rareté à l'apparition d'un objet, bannière qui claque, compteurs. Méthodes statiques sans
 * allocation (textes reçus déjà construits). Client seulement.
 */
final class ChestLootDraw {

    static final int BRASS = 0xFFD9A55A;
    static final int BRASS_DARK = 0xFF7A5124;

    private ChestLootDraw() {}

    /** Cadre : verre fumé, double filet de laiton, rivets, cristaux aux coins et au fronton. */
    static void frame(GuiGraphics g, int x, int y, int w, int h, int crystal, float open) {
        float a = Anim.clamp(open);
        Draw.glass(g, x, y, w, h, Theme.alpha(Theme.INK_2, 0.94f * a), Theme.alpha(BRASS, a));
        g.renderOutline(x + 3, y + 3, w - 6, h - 6, Theme.alpha(BRASS_DARK, 0.9f * a));
        g.fillGradient(x + 4, y + 4, x + w - 4, y + 34, Theme.alpha(crystal, 0.16f * a), 0);
        for (int i = 14; i < w - 14; i += 18) {
            rivet(g, x + i, y + 1, a);
            rivet(g, x + i, y + h - 2, a);
        }
        float pulse = 0.65f + 0.35f * (float) Math.sin(Anim.now() / 380.0);
        int glow = Theme.alpha(crystal, pulse * a);
        Draw.diamond(g, x, y, 4, glow, true);
        Draw.diamond(g, x + w - 1, y, 4, glow, true);
        Draw.diamond(g, x, y + h - 1, 4, glow, true);
        Draw.diamond(g, x + w - 1, y + h - 1, 4, glow, true);
        int cx = x + w / 2;
        Draw.diamond(g, cx, y, 7, Theme.alpha(BRASS, a), true);
        Draw.diamond(g, cx, y, 5, glow, true);
        Draw.diamond(g, cx, y, 2, Theme.alpha(0xFFFFFFFF, 0.8f * a), true);
    }

    private static void rivet(GuiGraphics g, int x, int y, float a) {
        g.fill(x - 1, y - 1, x + 1, y + 1, Theme.alpha(BRASS, a));
        g.fill(x - 1, y - 1, x, y, Theme.alpha(0xFFFFF0C8, a));
    }

    /** Engrenage de laiton (dents et moyeu) qui tourne d'un cran par seconde. */
    static void gear(GuiGraphics g, int cx, int cy, int r, int color) {
        float turn = (Anim.now() / 1000L) * 0.4f + Anim.easeOut(Anim.clamp((Anim.now() % 1000L) / 180f)) * 0.4f;
        for (int i = 0; i < 8; i++) {
            Draw.arc(g, cx, cy, r, r + 2, turn + i * 0.785f, 0.32f, color);
        }
        Draw.arc(g, cx, cy, r - 3, r, 0, 6.3f, color);
        Draw.arc(g, cx, cy, 0, 2, 0, 6.3f, color);
    }

    /**
     * Apparition d'un objet : halo, anneau qui s'élargit, rayons (rare et plus), étincelles (épique et plus).
     *
     * @param t âge depuis l'apparition (ms)
     */
    static void reveal(GuiGraphics g, int cx, int cy, int tier, int color, long t) {
        float ring = Anim.clamp(t / 420f);
        if (ring < 1) {
            float r = 6 + 22 * Anim.easeOut(ring);
            Draw.arc(g, cx, cy, r - 1.5f, r, 0, 6.3f, Theme.alpha(color, (1 - ring) * 0.9f));
        }
        float idle = 0.6f + 0.4f * (float) Math.sin((Anim.now() + cx * 37L) / 300.0);
        float flash = 1 - Anim.clamp(t / 600f);
        float glow = (0.18f + 0.1f * tier) * idle + flash * 0.5f;
        Draw.arc(g, cx, cy, 0, 13 + tier * 1.5f, 0, 6.3f, Theme.alpha(color, Math.min(0.55f, glow * 0.45f)));
        if (tier >= Rarity.RARE.ordinal()) {
            int rays = tier >= Rarity.LEGENDARY.ordinal() ? 10 : tier >= Rarity.EPIC.ordinal() ? 8 : 6;
            float spin = Anim.now() / (tier >= Rarity.LEGENDARY.ordinal() ? 1400f : 2400f);
            float len = 16 + tier * 3 + flash * 10;
            for (int i = 0; i < rays; i++) {
                Draw.arc(g, cx, cy, 9, len, spin + i * 6.283f / rays, 0.11f,
                        Theme.alpha(color, (0.22f + flash * 0.5f) * idle));
            }
        }
        if (tier >= Rarity.EPIC.ordinal() && t < 900) {
            float f = t / 900f;
            for (int i = 0; i < 8; i++) {
                double a = i * 0.785 + 0.4;
                float d = 6 + 26 * Anim.easeOut(f);
                int sx = cx + (int) (Math.sin(a) * d);
                int sy = cy - (int) (Math.cos(a) * d) + (int) (f * f * 10);
                g.fill(sx, sy, sx + 1, sy + 1, Theme.alpha(Theme.mix(color, 0xFFFFFFFF, 0.5f), 1 - f));
            }
        }
    }

    /** Case d'une pile vanilla (même cadre que les pièces). */
    static void itemCell(GuiGraphics g, Font font, ItemStack stack, int x, int y, boolean hovered, boolean selected,
                         float pop) {
        int size = GearUi.CELL;
        g.pose().pushPose();
        if (pop != 1) {
            g.pose().translate(x + size / 2f, y + size / 2f, 0);
            g.pose().scale(pop, pop, 1);
            g.pose().translate(-(x + size / 2f), -(y + size / 2f), 0);
        }
        g.fill(x, y, x + size, y + size, Theme.alpha(Theme.INK, 0.85f));
        g.fillGradient(x + 1, y + 1, x + size - 1, y + size - 1, 0x10FFFFFF, 0x30C8874A);
        g.renderOutline(x, y, size, size, Theme.alpha(Theme.COPPER, selected ? 1f : hovered ? 0.9f : 0.5f));
        int off = (size - 16) / 2;
        g.renderItem(stack, x + off, y + off);
        g.renderItemDecorations(font, stack, x + off, y + off);
        g.pose().popPose();
    }

    /** Repère de sélection au clavier : chevrons de laiton autour de la case. */
    static void selection(GuiGraphics g, int x, int y, int color) {
        int s = GearUi.CELL;
        float p = 0.6f + 0.4f * (float) Math.sin(Anim.now() / 200.0);
        int c = Theme.alpha(color, p);
        g.fill(x - 3, y - 3, x + 3, y - 2, c);
        g.fill(x - 3, y - 3, x - 2, y + 3, c);
        g.fill(x + s - 3, y - 3, x + s + 3, y - 2, c);
        g.fill(x + s + 2, y - 3, x + s + 3, y + 3, c);
        g.fill(x - 3, y + s + 2, x + 3, y + s + 3, c);
        g.fill(x - 3, y + s - 3, x - 2, y + s + 3, c);
        g.fill(x + s - 3, y + s + 2, x + s + 3, y + s + 3, c);
        g.fill(x + s + 2, y + s - 3, x + s + 3, y + s + 3, c);
    }

    /**
     * Bannière de rareté (épique, légendaire) : un bandeau qui se déploie, le texte qui claque (grossi puis à sa taille),
     * des filets de laiton, puis tout s'efface.
     *
     * @param t âge (ms) ; durée totale 1 700 ms
     */
    static void banner(GuiGraphics g, Font font, Component text, int cx, int cy, int w, int color, long t) {
        if (t < 0 || t > 1700) {
            return;
        }
        float in = Anim.easeOut(Anim.clamp(t / 160f));
        float out = 1 - Anim.clamp((t - 1350) / 350f);
        float a = in * out;
        int half = (int) (w / 2f * Anim.easeOut(Anim.clamp(t / 220f)));
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        Draw.fillGradientH(g, cx - half, cy - 13, cx, cy + 13, 0, Theme.alpha(Theme.INK, 0.92f * a));
        Draw.fillGradientH(g, cx, cy - 13, cx + half, cy + 13, Theme.alpha(Theme.INK, 0.92f * a), 0);
        Draw.fillGradientH(g, cx - half, cy - 13, cx, cy - 12, 0, Theme.alpha(BRASS, a));
        Draw.fillGradientH(g, cx, cy - 13, cx + half, cy - 12, Theme.alpha(BRASS, a), 0);
        Draw.fillGradientH(g, cx - half, cy + 12, cx, cy + 13, 0, Theme.alpha(BRASS, a));
        Draw.fillGradientH(g, cx, cy + 12, cx + half, cy + 13, Theme.alpha(BRASS, a), 0);
        float slam = t < 170 ? 3.2f - 2.2f * Anim.easeOut(t / 170f) : 1f + 0.08f * Math.max(0, 1 - (t - 170) / 160f);
        float scale = 2f * slam;
        g.pose().translate(cx, cy, 0);
        g.pose().scale(scale, scale, 1);
        int tw = font.width(text);
        g.drawString(font, text, -tw / 2 + 1, -4 + 1, Theme.alpha(Theme.mix(color, 0xFF000000, 0.6f), a * 0.8f), false);
        g.drawString(font, text, -tw / 2, -4, Theme.alpha(Theme.mix(color, 0xFFFFFFFF, 0.25f), a), false);
        g.pose().popPose();
        if (t < 260) {
            float f = t / 260f;
            g.fill(cx - half, cy - 13, cx + half, cy + 13, Theme.alpha(0xFFFFFFFF, 0.35f * (1 - f)));
        }
    }

    /** Fiche d'une pile vanilla : nom, lignes de l'infobulle (5 au plus), mention « objet de partie ». */
    static void itemCard(GuiGraphics g, Font font, Component name, java.util.List<Component> lines, Component note,
                         int x, int top, int w, float a) {
        int shown = Math.min(6, lines.size());
        int h = 14 + shown * Theme.LINE + 12;
        Draw.glass(g, x, top, w, h);
        Draw.line(g, font, name, x + 6, top + 5, w - 12, Theme.alpha(Theme.TEXT, a));
        int y = top + 5 + Theme.LINE + 2;
        for (int i = 1; i < shown; i++) {
            Draw.line(g, font, lines.get(i), x + 6, y, w - 12, Theme.alpha(Theme.TEXT_DIM, a));
            y += Theme.LINE;
        }
        Draw.line(g, font, note, x + 6, y + 2, w - 12, Theme.alpha(Theme.TEXT_FAINT, a));
    }

    /** Compteur : icône (rouage ou orbe d'expérience), montant, libellé. */
    static void counter(GuiGraphics g, Font font, boolean coins, String amount, Component label, int x, int y,
                        float alpha) {
        if (alpha <= 0.02f) {
            return;
        }
        int color = coins ? BRASS : 0xFF9CF06A;
        if (coins) {
            gear(g, x + 5, y + 4, 3, Theme.alpha(color, alpha));
        } else {
            Draw.arc(g, x + 5, y + 4, 0, 4, 0, 6.3f, Theme.alpha(color, alpha));
            Draw.arc(g, x + 5, y + 4, 0, 2, 0, 6.3f, Theme.alpha(0xFFFFFFFF, alpha * 0.8f));
        }
        g.drawString(font, amount, x + 13, y, Theme.alpha(color, alpha), true);
        g.drawString(font, label, x + 15 + font.width(amount), y, Theme.alpha(Theme.TEXT_DIM, alpha), false);
    }
}
