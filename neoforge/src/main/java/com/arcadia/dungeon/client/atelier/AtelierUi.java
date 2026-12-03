package com.arcadia.dungeon.client.atelier;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Habillage de l'Atelier : les surfaces (panneau, surface flottante, contrôle, puits), leurs états et le texte.
 * Tout est dessiné avec les jetons de {@link AtelierTheme}. Les coins sont « doux » : coupés d'un pixel (le mod n'a
 * pas de rendu de rectangles arrondis anticrénelés) ; le filet est intérieur, d'un pixel, plus clair en haut.
 */
final class AtelierUi {

    /** Entrée d'un menu : libellé affiché, action, et identifiant de raccourci (vide : aucun) montré à droite. */
    record Item(String label, Runnable action, String key) {
        Item(String label, Runnable action) {
            this(label, action, "");
        }

        /** Trait de séparation entre deux groupes d'entrées. */
        static Item separator() {
            return new Item("", null, "");
        }

        boolean isSeparator() {
            return action == null;
        }
    }

    /** Menu de la barre du haut : titre et entrées. */
    record Menu(String title, List<Item> items) {}

    // Anciens noms, gardés pour les panneaux qui ne sont pas encore passés aux jetons.
    static final int PANEL = AtelierTheme.PANEL;
    static final int PANEL_HEAD = AtelierTheme.HEADER;
    static final int ROW_HI = AtelierTheme.CONTROL_HOVER;
    static final int FIELD = AtelierTheme.WELL;
    static final int BAR = AtelierTheme.HEADER;
    static final int VIEW = AtelierTheme.INK;
    static final int EDGE = AtelierTheme.SEPARATOR;
    static final int ACCENT = AtelierTheme.ARCANE;
    static final int ACCENT_SOFT = AtelierTheme.ARCANE;
    static final int TEXT = AtelierTheme.TEXT;
    static final int DIM = AtelierTheme.TEXT_DIM;
    static final int FAINT = AtelierTheme.TEXT_FAINT;
    static final int GOLD = AtelierTheme.BRONZE;
    static final int HEAD = AtelierTheme.HEAD;

    private AtelierUi() {}

    // ---------------------------------------------------------------- formes

    /** Rectangle plein aux coins coupés d'un pixel. */
    static void soft(GuiGraphics g, int x, int y, int w, int h, int color) {
        if (w < 3 || h < 3) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x + 1, y, x + w - 1, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** Rectangle aux coins coupés, en dégradé vertical. */
    static void softGradient(GuiGraphics g, int x, int y, int w, int h, int top, int bottom) {
        g.fillGradient(x + 1, y, x + w - 1, y + h, top, bottom);
        g.fillGradient(x, y + 1, x + 1, y + h - 1, top, bottom);
        g.fillGradient(x + w - 1, y + 1, x + w, y + h - 1, top, bottom);
    }

    /** Filet intérieur d'un pixel, dégradé de haut en bas, coins coupés. */
    static void edge(GuiGraphics g, int x, int y, int w, int h, int top, int bottom) {
        if (w < 3 || h < 3) {
            return;
        }
        g.fill(x + 1, y, x + w - 1, y + 1, top);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, bottom);
        g.fillGradient(x, y + 1, x + 1, y + h - 1, top, bottom);
        g.fillGradient(x + w - 1, y + 1, x + w, y + h - 1, top, bottom);
    }

    /** Ombre douce de ce qui flotte : quatre pixels, décalée d'un pixel vers le bas. */
    static void shadow(GuiGraphics g, int x, int y, int w, int h) {
        for (int i = 4; i >= 1; i--) {
            soft(g, x - i, y - i + 1, w + 2 * i, h + 2 * i, AtelierTheme.SHADOW);
        }
    }

