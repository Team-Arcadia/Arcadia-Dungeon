package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.ui.DockLayout;
import com.arcadia.dungeon.core.ui.DockTree.Zone;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Gestes et dessin des panneaux ancrables de l'Atelier : en-tête (titre, onglets d'une pile, bouton de fermeture),
 * glisser un panneau par son en-tête avec les cibles d'ancrage et l'aperçu de la place obtenue (croix au milieu du
 * panneau ou de la vue survolés, carrés au milieu des quatre bords de la fenêtre ; lâché ailleurs, il flotte),
 * déplacer et redimensionner un flottant (coin bas droit), menu d'en-tête au clic droit, panneau Historique.
 */
final class AtelierDockUi {

    static final int MOVE = 120, RESIZE = 121;
    private static final int SQUARE = 16;

    private final AtelierScreen s;
    private final AtelierDock dock;
    /** Panneau tiré, décalage du pointeur dans son en-tête, rectangle au départ, onglet déjà montré au départ. */
    String dragged;
    private int grabX, grabY, startW, startH;
    private boolean wasShown;
    /** Rang de la première zone de chaque flottant dans les zones de l'image (clics réservés au flottant). */
    final int[] floatHot = new int[AtelierDock.SLOTS];
    private int[] saved;

    /** Cible d'ancrage : panneau, vue ou bords ; carré à viser ; place obtenue. */
    record Target(String id, Zone zone, int[] square, int[] preview) {}

    AtelierDockUi(AtelierScreen s, AtelierDock dock) {
        this.s = s;
        this.dock = dock;
    }

    // ---------------------------------------------------------------- panneaux et séparateurs

    /** Dessine le panneau d'un emplacement (chaque panneau garde son propre code de dessin). */
    void slot(GuiGraphics g, int slot, int mx, int my) {
        int head = AtelierTheme.HEAD;
        if (s.tab == AtelierFx.TAB) {
            s.fx.slot(g, slot, mx, my);
            return;
        }
        switch (slot) {
            case 0 -> {
                if (s.tab != 2) {
                    s.side.textures(g);
                } else if (s.panel(g, 0)) {
                    s.anim.states(g, s.px[0], s.py[0] + head, s.pw[0], s.ph[0] - head);
                }
            }
            case 1 -> {
                if (s.tab == 2) {
                    if (s.panel(g, 1)) {
                        s.anim.keyPanel(g, s.px[1], s.py[1] + head, s.pw[1], s.ph[1] - head);
                    }
                } else {
                    if (s.tab == 1 && s.image.on) {
                        AtelierImageDraw.layers(s, g);
                    } else {
                        s.side.plank(g);
                    }
                    s.uv.draw(g);
                }
            }
            case 2 -> {
                if (s.tab == 1) {
                    s.side.colors(g);
                } else {
                    s.side.element(g);
                }
            }
            case 3 -> {
                if (s.tab == 1 && s.image.on) {
                    AtelierImagePanel.draw(s, g);
                } else {
                    s.tree.draw(g, mx, my);
                }
            }
            case 4 -> {
                if (s.tab == 2 && s.panel(g, 4)) {
                    s.anim.dock(g, s.px[4], s.py[4] + head, s.pw[4], s.ph[4] - head);
                }
            }
            default -> history(g, slot);
        }
    }

    /** Séparateurs redimensionnables : zones de 4 px, filet ambre au survol et pendant le glissement. */
    void splitters(GuiGraphics g) {
        var list = dock.frame.splitters();
        int[] v = dock.frame.view();
        for (int i = 0; i < list.size(); i++) {
            var sp = list.get(i);
            String name = "split:" + sp.path();
            if (sp.columns() && sp.x() + AtelierTheme.GAP + 1 == v[0] && sp.h() == s.bodyBottom - s.bodyTop) {
                name = "split:left";
            } else if (sp.columns() && sp.x() + 1 == v[0] + v[2] && sp.h() == s.bodyBottom - s.bodyTop) {
                name = "split:right";
            } else if (!sp.columns() && sp.y() + 1 == v[1] + v[3] && sp.x() == v[0] && sp.w() == v[2]) {
                name = "split:dock";
            }
            s.splitter(g, i, sp.x(), sp.y(), sp.w(), sp.h(), name);
        }
    }

