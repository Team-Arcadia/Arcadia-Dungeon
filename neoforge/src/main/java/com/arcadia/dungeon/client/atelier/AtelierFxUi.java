package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.fx.FxLayerType;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;

/**
 * Petits éléments partagés par les panneaux du mode Effets : rangées (curseur, interrupteur, choix), en-têtes de
 * section, icône de chaque sorte de calque et traits fins (cercles de l'assembleur, courbes de la ligne de temps).
 * Rangées de {@link #ROW} pixels, lisibles à l'échelle d'interface de 1280 × 720.
 */
final class AtelierFxUi {

    static final int ROW = 13;

    private AtelierFxUi() {}

    /** Icône d'une sorte de calque (planche de l'Atelier). */
    static int icon(FxLayerType type) {
        return switch (type) {
            case RING -> AtelierIcons.RING;
            case RUNES -> AtelierIcons.RUNES;
            case POLYGON -> AtelierIcons.POLYGON;
            case GLYPHS -> AtelierIcons.GLYPHS;
            case MOTIF -> AtelierIcons.MOTIF;
            case WAVE -> AtelierIcons.WAVE;
            case BEAM -> AtelierIcons.BEAM;
            case SPHERE -> AtelierIcons.SPHERE;
            case COLUMN -> AtelierIcons.COLUMN;
            case ARC -> AtelierIcons.ARC;
            case LIGHTNING -> AtelierIcons.LIGHTNING;
            case PARTICLES -> AtelierIcons.PARTICLES;
            case IMAGE -> AtelierIcons.IMAGE;
            case TRAIL -> AtelierIcons.BEZIER;
            case SHAPE -> AtelierIcons.CUBE;
            case MODEL -> AtelierIcons.PERSON;
            case ZONE -> AtelierIcons.TARGET;
            case EFFECT -> AtelierIcons.SPARKLE;
            case DISTORT -> AtelierIcons.CURVES;
            case LIGHT -> AtelierIcons.LIGHT;
            case SHAKE -> AtelierIcons.SHAKE;
            case FLASH -> AtelierIcons.FLASH;
            case SOUND -> AtelierIcons.SOUND;
        };
    }

    /** En-tête de section : titre en petites capitales ambrées et filet ; rend le y suivant. */
    static int section(AtelierScreen s, GuiGraphics g, int x, int y, int w, String title) {
        Font font = s.font();
        g.drawString(font, AtelierUi.fit(font, title, w - 4), x + 2, y + 3, AtelierTheme.AMBER, false);
        g.fill(x + 2, y + 12, x + w - 2, y + 13, AtelierTheme.SEPARATOR);
        return y + 15;
    }

    /** Sections repliées du panneau Propriétés (par clé), gardées le temps de la session. */
    private static final java.util.Set<String> FOLDED = new java.util.HashSet<>();

    /** Vrai si la section {@code key} est dépliée. */
    static boolean open(String key) {
        return !FOLDED.contains(key);
    }

    /** Plie ou déplie une section (outils, auto-test). */
    static void fold(String key, boolean folded) {
        if (folded) {
            FOLDED.add(key);
        } else {
            FOLDED.remove(key);
        }
    }

