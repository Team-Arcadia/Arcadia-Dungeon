package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimCurve;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/**
 * Ligne de temps de l'onglet « Animer », dans un dock de hauteur variable : barre de tête (lecture, boucle, durée),
 * règle graduée, puis la feuille de clés (une piste par os animé, l'os choisi déplié en rotation, position, échelle)
 * ou les courbes du groupe choisi avec leurs poignées de Bézier. Porte aussi la géométrie (tick vers pixel, rangée
 * sous le curseur) dont se servent les entrées et l'auto-test.
 */
final class AtelierAnimTimeline {

    static final int HEAD = AtelierTheme.TOOLS, RULER = 10, LINE = AtelierTheme.ROW;
    private static final int[] STEPS = {1, 2, 5, 10, 20, 50, 100, 200, 500};

    private final AtelierAnimClip ed;
    private final AtelierAnimPose poses;
    int x, y, w, h = AtelierAnim.DOCK;
    /** Première rangée montrée de la feuille. */
    private int scroll;
    private String followed = "";
    private int followedRows = -1, followedLines = -1;
    /** Étendue des valeurs gardée fixe pendant qu'on tire une clé ou une poignée dans les courbes. */
    private double[] frozen;

    AtelierAnimTimeline(AtelierAnimClip ed, AtelierAnimPose poses) {
        this.ed = ed;
        this.poses = poses;
    }

    // ---------------------------------------------------------------- géométrie

