package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Panneau Structure : champ de recherche, puis os (dossiers) et cubes indentés ; compteur choisis / total, ajout d'un
 * cube ou d'un os dans l'en-tête ; à droite de chaque os, le cadenas, la lueur et l'œil. Double-clic pour renommer,
 * glisser-déposer pour changer de parent (cible encadrée, trait d'insertion, nom fantôme), clic droit pour le menu.
 * En mode Animer : les os seulement.
 */
final class AtelierTree {

    private static final int ROW = AtelierTheme.ROW, SEARCH_H = 14;
    private static final int[] CUBE_TINTS = {0xFFE8857A, 0xFF7AB8E8, 0xFFE8D27A, 0xFF86D99A, 0xFFB79AE8, 0xFFE89AC8};

    record Row(Sel sel, int depth) {}

    private final AtelierScreen s;
    private final AtelierDoc doc;
    final List<Row> rows = new ArrayList<>();
    int scroll;
    /** Filtre de la recherche (minuscules) ; vide : tout l'arbre. */
    String filter = "";
    Sel dragSel;
    private Sel lastClicked;
    private int lastClickAt = -100;

    AtelierTree(AtelierScreen screen) {
        this.s = screen;
        this.doc = screen.doc;
    }

    private int x() {
        return s.px[3];
    }

    private int w() {
        return s.pw[3];
    }

    /** Ordonnée de la première rangée. */
    private int y0() {
        return s.py[3] + AtelierTheme.HEAD + 2 + SEARCH_H + 2;
    }

    /**
     * Vrai si l'emplacement montre bien l'arbre : ni replié, ni caché, ni remplacé par « Réglages » (éditeur d'image
     * de l'onglet Peinture). Sinon les rangées sont périmées et aucun geste ne doit les atteindre.
     */
    boolean live() {
        return !s.folded(3) && !(s.tab == 1 && s.image.on);
    }

    /** Vrai si le point est dans le rectangle du panneau (bord droit compris : il peut être à gauche ou flottant). */
    private boolean inside(double mx, double my) {
        return mx >= x() && mx < x() + w() && my >= s.py[3] && my < s.py[3] + s.ph[3];
    }

    private int lines() {
        return Math.max(0, (s.py[3] + s.ph[3] - 2 - y0()) / ROW);
    }

    private void rebuild(String parent, int depth) {
        if (depth > 64) {
            return;
        }
        for (Bone bone : doc.model().bones()) {
            if (!filter.isEmpty()) {
                // Recherche : liste à plat des os et des cubes dont le nom contient le texte.
                if (depth == 0) {
                    if (bone.name().toLowerCase(Locale.ROOT).contains(filter)) {
                        rows.add(new Row(new Sel(bone.name(), -1), 0));
                    }
                    for (int i = 0; s.tab != 2 && i < bone.cubes().size(); i++) {
                        if (bone.cubes().get(i).name().toLowerCase(Locale.ROOT).contains(filter)) {
                            rows.add(new Row(new Sel(bone.name(), i), 1));
                        }
                    }
                }
                continue;
            }
            if (!bone.parent().equals(parent)) {
                continue;
            }
            rows.add(new Row(new Sel(bone.name(), -1), depth));
            boolean open = false;
            for (Sel sel : doc.selection) {
                open |= sel.bone().equals(bone.name());
            }
            // En mode Animation, la structure ne montre que les os.
            for (int i = 0; open && s.tab != 2 && i < bone.cubes().size(); i++) {
                rows.add(new Row(new Sel(bone.name(), i), depth + 1));
            }
            rebuild(bone.name(), depth + 1);
        }
    }

    /** Ligne de l'arbre sous la souris (indice dans {@code rows}), ou -1. */
    int rowAt(double mx, double my) {
        if (!live() || mx < x() || mx >= x() + w() || my < y0()) {
            return -1;
        }
        int line = (int) ((my - y0()) / ROW);
        return line < lines() && line + scroll < rows.size() ? line + scroll : -1;
    }

    /** Milieu de la ligne d'un os ou d'un cube, {@code null} si elle n'est pas affichée (auto-test). */
    int[] rowAt(Sel sel) {
        for (int i = 0; i < rows.size(); i++) {
            int line = i - scroll;
            if (rows.get(i).sel().equals(sel) && line >= 0 && line < lines() && live()) {
                return new int[] {x() + 50, y0() + line * ROW + ROW / 2};
            }
        }
        return null;
    }

    void draw(GuiGraphics g, int mouseX, int mouseY) {
        rows.clear();
        rebuild("", 0);
        if (!s.panel(g, 3)) {
            return;
        }
        Font font = s.font();
        int x = x(), y = s.py[3], w = w(), right = x + w;
        // En-tête : compteur choisis / total, puis ajout d'un cube et d'un os.
        int total = doc.model().bones().size() + (s.tab == 2 ? 0 : doc.model().cubeCount());
        String count = doc.selection.size() + " / " + total;
        // La croix de fermeture du panneau tient les 12 derniers pixels de l'en-tête.
        int head = right - 12;
        int buttons = s.tab == 0 ? 30 : 0;
        if (head - buttons - 6 - font.width(count) > x + 18 + font.width(s.t("panel.outliner").toUpperCase(Locale.ROOT))) {
            g.drawString(font, count, head - buttons - 6 - font.width(count), y + 3, AtelierTheme.TEXT_OFF, false);
        }
        if (s.tab == 0) {
            s.ui.iconButton(g, head - 29, y + 1, 12, AtelierIcons.CUBE, s.t("add_cube"), false, () -> s.act.run("add_cube"));
            s.ui.iconButton(g, head - 15, y + 1, 12, AtelierIcons.FOLDER, s.t("add_bone"), false, () -> s.act.run("add_bone"));
        }
        if (s.ph[3] < AtelierTheme.HEAD + SEARCH_H + 6) {
            return;
        }
        // Champ de recherche.
        boolean typing = s.editing == AtelierScreen.SEARCH;
        int sy = y + AtelierTheme.HEAD + 2;
        AtelierUi.well(g, x + 4, sy, w - 8, SEARCH_H, s.ui.hover("search", x + 4, sy, w - 8, SEARCH_H), typing ? 1 : 0);
        AtelierIcons.draw(g, AtelierIcons.SEARCH, x + 6, sy + 2, 10, AtelierTheme.TEXT_DIM);
        String shown = filter.isEmpty() && !typing ? s.t("tree.search") : filter + (typing ? "_" : "");
        g.drawString(font, AtelierUi.fit(font, shown, w - 28), x + 19, sy + 3, filter.isEmpty() && !typing
                ? AtelierTheme.TEXT_OFF : AtelierTheme.TEXT, false);
        s.ui.hot(x + 4, sy, w - 8, SEARCH_H, "search", () -> s.editing = AtelierScreen.SEARCH, null, "search");

        int visible = lines();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() - visible)));
        int hover = s.over.blocking() ? -1 : rowAt(mouseX, mouseY);
        boolean dragging = s.drag == AtelierScreen.TREE && dragSel != null && s.moved;
        List<String> required = ModelLibrary.requiredBones(doc.id);
        for (int i = scroll; i < rows.size() && i < scroll + visible; i++) {
            Row row = rows.get(i);
            int ry = y0() + (i - scroll) * ROW;
            Sel sel = row.sel();
            boolean chosen = doc.selection.contains(sel);
            AtelierUi.row(g, x + 1, ry, w - 2, ROW, s.ui.fades.get("row." + sel, hover == i), chosen);
            Bone bone = doc.model().bone(sel.bone());
            String name = sel.cube() < 0 ? sel.bone() : doc.cube(sel).name();
            boolean renaming = s.editing == AtelierScreen.RENAME && sel.equals(doc.primary());
            int rx = x + 5 + Math.min(row.depth(), 7) * 6;
            if (sel.cube() < 0) {
                AtelierIcons.draw(g, AtelierIcons.FOLDER, rx, ry + 1, 10, required.contains(sel.bone())
                        ? AtelierTheme.BRONZE : AtelierTheme.TEXT_DIM);
            } else {
                AtelierIcons.draw(g, AtelierIcons.CUBE, rx, ry + 1, 10, CUBE_TINTS[Math.floorMod(name.hashCode(),
                        CUBE_TINTS.length)]);
            }
            boolean flags = sel.cube() < 0 && bone != null;
            int room = right - (flags ? 40 : 4) - rx - 13;
            if (hover == i && !renaming && font.width(name) > room && mouseX < right - (flags ? 40 : 0)) {
                s.ui.tip = name;
            }
            g.drawString(font, renaming ? font.plainSubstrByWidth(s.buffer + "_", room) : AtelierUi.fit(font, name, room),
                    rx + 13, ry + 2, chosen || renaming ? AtelierTheme.TEXT : sel.cube() >= 0 ? AtelierTheme.TEXT_DIM
                            : AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, 0.6f), false);
            if (flags) {
                // Drapeaux : pleins s'ils sont actifs, atténués sinon ; œil barré en rouge atténué.
                boolean locked = doc.locked.contains(bone.name());
                int off = AtelierTheme.alpha(AtelierTheme.TEXT_OFF, 0.45f);
                AtelierIcons.draw(g, locked ? AtelierIcons.LOCK : AtelierIcons.LOCK_OPEN, right - 38, ry + 1, 10,
                        locked ? AtelierTheme.TEXT : off);
                AtelierIcons.draw(g, AtelierIcons.GLOW, right - 26, ry + 1, 10, bone.glow() ? AtelierTheme.AMBER : off);
                AtelierIcons.draw(g, bone.visible() ? AtelierIcons.EYE : AtelierIcons.EYE_OFF, right - 14, ry + 1, 10,
                        bone.visible() ? AtelierTheme.TEXT_DIM : AtelierTheme.alpha(AtelierTheme.DANGER, 0.7f));
            }
            if (dragging && hover == i && !sel.equals(dragSel)) {
                // Cible du glisser-déposer : rangée encadrée et trait d'insertion.
                AtelierUi.edge(g, x + 1, ry, w - 2, ROW, AtelierTheme.ARCANE, AtelierTheme.ARCANE_EDGE);
                g.fill(rx + 6, ry + ROW - 1, right - 4, ry + ROW, AtelierTheme.ARCANE);
            }
        }
        if (rows.isEmpty() && visible > 0) {
            g.drawString(font, AtelierUi.fit(font, s.t(filter.isEmpty() ? "none" : "empty"), w - 12), x + 6, y0() + 2,
                    AtelierTheme.TEXT_OFF, false);
        }
        if (hover >= 0 && rows.get(hover).sel().cube() < 0 && mouseX >= right - 39 && !dragging) {
            s.ui.tip = s.t(mouseX >= right - 14 ? "flag.visible" : mouseX >= right - 27 ? "flag.glow" : "flag.lock");
        }
        if (dragging) {
            // Nom fantôme près du curseur.
            String ghost = dragSel.cube() < 0 ? dragSel.bone() : doc.cube(dragSel) == null ? "" : doc.cube(dragSel).name();
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            AtelierUi.floating(g, mouseX + 8, mouseY + 4, font.width(ghost) + 8, 12);
            g.drawString(font, ghost, mouseX + 12, mouseY + 6, AtelierTheme.TEXT, false);
            g.pose().popPose();
        }
    }

    /** Clic gauche sur une rangée : drapeaux, choix, double-clic pour renommer, début du glisser. */
    boolean click(double mx, double my) {
        int row = rowAt(mx, my);
        if (row < 0) {
            return false;
        }
        Sel sel = rows.get(row).sel();
        int right = x() + w();
        if (sel.cube() < 0 && mx >= right - 39) {
            // Drapeaux de l'os : cadenas, lueur, œil.
            doc.toggle(sel.bone(), mx >= right - 14 ? 0 : mx >= right - 27 ? 1 : 2);
            return true;
        }
        dragSel = sel;
        s.drag = AtelierScreen.TREE;
        doc.select(sel, Screen.hasControlDown() || Screen.hasShiftDown());
        if (sel.equals(lastClicked) && s.ticks - lastClickAt < 8 && s.tab == 0) {
            s.act.startRename();
        }
        lastClicked = sel;
        lastClickAt = s.ticks;
        return true;
    }

    /** Fin du glisser : nouveau parent (la rangée visée, ou la racine sous la dernière rangée). */
    void drop(double mx, double my, boolean moved) {
        if (dragSel == null || !moved || !live() || !inside(mx, my)) {
            return;
        }
        int row = rowAt(mx, my);
        if (row >= 0) {
            Sel target = rows.get(row).sel();
            if (!target.bone().equals(dragSel.bone()) && !target.equals(dragSel)) {
                s.reparent(dragSel, target.bone());
            }
        } else if (dragSel.cube() < 0 && my > y0() + (rows.size() - scroll) * ROW && my < s.py[3] + s.ph[3]) {
            s.reparent(dragSel, "");
        }
    }

    /** Clic droit dans le panneau : menu de l'élément (choisi au passage) ou de l'arbre. */
    boolean context(double mx, double my) {
        if (!live() || !inside(mx, my) || my < y0()) {
            return false;
        }
        int row = rowAt(mx, my);
        if (row >= 0 && !doc.selection.contains(rows.get(row).sel())) {
            doc.select(rows.get(row).sel(), false);
        }
        List<AtelierUi.Item> items = new ArrayList<>();
        if (row >= 0 && s.tab != 2) {
            for (String id : new String[] {"rename", "duplicate", "delete", "", "hide"}) {
                items.add(id.isEmpty() ? AtelierUi.Item.separator() : s.act.item(id));
            }
            String bone = rows.get(row).sel().bone();
            items.add(new AtelierUi.Item(s.t("flag.lock"), () -> doc.toggle(bone, 2)));
            items.add(AtelierUi.Item.separator());
        } else if (row >= 0) {
            items.add(s.act.item("hide"));
        }
        if (s.tab == 0) {
            items.add(s.act.item("add_cube"));
            items.add(s.act.item("add_bone"));
        }
        if (!items.isEmpty()) {
            s.contextMenu(items);
        }
        return true;
    }

    boolean scrolled(double mx, double my, double sy) {
        if (live() && inside(mx, my)) {
            scroll -= (int) Math.signum(sy) * 3;
            return true;
        }
        return false;
    }
}