    /**
     * En-tête de section repliable : chevron, titre ambré et filet ; un clic plie ou déplie. Rend le y suivant ;
     * {@link #open} dit s'il faut dessiner le corps. {@code clickable} faux : rangée hors du corps visible.
     */
    static int fold(AtelierScreen s, GuiGraphics g, int x, int y, int w, String key, String title,
                    boolean clickable) {
        Font font = s.font();
        boolean open = open(key);
        String id = "fxfold:" + key;
        float hover = clickable ? s.ui.hover(id, x, y, w, ROW) : 0;
        AtelierIcons.draw(g, open ? AtelierIcons.CHEVRON_DOWN : AtelierIcons.CHEVRON_RIGHT, x + 1, y + 2, 9,
                AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.AMBER, hover));
        g.drawString(font, AtelierUi.fit(font, title, w - 16), x + 12, y + 3, AtelierTheme.AMBER, false);
        g.fill(x + 2, y + 12, x + w - 2, y + 13, AtelierTheme.SEPARATOR);
        if (clickable) {
            s.ui.hot(x, y, w, ROW, id, () -> fold(key, open), title, "");
        }
        return y + 15;
    }

    /**
     * Rangée « curseur » : libellé à gauche, puits avec barre de remplissage et valeur à droite. Le glisser est
     * relatif ({@code range} : écart pour toute la largeur du puits) ; un clic sans glisser ouvre la saisie.
     *
     * @return le y suivant
     */
    static int slider(AtelierFx fx, GuiGraphics g, int x, int y, int w, String id, String label, float value,
                      float lo, float hi, float range, boolean integer, Setter set, boolean enabled) {
        AtelierScreen s = fx.s;
        Font font = s.font();
        int lw = Math.max(36, Math.min(78, w * 2 / 5));
        int wx = x + lw, ww = w - lw - 2;
        float hover = enabled ? s.ui.hover(id, wx, y, ww, ROW - 1) : 0;
        g.drawString(font, AtelierUi.fit(font, label, lw - 4), x + 2, y + 3,
                enabled ? AtelierTheme.TEXT_DIM : AtelierTheme.TEXT_OFF, false);
        boolean typing = s.editing == AtelierFx.TEXT && fx.textField.equals("num:" + id);
        AtelierUi.well(g, wx, y, ww, ROW - 1, hover, typing ? 1 : 0);
        float f = hi > lo ? (Math.max(lo, Math.min(hi, value)) - lo) / (hi - lo) : 0;
        if (!typing) {
            g.fill(wx + 1, y + ROW - 3, wx + 1 + Math.round((ww - 2) * f), y + ROW - 2,
                    enabled ? AtelierTheme.ARCANE : AtelierTheme.TEXT_OFF);
        }
        String text = typing ? s.buffer + "_" : AtelierBars.trim(integer ? Math.round(value) : value);
        AtelierUi.right(g, font, AtelierUi.fit(font, text, ww - 4), wx + ww - 3, y + 2,
                enabled ? AtelierTheme.TEXT : AtelierTheme.TEXT_OFF);
        if (enabled) {
            s.ui.hot(wx, y, ww, ROW - 1, id, () -> {
                double x0 = s.mouseX();
                float v0 = value;
                fx.begin(new AtelierFx.Drag() {
                    @Override
                    public void to(double mx, double my) {
                        float v = v0 + (float) ((mx - x0) / Math.max(1, ww)) * range;
                        v = Math.max(lo, Math.min(hi, integer ? Math.round(v) : round(v)));
                        set.set(v);
                    }

                    @Override
                    public void end(boolean moved) {
                        if (!moved) {
                            fx.edit("num:" + id, "");
                        }
                    }
                });
            }, label, "");
        }
        return y + ROW;
    }

    /** Valeur posée par un curseur. */
    interface Setter {
        void set(float value);
    }

    /** Rangée « interrupteur » ; rend le y suivant. */
    static int toggle(AtelierScreen s, GuiGraphics g, int x, int y, int w, String id, String label, boolean on,
                      Runnable flip) {
        float hover = s.ui.hover(id, x, y, w, ROW - 1);
        g.drawString(s.font(), AtelierUi.fit(s.font(), label, w - 24), x + 2, y + 3,
                AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, Math.max(hover, on ? 1 : 0)), false);
        int sx = x + w - 19, sy = y + 2;
        AtelierUi.soft(g, sx, sy, 16, 8, on ? AtelierTheme.ARCANE : AtelierTheme.CONTROL_HOVER);
        AtelierUi.soft(g, on ? sx + 9 : sx + 1, sy + 1, 6, 6, on ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
        s.ui.hot(x, y, w, ROW - 1, id, flip, label, "");
        return y + ROW;
    }

    /** Rangée « choix » : libellé, puits avec la valeur et un chevron ; un clic ouvre la liste. */
    static int choice(AtelierScreen s, GuiGraphics g, int x, int y, int w, String id, String label, String value,
                      Runnable open) {
        Font font = s.font();
        int lw = label.isEmpty() ? 0 : Math.max(36, Math.min(78, w * 2 / 5));
        int wx = x + lw, ww = w - lw - 2;
        float hover = s.ui.hover(id, wx, y, ww, ROW - 1);
        if (!label.isEmpty()) {
            g.drawString(font, AtelierUi.fit(font, label, lw - 4), x + 2, y + 3, AtelierTheme.TEXT_DIM, false);
        }
        AtelierUi.well(g, wx, y, ww, ROW - 1, hover, 0);
        g.drawString(font, AtelierUi.fit(font, value, ww - 14), wx + 3, y + 2, AtelierTheme.TEXT, false);
        AtelierIcons.draw(g, AtelierIcons.CHEVRON_DOWN, wx + ww - 11, y + 2, 8, AtelierTheme.TEXT_DIM);
        s.ui.hot(wx, y, ww, ROW - 1, id, open, label, "");
        return y + ROW;
    }

    /** Bouton segmenté d'icônes (plan, teinte) : un bouton par valeur, celui en cours allumé. */
    static int segments(AtelierScreen s, GuiGraphics g, int x, int y, int w, String label, String[] names,
                        int[] icons, int current, java.util.function.IntConsumer pick) {
        return segments(s, g, x, y, w, label, names, icons, current, pick, false);
    }

    /** Libellé d'une propriété : longueur et largeur pour une zone en ligne (pas « Rayon », « Épaisseur »). */
    static String propLabel(AtelierScreen s, com.arcadia.dungeon.core.fx.FxLayer l,
                            com.arcadia.dungeon.core.fx.FxProp p) {
        boolean line = l != null && l.zone != null && "line".equals(l.zone.form());
        if (line && (p == com.arcadia.dungeon.core.fx.FxProp.SIZE || p == com.arcadia.dungeon.core.fx.FxProp.WIDTH)) {
            return s.t("fx.prop." + p.json() + ".line");
        }
        return s.t("fx.prop." + p.json());
    }

    /**
     * Hauteur de {@link #segments} avec {@code wrap} : deux lignes quand un libellé serait coupé à côté du titre.
     */
    static int segmentsHeight(Font font, int w, String[] names) {
        int lw = Math.max(36, Math.min(78, w * 2 / 5));
        int each = Math.max(12, (w - lw - 2) / names.length) - 4;
        for (String name : names) {
            if (font.width(name) > each) {
                return 2 * ROW;
            }
        }
        return ROW;
    }

    /** {@code wrap} : les choix passent sous le titre, sur toute la largeur, plutôt que d'être coupés. */
    static int segments(AtelierScreen s, GuiGraphics g, int x, int y, int w, String label, String[] names,
                        int[] icons, int current, java.util.function.IntConsumer pick, boolean wrap) {
        Font font = s.font();
        int lw = Math.max(36, Math.min(78, w * 2 / 5));
        if (wrap && icons == null && segmentsHeight(font, w, names) > ROW) {
            // Libellés trop longs pour la colonne : le libellé sur sa ligne, les choix sur toute la largeur dessous.
            g.drawString(font, AtelierUi.fit(font, label, w - 4), x + 2, y + 3, AtelierTheme.TEXT_DIM, false);
            y += ROW;
            lw = 2;
        } else {
            g.drawString(font, AtelierUi.fit(font, label, lw - 4), x + 2, y + 3, AtelierTheme.TEXT_DIM, false);
        }
        int bx = x + lw;
        int bw = Math.max(12, (w - lw - 2) / names.length);
        // Sous le titre : largeurs selon les libellés (« Projectile » entier à côté de « Cône »), le reste partagé.
        int spare = w - lw - 2;
        int text = 0;
        if (lw == 2) {
            for (String name : names) {
                text += font.width(name);
            }
            spare -= text + 8 * names.length;
        }
        for (int i = 0; i < names.length; i++) {
            int n = i;
            if (lw == 2 && spare >= 0) {
                bw = font.width(names[i]) + 8 + spare / names.length;
            } else if (lw == 2 && text > 0) {
                // Trop étroit même ainsi : largeurs proportionnelles aux libellés, marges réduites.
                bw = Math.max(12, font.width(names[i]) + (w - 4 - text) / names.length);
            }
            String id = "fxseg:" + label + ":" + i;
            float hover = s.ui.hover(id, bx, y, bw - 1, ROW - 1);
            AtelierUi.control(g, bx, y, bw - 1, ROW - 1, hover, current == i);
            if (icons != null && icons[i] >= 0) {
                AtelierIcons.draw(g, icons[i], bx + (bw - 1 - 10) / 2, y + 1, 10,
                        current == i ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
            } else {
                String t = AtelierUi.fit(font, names[i], bw - 2);
                g.drawString(font, t, bx + (bw - 1 - font.width(t)) / 2, y + 2,
                        current == i ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM, false);
            }
            s.ui.hot(bx, y, bw - 1, ROW - 1, id, () -> pick.accept(n), names[i], "");
            bx += bw;
        }
        return y + ROW;
    }

    // ---------------------------------------------------------------- traits

    /** Trait fin entre deux points (coordonnées d'interface, demi-pixels permis). */
    static void line(GuiGraphics g, float x0, float y0, float x1, float y1, float width, int argb) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.01f) {
            return;
        }
        float nx = -dy / len * width / 2, ny = dx / len * width / 2;
        Matrix4f m = g.pose().last().pose();
        VertexConsumer v = g.bufferSource().getBuffer(RenderType.gui());
        // Même sens de tour que GuiGraphics.fill : l'autre sens serait éliminé par le tri des faces.
        v.addVertex(m, x0 - nx, y0 - ny, 0).setColor(argb);
        v.addVertex(m, x0 + nx, y0 + ny, 0).setColor(argb);
        v.addVertex(m, x1 + nx, y1 + ny, 0).setColor(argb);
        v.addVertex(m, x1 - nx, y1 - ny, 0).setColor(argb);
    }

    /** Arc de cercle (degrés, sens horaire à l'écran), en {@code n} segments ; {@code dash} : part vide. */
    static void circle(GuiGraphics g, float cx, float cy, float r, float from, float sweep, int n, float dash,
                       float width, int argb) {
        float step = sweep / n;
        for (int i = 0; i < n; i++) {
            double a0 = Math.toRadians(from + i * step);
            double a1 = Math.toRadians(from + (i + 1 - dash) * step);
            line(g, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r,
                    cx + (float) Math.cos(a1) * r, cy + (float) Math.sin(a1) * r, width, argb);
        }
    }

    static float round(float v) {
        return Math.round(v * 1000) / 1000f;
    }
}