    // ---------------------------------------------------------------- en-tête

    /** En-tête du panneau d'un emplacement : titre ou onglets, fermeture, gestes. */
    void header(GuiGraphics g, int slot, String title) {
        String id = dock.idOf(slot);
        int x = s.px[slot], y = s.py[slot], w = s.pw[slot], h = s.ph[slot], head = AtelierTheme.HEAD;
        DockLayout layout = dock.current();
        boolean folded = layout.isFolded(id);
        String name = "panel:" + slot;
        List<String> mates = layout.stackmates(id);
        if (layout.isFloating(id)) {
            AtelierUi.soft(g, x - 1, y - 1, w + 2, h + 2, AtelierTheme.SHADOW);
            // Fond plein : rien de ce qui est dessous ne transparaît à travers un flottant.
            g.fill(x, y, x + w, y + h, AtelierTheme.INK);
        }
        if (mates.size() <= 1) {
            AtelierUi.panel(g, s.font(), x, y, w, h, net.minecraft.network.chat.Component.literal(title), folded,
                    s.ui.hover(name, x, y, w - 12, head));
            s.ui.hot(x, y, w - 12, head, name, () -> press(slot), null, "");
        } else {
            AtelierUi.panel(g, s.font(), x, y, w, h, net.minecraft.network.chat.Component.empty(), folded, 0);
            tabs(g, slot, mates, x + 12, y, w - 24);
        }
        int cx = x + w - 11;
        String close = "close:" + slot;
        float hover = s.ui.hover(close, cx, y + 2, 10, 10);
        AtelierIcons.draw(g, AtelierIcons.CLOSE, cx + 1, y + 3, 8, AtelierTheme.mix(AtelierTheme.TEXT_FAINT,
                AtelierTheme.DANGER, hover));
        s.ui.hot(cx, y + 2, 10, 10, close, () -> {
            dock.close(id);
            s.say("dock.closed", AtelierTheme.TEXT_DIM, title);
        }, s.t("dock.close"), "");
        if (layout.isFloating(id) && !folded) {
            String grip = "resize:" + slot;
            int gx = x + w - 7, gy = y + h - 7;
            float gh = s.ui.hover(grip, gx, gy, 7, 7);
            g.fill(gx + 4, gy + 1, gx + 5, gy + 5, AtelierTheme.alpha(AtelierTheme.BRONZE, 0.5f + 0.5f * gh));
            g.fill(gx + 1, gy + 4, gx + 5, gy + 5, AtelierTheme.alpha(AtelierTheme.BRONZE, 0.5f + 0.5f * gh));
            s.ui.hot(gx, gy, 7, 7, grip, () -> {
                dragged = id;
                grabX = (int) s.startX - (x + w);
                grabY = (int) s.startY - (y + h);
                s.drag = RESIZE;
            }, s.t("dock.resize"), "");
        }
    }

