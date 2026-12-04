package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierActSession.Draft;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionEdit;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Ligne de temps à pistes du compositeur, comme celle d'Animer : règle (clic ou glisser : se placer), une rangée par
 * piste (animation, effets, sons, annonces, dégâts) avec son bouton « + » (ajoute une entrée à la tête de lecture) et
 * ses entrées (losange au temps de l'entrée ; barre de vie d'un effet ; annonce étirée jusqu'au coup lié ; coup avec
 * le vol de son projectile). Clic : choisir ; glisser : déplacer au tick près. Au-delà de la durée, le vol des
 * projectiles est grisé.
 */
final class AtelierActTimeline {

    private static final int RULER = 12;
    private final AtelierAct act;
    private final AtelierScreen s;
    private float x0;
    private float ppt = 1;

    AtelierActTimeline(AtelierAct act) {
        this.act = act;
        this.s = act.s;
    }

    private float tx(float t) {
        return x0 + t * ppt;
    }

    static int icon(String track) {
        return switch (track) {
            case FxActionEdit.ANIMS -> AtelierIcons.PERSON;
            case FxActionEdit.EFFECTS -> AtelierIcons.SPARKLE;
            case FxActionEdit.SOUNDS -> AtelierIcons.SOUND;
            case FxActionEdit.ANNOUNCES -> AtelierIcons.RING_DASH;
            default -> AtelierIcons.TARGET;
        };
    }

    void draw(GuiGraphics g, int x, int y, int w, int h) {
        Draft d = act.draft();
        FxAction a = d.action();
        Font font = s.font();
        int lw = Math.max(94, Math.min(140, w / 4));
        int span = Math.max(1, a.span());
        x0 = x + lw + 6;
        ppt = Math.max(0.2f, (x + w - 8 - x0) / span);
        g.fill(x, y, x + w, y + h, AtelierTheme.alpha(AtelierTheme.INK_LOW, 0.6f));
        ruler(g, x + lw, y, w - lw, a, span);
        int tracks = FxActionEdit.TRACKS.size();
        int row = Math.max(10, Math.min(18, (h - RULER - 2) / tracks));
        int top = y + RULER + 2;
        if (span > a.length()) {
            // Vol des projectiles après la fin de l'action : zone grisée.
            g.fill((int) tx(a.length()), top, (int) tx(span) + 1, Math.min(y + h, top + row * tracks),
                    AtelierTheme.alpha(AtelierTheme.TEXT_OFF, 0.15f));
        }
        for (int i = 0; i < tracks && top + (i + 1) * row <= y + h; i++) {
            track(g, x, top + i * row, w, lw, row, FxActionEdit.TRACKS.get(i), d, font);
        }
        float px = tx(Math.min(AtelierAct.time, span));
        g.fill((int) px, y, (int) px + 1, y + h, AtelierTheme.AMBER);
        AtelierUi.diamond(g, (int) px, y + 4, 3, AtelierTheme.AMBER);
    }

    private void ruler(GuiGraphics g, int x, int y, int w, FxAction a, int span) {
        g.fill(x, y, x + w, y + RULER, AtelierTheme.HEADER);
        int step = ppt >= 8 ? 1 : ppt >= 3 ? 5 : ppt >= 1 ? 10 : 20;
        int label = step * (ppt * step >= 24 ? 1 : ppt * step * 2 >= 24 ? 2 : 4);
        for (int t = 0; t <= span; t += step) {
            int px = (int) tx(t);
            boolean big = t % label == 0;
            g.fill(px, y + (big ? 6 : 9), px + 1, y + RULER, big ? AtelierTheme.TEXT_DIM : AtelierTheme.TEXT_OFF);
            if (big && t < span) {
                AtelierUi.small(g, s.font(), String.valueOf(t), px + 2, y + 2, AtelierTheme.TEXT_DIM);
            }
        }
        int end = (int) tx(a.length());
        g.fill(end, y, end + 1, y + RULER, AtelierTheme.ARCANE);
        s.ui.hot(x, y, w, RULER, "actruler", () -> {
            act.play(false);
            AtelierFx.Drag scrub = (mx, my) -> act.time(Math.round(Math.max(0, (float) ((mx - x0) / ppt))));
            act.fx.begin(scrub);
            scrub.to(s.mouseX(), s.mouseY());
        }, s.t("fx.scrub"), "");
    }

