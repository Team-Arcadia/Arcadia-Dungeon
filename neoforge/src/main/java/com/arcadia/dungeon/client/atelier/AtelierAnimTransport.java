package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimClip;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.Map;

/**
 * Barre de lecture et règle de la ligne de temps. Barre : bascule Clés|Courbes, début, image précédente, lecture,
 * image suivante, fin, boucle, vitesse, durée (clic : saisie), fin du clip, puis à droite le zoom (−, tout voir, +).
 * Règle : graduations, fenêtre de dégâts du serveur, boucle (début tiré à la souris), repères (tirés), fin du clip et
 * tête de lecture avec son tick. Coin gauche de la règle : filtre des pistes et bascule des pistes vides.
 */
final class AtelierAnimTransport {

    private static final int[] STEPS = {1, 2, 5, 10, 20, 50, 100, 200, 500};

    private final AtelierAnimTimeline tl;
    private final AtelierAnimClip ed;

    AtelierAnimTransport(AtelierAnimTimeline tl) {
        this.tl = tl;
        this.ed = tl.ed;
    }

    private Component tr(String key) {
        return ed.tr(key);
    }

    // ---------------------------------------------------------------- barre de lecture

    void bar(GuiGraphics g) {
        AtelierScreen s = ed.screen;
        AnimClip clip = ed.clip;
        int top = tl.y + 1;
        // Zoom à droite d'abord : toujours là, quelle que soit la largeur.
        int zx = tl.x + tl.w - 4 - 3 * 17;
        s.ui.iconButton(g, zx, top, 16, AtelierIcons.MINUS, tr("anim.zoom_out").getString(), false,
                () -> tl.zoomAt((tl.left() + tl.right()) / 2.0, 1 / 1.5f));
        s.ui.iconButton(g, zx + 17, top, 16, AtelierIcons.FRAME, tr("anim.view_all").getString(), tl.zoom <= 1.0001f,
                tl::fit);
        s.ui.iconButton(g, zx + 34, top, 16, AtelierIcons.PLUS, tr("anim.zoom_in").getString(), false,
                () -> tl.zoomAt((tl.left() + tl.right()) / 2.0, 1.5f));
        int bx = segment(g, tl.x + 3, top + 1);
        s.flowStart(bx + 6, top, zx - 4);
        s.flowIcon(g, 0, AtelierIcons.FIRST, tr("anim.first"), false, () -> ed.playhead(0));
        s.flowIcon(g, 0, AtelierIcons.CHEVRON_LEFT, tr("anim.prev_tick"), false, () -> ed.playhead(ed.tick() - 1));
        s.flowIcon(g, 0, ed.playing ? AtelierIcons.PAUSE : AtelierIcons.PLAY, tr(ed.playing ? "pause" : "play"),
                ed.playing, () -> ed.playing = !ed.playing);
        s.flowIcon(g, 0, AtelierIcons.CHEVRON_RIGHT, tr("anim.next_tick"), false, () -> ed.playhead(ed.tick() + 1));
        s.flowIcon(g, 0, AtelierIcons.LAST, tr("anim.last"), false, () -> ed.playhead(ed.clip.length));
        s.flowIcon(g, 5, AtelierIcons.LOOP, tr("anim.loop"), ed.loop, () -> ed.loop = !ed.loop);
        float speed = ed.speed;
        s.flow(g, 2, Component.translatable(AtelierScreen.K + "anim.speed_short", speed == (int) speed
                ? String.valueOf((int) speed) : String.valueOf(speed)), speed != 1,
                () -> ed.speed = ed.speed >= 2 ? 0.25f : ed.speed * 2);
        s.flowIcon(g, 2, AtelierIcons.MINUS, tr("anim.shorter"), false,
                () -> ed.stretch(ed.clip.length - (Screen.hasShiftDown() ? 10 : 1)));
        s.flow(g, 0, Component.translatable(AtelierScreen.K + "anim.length", clip.length), false, this::askLength);
        s.flowIcon(g, 0, AtelierIcons.PLUS, tr("anim.longer"), false,
                () -> ed.stretch(ed.clip.length + (Screen.hasShiftDown() ? 10 : 1)));
        s.flow(g, 2, tr("anim.end." + AnimClip.ENDS[clip.end]), false, ed::cycleEnd);
        if (ed.files.jobs > 0 && s.flowX() + 40 <= zx - 4) {
            // Travail lourd hors du fil de rendu (import, cuisson, lecture).
            AtelierUi.text(g, tl.font(), AtelierUi.fit(tl.font(), tr("anim.working").getString(), zx - 8 - s.flowX()),
                    s.flowX() + 6, top + 4, AtelierTheme.AMBER);
        }
    }