    /** Onglets d'une pile : l'actif éclairé ; chacun se tire comme un en-tête. */
    private void tabs(GuiGraphics g, int slot, List<String> mates, int x, int y, int w) {
        // Colonne étroite : l'onglet actif garde son nom entier, les autres se partagent le reste (nom coupé, entier
        // dans l'info-bulle) au lieu d'abréger tous les onglets pareil.
        int n = mates.size(), even = Math.max(18, w / n), active = -1, tx = x;
        int[] widths = new int[n];
        for (int i = 0; i < n; i++) {
            active = dock.current().isShown(mates.get(i)) ? i : active;
        }
        int os0 = active < 0 ? -1 : dock.slotOf(mates.get(active));
        int activeW = os0 < 0 || n < 2 ? even : Math.max(even, Math.min(s.font().width(
                s.screenTitle(os0).toUpperCase(Locale.ROOT)) + 8, w - 18 * (n - 1)));
        for (int i = 0; i < n; i++) {
            widths[i] = os0 < 0 || n < 2 ? even : i == active ? activeW : Math.max(18, (w - activeW) / (n - 1));
        }
        for (int i = 0; i < n; i++) {
            String other = mates.get(i);
            int os = dock.slotOf(other);
            int each = widths[i];
            int tw = Math.min(each - 1, x + w - tx);
            tx += each;
            if (tw <= 4 || os < 0) {
                continue;
            }
            tx -= each;
            boolean on = dock.current().isShown(other);
            String name = "panel:" + os;
            float hover = s.ui.hover(name, tx, y + 1, tw, AtelierTheme.HEAD - 1);
            if (on) {
                g.fill(tx, y + 1, tx + tw, y + AtelierTheme.HEAD, AtelierTheme.alpha(AtelierTheme.ARCANE, 0.22f));
                g.fill(tx, y + AtelierTheme.HEAD - 1, tx + tw, y + AtelierTheme.HEAD, AtelierTheme.ARCANE);
            } else if (hover > 0.01f) {
                g.fill(tx, y + 1, tx + tw, y + AtelierTheme.HEAD, AtelierTheme.alpha(AtelierTheme.AMBER, 0.1f * hover));
            }
            String label = s.screenTitle(os).toUpperCase(Locale.ROOT);
            g.drawString(s.font(), AtelierUi.fit(s.font(), label, tw - 6), tx + 3, y + 3, on ? AtelierTheme.BRONZE
                    : AtelierTheme.TEXT_DIM, false);
            boolean cut = s.font().width(label) > tw - 6;
            s.ui.hot(tx, y + 1, tw, AtelierTheme.HEAD - 1, name, () -> press(os), cut ? s.screenTitle(os) : null, "");
            tx += each;
        }
    }

    /** Appui sur un en-tête ou un onglet : l'onglet est montré, le geste commence. */
    void press(int slot) {
        String id = dock.idOf(slot);
        wasShown = dock.current().isShown(id) && !dock.current().isFloating(id)
                || dock.current().isFloating(id);
        dock.current().activate(id);
        dragged = id;
        grabX = (int) s.startX - s.px[slot];
        grabY = (int) s.startY - s.py[slot];
        startW = s.pw[slot];
        startH = s.ph[slot];
        s.drag = MOVE;
    }

    void dragged(double mx, double my) {
        if (dragged == null) {
            return;
        }
        if (s.drag == RESIZE) {
            int[] r = dock.current().floatRect(dragged);
            if (r != null) {
                dock.current().moveFloat(dragged, r[0], r[1], Math.max(AtelierDock.METRICS.panelW(),
                        (int) mx - grabX - r[0]), Math.max(AtelierDock.METRICS.panelH(), (int) my - grabY - r[1]));
            }
        } else if (s.moved && dock.current().isFloating(dragged)) {
            int[] r = dock.current().floatRect(dragged);
            dock.current().moveFloat(dragged, (int) mx - grabX, (int) my - grabY, r[2], r[3]);
        }
    }

    /** Fin du geste : repli (clic sans glisser), ancrage sur la cible visée, ou panneau flottant. */
    void released(double mx, double my, boolean resize) {
        String id = dragged;
        dragged = null;
        if (id == null) {
            return;
        }
        if (resize) {
            dock.changed();
            return;
        }
        if (!s.moved) {
            if (wasShown) {
                dock.current().fold(id, !dock.current().isFolded(id));
            }
            dock.changed();
            return;
        }
        Target t = target(mx, my, id);
        if (t != null && dock.current().dock(id, t.id(), t.zone())) {
            dock.changed();
            s.say("dock.docked", AtelierTheme.TEXT_DIM, s.screenTitle(dock.slotOf(id)));
            return;
        }
        if (!dock.current().isFloating(id)) {
            int w = Math.max(140, Math.min(startW, 240));
            int h = Math.max(90, Math.min(startH, (s.bodyBottom - s.bodyTop) * 3 / 5));
            dock.current().floatPanel(id, (int) mx - Math.min(grabX, w - 20), (int) my - grabY, w, h);
        }
        dock.changed();
    }

    // ---------------------------------------------------------------- cibles d'ancrage