    boolean inside(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Largeur de la colonne des en-têtes de piste : réduite quand le dock est étroit. */
    int labels() {
        return w < 300 ? 64 : 84;
    }

    int ruler() {
        return y + HEAD;
    }

    int body() {
        return y + HEAD + RULER;
    }

    int bottom() {
        return y + h - 1;
    }

    float perTick() {
        return (w - labels() - 8) / (float) Math.max(1, ed.clip.length);
    }

    int tickX(float tick) {
        return x + labels() + 2 + Math.round(tick * perTick());
    }

    int tickAt(double mx) {
        return Math.max(0, Math.min(ed.clip.length, Math.round((float) (mx - tickX(0)) / perTick())));
    }

    /** Lignes de la feuille : les os animés, l'os sélectionné déplié en trois groupes. */
    List<String> lines() {
        List<String> out = new ArrayList<>();
        for (String name : ed.clip.bones()) {
            out.add(name);
            if (name.equals(ed.bone)) {
                out.add("#0");
                out.add("#1");
                out.add("#2");
            }
        }
        if (!ed.bone.isEmpty() && !out.contains(ed.bone)) {
            out.add(ed.bone);
            out.add("#0");
            out.add("#1");
            out.add("#2");
        }
        return out;
    }

    /** Première rangée montrée : la feuille suit l'os choisi quand il change, sinon elle garde son défilement. */
    private int first(List<String> lines) {
        int rows = Math.max(1, (bottom() - body()) / LINE);
        int at = lines.indexOf(ed.bone);
        if (at >= 0 && (!ed.bone.equals(followed) || rows != followedRows || lines.size() != followedLines)) {
            if (at < scroll) {
                scroll = at;
            } else if (at + 3 >= scroll + rows) {
                scroll = Math.min(at, at + 4 - rows);
            }
            followed = ed.bone;
            followedRows = rows;
            followedLines = lines.size();
        }
        scroll = Math.max(0, Math.min(scroll, lines.size() - rows));
        return scroll;
    }

    /** Défilement de la feuille à la molette ; vrai si le curseur est sur le dock. */
    boolean scrolled(double mx, double my, double delta) {
        if (!inside(mx, my)) {
            return false;
        }
        scroll -= (int) Math.signum(delta);
        return true;
    }

    /** Rang, dans {@link #lines()}, de la rangée sous le curseur, ou -1. */
    int rowAt(double my, List<String> lines) {
        if (my < body() || my >= bottom()) {
            return -1;
        }
        int row = first(lines) + (int) ((my - body()) / LINE);
        return row < lines.size() ? row : -1;
    }

    /** Point d'écran d'une clé de l'os sélectionné dans la feuille (auto-test), ou {@code null}. */
    int[] keyPoint(int tick) {
        List<String> lines = lines();
        int row = lines.indexOf(ed.bone);
        return row < 0 ? null : new int[] {tickX(tick), body() + (row - first(lines)) * LINE + LINE / 2};
    }

    int[] rulerPoint(int tick) {
        return new int[] {tickX(tick), ruler() + 4};
    }

    // ---------------------------------------------------------------- courbes : étendue et poignées

    /** Étendue des valeurs montrées par les courbes du groupe choisi (poignées des clés choisies comprises). */
    double[] range() {
        if (frozen != null && (ed.drag == 5 || ed.drag == 6)) {
            return frozen;
        }
        // Étendue gardée tant que rien n'a bougé : sinon 3 × (durée + 1) évaluations de courbe à chaque image.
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
        rangeCache = computeRange();
        return rangeCache;
    }

    private double[] rangeCache;
    private int rangeStamp, rangeGroup, rangeLayer, rangeSelection;
    private AnimClip rangeClip;
    private String rangeBone = "";

    private double[] computeRange() {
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
        return new double[] {lo - pad, hi + pad};
    }

    /** Fige l'étendue le temps d'un glissement : la courbe ne change pas d'échelle sous le curseur. */
    void freeze() {
        frozen = null;
        frozen = range();
    }

    float valueY(double v, double[] range) {
        int y0 = body(), y1 = bottom();
        return (float) (y1 - 2 - (v - range[0]) / (range[1] - range[0]) * span());
    }

    double valueAt(double my, double[] range) {
        int y1 = bottom();
        return range[0] + (y1 - 2 - my) / span() * (range[1] - range[0]);
    }

    /** Hauteur utile des courbes, jamais nulle : un dock réduit au minimum ne donne ni infini ni NaN. */
    int span() {
        return Math.max(1, bottom() - body() - 4);
    }

    /**
     * Point d'écran d'une poignée de Bézier (côté 0 gauche, 1 droit) d'une clé en interpolation courbe, ou
     * {@code null} si la clé n'a pas de voisine de ce côté.
     */
    float[] handle(AnimCurve c, AnimCurve.Key k, int side, double[] range) {
        int i = c.keys().indexOf(k);
        if (k.interp != AnimCurve.BEZIER || i < 0 || (side == 0 ? i == 0 : i == c.keys().size() - 1)) {
            return null;
        }
        double t = k.tick + (side == 0 ? k.lt : k.rt);
        return new float[] {x + labels() + 2 + (float) (t * perTick()), valueY(k.value + (side == 0 ? k.lv : k.rv), range)};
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

    // ---------------------------------------------------------------- dessin

    private Font font() {
        return Minecraft.getInstance().font;
    }

    /** Ligne de temps dans le dock : barre de tête, règle, feuille de clés ou courbes, tête de lecture. */
    void draw(GuiGraphics g, int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        int lab = labels(), ry = ruler();
        AtelierUi.glass(g, x, y, w, h);
        g.fill(x + 1, y + 1, x + w - 1, ry, AtelierTheme.HEADER);
        header(g);
        g.fill(x + 1, ry, x + lab, bottom(), AtelierTheme.HEADER);
        g.fill(x + lab, ry, x + w - 1, ry + RULER, AtelierTheme.WELL);
        g.enableScissor(x + 1, ry, x + w - 1, bottom());
        if (ed.curves) {
            curves(g);
        } else {
            sheet(g);
        }
        g.fill(x + lab - 1, ry, x + lab, bottom(), AtelierTheme.SEPARATOR);
        g.fill(x + 1, ry + RULER - 1, x + w - 1, ry + RULER, AtelierTheme.SEPARATOR);
        graduations(g);
        // Tête de lecture : trait d'un pixel, poignée triangulaire sur la règle.
        int px = tickX(ed.playhead);
        g.fill(px, ry, px + 1, bottom(), AtelierTheme.AMBER);
        for (int i = 0; i < 4; i++) {
            g.fill(px - 3 + i, ry + i, px + 4 - i, ry + i + 1, AtelierTheme.AMBER);
        }
        g.disableScissor();
    }

    /**
     * Barre de tête : courbes ou clés, début, lecture, fin, boucle, vitesse, durée, fin du clip. L'écran range les
     * boutons de gauche à droite et ne dessine pas ceux qui n'ont plus de place.
     */
    private void header(GuiGraphics g) {
        AtelierScreen s = ed.screen;
        AnimClip clip = ed.clip;
        s.flowStart(x + 3, y + 2, x + w - 3);
        s.flowIcon(g, 0, AtelierIcons.CURVES, ed.tr(ed.curves ? "anim.sheet" : "anim.curves"), ed.curves,
                () -> ed.curves = !ed.curves);
        s.flowIcon(g, 6, AtelierIcons.FIRST, ed.tr("anim.first"), false, () -> ed.playhead(0));
        s.flowIcon(g, 0, ed.playing ? AtelierIcons.PAUSE : AtelierIcons.PLAY, ed.tr(ed.playing ? "pause" : "play"),
                ed.playing, () -> ed.playing = !ed.playing);
        s.flowIcon(g, 0, AtelierIcons.LAST, ed.tr("anim.last"), false, () -> ed.playhead(ed.clip.length));
        s.flowIcon(g, 6, AtelierIcons.LOOP, ed.tr("anim.loop"), ed.loop, () -> ed.loop = !ed.loop);
        float speed = ed.speed;
        s.flow(g, 0, Component.translatable(AtelierScreen.K + "anim.speed_short", speed == (int) speed
                ? String.valueOf((int) speed) : String.valueOf(speed)), false,
                () -> ed.speed = ed.speed >= 2 ? 0.25f : ed.speed * 2);
        s.flowIcon(g, 6, AtelierIcons.MINUS, ed.tr("anim.shorter"), false,
                () -> ed.stretch(ed.clip.length - (Screen.hasShiftDown() ? 10 : 1)));
        s.flow(g, 0, Component.translatable(AtelierScreen.K + "anim.length", clip.length), false,
                () -> ed.stretch(ed.serverLength > 0 ? ed.serverLength : ed.clip.length));
        s.flowIcon(g, 0, AtelierIcons.PLUS, ed.tr("anim.longer"), false,
                () -> ed.stretch(ed.clip.length + (Screen.hasShiftDown() ? 10 : 1)));
        s.flow(g, 6, ed.tr("anim.end." + AnimClip.ENDS[clip.end]), false, ed::cycleEnd);
        // Travail lourd hors du fil de rendu (import, cuisson, lecture) : « en cours » à la place du compteur.
        String now = ed.files.jobs > 0 ? AtelierUi.fit(font(), ed.tr("anim.working").getString(),
                Math.max(0, x + w - 13 - s.flowX())) : String.format(Locale.ROOT, "%d / %d", Math.round(ed.playhead),
                clip.length);
        int nw = font().width(now);
        if (s.flowX() + 8 + nw <= x + w - 5) {
            AtelierUi.text(g, font(), now, x + w - 5 - nw, y + (HEAD - 7) / 2, AtelierTheme.TEXT_DIM);
        }
    }

    /** Règle : graduations, fenêtre de dégâts du serveur (hachurée, lecture seule), repères et événements. */
    private void graduations(GuiGraphics g) {
        AnimClip clip = ed.clip;
        int ry = ruler(), len = clip.length;
        float per = perTick();
        if (ed.serverWindup > 0) {
            int a = tickX(Math.min(len, ed.serverWindup)), b = tickX(Math.min(len, ed.serverWindup + 3)) + 1;
            g.fill(a, ry + RULER, b, bottom(), AtelierTheme.alpha(AtelierTheme.DANGER, 0.08f));
            AtelierUi.hatch(g, a, ry, Math.max(2, b - a), RULER - 1, AtelierTheme.alpha(AtelierTheme.DANGER, 0.55f));
        }
        int every = STEPS[STEPS.length - 1] * 2;
        for (int step : STEPS) {
            if (step * per >= (AtelierUi.smallScale() < 1 ? 24 : 30)) {
                every = step;
                break;
            }
        }
        int minor = every >= 5 ? every / 5 : 1;
        if (minor * per >= 3) {
            for (int t = 0; t <= len; t += minor) {
                if (t % every != 0) {
                    g.fill(tickX(t), ry + RULER - 3, tickX(t) + 1, ry + RULER - 1, AtelierTheme.TEXT_FAINT);
                }
            }
        }
        for (int t = 0; t <= len; t += every) {
            int tx = tickX(t);
            String text = String.valueOf(t);
            g.fill(tx, ry + RULER - 5, tx + 1, ry + RULER - 1, AtelierTheme.TEXT_DIM);
            if (tx + 2 + font().width(text) * AtelierUi.smallScale() <= x + w - 2) {
                AtelierUi.small(g, font(), text, tx + 2, ry + 1, AtelierTheme.TEXT_DIM);
            }
        }
        for (int at : clip.markers.values()) {
            int tx = tickX(at);
            g.fill(tx, ry, tx + 1, ry + RULER - 1, AtelierTheme.BRONZE);
            g.fill(tx + 1, ry, tx + 4, ry + 3, AtelierTheme.BRONZE);
        }
        for (AnimClip.Event e : clip.events) {
            int color = e.type().equals("sound") ? AtelierTheme.SUCCESS : e.type().equals("fx") ? AtelierTheme.ARCANE
                    : e.type().equals("shake") ? AtelierTheme.DANGER : AtelierTheme.BRONZE;
            int ex = tickX(e.at());
            g.fill(ex - 1, ry + RULER - 5, ex + 2, ry + RULER - 1, color);
            ed.screen.hot(ex - 2, ry + RULER - 6, 5, 6, "event:" + e.at(), () -> ed.playhead(e.at()),
                    ed.extras.eventsAt(e.at()), "");
        }
    }

    /** Feuille de clés : pistes zébrées de 12 px, en-têtes à gauche, clés en losange. */
    private void sheet(GuiGraphics g) {
        List<String> lines = lines();
        int lab = labels(), body = body();
        if (lines.isEmpty()) {
            AtelierUi.label(g, font(), ed.tr("anim.no_bone").getString(), x + 5, body + 2, lab - 8, LINE,
                    AtelierTheme.TEXT_DIM);
            return;
        }
        int first = first(lines);
        for (int i = first; i < lines.size() && body + (i - first + 1) * LINE <= bottom(); i++) {
            String line = lines.get(i);
            int ly = body + (i - first) * LINE;
            boolean sub = line.startsWith("#");
            int grp = sub ? line.charAt(1) - '0' : -1;
            String target = sub ? ed.bone : line;
            boolean on = sub ? grp == ed.group : line.equals(ed.bone);
            String name = sub ? "track:" + grp : "bone:" + line;
            if ((i & 1) == 1) {
                g.fill(x + lab, ly, x + w - 1, ly + LINE, AtelierTheme.STRIPE);
            }
            float hover = ed.screen.hover(name, x + 1, ly, w - 2, LINE);
            AtelierUi.row(g, x + 1, ly, lab - 2, LINE, hover, !sub && on);
            if (hover > 0.01f) {
                g.fill(x + lab, ly, x + w - 1, ly + LINE, AtelierTheme.alpha(AtelierTheme.ROW_HOVER, hover));
            }
            String label = sub ? ed.tr("anim.group." + AtelierAnimClip.GROUPS[grp]).getString() : line;
            AtelierUi.label(g, font(), label, x + (sub ? 14 : 5), ly, lab - (sub ? 17 : 8), LINE,
                    on ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
            if (sub) {
                ed.screen.hot(x + 1, ly, lab - 2, LINE, name, () -> ed.group = grp);
            } else {
                // Nom d'os coupé : info-bulle avec le nom complet.
                ed.screen.hot(x + 1, ly, lab - 2, LINE, name, () -> poses.selectBone(line),
                        font().width(line) > lab - 8 ? line : null, "");
            }
            AnimCurve[] cs = ed.layer().bones.get(target);
            TreeSet<Integer> ticks = new TreeSet<>();
            for (int ch = sub ? grp * 3 : 0; cs != null && ch < (sub ? grp * 3 + 3 : 9); ch++) {
                if (cs[ch] != null) {
                    cs[ch].keys().forEach(k -> ticks.add(k.tick));
                }
            }
            for (int t : ticks) {
                int kx = tickX(t), ky = ly + LINE / 2;
                if (target.equals(ed.bone) && ed.selected.contains(t)) {
                    AtelierUi.diamond(g, kx, ky, 3, AtelierTheme.ARCANE);
                    AtelierUi.diamond(g, kx, ky, 2, AtelierTheme.TEXT);
                } else {
                    AtelierUi.diamond(g, kx, ky, 3, sub ? AtelierTheme.alpha(AtelierTheme.BRONZE, 0.7f)
                            : AtelierTheme.BRONZE);
                }
            }
        }
    }

    /** Courbes des trois canaux du groupe choisi pour l'os sélectionné ; clés et poignées de Bézier se tirent. */
    private void curves(GuiGraphics g) {
        int y0 = body(), y1 = bottom(), lab = labels();
        int mx = ed.screen.mouseX(), my = ed.screen.mouseY();
        double[] range = range();
        for (int axis = 0; axis < 3 && y0 + 2 + (axis + 1) * LINE <= y1; axis++) {
            int ch = ed.group * 3 + axis, ly = y0 + 2 + axis * LINE;
            g.fill(x + 5, ly + 2, x + 7, ly + LINE - 2, AtelierTheme.AXIS[axis]);
            AtelierUi.label(g, font(), AnimClip.CHANNELS[ch], x + 10, ly, 22, LINE, !ed.bone.isEmpty()
                    && ed.clip.keyed(ed.bone, ch) ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
        }
        if (y1 - y0 >= 18) {
            String hi = String.format(Locale.ROOT, "%.1f", range[1]), lo = String.format(Locale.ROOT, "%.1f", range[0]);
            AtelierUi.small(g, font(), hi, x + lab - 3 - Math.round(font().width(hi) * AtelierUi.smallScale()), y0 + 2,
                    AtelierTheme.TEXT_DIM);
            AtelierUi.small(g, font(), lo, x + lab - 3 - Math.round(font().width(lo) * AtelierUi.smallScale()), y1 - 8,
                    AtelierTheme.TEXT_DIM);
        }
        g.enableScissor(x + lab, y0, x + w - 1, y1);
        int zero = (int) valueY(0, range);
        g.fill(x + lab, zero, x + w - 1, zero + 1, AtelierTheme.SEPARATOR);
        for (int axis = 0; axis < 3; axis++) {
            int ch = ed.group * 3 + axis, color = AtelierTheme.AXIS[axis];
            AnimCurve c = ed.bone.isEmpty() ? null : ed.layer().curve(ed.bone, ch, false);
            if (c == null || c.isEmpty()) {
                continue;
            }
            float px = Float.NaN, py = 0;
            for (int sx = tickX(0); sx <= tickX(ed.clip.length); sx += 2) {
                float sy = valueY(c.eval((sx - tickX(0)) / perTick()), range);
                if (!Float.isNaN(px)) {
                    AtelierView.line(g, px, py, sx, sy, 1f, color);
                }
                px = sx;
                py = sy;
            }
            for (AnimCurve.Key k : c.keys()) {
                int kx = tickX(k.tick), ky = (int) valueY(k.value, range);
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