    /** Durée tapée au clavier : le clip est étiré à la nouvelle durée (une étape d'annulation). */
    void askLength() {
        ed.screen.ask("anim.length_ask", text -> {
            try {
                // Vide : retour à la durée attendue par le serveur (comme le clic sur la durée d'avant).
                ed.stretch(text.isBlank() && ed.serverLength > 0 ? ed.serverLength : Integer.parseInt(text.strip()));
            } catch (NumberFormatException e) {
                ed.screen.say("bad_number", AtelierTheme.DANGER);
            }
        });
    }

    /** Bascule Clés|Courbes en deux segments ; rend l'abscisse suivante. */
    private int segment(GuiGraphics g, int x, int y) {
        AtelierScreen s = ed.screen;
        for (int i = 0; i < 2; i++) {
            boolean curves = i == 1, on = ed.curves == curves;
            String label = tr(curves ? "anim.curves" : "anim.sheet").getString();
            int w = tl.font().width(label) + 8;
            float hover = s.hover(label, x, y, w, 14);
            AtelierUi.control(g, x, y, w, 14, hover, on);
            AtelierUi.text(g, tl.font(), label, x + 4, y + 3, on ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM);
            s.hot(x, y, w, 14, label, () -> ed.curves = curves, label, "anim.curves");
            x += w;
        }
        return x;
    }

    // ---------------------------------------------------------------- règle

    /** Fond de la règle, grille des pistes, fenêtre du serveur et boucle (sous les pistes). */
    void rulerBack(GuiGraphics g) {
        int ry = tl.ruler(), len = ed.clip.length, l = tl.left(), r = tl.right();
        g.fill(l, ry, r, ry + AtelierAnimTimeline.RULER, AtelierTheme.WELL);
        int every = step();
        for (int t = 0; t <= len; t += every) {
            int tx = tl.tickX(t);
            g.fill(tx, tl.body(), tx + 1, tl.bottom(), AtelierTheme.STRIPE);
        }
        g.fill(tl.tickX(len) + 1, tl.body(), r, tl.bottom(), AtelierTheme.alpha(AtelierTheme.INK, 0.5f));
        if (ed.serverWindup > 0) {
            int a = tl.tickX(Math.min(len, ed.serverWindup)), b = tl.tickX(Math.min(len, ed.serverWindup + 3)) + 1;
            g.fill(a, tl.body(), b, tl.bottom(), AtelierTheme.alpha(AtelierTheme.DANGER, 0.08f));
            AtelierUi.hatch(g, a, ry + 5, Math.max(2, b - a), 5, AtelierTheme.alpha(AtelierTheme.DANGER, 0.55f));
        }
        if (loopShown()) {
            int a = tl.tickX(ed.clip.loopFrom), b = tl.tickX(len);
            int by = tl.body() - 3;
            g.fill(a, by, b + 1, by + 2, AtelierTheme.alpha(AtelierTheme.ARCANE, ed.drag == AtelierAnimTrackInput.LOOP
                    ? 1f : 0.6f));
            for (int i = 0; i < 4; i++) {
                g.fill(a, by - i, a + 4 - i, by - i + 1, AtelierTheme.ARCANE);
            }
        }
    }

    boolean loopShown() {
        return ed.loop || ed.clip.end == AnimClip.LOOP;
    }

    /** Pas des graduations numérotées : au moins 30 pixels entre deux nombres. */
    int step() {
        float per = tl.perTick();
        for (int step : STEPS) {
            if (step * per >= (AtelierUi.smallScale() < 1 ? 24 : 30)) {
                return step;
            }
        }
        return STEPS[STEPS.length - 1] * 2;
    }