    /** Toutes les cibles proposées pendant qu'on tire {@code id} avec la souris en {@code mx, my}. */
    List<Target> targets(double mx, double my, String id) {
        List<Target> out = new ArrayList<>();
        int top = s.bodyTop, bottom = s.bodyBottom, w = s.width, midY = (top + bottom) / 2 - SQUARE / 2,
                midX = w / 2 - SQUARE / 2;
        int stripW = Math.max(90, w / 5), stripH = Math.max(60, (bottom - top) / 4);
        out.add(new Target(DockLayout.ROOT, Zone.LEFT, sq(4, midY), new int[] {0, top, stripW, bottom - top}));
        out.add(new Target(DockLayout.ROOT, Zone.RIGHT, sq(w - SQUARE - 4, midY),
                new int[] {w - stripW, top, stripW, bottom - top}));
        out.add(new Target(DockLayout.ROOT, Zone.TOP, sq(midX, top + 4), new int[] {0, top, w, stripH}));
        out.add(new Target(DockLayout.ROOT, Zone.BOTTOM, sq(midX, bottom - SQUARE - 4),
                new int[] {0, bottom - stripH, w, stripH}));
        // Fenêtre flottante sous la souris (la plus haute) : seulement un onglet de plus, pas de bord.
        List<String> floats = dock.current().floating();
        for (int i = floats.size() - 1; i >= 0; i--) {
            String f = floats.get(i);
            int[] r = dock.frame.panels().get(f);
            if (r != null && mx >= r[0] && my >= r[1] && mx < r[0] + r[2] && my < r[1] + r[3]) {
                if (!dock.current().stackmates(f).contains(id)) {
                    out.add(new Target(f, Zone.TAB, sq(r[0] + r[2] / 2 - SQUARE / 2, r[1] + r[3] / 2 - SQUARE / 2),
                            r.clone()));
                    return out;
                }
                break;
            }
        }
        String over = null;
        int[] rect = null;
        for (DockLayout.Stack st : dock.frame.stacks()) {
            if (mx >= st.x() && my >= st.y() && mx < st.x() + st.w() && my < st.y() + st.h()
                    && !(st.panels().size() == 1 && st.panels().get(0).equals(id))) {
                over = st.panels().get(st.active());
                rect = new int[] {st.x(), st.y(), st.w(), st.h()};
            }
        }
        int[] v = dock.frame.view();
        if (over == null && mx >= v[0] && my >= v[1] && mx < v[0] + v[2] && my < v[1] + v[3]) {
            over = DockLayout.VIEW;
            rect = v;
        }
        if (over != null) {
            int cx = rect[0] + rect[2] / 2 - SQUARE / 2, cy = rect[1] + rect[3] / 2 - SQUARE / 2, step = SQUARE + 4;
            int hw = rect[2] / 2, hh = rect[3] / 2;
            if (!over.equals(DockLayout.VIEW)) {
                out.add(new Target(over, Zone.TAB, sq(cx, cy), rect.clone()));
            }
            out.add(new Target(over, Zone.LEFT, sq(cx - step, cy), new int[] {rect[0], rect[1], hw, rect[3]}));
            out.add(new Target(over, Zone.RIGHT, sq(cx + step, cy),
                    new int[] {rect[0] + rect[2] - hw, rect[1], hw, rect[3]}));
            out.add(new Target(over, Zone.TOP, sq(cx, cy - step), new int[] {rect[0], rect[1], rect[2], hh}));
            out.add(new Target(over, Zone.BOTTOM, sq(cx, cy + step),
                    new int[] {rect[0], rect[1] + rect[3] - hh, rect[2], hh}));
        }
        return out;
    }

    private static int[] sq(int x, int y) {
        return new int[] {x, y, SQUARE, SQUARE};
    }

    /** Cible dont le carré est sous la souris, ou {@code null} (le panneau flottera). */
    Target target(double mx, double my, String id) {
        for (Target t : targets(mx, my, id)) {
            int[] q = t.square();
            if (mx >= q[0] - 2 && my >= q[1] - 2 && mx < q[0] + q[2] + 2 && my < q[1] + q[3] + 2) {
                return t;
            }
        }
        return null;
    }

