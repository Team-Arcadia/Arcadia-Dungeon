package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.client.ui.Draw;
import com.arcadia.dungeon.client.ui.Theme;
import com.arcadia.dungeon.core.talent.TalentEffect;
import com.arcadia.dungeon.net.TalentState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Dessin de l'arbre de talents : nœuds (cadre selon l'état, symbole de l'effet tracé en code, pastilles de rang),
 * liens en équerre façon circuit cuivré, fiche de survol. Aucune texture : tout est fait de rectangles et d'arcs.
 */
final class TalentUi {

    /** État d'un nœud pour l'affichage. */
    enum Look { LOCKED, BUYABLE, OWNED, MAXED }

    private TalentUi() {}

    // ---------------------------------------------------------------- nœuds

    /**
     * Nœud centré en ({@code cx}, {@code cy}), demi-taille {@code r}. {@code buyable} : un rang de plus est
     * achetable maintenant (halo qui bat), qu'il soit déjà appris ou non.
     */
    static void node(GuiGraphics g, TalentState.Node node, int rank, Look look, boolean buyable, String classId,
                     int cx, int cy, int r, boolean hovered, float pulse) {
        int accent = Theme.classColor(classId);
        int border = switch (look) {
            case MAXED -> Theme.WARM;
            case OWNED -> accent;
            case BUYABLE -> Theme.mix(Theme.COPPER, Theme.WARM, pulse);
            case LOCKED -> Theme.alpha(Theme.TEXT_FAINT, 0.7f);
        };
        int fill = switch (look) {
            case MAXED, OWNED -> Theme.alpha(accent, 0.24f);
            case BUYABLE -> Theme.alpha(Theme.COPPER, 0.10f + 0.08f * pulse);
            case LOCKED -> Theme.alpha(Theme.INK, 0.85f);
        };
        boolean unlock = node.effect() == TalentEffect.UNLOCK_SKILL;
        if (buyable || hovered) {
            // Halo doux autour d'un nœud achetable ou survolé.
            int halo = Theme.alpha(hovered ? Theme.WARM : Theme.COPPER, hovered ? 0.24f : 0.08f + 0.14f * pulse);
            if (unlock) {
                Draw.diamond(g, cx, cy, r + 7, halo, true);
            } else {
                g.fill(cx - r - 3, cy - r - 3, cx + r + 3, cy + r + 3, halo);
            }
        }
        if (unlock) {
            Draw.diamond(g, cx, cy, r + 4, Theme.alpha(Theme.INK, 0.95f), true);
            Draw.diamond(g, cx, cy, r + 3, fill, true);
            Draw.diamond(g, cx, cy, r + 4, border, false);
            Draw.diamond(g, cx, cy, r + 1, Theme.alpha(border, 0.45f), false);
        } else {
            g.fill(cx - r, cy - r, cx + r, cy + r, Theme.alpha(Theme.INK, 0.95f));
            g.fill(cx - r, cy - r, cx + r, cy + r, fill);
            outline(g, cx - r, cy - r, 2 * r, 2 * r, border);
            if (look == Look.MAXED) {
                Draw.corners(g, cx - r - 2, cy - r - 2, 2 * r + 4, 2 * r + 4, Theme.WARM);
            }
        }
        int ink = look == Look.LOCKED ? Theme.alpha(Theme.TEXT_DIM, 0.55f)
                : look == Look.BUYABLE ? Theme.TEXT : Theme.mix(accent, 0xFFFFFFFF, 0.4f);
        glyph(g, node.effect(), classId, cx, cy, ink);
        pips(g, rank, node.maxRank(), cx, cy + r + (unlock ? 7 : 4), look == Look.LOCKED ? Theme.TEXT_FAINT : accent);
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, color);
        g.fill(x, y + h - 1, x + w, y + h, color);
        g.fill(x, y + 1, x + 1, y + h - 1, color);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    /** Pastilles de rang sous le nœud, cerclées d'encre pour rester lisibles sur les liens. */
    private static void pips(GuiGraphics g, int rank, int max, int cx, int y, int color) {
        int size = 4;
        int gap = 2;
        int total = max * size + (max - 1) * gap;
        int x = cx - total / 2;
        g.fill(x - 1, y - 1, x + total + 1, y + size + 1, Theme.alpha(Theme.INK, 0.9f));
        for (int i = 0; i < max; i++) {
            int px = x + i * (size + gap);
            g.fill(px, y, px + size, y + size, i < rank ? color : Theme.alpha(Theme.TEXT_FAINT, 0.5f));
        }
    }

