package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.anim.EventLanes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Section « Événements » de la ligne de temps, toujours au-dessus des pistes d'os : en-tête repliable, puis une piste
 * par sorte (effets, sons, secousses) qui se dédouble quand des blocs se chevauchent. Un bloc va de l'instant de
 * l'événement à la fin de sa durée réelle ({@link AtelierAnimDurations}), avec icône et nom ; il se choisit et se tire
 * ({@link AtelierAnimTrackInput}). Le « + » d'une piste ajoute un événement de sa sorte à la tête de lecture.
 */
final class AtelierAnimEventTrack {

    static final int[] COLORS = {AtelierTheme.ARCANE, AtelierTheme.SUCCESS, AtelierTheme.DANGER};
    static final String[] NAMES = {"anim.lane.fx", "anim.lane.sound", "anim.lane.shake"};
    /** Section repliée (une seule ligne de résumé), gardée le temps de la session. */
    static boolean folded;

    private final AtelierAnimTimeline tl;
    private final AtelierAnimClip ed;
    /** Calculés à chaque image : sous-piste et durée par rang d'événement, sous-pistes montrées par sorte. */
    int[] lane = new int[0], length = new int[0];
    final int[] shown = new int[3];

    AtelierAnimEventTrack(AtelierAnimTimeline tl) {
        this.tl = tl;
        this.ed = tl.ed;
    }

