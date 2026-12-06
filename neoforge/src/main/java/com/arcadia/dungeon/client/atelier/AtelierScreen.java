package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.ui.UiSounds;
import com.arcadia.dungeon.core.model.ModelLimits;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/**
 * Atelier de modèles : écran plein d'édition d'un modèle du mod (staff), agencé comme un modélisateur de bureau.
 * De haut en bas : barre de menus, onglets des documents ouverts, barre d'outils (outils du mode à gauche ; sélecteur
 * de mode puis « Publier » à droite). Trois colonnes séparées par un vide de 2 px : barre gauche, vue 3D (ligne de
 * temps dessous en mode Animer), barre droite ; barre d'état en bas. Cette classe tient l'état, le cycle de vie, la
 * mise en page, l'ordre de rendu, l'aiguillage des entrées et l'API de l'auto-test ; le reste est dans
 * {@link AtelierActions}, {@link AtelierBars}, {@link AtelierSide}, {@link AtelierTree}, {@link AtelierViewport},
 * {@link AtelierOverlays} et {@link AtelierWidgets}.
 */
public final class AtelierScreen extends AtelierScreenProbes {

    /** Rectangles d'UV par face tirés à la souris sur la planche. */
    final AtelierUvDrag uv = new AtelierUvDrag(this);

    public AtelierScreen(AtelierDoc doc) {
        super(doc);
    }

    public AtelierUvDrag uv() {
        return uv;
    }