    // Symboles 9 x 9 (X : plein, + : demi-teinte), tracés pixel par pixel.
    private static final String[] HEART = {".XX...XX.", "XXXX.XXXX", "XXXXXXXXX", "XXXXXXXXX", ".XXXXXXX.",
            "..XXXXX..", "...XXX...", "....X....", "........."};
    private static final String[] BOLT = {".....XXX.", "....XXX..", "...XXX...", "..XXXXXX.", ".XXXXXX..",
            "....XXX..", "...XXX...", "..XX.....", ".X......."};
    private static final String[] REGEN = {"...XXX...", ".XX...XX.", ".X.....X.", "X.......X", "X...X...X",
            "X..XXX..X", ".X.XXX.X.", ".XX...XX.", "...XXX..."};
    private static final String[] SWORD = {".......XX", "......XXX", ".....XXX.", "....XXX..", "X..XXX...",
            ".XXXX....", "..XX.....", ".XX+X....", "XX......."};
    private static final String[] BURST = {"....X....", "....X....", "..X.X.X..", "...XXX...", "XXXX+XXXX",
            "...XXX...", "..X.X.X..", "....X....", "....X...."};
    private static final String[] CLOCK = {"..XXXXX..", ".X.....X.", "X...X...X", "X...X...X", "X...XXX.X",
            "X.......X", "X.......X", ".X.....X.", "..XXXXX.."};
    private static final String[] CLOCK_SKILL = {"..XXXX.XX", ".X....XXX", "X...X..XX", "X...X....",
            "X...XXX.X", "X.......X", "X.......X", ".X.....X.", "..XXXXX.."};
    private static final String[] UP = {"....X....", "...XXX...", "..XX.XX..", ".XX...XX.", "XX.....XX",
            "....+....", "...+++...", "..++.++..", ".++...++."};
    private static final String[] DOWN = {"...XXX...", "...XXX...", "...XXX...", "XXXXXXXXX", ".XXXXXXX.",
            "..XXXXX..", "...XXX...", "....X....", "+++++++++"};

    private static final String[] PAW_HEART = {".X.X.X.X.", ".X.X.X.X.", ".........", "..XXXXX..", ".XXXXXXX.",
            ".XXXXXXX.", "..XX+XX..", "...+++...", "....+...."};
    private static final String[] FANG = {"XXXXXXXXX", "XXXXXXXXX", ".X.XXX.X.", ".X..X..X.", "..X...X..",
            ".........", "..X...X..", ".X..X..X.", "XXXXXXXXX"};
    private static final String[] PAW_CLOCK = {".X.X.X...", ".X.X.X...", ".........", "XXXXX....", "XXXXX.+++",
            "XXXXX+..+", ".XXX.+.++", ".....+..+", "......+++"};

    /** Symbole de l'effet, centré, environ 9 x 9 pixels. */
    static void glyph(GuiGraphics g, TalentEffect effect, String classId, int cx, int cy, int color) {
        String[] mask = switch (effect) {
            case HEALTH -> HEART;
            case ENERGY -> BOLT;
            case ENERGY_REGEN -> REGEN;
            case DAMAGE -> SWORD;
            case CRIT -> BURST;
            case COOLDOWN -> CLOCK;
            case SKILL_COOLDOWN -> CLOCK_SKILL;
            case SKILL_PARAM -> UP;
            case SKILL_COST -> DOWN;
            case UNLOCK_SKILL -> null;
            case FAMILIAR_HEALTH -> PAW_HEART;
            case FAMILIAR_DAMAGE -> FANG;
            case FAMILIAR_RESPAWN -> PAW_CLOCK;
        };
        if (mask == null) {
            Draw.emblem(g, classId, cx - Draw.EMBLEM / 2, cy - Draw.EMBLEM / 2, 1, color);
            return;
        }
        int x0 = cx - 4;
        int y0 = cy - 4;
        int half = Theme.alpha(color, 0.5f);
        int shadow = Theme.alpha(0xFF000000, 0.55f);
        for (int pass = 0; pass < 2; pass++) {
            for (int row = 0; row < mask.length; row++) {
                String line = mask[row];
                for (int col = 0; col < line.length(); col++) {
                    char c = line.charAt(col);
                    if (c == '.') {
                        continue;
                    }
                    int px = x0 + col + (pass == 0 ? 1 : 0);
                    int py = y0 + row + (pass == 0 ? 1 : 0);
                    g.fill(px, py, px + 1, py + 1, pass == 0 ? shadow : c == 'X' ? color : half);
                }
            }
        }
    }

    // ---------------------------------------------------------------- liens