    /** Sous-pistes de chaque sorte, bornées pour laisser au moins deux rangées d'os sous la section. */
    void layout() {
        List<AnimClip.Event> events = ed.clip.events;
        int n = events.size();
        lane = new int[n];
        length = new int[n];
        int room = Math.max(3, (tl.bottom() - tl.body() - AtelierAnimTimeline.LANE - 2 * AtelierAnimTimeline.LINE)
                / AtelierAnimTimeline.LANE);
        for (int type = 0; type < 3; type++) {
            List<Integer> mine = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if (AtelierAnimEvents.typeIndex(events.get(i)) == type) {
                    mine.add(i);
                }
            }
            int[] s = new int[mine.size()], e = new int[mine.size()];
            for (int k = 0; k < mine.size(); k++) {
                AnimClip.Event ev = events.get(mine.get(k));
                length[mine.get(k)] = AtelierAnimDurations.of(ev);
                s[k] = ev.at();
                e[k] = ev.at() + length[mine.get(k)];
            }
            int[] l = EventLanes.lanes(s, e);
            for (int k = 0; k < mine.size(); k++) {
                lane[mine.get(k)] = l[k];
            }
            shown[type] = Math.max(1, EventLanes.count(l));
        }
        // Trop de sous-pistes pour la hauteur : les dernières se superposent dans la dernière montrée.
        while (shown[0] + shown[1] + shown[2] > room) {
            int most = shown[0] >= shown[1] && shown[0] >= shown[2] ? 0 : shown[1] >= shown[2] ? 1 : 2;
            if (shown[most] <= 1) {
                break;
            }
            shown[most]--;
        }
    }

    int height() {
        int h = AtelierAnimTimeline.LANE;
        return folded ? h : h + (shown[0] + shown[1] + shown[2]) * AtelierAnimTimeline.LANE;
    }

    /** Haut de la sous-piste {@code sub} de la sorte {@code type}. */
    int laneY(int type, int sub) {
        int y = tl.body() + AtelierAnimTimeline.LANE;
        for (int t = 0; t < type; t++) {
            y += shown[t] * AtelierAnimTimeline.LANE;
        }
        return y + Math.min(sub, shown[type] - 1) * AtelierAnimTimeline.LANE;
    }

    /** Sorte de la piste sous {@code my} ; -2 sur l'en-tête de la section, -1 hors de la section. */
    int typeAt(double my) {
        if (my < tl.body() || my >= tl.body() + height()) {
            return -1;
        }
        if (my < tl.body() + AtelierAnimTimeline.LANE || folded) {
            return -2;
        }
        for (int t = 0; t < 3; t++) {
            if (my < laneY(t, shown[t] - 1) + AtelierAnimTimeline.LANE) {
                return t;
            }
        }
        return -1;
    }

    /** Rectangle du bloc de l'événement de rang {@code i} : x0, y0, x1, y1 (non coupé). */
    int[] rect(int i) {
        AnimClip.Event e = ed.clip.events.get(i);
        int type = AtelierAnimEvents.typeIndex(e);
        int x0 = tl.tickX(e.at()), x1 = Math.max(x0 + 6, tl.tickX(e.at() + length[i]));
        int y0 = laneY(type, lane[i]) + 1;
        return new int[] {x0, y0, x1, y0 + AtelierAnimTimeline.LANE - 2};
    }

    /** Rang de l'événement dont le bloc est sous le point (le dernier dessiné l'emporte), ou -1. */
    int blockAt(double mx, double my) {
        if (folded || i0(mx, my)) {
            return -1;
        }
        for (int i = Math.min(lane.length, ed.clip.events.size()) - 1; i >= 0; i--) {
            int[] r = rect(i);
            if (mx >= r[0] && mx < r[2] && my >= r[1] && my < r[3]) {
                return i;
            }
        }
        return -1;
    }

    private boolean i0(double mx, double my) {
        return mx < tl.left() || mx >= tl.right() || typeAt(my) < 0;
    }

    int[] blockPoint(int index) {
        if (folded || index < 0 || index >= lane.length) {
            return null;
        }
        int[] r = rect(index);
        int cx = Math.max(tl.left() + 1, Math.min(tl.right() - 2, Math.min(r[0] + 4, (r[0] + r[2]) / 2)));
        return r[0] >= tl.right() || r[2] <= tl.left() ? null : new int[] {cx, (r[1] + r[3]) / 2};
    }

    int[] lanePoint(String type, int tick) {
        int t = List.of(AtelierAnimEvents.TYPES).indexOf(type);
        if (t < 0 || folded) {
            return null;
        }
        return new int[] {tl.tickX(tick), laneY(t, 0) + AtelierAnimTimeline.LANE / 2};
    }

    // ---------------------------------------------------------------- dessin

    void content(GuiGraphics g) {
        List<AnimClip.Event> events = ed.clip.events;
        int top = tl.body(), l = tl.left(), r = tl.right(), lane = AtelierAnimTimeline.LANE;
        g.fill(l, top, r, top + height(), AtelierTheme.alpha(AtelierTheme.INK_LOW, 0.6f));
        if (folded) {
            for (AnimClip.Event e : events) {
                int ex = tl.tickX(e.at());
                g.fill(ex, top + 3, ex + 2, top + lane - 3, COLORS[AtelierAnimEvents.typeIndex(e)]);
            }
            return;
        }
        for (int t = 0; t < 3; t++) {
            for (int sub = 0; sub < shown[t]; sub++) {
                int ly = laneY(t, sub);
                if ((t & 1) == 0) {
                    g.fill(l, ly, r, ly + lane, AtelierTheme.STRIPE);
                }
            }
        }
        for (int i = 0; i < events.size() && i < this.lane.length; i++) {
            block(g, i, events.get(i));
        }
    }

    private void block(GuiGraphics g, int i, AnimClip.Event e) {
        int[] rc = rect(i);
        int type = AtelierAnimEvents.typeIndex(e);
        boolean on = ed.events.selected.contains(e);
        boolean bad = AnimEvents.problem(e.type(), e.id()) != null;
        int color = bad ? AtelierTheme.WARNING : AnimEvents.MARKER.equals(e.type()) ? AtelierTheme.BRONZE
                : COLORS[type];
        String name = "evblock:" + i;
        float hover = ed.screen.hover(name, rc[0], rc[1], rc[2] - rc[0], rc[3] - rc[1]);
        g.fill(rc[0], rc[1], rc[2], rc[3], AtelierTheme.alpha(color, on ? 0.55f : 0.28f + 0.15f * hover));
        g.fill(rc[0], rc[1], rc[0] + 1, rc[3], color);
        if (on) {
            g.renderOutline(rc[0], rc[1], rc[2] - rc[0], rc[3] - rc[1], AtelierTheme.TEXT);
        }
        int room = rc[2] - rc[0] - 4;
        if (room >= 9) {
            AtelierIcons.draw(g, AtelierAnimEventPanel.ICONS[type], rc[0] + 2, rc[1] + 1, 7, AtelierTheme.TEXT);
        }
        if (room >= 24) {
            String label = AnimEvents.dataFx(e.id()) ? AtelierAnimFx.effect(e.id()) : e.id().replace(
                    AnimEvents.SOUND_SPACE + ":", "");
            AtelierUi.small(g, tl.font(), AtelierUi.fit(tl.font(), label, Math.round((room - 10)
                    / AtelierUi.smallScale())), rc[0] + 11, rc[1] + 2, AtelierTheme.TEXT);
        }
        int hx0 = Math.max(tl.left(), rc[0]), hx1 = Math.min(tl.right(), rc[2]);
        if (hx1 > hx0 && rc[3] <= tl.bottom()) {
            String tip = ed.fx.text(e) + " · " + Component.translatable(AtelierScreen.K + "anim.event.at_value",
                    e.at(), length[i]).getString();
            ed.screen.hot(hx0, rc[1], hx1 - hx0, rc[3] - rc[1], name,
                    () -> ed.screen.anim.input.track.pressBlock(i), tip, "");
        }
    }

    void labels(GuiGraphics g) {
        AtelierScreen s = ed.screen;
        int x = tl.x + 1, w = tl.labels() - 2, top = tl.body(), lane = AtelierAnimTimeline.LANE;
        // En-tête de la section : chevron, titre, nombre d'événements.
        String head = Component.translatable(AtelierScreen.K + "anim.events_section", ed.clip.events.size())
                .getString();
        float hover = s.hover("tl:events", x, top, w, lane);
        AtelierUi.row(g, x, top, w, lane, hover, false);
        AtelierIcons.draw(g, folded ? AtelierIcons.CHEVRON_RIGHT : AtelierIcons.CHEVRON_DOWN, x + 2, top + 2, 7,
                AtelierTheme.TEXT_DIM);
        AtelierUi.small(g, tl.font(), AtelierUi.fit(tl.font(), head.toUpperCase(java.util.Locale.ROOT),
                Math.round((w - 12) / AtelierUi.smallScale())), x + 11, top + 3, AtelierTheme.BRONZE);
        s.hot(x, top, w, lane, "tl:events", () -> folded = !folded, s.t(folded ? "anim.tl_unfold" : "anim.tl_fold"), "");
        if (folded) {
            return;
        }
        for (int t = 0; t < 3; t++) {
            int ly = laneY(t, 0);
            AtelierIcons.draw(g, AtelierAnimEventPanel.ICONS[t], x + 6, ly + 2, 7, COLORS[t]);
            AtelierUi.small(g, tl.font(), AtelierUi.fit(tl.font(), s.t(NAMES[t]), Math.round((w - 32)
                    / AtelierUi.smallScale())), x + 16, ly + 3, AtelierTheme.TEXT_DIM);
            int type = t;
            s.ui.iconButton(g, x + w - 11, ly + 1, 9, AtelierIcons.PLUS, s.t("anim.lane.add." + t), false,
                    () -> ed.screen.anim.input.track.addPopup(type, ed.tick()));
        }
    }
}