    /** Carrés des cibles et aperçu de la place, par-dessus tout pendant qu'on tire un en-tête. */
    void drawDrop(GuiGraphics g, int mx, int my) {
        if (s.drag != MOVE || dragged == null || !s.moved) {
            return;
        }
        Target hit = target(mx, my, dragged);
        g.pose().pushPose();
        g.pose().translate(0, 0, 250);
        if (hit != null) {
            int[] p = hit.preview();
            g.fill(p[0], p[1], p[0] + p[2], p[1] + p[3], AtelierTheme.alpha(AtelierTheme.ARCANE, 0.22f));
            g.renderOutline(p[0], p[1], p[2], p[3], AtelierTheme.ARCANE_EDGE);
        }
        for (Target t : targets(mx, my, dragged)) {
            int[] q = t.square();
            boolean on = t == hit || hit != null && hit.id().equals(t.id()) && hit.zone() == t.zone();
            g.fill(q[0], q[1], q[0] + q[2], q[1] + q[3], on ? AtelierTheme.ARCANE_DEEP : 0xCC121824);
            g.renderOutline(q[0], q[1], q[2], q[3], AtelierTheme.ARCANE_EDGE);
            int i = 3;
            switch (t.zone()) {
                case LEFT -> g.fill(q[0] + i, q[1] + i, q[0] + 8, q[1] + q[3] - i, AtelierTheme.ARCANE);
                case RIGHT -> g.fill(q[0] + q[2] - 8, q[1] + i, q[0] + q[2] - i, q[1] + q[3] - i, AtelierTheme.ARCANE);
                case TOP -> g.fill(q[0] + i, q[1] + i, q[0] + q[2] - i, q[1] + 8, AtelierTheme.ARCANE);
                case BOTTOM -> g.fill(q[0] + i, q[1] + q[3] - 8, q[0] + q[2] - i, q[1] + q[3] - i, AtelierTheme.ARCANE);
                default -> g.renderOutline(q[0] + i, q[1] + i, q[2] - 2 * i, q[3] - 2 * i, AtelierTheme.ARCANE);
            }
        }
        if (hit == null) {
            // Lâché ici, le panneau flotte : son cadre suit la souris.
            int w = Math.max(140, Math.min(startW, 240)), h = Math.max(60, Math.min(startH, 160));
            int x = mx - Math.min(grabX, w - 20), y = my - grabY;
            g.renderOutline(x, y, w, h, AtelierTheme.alpha(AtelierTheme.AMBER, 0.8f));
        }
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- flottants et menus

    /** Emplacement du flottant du dessus sous la souris, ou -1. */
    int floatAt(double mx, double my) {
        List<String> order = dock.current().floating();
        for (int i = order.size() - 1; i >= 0; i--) {
            int slot = dock.slotOf(order.get(i));
            if (slot >= 0 && !dock.hidden[slot] && mx >= s.px[slot] && my >= s.py[slot] && mx < s.px[slot] + s.pw[slot]
                    && my < s.py[slot] + s.ph[slot]) {
                return slot;
            }
        }
        return -1;
    }

    /**
     * Le temps d'un clic dans un flottant, les autres panneaux et la vue n'ont plus de place : le code de chaque
     * panneau, qui teste ses propres rectangles, ne voit que le flottant.
     */
    void mask(int keep) {
        saved = new int[AtelierDock.SLOTS * 4 + 4];
        for (int i = 0; i < AtelierDock.SLOTS; i++) {
            saved[i * 4] = s.px[i];
            saved[i * 4 + 1] = s.py[i];
            saved[i * 4 + 2] = s.pw[i];
            saved[i * 4 + 3] = s.ph[i];
            if (i != keep) {
                s.pw[i] = 0;
                s.ph[i] = 0;
            }
        }
        int k = AtelierDock.SLOTS * 4;
        saved[k] = s.vx;
        saved[k + 1] = s.vy;
        saved[k + 2] = s.vw;
        saved[k + 3] = s.vh;
        s.vw = 0;
        s.vh = 0;
    }

    void unmask() {
        if (saved == null) {
            return;
        }
        for (int i = 0; i < AtelierDock.SLOTS; i++) {
            s.px[i] = saved[i * 4];
            s.py[i] = saved[i * 4 + 1];
            s.pw[i] = saved[i * 4 + 2];
            s.ph[i] = saved[i * 4 + 3];
        }
        int k = AtelierDock.SLOTS * 4;
        s.vx = saved[k];
        s.vy = saved[k + 1];
        s.vw = saved[k + 2];
        s.vh = saved[k + 3];
        saved = null;
    }

    /** Clic droit sur un en-tête : détacher, ancrer à un bord, replier, fermer. */
    boolean context(double mx, double my) {
        for (int slot = 0; slot < AtelierDock.SLOTS; slot++) {
            String id = dock.idOf(slot);
            if (id == null || dock.hidden[slot] || mx < s.px[slot] || mx >= s.px[slot] + s.pw[slot]
                    || my < s.py[slot] || my >= s.py[slot] + AtelierTheme.HEAD) {
                continue;
            }
            int f = floatAt(mx, my);
            if (f >= 0 && f != slot) {
                continue;
            }
            List<AtelierUi.Item> items = new ArrayList<>();
            if (!dock.current().isFloating(id) || dock.current().stackmates(id).size() > 1) {
                items.add(new AtelierUi.Item(s.t("dock.float"), () -> dock.floatPanel(id)));
            }
            for (String z : new String[] {"left", "right", "top", "bottom"}) {
                items.add(new AtelierUi.Item(s.t("dock.edge_" + z), () -> dock.dock(id, DockLayout.ROOT, z)));
            }
            items.add(AtelierUi.Item.separator());
            items.add(new AtelierUi.Item(s.t(dock.current().isFolded(id) ? "dock.unfold" : "dock.fold"),
                    () -> dock.fold(id, !dock.current().isFolded(id))));
            items.add(new AtelierUi.Item(s.t("dock.close"), () -> dock.close(id)));
            s.contextMenu(items);
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- panneau Historique

    /** Étapes à annuler, la plus récente en haut ; un clic revient juste avant cette étape. */
    void history(GuiGraphics g, int slot) {
        if (!s.panel(g, slot)) {
            return;
        }
        int x = s.px[slot] + 4, y = s.py[slot] + AtelierTheme.HEAD + 3, w = s.pw[slot] - 8;
        int bottom = s.py[slot] + s.ph[slot] - 2, row = AtelierTheme.ROW;
        AtelierUi.text(g, s.font(), AtelierUi.fit(s.font(), s.t("dock.history_now"), w), x + 2, y + 2,
                AtelierTheme.AMBER);
        y += row;
        // En mode Animer, l'historique est celui du clip : ses étapes n'ont pas de nom, on les numérote.
        boolean clip = s.tab == 2;
        List<String> labels = clip ? java.util.Collections.nCopies(s.anim.undoSize(), "") : s.doc.undoLabels();
        for (int i = 0; i < labels.size() && y + row <= bottom; i++, y += row) {
            String label = labels.get(i).isEmpty()
                    ? (clip ? net.minecraft.network.chat.Component.translatable(AtelierScreen.K + "undo_step",
                            labels.size() - i).getString() : s.t("dock.history_unnamed"))
                    : labels.get(i);
            String name = "history:" + i;
            float hover = s.ui.hover(name, x, y, w, row);
            if (hover > 0.01f) {
                g.fill(x, y, x + w, y + row, AtelierTheme.alpha(AtelierTheme.AMBER, 0.1f * hover));
            }
            AtelierUi.text(g, s.font(), AtelierUi.fit(s.font(), label, w - 4), x + 2, y + 2, AtelierTheme.TEXT_DIM);
            int steps = i + 1;
            s.ui.hot(x, y, w, row, name, () -> {
                int done = 0;
                while (done < steps && (clip ? s.anim.undo() : s.doc.undo())) {
                    done++;
                }
                s.say(done > 0 ? "undone" : "nothing", AtelierTheme.TEXT_DIM);
            }, s.t("dock.history_tip"), "");
        }
    }
}