    /**
     * Lien en équerre du parent ({@code px}, {@code py}) vers l'enfant : descente courte, palier à la hauteur
     * {@code elbow} (juste sous la rangée du parent, pour ne jamais traverser un autre nœud), descente.
     * Allumé (les deux appris), ouvert (parent appris) ou éteint.
     */
    static void link(GuiGraphics g, int px, int py, int cx, int cy, int elbow, int color, boolean lit) {
        int mid = Math.min(elbow, cy - 2);
        int w = lit ? 2 : 1;
        if (lit) {
            int glow = Theme.alpha(color, 0.25f);
            vertical(g, px, py, mid, w + 2, glow);
            horizontal(g, px, cx, mid, w + 2, glow);
            vertical(g, cx, mid, cy, w + 2, glow);
        }
        vertical(g, px, py, mid, w, color);
        horizontal(g, px, cx, mid, w, color);
        vertical(g, cx, mid, cy, w, color);
    }

    private static void vertical(GuiGraphics g, int x, int y0, int y1, int w, int color) {
        g.fill(x - w / 2, Math.min(y0, y1), x - w / 2 + w, Math.max(y0, y1) + (w + 1) / 2, color);
    }

    private static void horizontal(GuiGraphics g, int x0, int x1, int y, int w, int color) {
        g.fill(Math.min(x0, x1) - w / 2, y - w / 2, Math.max(x0, x1) - w / 2 + w, y - w / 2 + w, color);
    }

    // ---------------------------------------------------------------- textes

    static String number(float value) {
        return value == Math.rint(value) ? Integer.toString((int) value) : String.format("%.1f", value);
    }

    static Component skillName(String effect) {
        return Component.translatable("arcadia_dungeon.skill." + effect + ".name");
    }

    /** Ce que fait le nœud, avec les valeurs. */
    static Component description(TalentState.Node node, int rank) {
        Component skill = node.skill().isEmpty() ? Component.empty() : skillName(node.skill());
        Component param = node.param().isEmpty() ? Component.empty()
                : Component.translatable("arcadia_dungeon.talent.param." + node.param());
        return Component.translatable(node.effect().descriptionKey(), number(node.value()),
                number(node.value() * rank), skill, param);
    }

    /** Lignes de la fiche de survol : nom, rang, effet, conditions, action. */
    static List<Line> lines(TalentState state, int index, Component reason) {
        TalentState.Node node = state.nodes().get(index);
        int rank = state.rank(index);
        List<Line> lines = new ArrayList<>();
        int accent = Theme.classColor(state.classId());
        lines.add(new Line(Component.translatable("arcadia_dungeon.talent."
                + state.classId().substring(state.classId().indexOf(':') + 1) + "." + node.id()), accent, false));
        lines.add(new Line(Component.translatable("arcadia_dungeon.hub.talents.rank", rank, node.maxRank()),
                Theme.TEXT_DIM, false));
        lines.add(new Line(description(node, rank), Theme.TEXT, true));
        for (int parent : node.requires()) {
            if (state.rank(parent) == 0) {
                TalentState.Node required = state.nodes().get(parent);
                lines.add(new Line(Component.translatable("arcadia_dungeon.hub.talents.requires",
                        Component.translatable("arcadia_dungeon.talent." + state.classId()
                                .substring(state.classId().indexOf(':') + 1) + "." + required.id())),
                        Theme.DANGER, true));
            }
        }
        if (state.level() < node.level()) {
            lines.add(new Line(Component.translatable("arcadia_dungeon.hub.talents.min_level", node.level()),
                    Theme.DANGER, false));
        }
        if (reason != null) {
            lines.add(new Line(reason, reason == BUY ? Theme.WARM : Theme.TEXT_FAINT, true));
        }
        return lines;
    }

    static final Component BUY = Component.translatable("arcadia_dungeon.hub.talents.buy");

    record Line(Component text, int color, boolean wrap) {}

    /** Fiche flottante près de la souris, au-dessus du reste. */
    static void card(GuiGraphics g, Font font, List<Line> lines, int mx, int my, int screenW, int screenH) {
        int w = Math.min(190, screenW - 8);
        int inner = w - 12;
        int h = 8;
        for (Line line : lines) {
            h += line.wrap() ? Draw.wrappedHeight(font, line.text(), inner) + 2 : 12;
        }
        h += 2;
        int x = mx + 12;
        int y = my + 8;
        if (x + w > screenW - 4) {
            x = Math.max(4, mx - w - 8);
        }
        if (y + h > screenH - 4) {
            y = Math.max(4, screenH - h - 4);
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        Draw.glass(g, x, y, w, h, Theme.GLASS_HI, Theme.COPPER_DIM);
        Draw.corners(g, x, y, w, h, lines.getFirst().color());
        int ty = y + 6;
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            if (line.wrap()) {
                ty = Draw.wrapped(g, font, line.text(), x + 6, ty, inner, line.color(), y + h) + 2;
            } else {
                Draw.line(g, font, line.text(), x + 6, ty, inner, line.color());
                ty += 12;
            }
            if (i == 1) {
                Draw.hairline(g, x + 6, ty - 2, inner, Theme.COPPER_FAINT);
                ty += 2;
            }
        }
        g.pose().popPose();
    }
}
