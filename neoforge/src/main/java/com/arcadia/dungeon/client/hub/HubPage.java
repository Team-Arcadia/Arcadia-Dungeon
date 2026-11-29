package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.net.HubState;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Un onglet du hub. {@link #init} reçoit la zone de contenu et ajoute ses widgets à l'écran ;
 * {@link #render} dessine le reste, avant les widgets.
 */
abstract class HubPage {

    protected final HubScreen screen;
    protected int x;
    protected int y;
    protected int w;
    protected int h;

    HubPage(HubScreen screen) {
        this.screen = screen;
    }

    final void layout(int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
    }

    protected HubState state() {
        return screen.state();
    }

    protected Font font() {
        return screen.font();
    }

    /** {@code state} n'est jamais nul ici. */
    abstract void init(HubState state);

    abstract void render(GuiGraphics g, HubState state, int mouseX, int mouseY, float partialTick);

    boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return false;
    }

    /** L'écran se ferme. */
    void closed() {}

    /** Un champ de saisie de la page a le focus : les raccourcis à une touche sont coupés. */
    boolean typing() {
        return false;
    }

    /** Avant une reconstruction des widgets due à un nouvel état. */
    void beforeRebuild() {}

    /** Après reconstruction des widgets : rendre le focus au champ de saisie s'il l'avait. */
    void restoreFocus() {}
}
