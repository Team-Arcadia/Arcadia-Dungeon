package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimCurve;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;
import java.util.Locale;

/**
 * Vue « Courbes » de la ligne de temps, sous la section des événements : les trois canaux du groupe choisi
 * (rotation, position, échelle) de l'os choisi, clés et poignées de Bézier à tirer. Tient l'étendue des valeurs
 * (figée pendant un glisser) et les cibles sous le curseur.
 */
final class AtelierAnimCurvesView {

    private final AtelierAnimTimeline tl;
    private final AtelierAnimClip ed;
    private double[] frozen, rangeCache;
    private int rangeStamp, rangeGroup, rangeLayer, rangeSelection;
    private AnimClip rangeClip;
    private String rangeBone = "";

    AtelierAnimCurvesView(AtelierAnimTimeline tl) {
        this.tl = tl;
        this.ed = tl.ed;
    }

    int top() {
        return tl.bonesTop();
    }

    /** Étendue des valeurs montrées (poignées des clés choisies comprises), gardée tant que rien n'a bougé. */
    double[] range() {
        if (frozen != null && (ed.drag == 5 || ed.drag == 6)) {
            return frozen;
        }
        int selection = ed.selected.hashCode();
        if (rangeCache != null && rangeStamp == ed.stamp && rangeClip == ed.clip && rangeGroup == ed.group
                && rangeLayer == ed.layerIndex() && rangeSelection == selection && rangeBone.equals(ed.bone)) {
            return rangeCache;
        }
        rangeStamp = ed.stamp;
        rangeClip = ed.clip;
        rangeGroup = ed.group;
        rangeLayer = ed.layerIndex();
        rangeSelection = selection;
        rangeBone = ed.bone;
        int group = ed.group;
        double lo = group == 2 ? 0 : -1, hi = group == 2 ? 2 : 1;
        AnimCurve[] cs = ed.layer().bones.get(ed.bone);
        for (int ch = group * 3; cs != null && ch < group * 3 + 3; ch++) {
            for (int t = 0; cs[ch] != null && t <= ed.clip.length; t++) {
                double v = cs[ch].eval(t);
                lo = Math.min(lo, v);
                hi = Math.max(hi, v);
            }
            for (int t : ed.selected) {
                AnimCurve.Key k = cs[ch] == null ? null : cs[ch].at(t);
                if (k != null && k.interp == AnimCurve.BEZIER) {
                    lo = Math.min(lo, k.value + Math.min(k.lv, k.rv));
                    hi = Math.max(hi, k.value + Math.max(k.lv, k.rv));
                }
            }
        }
        double pad = (hi - lo) * 0.1;
        rangeCache = new double[] {lo - pad, hi + pad};
        return rangeCache;
    }

    /** Fige l'étendue le temps d'un glissement : la courbe ne change pas d'échelle sous le curseur. */
    void freeze() {
        frozen = null;
        rangeCache = null;
        frozen = range();
    }

    /** Hauteur utile des courbes, jamais nulle : un dock réduit au minimum ne donne ni infini ni NaN. */
    int span() {
        return Math.max(1, tl.bottom() - top() - 4);
    }

    float valueY(double v, double[] range) {
        return (float) (tl.bottom() - 2 - (v - range[0]) / (range[1] - range[0]) * span());
    }

    double valueAt(double my, double[] range) {
        return range[0] + (tl.bottom() - 2 - my) / span() * (range[1] - range[0]);
    }

    /** Point d'écran d'une poignée de Bézier (côté 0 gauche, 1 droit), ou {@code null} sans voisine de ce côté. */
    float[] handle(AnimCurve c, AnimCurve.Key k, int side, double[] range) {
        int i = c.keys().indexOf(k);
        if (k.interp != AnimCurve.BEZIER || i < 0 || (side == 0 ? i == 0 : i == c.keys().size() - 1)) {
            return null;
        }
        double t = k.tick + (side == 0 ? k.lt : k.rt);
        return new float[] {tl.left() + 5 + (float) ((t - tl.start) * tl.perTick()),
                valueY(k.value + (side == 0 ? k.lv : k.rv), range)};
    }

    /** Poignée de la clé choisie à ce tick, sur le premier canal du groupe qui en porte une (auto-test). */
    int[] handlePoint(int tick, int side) {
        if (!ed.curves || ed.bone.isEmpty() || !ed.selected.contains(tick)) {
            return null;
        }
        double[] range = range();
        for (int ch = ed.group * 3; ch < ed.group * 3 + 3; ch++) {
            AnimCurve c = ed.layer().curve(ed.bone, ch, false);
            AnimCurve.Key k = c == null ? null : c.at(tick);
            float[] p = k == null ? null : handle(c, k, side, range);
            if (p != null) {
                return new int[] {Math.round(p[0]), Math.round(p[1])};
            }
        }
        return null;
    }

    /** Clé des courbes sous le curseur : {@code {canal, tick}}, ou {@code null}. */
    int[] keyAt(double mx, double my) {
        double[] range = range();
        AnimCurve[] cs = ed.layer().bones.get(ed.bone);
        for (int ch = ed.group * 3; cs != null && ch < ed.group * 3 + 3; ch++) {
            for (AnimCurve.Key k : cs[ch] == null ? List.<AnimCurve.Key>of() : cs[ch].keys()) {
                if (Math.abs(tl.tickX(k.tick) - mx) < 4 && Math.abs(valueY(k.value, range) - my) < 4) {
                    return new int[] {ch, k.tick};
                }
            }
        }
        return null;
    }

