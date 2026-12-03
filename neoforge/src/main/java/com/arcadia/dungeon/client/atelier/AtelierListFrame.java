package com.arcadia.dungeon.client.atelier;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Mise en page de l'écran d'accueil de l'Atelier : barre d'outils, grille de cartes (colonnes selon la largeur),
 * défilement, carte sous le pointeur. {@link AtelierListScreen} y ajoute le contenu, le dessin et les entrées.
 */
abstract class AtelierListFrame extends Screen {

    static final String K = "arcadia_dungeon.atelier.";
    static final int BAR = 20, SIDE = 8, GAP = 8, NAME = 16, MAX_SEARCH = 32;

    final List<String> shown = new ArrayList<>();
    /** Défilement visé et défilement affiché (pixels) : le second rejoint le premier en douceur. */
    float scrollTarget;
    float scroll;
    /** Fondus de survol des contrôles de la liste. */
    final AtelierUi.Fades fades = new AtelierUi.Fades();

    AtelierListFrame(Component title) {
        super(title);
    }

    // ---------------------------------------------------------------- géométrie

    int toolY() {
        return BAR + 6;
    }

    int gridX() {
        return SIDE;
    }

    int gridY() {
        return BAR + 6 + AtelierTheme.CONTROL_H + 6;
    }

    int gridW() {
        return Math.max(40, this.width - 2 * SIDE - 5);
    }

    int gridH() {
        return Math.max(20, this.height - AtelierTheme.STATUS - 4 - gridY());
    }

    /** Largeur visée d'une carte : plus grande sur les très grands écrans. */
    int cardBase() {
        return this.width < 1100 ? 96 : this.width < 2000 ? 128 : 176;
    }

    int cols() {
        return Math.max(1, (gridW() + GAP) / (cardBase() + GAP));
    }

    int cardW() {
        int cols = cols();
        return (gridW() - (cols - 1) * GAP) / cols;
    }

    int cardH() {
        return cardBase() * 7 / 8;
    }

    int maxScroll() {
        int rows = (shown.size() + cols() - 1) / cols();
        return Math.max(0, rows * (cardH() + GAP) - GAP - gridH());
    }

    int cardX(int index) {
        return gridX() + index % cols() * (cardW() + GAP);
    }

    int cardY(int index) {
        return gridY() + index / cols() * (cardH() + GAP) - Math.round(scroll);
    }

    /** Rang de la carte sous un point de l'écran, -1 s'il n'y en a pas. */
    int indexAt(double mx, double my) {
        if (mx < gridX() || mx >= gridX() + gridW() || my < gridY() || my >= gridY() + gridH()) {
            return -1;
        }
        int col = (int) ((mx - gridX()) / (cardW() + GAP));
        int row = (int) Math.floor((my - gridY() + Math.round(scroll)) / (cardH() + GAP));
        int index = row * cols() + col;
        if (col >= cols() || index < 0 || index >= shown.size()) {
            return -1;
        }
        boolean inside = mx < cardX(index) + cardW() && my >= cardY(index) && my < cardY(index) + cardH();
        return inside ? index : -1;
    }

    int openW() {
        return Math.min(this.font.width(I18n.get(K + "open")) + 16, Math.max(40, this.width / 2 - SIDE - 4));
    }

    int searchW() {
        return Math.max(60, Math.min(220, this.width - 2 * SIDE - openW() - newW() - 14));
    }

    int newW() {
        return this.font.width(I18n.get(K + "new_model")) + 26;
    }

    static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // ---------------------------------------------------------------- dessin commun

    void empty(GuiGraphics g, int mouseX, int mouseY) {
        int cx = gridX() + gridW() / 2;
        int cy = gridY() + gridH() / 2;
        AtelierIcons.draw(g, AtelierIcons.SEARCH, cx - 8, cy - 30, 16, AtelierTheme.TEXT_FAINT);
        String line = AtelierUi.fit(this.font, I18n.get(K + "list.empty"), gridW() - 8);
        g.drawString(this.font, line, cx - this.font.width(line) / 2, cy - 8, AtelierTheme.TEXT_DIM, false);
        int[] r = clearRect();
        float hover = fades.get("empty.clear", in(mouseX, mouseY, r[0], r[1], r[2], r[3]));
        AtelierUi.control(g, r[0], r[1], r[2], r[3], hover, false);
        String label = AtelierUi.fit(this.font, I18n.get(K + "clear"), r[2] - 8);
        g.drawString(this.font, label, r[0] + (r[2] - this.font.width(label)) / 2, r[1] + (r[3] - 7) / 2,
                AtelierTheme.TEXT, false);
    }

    /** Bouton « effacer la recherche » de l'état vide : x, y, largeur, hauteur. */
    int[] clearRect() {
        int w = Math.min(gridW() - 8, this.font.width(I18n.get(K + "clear")) + 16);
        return new int[] {gridX() + (gridW() - w) / 2, gridY() + gridH() / 2 + 8, w, AtelierTheme.CONTROL_H};
    }

    void scrollBar(GuiGraphics g) {
        int max = maxScroll();
        if (max <= 0) {
            return;
        }
        int x = gridX() + gridW() + 2;
        int h = gridH();
        g.fill(x, gridY(), x + 3, gridY() + h, AtelierTheme.STRIPE);
        int thumb = Math.max(12, h * h / (h + max));
        int y = gridY() + Math.round((h - thumb) * Math.max(0, Math.min(1, scroll / max)));
        AtelierUi.soft(g, x, y, 3, thumb, AtelierTheme.alpha(AtelierTheme.BRONZE, 0.6f));
    }
}
