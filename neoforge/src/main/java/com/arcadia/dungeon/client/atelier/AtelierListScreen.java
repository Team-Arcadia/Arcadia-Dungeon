package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.client.ui.UiSounds;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Écran d'accueil de l'Atelier : barre de titre, recherche (la saisie y va directement), puis une grille de cartes,
 * une par modèle remplaçable, avec sa vignette en 3D ({@link AtelierThumbs}), son nom et son état (par défaut,
 * modifié sur ce serveur, brouillon local). Un clic choisit, un second clic ou Entrée ouvre l'éditeur ; les flèches
 * déplacent le choix, Échap ferme. Ouvert par l'outil « Atelier de modèles » d'ArcadiaBuild ou par
 * {@code /arcadia_dungeon atelier}.
 */
public final class AtelierListScreen extends AtelierListFrame {

    private static final float YAW = 215, YAW_HOVER = 28;

    /** Modèles qui ont un brouillon local, relevés quand la liste est refaite (pas à chaque image). */
    private final Set<String> drafts = new HashSet<>();
    private final Set<String> custom = new HashSet<>();
    /** Modèle personnalisé dont la suppression attend un second appui, et dernier mot du serveur. */
    private String deleting = "";
    private String notice = "";
    private final AtelierThumbs thumbs = new AtelierThumbs();
    private String search = "";
    private String selected = "";
    private long lastFrame = System.nanoTime();
    private String hovered = "";
    private long hoveredSince;
    private boolean hoveredCut;
    private boolean closing;

    public AtelierListScreen() {
        super(Component.translatable(K + "title"));
    }

    /** Rectangle du bouton « Nouveau modèle » : {x, y, l, h}. */
    public int[] newRect() {
        return new int[] {this.width - SIDE - openW() - 6 - newW(), toolY(), newW(), AtelierTheme.CONTROL_H};
    }

    public void newModel() {
        this.minecraft.setScreen(new AtelierNewScreen(""));
    }

    /** Supprime le modèle personnalisé choisi : premier appel, demande de confirmer ; second, envoi au serveur. */
    public void deleteSelected() {
        if (!custom.contains(selected)) {
            return;
        }
        if (!deleting.equals(selected)) {
            deleting = selected;
            notice = I18n.get(K + "list.delete_confirm", selected);
            UiSounds.tick(0.6f);
            return;
        }
        String id = selected;
        deleting = "";
        if (ModelLibrary.overridden(id)) {
            com.arcadia.dungeon.client.model.ModelClient.onResult(result -> {
                notice = result.ok() ? I18n.get(K + "list.deleted", id) : result.problem();
                if (result.ok()) {
                    AtelierClient.dropDraft(id);
                    selected = "";
                    custom.remove(id);
                    shown.remove(id);
                }
            });
            com.arcadia.dungeon.client.model.ModelClient.reset(id);
            notice = I18n.get(K + "list.deleting", id);
        } else {
            // Jamais publié : seul le brouillon local existe.
            AtelierClient.dropDraft(id);
            selected = "";
            custom.remove(id);
            shown.remove(id);
            notice = I18n.get(K + "list.deleted", id);
        }
    }

    /** Dernier message de la barre d'état (suppression) ; tests. */
    public String notice() {
        return notice;
    }

    // ---------------------------------------------------------------- contenu

    @Override
    protected void init() {
        AtelierScale.apply(this.minecraft);
        this.width = this.minecraft.getWindow().getGuiScaledWidth();
        this.height = this.minecraft.getWindow().getGuiScaledHeight();
        // Une lecture du dossier des brouillons à l'ouverture ; la recherche ne retourne plus au disque.
        AtelierClient.rescanDrafts();
        fill();
    }

    private void fill() {
        shown.clear();
        drafts.clear();
        String wanted = search.toLowerCase(Locale.ROOT).strip();
        // Les modèles personnalisés (publiés ou encore en brouillon) d'abord, à part de ceux du mod.
        custom.clear();
        custom.addAll(AtelierClient.customIds());
        Set<String> known = AtelierClient.draftIds();
        List<String> all = new ArrayList<>(custom);
        all.addAll(ModelLibrary.ids());
        for (String id : all) {
            if (wanted.isEmpty() || id.contains(wanted)) {
                shown.add(id);
                if (known.contains(id)) {
                    drafts.add(id);
                }
            }
        }
        scrollTarget = 0;
        scroll = 0;
    }

    /** Modèles affichés (après recherche). */
    public List<String> shown() {
        return shown;
    }

    public String selected() {
        return selected;
    }

    /** Remplace le texte de la recherche (filtre par nom) et refait la grille. */
    public void search(String texte) {
        String value = texte == null ? "" : texte;
        search = value.length() > MAX_SEARCH ? value.substring(0, MAX_SEARCH) : value;
        fill();
    }