    /** Poignée de Bézier sous le curseur, parmi les clés choisies : {@code {canal, tick, côté}}, ou {@code null}. */
    int[] handleAt(double mx, double my) {
        double[] range = range();
        AnimCurve[] cs = ed.layer().bones.get(ed.bone);
        for (int ch = ed.group * 3; cs != null && ch < ed.group * 3 + 3; ch++) {
            for (int t : ed.selected) {
                AnimCurve.Key k = cs[ch] == null ? null : cs[ch].at(t);
                for (int side = 0; k != null && side < 2; side++) {
                    float[] p = handle(cs[ch], k, side, range);
                    if (p != null && Math.abs(p[0] - mx) < 4 && Math.abs(p[1] - my) < 4) {
                        return new int[] {ch, t, side};
                    }
                }
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- dessin

    void labels(GuiGraphics g) {
        int y0 = top(), y1 = tl.bottom(), lab = tl.labels(), x = tl.x, line = AtelierAnimTimeline.LINE;
        String head = ed.bone.isEmpty() ? ed.tr("anim.no_bone").getString() : ed.bone + " · "
                + ed.tr("anim.group." + AtelierAnimClip.GROUPS[ed.group] + ".short").getString();
        AtelierUi.label(g, tl.font(), head, x + 5, y0, lab - 8, line, AtelierTheme.TEXT);
        double[] range = range();
        for (int axis = 0; axis < 3 && y0 + (axis + 2) * line <= y1; axis++) {
            int ch = ed.group * 3 + axis, ly = y0 + (axis + 1) * line;
            g.fill(x + 5, ly + 2, x + 7, ly + line - 2, AtelierTheme.AXIS[axis]);
            AtelierUi.label(g, tl.font(), AnimClip.CHANNELS[ch], x + 10, ly, 22, line, !ed.bone.isEmpty()
                    && ed.clip.keyed(ed.bone, ch) ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
        }
        if (y1 - y0 >= 30) {
            String hi = String.format(Locale.ROOT, "%.1f", range[1]), lo = String.format(Locale.ROOT, "%.1f", range[0]);
            AtelierUi.small(g, tl.font(), hi, x + lab - 3 - Math.round(tl.font().width(hi) * AtelierUi.smallScale()),
                    y0 + line + 2, AtelierTheme.TEXT_DIM);
            AtelierUi.small(g, tl.font(), lo, x + lab - 3 - Math.round(tl.font().width(lo) * AtelierUi.smallScale()),
                    y1 - 8, AtelierTheme.TEXT_DIM);
        }
    }

    void content(GuiGraphics g) {
        int y0 = top(), y1 = tl.bottom(), l = tl.left(), r = tl.right();
        int mx = ed.screen.mouseX(), my = ed.screen.mouseY();
        double[] range = range();
        g.enableScissor(l, y0, r, y1);
        int zero = (int) valueY(0, range);
        g.fill(l, zero, r, zero + 1, AtelierTheme.SEPARATOR);
        for (int axis = 0; axis < 3; axis++) {
            int ch = ed.group * 3 + axis, color = AtelierTheme.AXIS[axis];
            AnimCurve c = ed.bone.isEmpty() ? null : ed.layer().curve(ed.bone, ch, false);
            if (c == null || c.isEmpty()) {
                continue;
            }
            float px = Float.NaN, py = 0;
            for (int sx = Math.max(l, tl.tickX(0)); sx <= Math.min(r, tl.tickX(ed.clip.length)); sx += 2) {
                float sy = valueY(c.eval(tl.tickAtExact(sx)), range);
                if (!Float.isNaN(px)) {
                    AtelierView.line(g, px, py, sx, sy, 1f, color);
                }
                px = sx;
                py = sy;
            }
            for (AnimCurve.Key k : c.keys()) {
                int kx = tl.tickX(k.tick), ky = (int) valueY(k.value, range);
                boolean on = ed.selected.contains(k.tick);
                for (int side = 0; on && side < 2; side++) {
                    float[] p = handle(c, k, side, range);
                    if (p != null) {
                        boolean held = ed.drag == 6 && ed.dragChannel == ch && ed.dragTick == k.tick && ed.dragSide == side;
                        boolean over = held || ed.drag == 0 && Math.abs(p[0] - mx) < 4 && Math.abs(p[1] - my) < 4;
                        int tint = over ? AtelierTheme.AMBER : AtelierTheme.alpha(color, 0.7f);
                        AtelierView.line(g, kx + 0.5f, ky + 0.5f, p[0] + 0.5f, p[1] + 0.5f, 1f, tint);
                        AtelierUi.soft(g, Math.round(p[0]) - 2, Math.round(p[1]) - 2, 5, 5, over ? AtelierTheme.AMBER : color);
                    }
                }
                if (on) {
                    AtelierUi.diamond(g, kx, ky, 3, AtelierTheme.ARCANE);
                    AtelierUi.diamond(g, kx, ky, 2, AtelierTheme.TEXT);
                } else {
                    AtelierUi.diamond(g, kx, ky, 2, color);
                }
            }
        }
        g.disableScissor();
    }
}