    /** Surface d'un panneau ancré : encre, lumière chaude qui tombe du haut, filet cuivré. */
    static void glass(GuiGraphics g, int x, int y, int w, int h) {
        soft(g, x, y, w, h, AtelierTheme.PANEL);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 28), AtelierTheme.PANEL_LIGHT, 0x00FFD08A);
        edge(g, x, y, w, h, AtelierTheme.EDGE_TOP, AtelierTheme.EDGE_BOTTOM);
    }

    /** Surface flottante (menu, fenêtre, info-bulle, notification) : ombre, fond plus dense, filet. */
    static void floating(GuiGraphics g, int x, int y, int w, int h) {
        shadow(g, x, y, w, h);
        soft(g, x, y, w, h, AtelierTheme.FLOAT);
        g.fillGradient(x + 1, y + 1, x + w - 1, y + Math.min(h - 1, 20), AtelierTheme.PANEL_LIGHT, 0x00FFD08A);
        edge(g, x, y, w, h, AtelierTheme.EDGE_TOP, AtelierTheme.EDGE_BOTTOM);
    }

    /**
     * Panneau titré d'une barre latérale : surface, en-tête net (titre en capitales bronze), chevron de pli.
     * {@code hover} (0 à 1) éclaire l'en-tête ; le clic sur l'en-tête est géré par l'écran.
     */
    static void panel(GuiGraphics g, Font font, int x, int y, int w, int h, Component title, boolean folded,
                      float hover) {
        glass(g, x, y, w, h);
        int head = Math.min(h, AtelierTheme.HEAD);
        soft(g, x + 1, y + 1, w - 2, head - 1, AtelierTheme.mix(AtelierTheme.HEADER, 0xFF1B2333, hover));
        if (!folded && h > head) {
            g.fill(x + 1, y + head, x + w - 1, y + head + 1, AtelierTheme.SEPARATOR);
        }
        AtelierIcons.draw(g, folded ? AtelierIcons.CHEVRON_RIGHT : AtelierIcons.CHEVRON_DOWN, x + 3, y + 3, 8,
                AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, hover));
        g.drawString(font, title.getString().toUpperCase(Locale.ROOT), x + 14, y + 3, AtelierTheme.BRONZE, false);
    }

    /** Fond d'un contrôle : repos, survol (éclairci, lueur ambre), actif (bleu arcane 25 %, filet bleu). */
    static void control(GuiGraphics g, int x, int y, int w, int h, float hover, boolean active) {
        if (active) {
            soft(g, x, y, w, h, AtelierTheme.mix(AtelierTheme.ARCANE_SOFT, 0x596FA8FF, hover));
            edge(g, x, y, w, h, AtelierTheme.ARCANE_EDGE, AtelierTheme.alpha(AtelierTheme.ARCANE_EDGE, 0.5f));
            return;
        }
        soft(g, x, y, w, h, AtelierTheme.mix(AtelierTheme.CONTROL, AtelierTheme.CONTROL_HOVER, hover));
        if (hover > 0.01f) {
            soft(g, x, y, w, h, AtelierTheme.alpha(AtelierTheme.AMBER, 0.1f * hover));
        }
        edge(g, x, y, w, h, AtelierTheme.mix(AtelierTheme.EDGE_BOTTOM, AtelierTheme.EDGE_TOP, hover),
                AtelierTheme.alpha(AtelierTheme.EDGE_BOTTOM, 0.4f + 0.6f * hover));
    }

    /** Bouton « fantôme » des barres d'outils : aucun cadre tant qu'il n'est ni survolé ni actif. */
    static void ghost(GuiGraphics g, int x, int y, int w, int h, float hover, boolean active) {
        if (active) {
            control(g, x, y, w, h, hover, true);
        } else if (hover > 0.01f) {
            soft(g, x, y, w, h, AtelierTheme.alpha(AtelierTheme.CONTROL_HOVER, hover));
            edge(g, x, y, w, h, AtelierTheme.alpha(AtelierTheme.EDGE_TOP, hover),
                    AtelierTheme.alpha(AtelierTheme.EDGE_BOTTOM, hover));
        }
    }

    /** Bouton plein doré : l'action principale, un seul par fenêtre. */
    static void primary(GuiGraphics g, int x, int y, int w, int h, float hover) {
        softGradient(g, x, y, w, h, AtelierTheme.mix(AtelierTheme.GOLD_TOP, 0xFFEBB878, hover),
                AtelierTheme.mix(AtelierTheme.GOLD_BOTTOM, 0xFFCB8A4C, hover));
        g.fill(x + 1, y, x + w - 1, y + 1, 0x55FFFFFF);
    }

    /** Bouton de danger : neutre au repos, rouge au survol. */
    static void danger(GuiGraphics g, int x, int y, int w, int h, float hover) {
        control(g, x, y, w, h, 0, false);
        if (hover > 0.01f) {
            soft(g, x, y, w, h, AtelierTheme.alpha(AtelierTheme.DANGER, 0.25f * hover));
            edge(g, x, y, w, h, AtelierTheme.alpha(AtelierTheme.DANGER, 0.8f * hover),
                    AtelierTheme.alpha(AtelierTheme.DANGER, 0.4f * hover));
        }
    }

    /** Puits enfoncé d'un champ : {@code state} 0 repos, 1 focus (filet bleu), 2 erreur (filet rouge), 3 glissé (ambre). */
    static void well(GuiGraphics g, int x, int y, int w, int h, float hover, int state) {
        soft(g, x, y, w, h, AtelierTheme.WELL);
        int line = state == 1 ? AtelierTheme.ARCANE : state == 2 ? AtelierTheme.DANGER : state == 3
                ? AtelierTheme.AMBER : AtelierTheme.mix(AtelierTheme.EDGE_BOTTOM, AtelierTheme.EDGE_TOP, hover);
        edge(g, x, y, w, h, AtelierTheme.alpha(line, state == 0 ? 0.7f : 1f), state == 0 ? AtelierTheme.EDGE_BOTTOM
                : AtelierTheme.alpha(line, 0.6f));
    }

    /** Rangée d'une liste : survol éclairci ; sélection en bleu arcane 18 % avec une barre de 2 px à gauche. */
    static void row(GuiGraphics g, int x, int y, int w, int h, float hover, boolean selected) {
        if (selected) {
            g.fill(x, y, x + w, y + h, AtelierTheme.ARCANE_ROW);
            g.fill(x, y, x + 2, y + h, AtelierTheme.ARCANE);
        }
        if (hover > 0.01f) {
            g.fill(x, y, x + w, y + h, AtelierTheme.alpha(AtelierTheme.ROW_HOVER, hover));
        }
    }

    /** Losange plein de rayon {@code r} (clés de la ligne de temps), bords nets. */
    static void diamond(GuiGraphics g, int cx, int cy, int r, int color) {
        for (int i = -r; i <= r; i++) {
            int half = r - Math.abs(i);
            g.fill(cx - half, cy + i, cx + half + 1, cy + i + 1, color);
        }
    }

    /** Hachures diagonales dans un rectangle (zone en lecture seule, par exemple la fenêtre de dégâts). */
    static void hatch(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.enableScissor(x, y, x + w, y + h);
        for (int i = -h; i < w; i += 4) {
            for (int k = 0; k < h; k++) {
                g.fill(x + i + k, y + h - 1 - k, x + i + k + 1, y + h - k, color);
            }
        }
        g.disableScissor();
    }

    // ---------------------------------------------------------------- texte

    /** Texte sans ombre, à l'échelle 1. */
    static void text(GuiGraphics g, Font font, String text, int x, int y, int color) {
        g.drawString(font, text, x, y, color, false);
    }

    /** Texte coupé à {@code w} pixels avec des points de suspension. */
    static String fit(Font font, String text, int w) {
        if (font.width(text) <= w) {
            return text;
        }
        return font.plainSubstrByWidth(text, Math.max(0, w - font.width("…"))) + "…";
    }

    /** Texte coupé si besoin, ordonnée centrée sur la hauteur des capitales dans une rangée de {@code h}. */
    static void label(GuiGraphics g, Font font, String text, int x, int y, int w, int h, int color) {
        g.drawString(font, fit(font, text, w), x, y + (h - 7) / 2, color, false);
    }

    static void right(GuiGraphics g, Font font, String text, int rightX, int y, int color) {
        g.drawString(font, text, rightX - font.width(text), y, color, false);
    }

    /** Petit texte (0,75) : graduations de la ligne de temps seulement. */
    /** Échelle du petit texte (graduations) : 0,75, ou 1 quand un pixel d'interface vaut un pixel réel. */
    static float smallScale() {
        return net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale() >= 2 ? 0.75f : 1f;
    }

    static void small(GuiGraphics g, Font font, String text, int x, int y, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(smallScale(), smallScale(), 1);
        g.drawString(font, text, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Info-bulle en surface flottante : libellé, et raccourci en atténué à droite s'il y en a un. */
    static void tooltip(GuiGraphics g, Font font, String text, String shortcut, int mx, int my, int sw, int sh,
                        float alpha) {
        int w = font.width(text) + 10 + (shortcut.isEmpty() ? 0 : font.width(shortcut) + 8);
        int x = Math.max(4, Math.min(mx + 8, sw - w - 4));
        int y = my + 14 + 13 > sh - 2 ? my - 16 : my + 14;
        y -= Math.round((1 - alpha) * 2);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        floating(g, x, y, w, 13);
        g.drawString(font, text, x + 5, y + 3, AtelierTheme.alpha(AtelierTheme.TEXT, alpha), false);
        if (!shortcut.isEmpty()) {
            g.drawString(font, shortcut, x + w - 5 - font.width(shortcut), y + 3,
                    AtelierTheme.alpha(AtelierTheme.AMBER, alpha), false);
        }
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- mouvement

    /**
     * Fondus par nom (survol des boutons, des rangées) : approche exponentielle sur l'horloge réelle, interruptible.
     * Une entrée qui n'est plus demandée retombe puis disparaît.
     */
    static final class Fades {
        private final Map<String, float[]> values = new HashMap<>();
        private long last = System.nanoTime();
        private float dt;

        /** À appeler une fois par image, avant les demandes. */
        void frame() {
            long now = System.nanoTime();
            dt = Math.min(100f, (now - last) / 1_000_000f);
            last = now;
            values.values().removeIf(v -> {
                if (v[1] == 0) {
                    v[0] += (0 - v[0]) * (1 - (float) Math.exp(-dt / (AtelierTheme.HOVER_MS / 3)));
                }
                boolean dead = v[1] == 0 && v[0] < 0.01f;
                v[1] = 0;
                return dead;
            });
        }

        /** Valeur lissée (0 à 1) de {@code name}, qui tend vers 1 tant que {@code on} est vrai. */
        float get(String name, boolean on) {
            float[] v = values.get(name);
            if (v == null) {
                if (!on) {
                    return 0;
                }
                v = new float[2];
                values.put(name, v);
            }
            if (on) {
                v[0] += (1 - v[0]) * (1 - (float) Math.exp(-dt / (AtelierTheme.HOVER_MS / 3)));
                v[1] = 1;
            }
            return v[0];
        }
    }

    // ---------------------------------------------------------------- couleur

    /** Teinte, saturation, valeur (0 à 1) vers ARGB opaque. */
    static int hsv(float h, float s, float v) {
        return 0xFF000000 | net.minecraft.util.Mth.hsvToRgb(Math.min(0.9999f, Math.max(0, h)), s, v) & 0xFFFFFF;
    }

    static float[] toHsv(int argb) {
        float r = (argb >> 16 & 0xFF) / 255f, gr = (argb >> 8 & 0xFF) / 255f, b = (argb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(gr, b)), min = Math.min(r, Math.min(gr, b));
        float d = max - min;
        float h = d == 0 ? 0 : max == r ? ((gr - b) / d + 6) % 6 : max == gr ? (b - r) / d + 2 : (r - gr) / d + 4;
        return new float[] {h / 6f, max == 0 ? 0 : d / max, max};
    }
}
