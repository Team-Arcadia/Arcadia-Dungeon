package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.core.fx.FxColorTrack;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxLayer;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Rangée « couleur » du panneau Propriétés : losange de clé, pastille, et sélecteur teinte / saturation /
 * luminosité déplié au clic. Les réglages passent par la retouche du panneau ({@link AtelierFxProps.Edit}).
 */
final class AtelierFxColor {

    private static final int ROW = AtelierFxUi.ROW;
    private final AtelierFxProps props;
    private final AtelierFx fx;
    private final AtelierScreen s;
    private boolean picker;

    AtelierFxColor(AtelierFxProps props, AtelierFx fx) {
        this.props = props;
        this.fx = fx;
        this.s = fx.s;
    }

    int draw(GuiGraphics g, int x, int y, int w, FxLayer l, float local, AtelierFxProps.Edit edit, boolean on) {
        Draft d = fx.draft();
        int argb = l.color(local);
        FxColorTrack track = l.colorTrack();
        boolean keyed = track != null && track.size() > 1;
        boolean here = keyed && colorKeyAt(track, local) >= 0;
        if (props.row(y)) {
            AtelierUi.diamond(g, x + 4, y + 6, here ? 3 : 2, here ? AtelierTheme.AMBER : keyed
                    ? AtelierTheme.mix(AtelierTheme.AMBER, AtelierTheme.TEXT_OFF, 0.5f) : AtelierTheme.TEXT_OFF);
            if (on) {
                s.ui.hot(x, y, 10, ROW - 1, "fxkey:color", () -> toggleColorKey(local), s.t("fx.key.toggle"), "");
            }
            if (d.prop == null) {
                g.fill(x + 9, y + 2, x + 10, y + ROW - 3, AtelierTheme.ARCANE);
            }
            int lw = Math.max(36, Math.min(78, (w - 10) * 2 / 5));
            g.drawString(s.font(), AtelierUi.fit(s.font(), s.t("fx.prop.color"), lw - 4), x + 12, y + 3,
                    AtelierTheme.TEXT_DIM, false);
            s.ui.hot(x + 10, y, lw - 2, ROW - 1, "fxfollow:color", () -> d.prop = null, s.t("fx.follow"), "");
            int sx = x + 10 + lw, sw = w - 12 - lw;
            AtelierUi.soft(g, sx, y + 1, sw, ROW - 3, 0xFF000000 | argb);
            g.renderOutline(sx, y + 1, sw, ROW - 3, picker ? AtelierTheme.AMBER : AtelierTheme.SEPARATOR);
            g.drawString(s.font(), FxColorTrack.format(argb).substring(3), sx + 3, y + 3,
                    (argb >> 8 & 0xFF) > 150 ? 0xFF101010 : 0xFFF0F0F0, false);
            if (on) {
                s.ui.hot(sx, y + 1, sw, ROW - 3, "fxcolor", () -> picker = !picker, s.t("fx.prop.color"), "");
            }
        }
        y += ROW;
        if (!picker || !on) {
            return y;
        }
        // Sélecteur : carré saturation × luminosité, barre de teinte à droite.
        int size = Math.min(w - 30, 70), sx = x + 12, hx = sx + size + 4;
        if (props.shown(y) && props.shown(y + size)) {
            float[] hsv = AtelierUi.toHsv(argb);
            for (int i = 0; i < size; i += 2) {
                for (int j = 0; j < size; j += 2) {
                    g.fill(sx + i, y + j, sx + i + 2, y + j + 2, AtelierUi.hsv(hsv[0], i / (float) size,
                            1 - j / (float) size));
                }
                g.fill(hx, y + i, hx + 8, y + i + 2, AtelierUi.hsv(i / (float) size, 1, 1));
            }
            int kx = sx + Math.round(hsv[1] * size), ky = y + Math.round((1 - hsv[2]) * size);
            g.renderOutline(kx - 2, ky - 2, 5, 5, 0xFFFFFFFF);
            g.fill(hx - 1, y + Math.round(hsv[0] * size), hx + 9, y + Math.round(hsv[0] * size) + 1, 0xFFFFFFFF);
            int top = y;
            if (props.inside(top) && props.inside(top + size - ROW)) {
                s.ui.hot(sx, top, size, size, "fxsv", () -> pickColor(sx, top, size, false, local, edit),
                        s.t("fx.prop.color"), "");
                s.ui.hot(hx, top, 8, size, "fxhue", () -> pickColor(hx, top, size, true, local, edit),
                        s.t("fx.prop.color"), "");
            }
        }
        return y + size + 4;
    }

    private void pickColor(int x0, int y0, int size, boolean hue, float local, AtelierFxProps.Edit edit) {
        AtelierFx.Drag drag = (mx, my) -> {
            FxLayer l = fx.draft().selected();
            if (l == null) {
                return;
            }
            float[] hsv = AtelierUi.toHsv(l.color(local));
            float fy = (float) Math.max(0, Math.min(1, (my - y0) / size));
            if (hue) {
                hsv[0] = Math.min(0.999f, fy);
            } else {
                hsv[1] = (float) Math.max(0, Math.min(1, (mx - x0) / size));
                hsv[2] = 1 - fy;
            }
            int argb = (l.color(local) & 0xFF000000) | (AtelierUi.hsv(hsv[0], hsv[1], hsv[2]) & 0xFFFFFF);
            edit.run(s.t("fx.prop.color"), "color", c -> FxEdit.colorValue(c, local, argb));
        };
        fx.begin(drag);
        drag.to(s.mouseX(), s.mouseY());
    }

    static int colorKeyAt(FxColorTrack track, float local) {
        for (int i = 0; track != null && i < track.size(); i++) {
            if (Math.abs(track.time(i) - local) < FxEdit.SAME_KEY) {
                return i;
            }
        }
        return -1;
    }

    private void toggleColorKey(float local) {
        Draft d = fx.draft();
        FxLayer l = d.selected();
        if (l == null) {
            return;
        }
        d.prop = null;
        int at = colorKeyAt(l.colorTrack(), local);
        if (at >= 0 && l.colorTrack().size() > 1) {
            props.layerEdit(d, d.layer, s.t("fx.key.delete"), c -> FxEdit.color(c, FxEdit.removeColorKey(c.colorTrack(),
                    at)));
        } else {
            props.keyHere(null);
        }
    }

}
