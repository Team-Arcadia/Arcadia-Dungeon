package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.core.fx.FxColorTrack;
import com.arcadia.dungeon.core.fx.FxEase;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffect;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxPresets;
import com.arcadia.dungeon.core.fx.FxProp;
import com.arcadia.dungeon.core.fx.FxTrack;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;

/**
 * Ligne de temps du mode Effets : règle (clic ou glisser : se placer), une barre par calque (glisser : déplacer ;
 * bords : début et fin ; copies répétées en contour), losanges des clés de la propriété suivie sur le calque choisi,
 * et dessous la courbe de cette propriété : clés à glisser en temps et en valeur, interpolation de la clé choisie.
 */
final class AtelierFxTimeline {

    private static final int ROW = 12, RULER = 12;
    private final AtelierFx fx;
    private final AtelierScreen s;
    private int scroll;
    private int[] rows = new int[4];
    // Géométrie de la dernière image : origine et pixels par tick.
    private float x0;
    private float ppt = 1;

    AtelierFxTimeline(AtelierFx fx) {
        this.fx = fx;
        this.s = fx.s;
    }

    private float tx(float t) {
        return x0 + t * ppt;
    }

    private float tAt(double mx) {
        return (float) ((mx - x0) / ppt);
    }

    void draw(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        Draft d = fx.draft();
        FxEffect e = d.effect();
        Font font = s.font();
        int lw = Math.max(70, Math.min(110, w / 4));
        x0 = x + lw + 4;
        ppt = Math.max(0.2f, (x + w - 6 - x0) / Math.max(1, e.length()));
        g.fill(x, y, x + w, y + h, AtelierTheme.alpha(AtelierTheme.INK_LOW, 0.6f));
        ruler(g, x + lw, y, w - lw, e);
        boolean curve = h >= 74;
        int ch = curve ? Math.max(30, h / 3) : 0;
        int top = y + RULER + 2, bottom = y + h - ch - (curve ? 3 : 0);
        int count = Math.max(0, (bottom - top) / ROW);
        rows = new int[] {x, top, w, count * ROW};
        scroll = Math.max(0, Math.min(scroll, e.layers().size() - count));
        for (int i = 0; i < count && i + scroll < e.layers().size(); i++) {
            int index = i + scroll;
            layerRow(g, x, top + i * ROW, w, lw, index, e.layers().get(index), d, font);
        }
        if (curve) {
            curve(g, x, bottom + 3, w, ch, lw, d);
        }
        // Tête de lecture sur toute la hauteur.
        float px = tx(Math.min(fx.time(), e.length()));
        g.fill((int) px, y, (int) px + 1, y + h, AtelierTheme.AMBER);
        AtelierUi.diamond(g, (int) px, y + 4, 3, AtelierTheme.AMBER);
    }

    private void ruler(GuiGraphics g, int x, int y, int w, FxEffect e) {
        g.fill(x, y, x + w, y + RULER, AtelierTheme.HEADER);
        int step = ppt >= 8 ? 1 : ppt >= 3 ? 5 : ppt >= 1 ? 10 : 20;
        int label = step * (ppt * step >= 24 ? 1 : ppt * step * 2 >= 24 ? 2 : 4);
        for (int t = 0; t <= e.length(); t += step) {
            int px = (int) tx(t);
            boolean big = t % label == 0;
            g.fill(px, y + (big ? 6 : 9), px + 1, y + RULER, big ? AtelierTheme.TEXT_DIM : AtelierTheme.TEXT_OFF);
            if (big && t < e.length()) {
                AtelierUi.small(g, s.font(), String.valueOf(t), px + 2, y + 2, AtelierTheme.TEXT_DIM);
            }
        }
        if (e.loop()) {
            AtelierIcons.draw(g, AtelierIcons.LOOP, x + w - 11, y + 1, 10, AtelierTheme.ARCANE);
        }
        s.ui.hot(x, y, w, RULER, "fxruler", () -> {
            fx.play(false);
            AtelierFx.Drag scrub = (mx, my) -> fx.time(Math.round(Math.max(0, tAt(mx))));
            fx.begin(scrub);
            scrub.to(s.mouseX(), s.mouseY());
        }, s.t("fx.scrub"), "");
    }