    /** Graduations, repères, fin du clip et tête de lecture (par-dessus les pistes). */
    void rulerFront(GuiGraphics g) {
        AnimClip clip = ed.clip;
        int ry = tl.ruler(), len = clip.length, every = step();
        int minor = every >= 5 ? every / 5 : 1;
        int from = Math.max(0, (int) tl.start), to = Math.min(len, (int) Math.ceil(tl.start + tl.visible()) + 1);
        if (minor * tl.perTick() >= 3) {
            for (int t = from - from % minor; t <= to; t += minor) {
                if (t % every != 0) {
                    g.fill(tl.tickX(t), ry + 10, tl.tickX(t) + 1, ry + 12, AtelierTheme.TEXT_FAINT);
                }
            }
        }
        int head = tl.tickX(ed.playhead);
        for (int t = from - from % every; t <= to; t += every) {
            int tx = tl.tickX(t);
            g.fill(tx, ry + 8, tx + 1, ry + 12, AtelierTheme.TEXT_DIM);
            String num = String.valueOf(t);
            int w = Math.round(tl.font().width(num) * AtelierUi.smallScale());
            // Nombre à droite du trait, ou à sa gauche s'il déborderait (bibliothèque) ; caché sous la pastille.
            int nx = tx + 2 + w > tl.right() ? tx - 1 - w : tx + 2;
            if (nx + w < head - 8 || nx > head + 8) {
                AtelierUi.small(g, tl.font(), num, nx, ry + 3, AtelierTheme.TEXT_DIM);
            }
        }
        int end = tl.tickX(len);
        g.fill(end, ry, end + 1, tl.bottom(), AtelierTheme.alpha(AtelierTheme.BRONZE, 0.6f));
        for (Map.Entry<String, Integer> m : clip.markers.entrySet()) {
            int tx = tl.tickX(m.getValue());
            g.fill(tx, ry, tx + 1, tl.bottom(), AtelierTheme.alpha(AtelierTheme.BRONZE, 0.35f));
            for (int i = 0; i < 4; i++) {
                g.fill(tx - 3 + i, ry + i, tx + 4 - i, ry + i + 1, AtelierTheme.BRONZE);
            }
            if (tx - 3 >= tl.left() && tx + 4 <= tl.right()) {
                // Repère tiré à la souris ; un clic sans glisser y amène la tête de lecture.
                ed.screen.hot(tx - 3, ry, 7, 5, "marker:" + m.getKey(), () -> ed.screen.anim.input.track
                        .pressMarker(m.getKey()), m.getKey() + " · " + m.getValue(), "");
            }
        }
        // Tête de lecture : trait, et son tick dans une pastille ambrée sur la règle.
        int px = tl.tickX(ed.playhead);
        g.fill(px, ry, px + 1, tl.bottom(), AtelierTheme.AMBER);
        String now = String.format(Locale.ROOT, "%d", Math.round(ed.playhead));
        int nw = Math.round(tl.font().width(now) * AtelierUi.smallScale()) + 4;
        int nx = Math.max(tl.left(), Math.min(tl.right() - nw, px - nw / 2));
        g.fill(nx, ry + 5, nx + nw, ry + 13, AtelierTheme.AMBER);
        AtelierUi.small(g, tl.font(), now, nx + 2, ry + 6, AtelierTheme.ON_GOLD);
    }

    // ---------------------------------------------------------------- coin : filtre, pistes vides

    void corner(GuiGraphics g) {
        AtelierScreen s = ed.screen;
        AtelierAnimRows rows = tl.rows;
        int x = tl.x + 2, y = tl.ruler() + 1, w = tl.labels() - 4 - 13, h = AtelierAnimTimeline.RULER - 2;
        boolean typing = tl.typing == 2;
        AtelierUi.well(g, x, y, w, h, s.hover("tl:filter", x, y, w, h), typing ? 3 : 0);
        AtelierIcons.draw(g, AtelierIcons.SEARCH, x + 2, y + 2, 8, AtelierTheme.TEXT_DIM);
        String text = rows.filter.isEmpty() && !typing ? tr("anim.filter").getString() : rows.filter
                + (typing && s.ticks / 10 % 2 == 0 ? "_" : "");
        AtelierUi.small(g, tl.font(), AtelierUi.fit(tl.font(), text, Math.round((w - 13) / AtelierUi.smallScale())),
                x + 12, y + 3, rows.filter.isEmpty() && !typing ? AtelierTheme.TEXT_FAINT : AtelierTheme.TEXT);
        s.hot(x, y, w, h, "tl:filter", () -> tl.typing = 2, tr("anim.filter_tip").getString(), "");
        s.ui.iconButton(g, x + w + 1, y, 12, rows.hideEmpty ? AtelierIcons.EYE_OFF : AtelierIcons.EYE,
                tr("anim.tracks_empty").getString(), !rows.hideEmpty, () -> rows.hideEmpty = !rows.hideEmpty);
    }
}