    // ---------------------------------------------------------------- cycle de vie

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        AtelierScale.apply(this.minecraft);
        this.width = this.minecraft.getWindow().getGuiScaledWidth();
        this.height = this.minecraft.getWindow().getGuiScaledHeight();
        // Ici et non dans le constructeur : le removed() de l'écran précédent passe après le constructeur.
        act.listen();
    }

    @Override
    public void resize(Minecraft mc, int w, int h) {
        if (closing) {
            // Échelle du jeu rendue à la fermeture : cet écran n'a plus rien à refaire.
            return;
        }
        AtelierScale.apply(mc);
        super.resize(mc, mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
    }

    /** Change l'échelle d'interface de l'Atelier (0 : automatique) et refait la mise en page. */
    void scale(int value) {
        prefs.scale = value;
        prefs.save();
        resize(this.minecraft, 0, 0);
    }

    @Override
    public void tick() {
        ticks++;
        act.tick();
    }

    @Override
    public void onClose() {
        AtelierTabs.clear();
        super.onClose();
    }

    @Override
    public void removed() {
        prefs.camera(doc.id, camera);
        act.close();
        anim.close();
        fx.close();
        preview.stop();
        AtelierView.close();
        closing = true;
        AtelierScale.restore(this.minecraft);
    }

    // ---------------------------------------------------------------- mise en page

    boolean inView(double mx, double my) {
        return mx >= vx && mx < vx + vw && my >= vy && my < vy + vh;
    }

    /** Vrai si la souris est dans le panneau {@code index}. */
    boolean inPanel(int index) {
        return mouseX >= px[index] && mouseX < px[index] + pw[index] && mouseY >= py[index]
                && mouseY < py[index] + ph[index];
    }

    /** Vrai si le panneau de l'emplacement ne montre rien d'autre que son en-tête (replié) ou rien du tout. */
    boolean folded(int index) {
        String id = dock.idOf(index);
        return dock.hidden[index] || id == null || dock.current().isFolded(id);
    }

    /**
     * Corps de l'écran entre les barres du haut et la barre d'état ; panneaux et vues viennent de la disposition du
     * mode ({@link AtelierDock}).
     */
    private void layout() {
        int gap = AtelierTheme.GAP;
        bodyTop = top + gap;
        bodyBottom = this.height - AtelierTheme.STATUS - gap;
        dock.layout();
    }

    /** Refait la mise en page tout de suite (MCP : rectangles à jour sans attendre l'image suivante). */
    public void relayout() {
        layout();
    }

    /** Fond et en-tête du panneau {@code index} ; rend faux s'il est replié ou caché (rien d'autre à dessiner). */
    boolean panel(GuiGraphics g, int index) {
        if (dock.hidden[index] || dock.idOf(index) == null) {
            return false;
        }
        dockUi.header(g, index, screenTitle(index));
        return !folded(index);
    }

    void splitter(GuiGraphics g, int index, int x, int y, int w, int h, String name) {
        float glow = drag == SPLIT && split == index ? 1 : ui.hover(name, x, y, w, h);
        if (glow > 0.01f) {
            int color = AtelierTheme.alpha(AtelierTheme.AMBER, 0.85f * glow);
            if (w > h) {
                g.fill(x, y + 1, x + w, y + 3, color);
            } else {
                g.fill(x + 1, y, x + 3, y + h, color);
            }
        }
        ui.hot(x, y, w, h, name, () -> {
            drag = SPLIT;
            split = index;
        }, null, "");
    }

    private void dragSplit(double mx, double my) {
        var list = dock.frame.splitters();
        if (split < 0 || split >= list.size()) {
            return;
        }
        var sp = list.get(split);
        int size = dock.current().dragSplit(sp.path(), (int) (sp.columns() ? mx : my));
        if (size > 0 && sp.path().isEmpty() && sp.columns()) {
            // Largeur de la colonne gauche gardée aussi à part : le préréglage d'origine la reprend.
            prefs.left = Math.max(96, Math.min(320, size));
        }
    }

    // ---------------------------------------------------------------- rendu

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        if (probeX >= 0) {
            // Pointeur imposé (auto-test, MCP) : survols et info-bulles sans le vrai curseur.
            mx = probeX;
            my = probeY;
        }
        mouseX = mx;
        mouseY = my;
        ui.frame();
        layout();
        if (mesh == null || meshVersion != doc.modelVersion) {
            // Seul endroit où le maillage est refait : quand le modèle a changé.
            mesh = AtelierMesh.build(doc.model());
            meshVersion = doc.modelVersion;
        }
        AtelierView.sync(doc);
        g.fill(0, 0, this.width, this.height, AtelierTheme.INK);
        views.draw(g, mx, my, partial);
        bars.menuBar(g, mx, my);
        bars.tabs(g);
        bars.toolbar(g);
        // Panneaux ancrés dans l'ordre de leurs emplacements, puis les flottants, du dessous au dessus.
        for (int slot = 0; slot < AtelierDock.SLOTS; slot++) {
            if (!dock.hidden[slot] && !dock.floating(slot)) {
                dockUi.slot(g, slot, mx, my);
            }
        }
        AtelierImageDraw.hoverLoupe(this, g, mx, my);
        dockUi.splitters(g);
        java.util.List<String> floating = dock.current().floating();
        for (int i = 0; i < floating.size(); i++) {
            int slot = dock.slotOf(floating.get(i));
            if (slot < 0 || dock.hidden[slot]) {
                continue;
            }
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0, 0, 100 + 10 * i);
            dockUi.floatHot[slot] = ui.count();
            dockUi.slot(g, slot, mx, my);
            g.pose().popPose();
        }
        dockUi.drawDrop(g, mx, my);
        bars.status(g);
        over.draw(g, mx, my);
        over.askDraw(g);
    }

    // ---------------------------------------------------------------- souris

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        mouseX = (int) mx;
        mouseY = (int) my;
        if (over.click(mx, my, button)) {
            return true;
        }
        if (editing >= 0) {
            commitEdit();
        }
        startX = mx;
        startY = my;
        moved = false;
        int floatSlot = dockUi.floatAt(mx, my);
        if (floatSlot >= 0) {
            dock.current().activate(dock.idOf(floatSlot));
        } else if (views.at(mx, my) >= 0) {
            // Un clic dans une vue de la vue scindée lui donne la main avant tout le reste.
            views.activate(views.at(mx, my));
        }
        if (button == 1 && dockUi.context(mx, my)) {
            return true;
        }
        if (floatSlot < 0) {
            return clicked(mx, my, button, 0);
        }
        dockUi.mask(floatSlot);
        try {
            return clicked(mx, my, button, dockUi.floatHot[floatSlot]);
        } finally {
            dockUi.unmask();
        }
    }

    /** Suite du clic ; {@code hotFrom} : premier rang des zones à considérer (celles du flottant cliqué). */
    private boolean clicked(double mx, double my, int button, int hotFrom) {
        if (AtelierImageActions.press(this, mx, my, button) || tab == 2 && button == 2 && anim.middle(mx, my)) {
            return true;
        }
        if (button == 1) {
            // Clic droit : menus contextuels des panneaux tout de suite ; dans la vue, au relâché s'il n'a pas glissé.
            if (tab == 2 && anim.contextClick(mx, my) || tree.context(mx, my) || side.context(mx, my)) {
                return true;
            }
        } else if (button == 0) {
            AtelierWidgets.Hot hot = ui.at(mx, my, hotFrom);
            if (hot != null) {
                UiSounds.click(1f);
                hot.action().run();
                return true;
            }
            // Poignées de trajectoire avant la cible d'aperçu : petites et précises, elles gagnent quand elles sont
            // sous la souris, même si la silhouette de la cible les recouvre.
            if (tab == AtelierFx.TAB && (!inView(mx, my) || fx.act.on() && fx.act.view.press(mx, my)
                    || !fx.act.on() && fx.props.path.press(mx, my) || fx.stage.press(mx, my))) {
                return true;
            }
            if (tab == 2 && anim.click(mx, my, button, mesh, camera, view.handle(), inView(mx, my))
                    || tree.click(mx, my) || uv.press(mx, my) || side.click(mx, my)) {
                return true;
            }
        }
        if (!inView(mx, my)) {
            return true;
        }
        if (button != 0 || tab == AtelierFx.TAB) {
            drag = button == 2 || hasShiftDown() ? PAN : ORBIT;
        } else {
            view.click(mx, my);
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        mouseX = (int) mx;
        mouseY = (int) my;
        moved |= Math.abs(mx - startX) + Math.abs(my - startY) > 3;
        if (tab == 2 && anim.dragged(mx, my, camera) || fx.dragged(mx, my)) {
            return true;
        }
        if (drag == 0 && side.fieldPress >= 0 && moved) {
            side.beginFieldDrag();
        }
        switch (drag) {
            case ORBIT -> camera.orbit((float) dx, (float) dy);
            case PAN -> camera.pan((float) dx, (float) dy);
            case GIZMO -> view.dragGizmo(mx, my);
            case SV, HUE -> side.pickColor(mx, my, drag == HUE);
            case PAINT -> side.stroke.dragPaint(mx, my);
            case SPLIT -> dragSplit(mx, my);
            case FIELD -> side.dragField(mx);
            case AtelierUvDrag.DRAG -> uv.drag(mx, my);
            case AtelierImage.DRAG -> image.drag(mx, my, dx, dy);
            case AtelierImage.PAN -> AtelierImageActions.canvas(this).pan(dx, dy);
            case AtelierImageActions.PLANK_PAN -> side.plankCanvas.pan(dx, dy);
            case AtelierUvTools.DRAG -> uvt.drag(mx, my);
            case AtelierDockUi.MOVE, AtelierDockUi.RESIZE -> dockUi.dragged(mx, my);
            default -> {
            }
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (tab == 2 && anim.released() || fx.released()) {
            return true;
        }
        int was = drag;
        drag = 0;
        switch (was) {
            case MARQUEE -> view.marquee(mx, my, moved);
            case PAINT -> side.stroke.endPaint();
            case AtelierUvDrag.DRAG -> uv.release();
            case AtelierImage.DRAG -> image.release();
            case AtelierUvTools.DRAG -> uvt.release(hasControlDown());
            case SV, HUE -> paint.color(paint.color);
            case TREE -> tree.drop(mx, my, moved);
            case FIELD -> side.endFieldDrag();
            case SPLIT -> dock.changed();
            case AtelierDockUi.MOVE -> dockUi.released(mx, my, false);
            case AtelierDockUi.RESIZE -> dockUi.released(mx, my, true);
            case ORBIT -> {
                if (button == 1 && !moved && inView(mx, my)) {
                    over.context(view.menu(), (int) mx, (int) my);
                }
            }
            case 0 -> {
                if (side.fieldPress >= 0 && !moved) {
                    editing = side.fieldPress;
                    buffer = "";
                }
            }
            default -> {
            }
        }
        side.fieldPress = -1;
        tree.dragSel = null;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (over.scrolled(sy)) {
            return true;
        }
        int floatSlot = dockUi.floatAt(mx, my);
        if (floatSlot >= 0) {
            dockUi.mask(floatSlot);
        } else if (views.at(mx, my) >= 0) {
            views.activate(views.at(mx, my));
        }
        try {
            boolean panel = tab == AtelierFx.TAB ? fx.scrolled(mx, my, sy) : tree.scrolled(mx, my, sy);
            if (panel || tab == 2 && anim.scrolled(mx, my, sy)
                    || AtelierImageActions.scrolled(this, mx, my, sy)) {
                return true;
            }
            if (inView(mx, my)) {
                view.zoom(mx, my, sy);
            }
            return true;
        } finally {
            dockUi.unmask();
        }
    }

    // ---------------------------------------------------------------- clavier

    void commitEdit() {
        int code = editing;
        editing = -1;
        if (code == SEARCH || buffer.isEmpty()) {
            return;
        }
        if (code == RENAME) {
            rename(buffer);
            return;
        }
        if (code == AtelierFx.TEXT) {
            fx.commitText(buffer);
            return;
        }
        if (code == ASK) {
            askDone.accept(buffer.length() > 32 ? buffer.substring(0, 32) : buffer);
            return;
        }
        try {
            doc.label(t("field." + AtelierSide.FIELDS[Math.min(4, code / 3)]));
            doc.setValue(code / 3, code % 3, Double.parseDouble(buffer.replace(',', '.')));
        } catch (NumberFormatException e) {
            say("bad_number", AtelierTheme.DANGER);
        } finally {
            doc.label("");
        }
    }

    @Override
    public boolean charTyped(char c, int modifiers) {
        if (over.typed(c) || fx.typed(c) || tab == 2 && anim.typed(c)) {
            return true;
        }
        if (editing == SEARCH) {
            if (c >= ' ' && tree.filter.length() < ModelLimits.MAX_NAME) {
                tree.filter += Character.toLowerCase(c);
            }
        } else if (editing == RENAME || editing == ASK) {
            // Les noms sont en minuscules : une majuscule est convertie, pas refusée.
            char low = Character.toLowerCase(c);
            if ((low >= 'a' && low <= 'z' || low >= '0' && low <= '9' || low == '_')
                    && buffer.length() < ModelLimits.MAX_NAME) {
                buffer += low;
            }
        } else if (editing >= 0 && (c >= '0' && c <= '9' || c == '.' || c == ',' || c == '-')) {
            if (buffer.length() < ModelLimits.MAX_NAME) {
                buffer += c;
            }
        }
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        boolean ctrl = hasControlDown() || (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        boolean shift = hasShiftDown() || (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
        boolean alt = hasAltDown() || (modifiers & GLFW.GLFW_MOD_ALT) != 0;
        int mods = (ctrl ? AtelierKeys.CTRL : 0) | (shift ? AtelierKeys.SHIFT : 0) | (alt ? AtelierKeys.ALT : 0);
        if (over.key(key, mods) || tab == 2 && !over.blocking() && anim.searchKey(key)) {
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (editing >= 0) {
                if (editing == SEARCH) {
                    tree.filter = "";
                }
                editing = -1;
            } else {
                onClose();
            }
            return true;
        }
        if (editing >= 0) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                commitEdit();
            } else if (key == GLFW.GLFW_KEY_BACKSPACE && editing == SEARCH && !tree.filter.isEmpty()) {
                tree.filter = tree.filter.substring(0, tree.filter.length() - 1);
            } else if (key == GLFW.GLFW_KEY_BACKSPACE && !buffer.isEmpty()) {
                buffer = buffer.substring(0, buffer.length() - 1);
            }
            return true;
        }
        if (tab == 2 && anim.keyPressed(key) || tab == AtelierFx.TAB && fx.keyPressed(key, mods)) {
            return true;
        }
        if (drag != 0) {
            // Glisser en cours (outil d'image, poignée, panneau…) : aucun raccourci ne change l'outil ni le
            // document sous le geste ; il reprend au relâché.
            return true;
        }
        double s = STEPS[step];
        String id = AtelierImageActions.find(this, key, mods);
        if (ctrl && shift && key == GLFW.GLFW_KEY_Z) {
            redo();
        } else if (id != null) {
            act.run(id);
        } else if (key == GLFW.GLFW_KEY_G && mods == 0 && tab == 0) {
            tool = 0;
        } else if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
            nudge(tool, key == GLFW.GLFW_KEY_LEFT ? -s : s, 0, 0);
        } else if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
            double d = key == GLFW.GLFW_KEY_UP ? s : -s;
            nudge(tool, 0, shift ? 0 : d, shift ? -d : 0);
        } else if (mods == 0 && (key == GLFW.GLFW_KEY_KP_1 || key == GLFW.GLFW_KEY_1)) {
            camera.preset(0);
        } else if (mods == 0 && (key == GLFW.GLFW_KEY_KP_3 || key == GLFW.GLFW_KEY_3)) {
            camera.preset(1);
        } else if (mods == 0 && (key == GLFW.GLFW_KEY_KP_7 || key == GLFW.GLFW_KEY_7)) {
            camera.preset(2);
        } else if (mods == 0 && (key == GLFW.GLFW_KEY_KP_5 || key == GLFW.GLFW_KEY_5)) {
            camera.preset(3);
        }
        // Toutes les touches restent à l'Atelier : rien ne fuit vers les raccourcis du jeu.
        return true;
    }
}