    private void layerRow(GuiGraphics g, int x, int y, int w, int lw, int index, FxLayer l, Draft d, Font font) {
        boolean on = index == d.layer;
        boolean hidden = d.flag(index, AtelierFxSession.HIDDEN), locked = d.flag(index, AtelierFxSession.LOCKED);
        String name = "fxtl:" + index;
        AtelierUi.row(g, x + 1, y, lw, ROW - 1, s.ui.hover(name, x + 1, y, lw, ROW - 1), on);
        int tint = hidden ? AtelierTheme.TEXT_OFF : on ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM;
        AtelierIcons.draw(g, AtelierFxUi.icon(l.type), x + 3, y + 1, 10, tint);
        g.drawString(font, AtelierUi.fit(font, fx.panels.label(l), lw - 18), x + 16, y + 2, tint, false);
        s.ui.hot(x + 1, y, lw, ROW - 1, name, () -> fx.panels.select(index), fx.panels.label(l), "");
        int color = l.colorTrack() == null ? AtelierTheme.TEXT_DIM : 0xFF000000 | l.color(0);
        for (int k = 1; k < l.repeat; k++) {
            float a = tx(l.startOf(k)), b = tx(Math.min(d.effect().length(), l.startOf(k) + l.span()));
            g.renderOutline((int) a, y + 2, Math.max(2, (int) (b - a)), ROW - 4, AtelierTheme.alpha(color, 0.5f));
        }
        float a = tx(l.start), b = tx(l.end);
        int bw = Math.max(3, (int) (b - a));
        String bar = "fxbar:" + index;
        float hover = s.ui.hover(bar, (int) a, y + 1, bw, ROW - 2);
        AtelierUi.soft(g, (int) a, y + 2, bw, ROW - 4, AtelierTheme.alpha(color, hidden ? 0.25f : on ? 0.85f
                : 0.5f + 0.2f * hover));
        if (on) {
            g.renderOutline((int) a, y + 1, bw, ROW - 2, AtelierTheme.ARCANE);
            keys(g, y, l, d);
        }
        if (!locked) {
            s.ui.hot((int) a, y + 1, bw, ROW - 2, bar, () -> dragBar(index, (int) a, bw), s.t("fx.bar"), "");
        }
    }

    /** Glisser d'une barre : le milieu déplace, les 3 px des bords règlent début et fin. */
    private void dragBar(int index, int a, int bw) {
        Draft d = fx.draft();
        fx.panels.select(index);
        FxLayer l0 = d.effect().layers().get(index);
        double start = s.mouseX();
        int edge = start < a + 3 ? -1 : start > a + bw - 3 ? 1 : 0;
        int n = d.effect().length();
        fx.begin((mx, my) -> {
            int dt = Math.round((float) ((mx - start) / ppt));
            FxLayer c = switch (edge) {
                case -1 -> FxEdit.timing(l0, n, Math.min(l0.end - 1, l0.start + dt), l0.end, l0.repeat, l0.every);
                case 1 -> FxEdit.timing(l0, n, l0.start, l0.end + dt, l0.repeat, l0.every);
                default -> {
                    int st = Math.max(0, Math.min(n - l0.span(), l0.start + dt));
                    yield FxEdit.timing(l0, n, st, st + l0.span(), l0.repeat, l0.every);
                }
            };
            d.change(s.t("fx.bar"), "bar:" + index, ef -> FxEdit.setLayer(ef, index, c));
        });
    }

    /** Losanges des clés de la propriété suivie sur la barre du calque choisi. */
    private void keys(GuiGraphics g, int y, FxLayer l, Draft d) {
        int n = d.prop == null ? l.colorTrack() == null ? 0 : l.colorTrack().size()
                : l.track(d.prop) == null ? 0 : l.track(d.prop).size();
        for (int k = 0; k < n; k++) {
            float t = d.prop == null ? l.colorTrack().time(k) : l.track(d.prop).time(k);
            int px = (int) tx(l.start + t);
            AtelierUi.diamond(g, px, y + ROW / 2, k == d.key ? 4 : 3, k == d.key ? AtelierTheme.AMBER : 0xFFFFFFFF);
        }
    }