    /**
     * Milieu de la carte d'un modèle à l'écran, {@code null} s'il est absent ou hors de la grille visible. Un
     * défilement lissé en cours est d'abord mené à son terme, pour que le point rendu reste vrai (auto-test).
     */
    public int[] cardAt(String id) {
        scroll = scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll()));
        int index = shown.indexOf(id);
        if (index < 0) {
            return null;
        }
        int cx = cardX(index) + cardW() / 2;
        int cy = cardY(index) + cardH() / 2;
        return cy < gridY() || cy >= gridY() + gridH() ? null : new int[] {cx, cy};
    }

    /** Ancien nom de {@link #cardAt} (du temps de la liste en lignes), gardé pour l'auto-test. */
    public int[] rowAt(String id) {
        return cardAt(id);
    }

    /** Ouvre le modèle choisi dans l'éditeur. */
    public void open() {
        if (!selected.isEmpty()) {
            AtelierClient.open(selected);
        }
    }

    private void select(int index) {
        if (index < 0 || index >= shown.size()) {
            return;
        }
        selected = shown.get(index);
        // La carte choisie est ramenée en entier dans la grille.
        int top = index / cols() * (cardH() + GAP);
        if (top < scrollTarget) {
            scrollTarget = top;
        } else if (top + cardH() > scrollTarget + gridH()) {
            scrollTarget = top + cardH() - gridH();
        }
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll()));
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        thumbs.close();
        super.removed();
        closing = true;
        AtelierScale.restore(this.minecraft);
    }

    @Override
    public void resize(net.minecraft.client.Minecraft mc, int w, int h) {
        if (closing) {
            return;
        }
        AtelierScale.apply(mc);
        super.resize(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }

    // ---------------------------------------------------------------- dessin

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {
        g.fillGradient(0, 0, this.width, this.height, AtelierTheme.INK, AtelierTheme.INK_LOW);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        renderBackground(g, mouseX, mouseY, partial);
        long now = System.nanoTime();
        float dt = Math.min(100f, (now - lastFrame) / 1_000_000f);
        lastFrame = now;
        fades.frame();
        thumbs.frame();
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll()));
        scroll += (scrollTarget - scroll) * (1 - (float) Math.exp(-dt / 55f));
        if (Math.abs(scrollTarget - scroll) < 0.4f) {
            scroll = scrollTarget;
        }

        titleBar(g, mouseX, mouseY);
        toolRow(g, mouseX, mouseY);
        int over = indexAt(mouseX, mouseY);
        String overId = over < 0 ? "" : shown.get(over);
        if (!overId.equals(hovered)) {
            hovered = overId;
            hoveredSince = System.currentTimeMillis();
            hoveredCut = false;
        }
        if (shown.isEmpty()) {
            empty(g, mouseX, mouseY);
        } else {
            g.enableScissor(gridX(), gridY(), gridX() + gridW(), gridY() + gridH());
            for (int i = 0; i < shown.size(); i++) {
                int y = cardY(i);
                if (y + cardH() > gridY() && y < gridY() + gridH()) {
                    card(g, i, cardX(i), y, cardW(), cardH(), i == over);
                }
            }
            g.disableScissor();
            scrollBar(g);
        }
        AtelierListCards.status(g, this.font, selected, this.width, this.height);
        if (!deleting.isEmpty() && !deleting.equals(selected)) {
            deleting = "";
            notice = "";
        }
        String left = !notice.isEmpty() ? notice : custom.contains(selected) ? I18n.get(K + "list.custom_hint") : "";
        if (!left.isEmpty()) {
            g.fill(0, this.height - AtelierTheme.STATUS + 1, this.width * 2 / 5, this.height, AtelierTheme.HEADER);
            AtelierUi.label(g, this.font, left, SIDE, this.height - AtelierTheme.STATUS + 1, this.width * 2 / 5 - SIDE,
                    AtelierTheme.STATUS - 1, !deleting.isEmpty() ? AtelierTheme.DANGER : AtelierTheme.TEXT_DIM);
        }
        long held = System.currentTimeMillis() - hoveredSince;
        if (hoveredCut && !hovered.isEmpty() && held >= AtelierTheme.TIP_DELAY_MS) {
            AtelierUi.tooltip(g, this.font, hovered, "", mouseX, mouseY, this.width, this.height,
                    Math.min(1f, (held - AtelierTheme.TIP_DELAY_MS) / AtelierTheme.HOVER_MS));
        }
    }

    private void titleBar(GuiGraphics g, int mouseX, int mouseY) {
        g.fill(0, 0, this.width, BAR, AtelierTheme.HEADER);
        g.fillGradient(0, 0, this.width, BAR, AtelierTheme.PANEL_LIGHT, 0x00FFD08A);
        g.fill(0, BAR - 1, this.width, BAR, AtelierTheme.EDGE_BOTTOM);
        AtelierIcons.draw(g, AtelierIcons.CUBE, SIDE - 2, 2, 16, AtelierTheme.BRONZE);
        String count = I18n.get(K + "list.count", shown.size(), ModelLibrary.ids().size() + custom.size());
        int countW = this.font.width(count);
        int closeX = this.width - SIDE - 12;
        AtelierUi.label(g, this.font, this.title.getString().toUpperCase(Locale.ROOT), SIDE + 18, 0,
                Math.max(20, closeX - countW - 16 - SIDE - 18), BAR, AtelierTheme.BRONZE);
        if (closeX - countW - 8 > SIDE + 60) {
            AtelierUi.right(g, this.font, count, closeX - 8, (BAR - 7) / 2, AtelierTheme.TEXT_DIM);
        }
        float hover = fades.get("close", in(mouseX, mouseY, closeX - 2, 2, 16, 16));
        AtelierUi.ghost(g, closeX - 2, 2, 16, 16, hover, false);
        AtelierIcons.draw(g, AtelierIcons.CLOSE, closeX - 2, 2, 16,
                AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, hover));
    }

    private void toolRow(GuiGraphics g, int mouseX, int mouseY) {
        int y = toolY();
        int h = AtelierTheme.CONTROL_H;
        int sw = searchW();
        float hover = fades.get("search", in(mouseX, mouseY, SIDE, y, sw, h));
        AtelierUi.well(g, SIDE, y, sw, h, hover, search.isEmpty() ? 0 : 1);
        AtelierIcons.draw(g, AtelierIcons.SEARCH, SIDE + 1, y, 16,
                search.isEmpty() ? AtelierTheme.TEXT_DIM : AtelierTheme.ARCANE);
        int textX = SIDE + 21;
        int textW = sw - 21 - 16;
        if (search.isEmpty()) {
            AtelierUi.label(g, this.font, I18n.get(K + "search"), textX, y, textW, h, AtelierTheme.TEXT_OFF);
        } else {
            // Texte trop long : on garde la fin visible, là où l'on écrit.
            String tail = search;
            while (this.font.width(tail) > textW - 4 && tail.length() > 1) {
                tail = tail.substring(1);
            }
            AtelierUi.text(g, this.font, tail, textX, y + (h - 7) / 2, AtelierTheme.TEXT);
            textX += this.font.width(tail);
            float clear = fades.get("clear", in(mouseX, mouseY, SIDE + sw - 16, y, 16, h));
            AtelierIcons.draw(g, AtelierIcons.CLOSE, SIDE + sw - 16, y, 16,
                    AtelierTheme.mix(AtelierTheme.TEXT_DIM, AtelierTheme.TEXT, clear));
        }
        if (System.currentTimeMillis() / 500 % 2 == 0) {
            g.fill(textX + (search.isEmpty() ? -2 : 1), y + 3, textX + (search.isEmpty() ? -1 : 2), y + h - 3,
                    AtelierTheme.AMBER);
        }

        int[] nr = newRect();
        AtelierUi.control(g, nr[0], nr[1], nr[2], nr[3], fades.get("new", in(mouseX, mouseY, nr[0], nr[1], nr[2],
                nr[3])), false);
        AtelierIcons.draw(g, AtelierIcons.PLUS, nr[0] + 2, nr[1], 16, AtelierTheme.AMBER);
        g.drawString(this.font, I18n.get(K + "new_model"), nr[0] + 19, nr[1] + (h - 7) / 2, AtelierTheme.TEXT, false);
        int ow = openW();
        int ox = this.width - SIDE - ow;
        String label = I18n.get(K + "open");
        if (selected.isEmpty()) {
            AtelierUi.control(g, ox, y, ow, h, 0, false);
            g.drawString(this.font, AtelierUi.fit(this.font, label, ow - 8),
                    ox + (ow - Math.min(this.font.width(label), ow - 8)) / 2, y + (h - 7) / 2,
                    AtelierTheme.alpha(AtelierTheme.TEXT_OFF, 0.6f), false);
        } else {
            AtelierUi.primary(g, ox, y, ow, h, fades.get("open", in(mouseX, mouseY, ox, y, ow, h)));
            g.drawString(this.font, AtelierUi.fit(this.font, label, ow - 8),
                    ox + (ow - Math.min(this.font.width(label), ow - 8)) / 2, y + (h - 7) / 2,
                    AtelierTheme.ON_GOLD, false);
        }
    }

    private void card(GuiGraphics g, int index, int x, int y, int w, int h, boolean over) {
        String id = shown.get(index);
        boolean cut = AtelierListCards.card(g, this.font, thumbs, fades, id, index, id.equals(selected),
                drafts.contains(id), x, y, w, h, over, gridY(), gridH(), this.width, this.height);
        if (custom.contains(id)) {
            // Étiquette des modèles personnalisés : créés ici, supprimables (Suppr).
            String tag = I18n.get(K + "list.custom");
            int tw = Math.round(this.font.width(tag) * AtelierUi.smallScale()) + 6;
            AtelierUi.soft(g, x + w - tw - 3, y + 3, tw, 9, AtelierTheme.alpha(AtelierTheme.AMBER, 0.85f));
            AtelierUi.small(g, this.font, tag, x + w - tw, y + 5, AtelierTheme.ON_GOLD);
        }
        if (over) {
            hoveredCut = cut;
        }
    }

    // ---------------------------------------------------------------- entrées

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) {
            return super.mouseClicked(mx, my, button);
        }
        int index = indexAt(mx, my);
        if (index >= 0) {
            boolean again = shown.get(index).equals(selected);
            select(index);
            UiSounds.click(1f);
            if (again) {
                // Second clic sur le même modèle : il s'ouvre.
                open();
            }
            return true;
        }
        int y = toolY();
        int[] nr = newRect();
        if (in(mx, my, nr[0], nr[1], nr[2], nr[3])) {
            UiSounds.click(1f);
            newModel();
            return true;
        }
        if (in(mx, my, this.width - SIDE - 14, 2, 16, 16)) {
            UiSounds.click(1f);
            onClose();
            return true;
        }
        if (!selected.isEmpty() && in(mx, my, this.width - SIDE - openW(), y, openW(), AtelierTheme.CONTROL_H)) {
            UiSounds.click(1f);
            open();
            return true;
        }
        if (!search.isEmpty() && in(mx, my, SIDE + searchW() - 16, y, 16, AtelierTheme.CONTROL_H)) {
            UiSounds.click(1f);
            search("");
            return true;
        }
        if (shown.isEmpty()) {
            int[] r = clearRect();
            if (in(mx, my, r[0], r[1], r[2], r[3])) {
                UiSounds.click(1f);
                search("");
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (sy != 0 && my >= gridY() && my < gridY() + gridH()) {
            // Un cran : une rangée de cartes ; le défilement affiché suit en douceur.
            scrollTarget = Math.max(0, Math.min(scrollTarget - (float) Math.signum(sy) * (cardH() + GAP),
                    maxScroll()));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        int at = shown.indexOf(selected);
        int cols = cols();
        switch (key) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (at < 0 && !shown.isEmpty()) {
                    // Rien de choisi parmi les cartes affichées : Entrée ouvre la première (recherche puis Entrée).
                    select(0);
                }
                open();
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> deleteSelected();
            case GLFW.GLFW_KEY_N -> {
                if (!hasControlDown() || !hasShiftDown()) {
                    return super.keyPressed(key, scan, mods);
                }
                newModel();
            }
            case GLFW.GLFW_KEY_RIGHT -> select(at < 0 ? 0 : Math.min(shown.size() - 1, at + 1));
            case GLFW.GLFW_KEY_LEFT -> select(at < 0 ? 0 : Math.max(0, at - 1));
            case GLFW.GLFW_KEY_DOWN -> select(at < 0 ? 0 : at + cols < shown.size() ? at + cols : at);
            case GLFW.GLFW_KEY_UP -> select(at < 0 ? 0 : at - cols >= 0 ? at - cols : at);
            case GLFW.GLFW_KEY_HOME -> select(0);
            case GLFW.GLFW_KEY_END -> select(shown.size() - 1);
            case GLFW.GLFW_KEY_PAGE_DOWN -> scrollTarget = Math.min(maxScroll(), scrollTarget + gridH());
            case GLFW.GLFW_KEY_PAGE_UP -> scrollTarget = Math.max(0, scrollTarget - gridH());
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (!search.isEmpty()) {
                    search(hasControlDown() ? "" : search.substring(0, search.length() - 1));
                }
            }
            case GLFW.GLFW_KEY_V -> {
                if (!hasControlDown()) {
                    return super.keyPressed(key, scan, mods);
                }
                String pasted = this.minecraft == null ? "" : this.minecraft.keyboardHandler.getClipboard();
                StringBuilder clean = new StringBuilder(search);
                for (int i = 0; i < pasted.length() && clean.length() < MAX_SEARCH; i++) {
                    if (pasted.charAt(i) >= ' ' && pasted.charAt(i) != 127) {
                        clean.append(pasted.charAt(i));
                    }
                }
                search(clean.toString());
            }
            default -> {
                return super.keyPressed(key, scan, mods);
            }
        }
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (c >= ' ' && c != 127 && search.length() < MAX_SEARCH) {
            search(search + c);
            return true;
        }
        return super.charTyped(c, mods);
    }
}
