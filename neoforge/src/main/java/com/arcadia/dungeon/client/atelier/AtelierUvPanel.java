package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.core.model.UvLayout.Island;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;
import java.util.function.IntConsumer;

/**
 * Panneau UV du mode Édition : faces nommées sur deux rangées, planche cadrée sur la face choisie (ou sur les cubes
 * choisis), message quand rien n'est choisi ; sans choix, la planche cadre le contenu peint de la texture.
 */
final class AtelierUvPanel {

    /** Hauteur réservée aux onglets des faces, au-dessus de la planche. */
    static final int TABS = 30;
    private static final int COLS = 3, TAB_H = 13;

    private static int[] contentCache;
    private static Object contentOf;
    private static long contentAt;

    private AtelierUvPanel() {}

    /** Rectangle de pixels non transparents de la texture (gardé une demi-seconde), ou {@code null} si elle est vide. */
    static int[] content(AtelierDoc doc) {
        int[] px = doc.pixels();
        long now = System.currentTimeMillis();
        if (px == contentOf && now - contentAt < 500) {
            return contentCache;
        }
        int w = doc.width(), h = doc.height();
        int u0 = w, v0 = h, u1 = -1, v1 = -1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            for (int x = 0; x < w; x++) {
                if (px[row + x] >>> 24 != 0) {
                    u0 = Math.min(u0, x);
                    u1 = Math.max(u1, x);
                    v0 = Math.min(v0, y);
                    v1 = Math.max(v1, y);
                }
            }
        }
        contentOf = px;
        contentAt = now;
        contentCache = u1 < 0 ? null : new int[] {u0, v0, u1 + 1, v1 + 1};
        return contentCache;
    }

    /** Rectangle des UV des cubes choisis (seulement la face {@code face} si elle existe chez eux), ou {@code null}. */
    static int[] selection(AtelierScreen s, int face) {
        AtelierDoc doc = s.doc;
        if (doc.selection.isEmpty()) {
            return null;
        }
        // Îles tirées du modèle lui-même (pas du maillage, refait seulement au dessin) : à jour dès la retouche.
        double[] all = {Double.MAX_VALUE, Double.MAX_VALUE, -1, -1}, one = all.clone();
        for (Island i : s.uvt.cached()) {
            if (!doc.selection.contains(new Sel(i.bone(), i.cube()))) {
                continue;
            }
            grow(all, i);
            if (i.face().ordinal() == face) {
                grow(one, i);
            }
        }
        double[] r = one[2] > one[0] ? one : all;
        if (r[2] <= r[0]) {
            return null;
        }
        return new int[] {(int) Math.floor(r[0]), (int) Math.floor(r[1]), (int) Math.ceil(r[2]), (int) Math.ceil(r[3])};
    }

    private static void grow(double[] r, Island i) {
        r[0] = Math.min(r[0], i.u0());
        r[1] = Math.min(r[1], i.v0());
        r[2] = Math.max(r[2], i.u1());
        r[3] = Math.max(r[3], i.v1());
    }

    /** Cadrage de la planche : la sélection (avec une marge), sinon le contenu de la texture. */
    static int[] focus(AtelierScreen s, int face) {
        int[] r = selection(s, face);
        if (r == null) {
            r = content(s.doc);
        }
        if (r == null) {
            return null;
        }
        int m = Math.max(1, Math.max(r[2] - r[0], r[3] - r[1]) / 6);
        return new int[] {r[0] - m, r[1] - m, r[2] + m, r[3] + m};
    }

    /**
     * Cadrage de la planche (Édition seulement) : il suit le choix (cubes, face), pas chaque retouche des UV, pour que
     * la planche ne bouge pas sous la souris ; recadré aussi, hors glisser, quand la face sort du cadre. Rend la clé
     * du choix, à repasser à l'appel suivant.
     */
    static String refocus(AtelierScreen s, AtelierCanvas c, int face, String before) {
        AtelierDoc doc = s.doc;
        String key = s.tab + "|" + face + "|" + doc.selection + "|" + doc.width() + "x" + doc.height();
        if (s.tab != 0) {
            c.focus(null);
            return key;
        }
        int[] want = focus(s, face), now = c.focusRect();
        boolean out = want != null && (now == null || want[0] < now[0] || want[1] < now[1] || want[2] > now[2]
                || want[3] > now[3]);
        if (!key.equals(before) || doc.selection.isEmpty() || out && s.drag == 0) {
            c.focus(want);
        }
        return key;
    }

    /** Onglets des six faces sur deux rangées de trois, au-dessus de la planche ; un clic sur l'actif le retire. */
    static void tabs(AtelierScreen s, GuiGraphics g, int x, int y, int w, int current, IntConsumer pick) {
        Font font = s.font();
        int cw = (w - (COLS - 1)) / COLS;
        for (int i = 0; i < 6; i++) {
            int face = i, fx = x + i % COLS * (cw + 1), fy = y + i / COLS * (TAB_H + 1);
            String full = s.t("face." + i), label = AtelierUi.fit(font, full, cw - 4);
            AtelierUi.ghost(g, fx, fy, cw, TAB_H, s.ui.hover("face:" + i, fx, fy, cw, TAB_H), current == i);
            g.drawString(font, label, fx + (cw - font.width(label)) / 2, fy + 3, current == i ? AtelierTheme.TEXT
                    : AtelierTheme.TEXT_DIM, false);
            s.ui.hot(fx, fy, cw, TAB_H, "face:" + i, () -> pick.accept(current == face ? -1 : face),
                    s.t("uv.face_tab") + " : " + full, "");
        }
    }

    /** Quand aucun cube n'est choisi : un bandeau en bas de la planche qui dit quoi faire. */
    static void hint(AtelierScreen s, GuiGraphics g, AtelierCanvas c) {
        if (!s.doc.selection.isEmpty()) {
            return;
        }
        Font font = s.font();
        List<FormattedCharSequence> lines = font.split(s.tr("uv.pick_cube"), c.rw - 8);
        int h = lines.size() * 10 + 6, y = c.ry + c.rh - h;
        g.fill(c.rx, y, c.rx + c.rw, c.ry + c.rh, AtelierTheme.alpha(0xFF0B0E14, 0.85f));
        for (FormattedCharSequence line : lines) {
            g.drawString(font, line, c.rx + (c.rw - font.width(line)) / 2, y + 4, AtelierTheme.TEXT, false);
            y += 10;
        }
    }
}