    private void curve(GuiGraphics g, int x, int y, int w, int h, int lw, Draft d) {
        FxLayer l = d.selected();
        g.fill(x, y - 2, x + w, y - 1, AtelierTheme.SEPARATOR);
        if (l == null) {
            return;
        }
        Font font = s.font();
        List<FxProp> props = FxPresets.props(l.type);
        String follow = d.prop == null ? s.t("fx.prop.color") : AtelierFxUi.propLabel(s, l, d.prop);
        AtelierFxUi.choice(s, g, x + 2, y, lw, "fxcurve:prop", "", follow, () -> {
            List<String> labels = new ArrayList<>();
            for (FxProp p : props) {
                labels.add(AtelierFxUi.propLabel(s, l, p));
            }
            if (FxPresets.colored(l.type)) {
                labels.add(s.t("fx.prop.color"));
            }
            s.popup("fx.follow", labels, picked -> {
                int i = labels.indexOf(picked);
                d.prop = i < props.size() ? props.get(i) : null;
                d.key = -1;
            });
        });
        if (d.key >= 0) {
            FxEase ease = d.prop == null ? l.colorTrack() == null || d.key >= l.colorTrack().size() ? null
                    : l.colorTrack().ease(d.key) : l.track(d.prop) == null || d.key >= l.track(d.prop).size() ? null
                    : l.track(d.prop).ease(d.key);
            if (ease != null) {
                AtelierFxUi.choice(s, g, x + 2, y + ROW + 2, lw, "fxcurve:ease", "", s.t("fx.ease." + ease.json()),
                        this::easeMenu);
            }
        }
        int cx = (int) tx(0), cw = (int) (tx(d.effect().length()) - cx), cy = y + 2, chh = h - 4;
        AtelierUi.soft(g, cx, cy, cw, chh, AtelierTheme.alpha(AtelierTheme.WELL, 0.8f));
        int a = (int) tx(l.start), b = (int) tx(l.end);
        if (d.prop == null) {
            for (int px = a; px < b; px++) {
                g.fill(px, cy + 4, px + 1, cy + chh - 4, 0xFF000000 | l.color((px - a) / ppt));
            }
            FxColorTrack track = l.colorTrack();
            for (int k = 0; track != null && k < track.size(); k++) {
                keyHandle(g, k, (int) tx(l.start + track.time(k)), cy + chh / 2, d, l, cy, chh, 0, 1);
            }
            return;
        }
        FxTrack track = l.track(d.prop);
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (int px = a; px <= b; px += 2) {
            float v = l.prop(d.prop, (px - a) / ppt);
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        if (hi - lo < 0.01f) {
            lo -= 1;
            hi += 1;
        }
        float pad = (hi - lo) * 0.15f;
        lo -= pad;
        hi += pad;
        float prev = Float.NaN;
        for (int px = a; px <= b; px++) {
            float v = l.prop(d.prop, (px - a) / ppt);
            float py = cy + chh - (v - lo) / (hi - lo) * chh;
            if (!Float.isNaN(prev)) {
                AtelierFxUi.line(g, px - 1, prev, px, py, 1.2f, AtelierTheme.ARCANE);
            }
            prev = py;
        }
        for (int k = 0; track != null && k < track.size(); k++) {
            int py = (int) (cy + chh - (track.value(k) - lo) / (hi - lo) * chh);
            keyHandle(g, k, (int) tx(l.start + track.time(k)), py, d, l, cy, chh, lo, hi);
        }
        // Bornes dans la colonne des noms, sous le choix de la propriété : jamais sous une clé.
        AtelierUi.small(g, font, AtelierBars.trim(hi - pad), x + 4, Math.max(y + AtelierFxUi.ROW + 3, cy + 1),
                AtelierTheme.TEXT_OFF);
        AtelierUi.small(g, font, AtelierBars.trim(lo + pad), x + 4, cy + chh - 7, AtelierTheme.TEXT_OFF);
    }

    /** Losange d'une clé de la courbe : clic pour la choisir, glisser pour la déplacer (temps, et valeur). */
    private void keyHandle(GuiGraphics g, int k, int px, int py, Draft d, FxLayer l, int cy, int chh, float lo,
                           float hi) {
        boolean on = k == d.key;
        AtelierUi.diamond(g, px, py, on ? 4 : 3, on ? AtelierTheme.AMBER : 0xFFFFFFFF);
        if (d.flag(d.layer, AtelierFxSession.LOCKED)) {
            return;
        }
        int index = d.layer;
        FxProp prop = d.prop;
        s.ui.hot(px - 4, py - 4, 9, 9, "fxck:" + k, () -> {
            d.key = k;
            FxLayer l0 = d.effect().layers().get(index);
            fx.begin((mx, my) -> {
                float t = (float) ((mx - tx(l0.start)) / ppt);
                if (prop == null) {
                    FxColorTrack c = l0.colorTrack();
                    FxColorTrack moved = FxEdit.removeColorKey(c, k);
                    float lo2 = k == 0 ? 0 : c.time(k - 1) + 1;
                    float hi2 = k == c.size() - 1 ? l0.span() : c.time(k + 1) - 1;
                    float at = Math.max(lo2, Math.min(Math.max(lo2, hi2), Math.round(t)));
                    FxColorTrack next = FxEdit.setColorKey(moved, at, c.color(k), c.ease(k));
                    d.change(s.t("fx.key.move"), "key:" + k, ef -> FxEdit.setLayer(ef, index,
                            FxEdit.color(ef.layers().get(index), next)));
                    return;
                }
                FxTrack tr = l0.track(prop);
                float value = hi <= lo ? tr.value(k) : lo + (float) ((cy + chh - my) / chh) * (hi - lo);
                FxTrack next = FxEdit.keyValue(FxEdit.moveKey(tr, k, t, l0.span()), prop, k, value);
                d.change(s.t("fx.key.move"), "key:" + k, ef -> FxEdit.setLayer(ef, index,
                        FxEdit.track(ef.layers().get(index), prop, next)));
            });
        }, s.t("fx.key.move"), "");
    }

    private void easeMenu() {
        Draft d = fx.draft();
        List<String> labels = new ArrayList<>();
        for (FxEase e : FxEase.values()) {
            labels.add(s.t("fx.ease." + e.json()));
        }
        int index = d.layer, k = d.key;
        FxProp prop = d.prop;
        s.popup("fx.ease", labels, picked -> {
            FxEase ease = FxEase.values()[labels.indexOf(picked)];
            d.change(s.t("fx.ease"), "", ef -> {
                FxLayer c = ef.layers().get(index);
                if (prop == null) {
                    FxColorTrack t = c.colorTrack();
                    return FxEdit.setLayer(ef, index, FxEdit.color(c, FxEdit.setColorKey(t, t.time(k), t.color(k),
                            ease)));
                }
                return FxEdit.setLayer(ef, index, FxEdit.track(c, prop, FxEdit.ease(c.track(prop), k, ease)));
            });
        });
    }

    /** Retire la clé choisie de la propriété suivie. */
    void deleteKey() {
        Draft d = fx.draft();
        if (d.key < 0 || d.selected() == null) {
            return;
        }
        String err = AtelierFxCommands.removeKey(fx, d.prop == null ? "color" : d.prop.json(), d.key);
        if (err.isEmpty()) {
            d.key = -1;
        }
    }

    boolean scrolled(double mx, double my, double delta) {
        if (mx >= rows[0] && my >= rows[1] && mx < rows[0] + rows[2] && my < rows[1] + rows[3]) {
            scroll -= (int) Math.signum(delta);
            return true;
        }
        return false;
    }
}