    private void track(GuiGraphics g, int x, int y, int w, int lw, int row, String track, Draft d, Font font) {
        FxAction a = d.action();
        boolean on = d.track.equals(track);
        int n = FxActionEdit.count(a, track);
        String name = "acttrack:" + track;
        AtelierUi.row(g, x + 1, y, lw - 14, row - 1, s.ui.hover(name, x + 1, y, lw - 14, row - 1), on);
        int tint = on ? AtelierTheme.TEXT : AtelierTheme.TEXT_DIM;
        int ty = y + (row - 9) / 2;
        AtelierIcons.draw(g, icon(track), x + 3, ty - 1, 10, tint);
        String title = s.t("act.track." + track) + " " + n;
        g.drawString(font, AtelierUi.fit(font, title, lw - 32), x + 16, ty, tint, false);
        s.ui.hot(x + 1, y, lw - 14, row - 1, name, () -> {
            d.track = track;
            d.index = Math.min(Math.max(0, d.index), n - 1);
        }, s.t("act.track." + track), "");
        boolean full = n >= FxActionEdit.max(track);
        String add = "actadd:" + track;
        int bx = x + lw - 12;
        float hover = full ? 0 : s.ui.hover(add, bx, y, 11, row - 1);
        AtelierIcons.draw(g, AtelierIcons.PLUS, bx, ty - 1, 10, full ? AtelierTheme.TEXT_OFF
                : AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.AMBER, hover));
        if (!full) {
            s.ui.hot(bx, y, 11, row - 1, add, () -> act.panels.add(track), s.t("act.add." + track), "");
        }
        g.fill((int) x0, y + row - 1, x + w - 4, y + row, AtelierTheme.alpha(AtelierTheme.SEPARATOR, 0.6f));
        for (int i = 0; i < n; i++) {
            entry(g, y, row, track, i, a, d);
        }
    }

    /** Fin (exclue) de la barre d'une entrée : vie de l'effet, coup lié d'une annonce, vol d'un projectile. */
    private static int end(FxAction a, String track, int i) {
        int t = FxActionEdit.time(a, track, i);
        return switch (track) {
            case FxActionEdit.EFFECTS -> {
                com.arcadia.dungeon.core.fx.FxEffect c = AtelierFxSession.peek(a.effects().get(i).fx());
                yield c == null ? t : t + c.life();
            }
            case FxActionEdit.ANNOUNCES -> {
                FxAction.Cue c = a.announces().get(i);
                yield c.hit() >= 0 && c.hit() < a.hits().size() ? Math.max(t, a.hits().get(c.hit()).t()) : t;
            }
            case FxActionEdit.HITS -> t + (a.hits().get(i).form() == FxAction.Form.PROJECTILE
                    ? a.hits().get(i).flight() : 0);
            default -> t;
        };
    }

    private void entry(GuiGraphics g, int y, int row, String track, int i, FxAction a, Draft d) {
        int t = FxActionEdit.time(a, track, i);
        boolean on = d.track.equals(track) && d.index == i;
        int color = track.equals(FxActionEdit.HITS) ? AtelierTheme.DANGER : track.equals(FxActionEdit.ANNOUNCES)
                ? AtelierTheme.AMBER : AtelierTheme.ARCANE;
        int px = (int) tx(t), cy = y + (row - 1) / 2;
        int e = end(a, track, i);
        if (e > t) {
            // Une vie d'effet plus longue que l'action s'arrête au bord de la piste.
            int bx = (int) tx(Math.min(e, Math.max(1, a.span())));
            AtelierUi.soft(g, px, cy - 2, Math.max(2, bx - px), 5, AtelierTheme.alpha(color, on ? 0.7f : 0.35f));
        }
        String id = "actent:" + track + ":" + i;
        float hover = s.ui.hover(id, px - 4, y, 9, row - 1);
        AtelierUi.diamond(g, px, cy, on ? 4 : 3, on ? AtelierTheme.TEXT : AtelierTheme.mix(color, 0xFFFFFFFF,
                hover * 0.5f));
        s.ui.hot(px - 4, y, 9, row - 1, id, () -> {
            d.track = track;
            d.index = i;
            double start = s.mouseX();
            act.fx.begin((mx, my) -> {
                int dt = Math.round((float) ((mx - start) / ppt));
                act.say(d.change("move:" + track + ":" + i, x -> FxActionEdit.move(x, track, i, t + dt)));
            });
        }, AtelierActPanels.describe(s, a, track, i), "");
    }
}
