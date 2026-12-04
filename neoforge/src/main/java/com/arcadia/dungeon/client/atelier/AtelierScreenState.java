package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Consumer;

/**
 * État de l'écran de l'Atelier et accès : document, caméra, composants, mise en page calculée, saisie et geste en
 * cours ; API attendue par l'onglet Animer ({@code hot}, {@code hover}, {@code button}, {@code flow…}) et repères
 * publics de l'auto-test. Le cycle de vie, le rendu et les entrées sont dans {@link AtelierScreen}.
 */
abstract class AtelierScreenState extends Screen {

    static final String K = "arcadia_dungeon.atelier.";
    static final double[] STEPS = {1, 0.5, 0.25, 0.125};
    /** Saisies hors champs numériques : renommage, recherche de l'arbre. */
    static final int RENAME = 100, SEARCH = 101, ASK = 102;
    /** Invite de saisie d'un nom ({@code [a-z0-9_]}) : titre affiché et suite donnée à la validation. */
    String askTitle = "";
    java.util.function.Consumer<String> askDone;

    void ask(String key, java.util.function.Consumer<String> done) {
        askTitle = t(key);
        askDone = done;
        editing = ASK;
        buffer = "";
    }
    /** Gestes de souris. */
    static final int ORBIT = 1, PAN = 2, GIZMO = 3, MARQUEE = 4, PAINT = 5, TREE = 6, SV = 7, HUE = 8, SPLIT = 9,
            FIELD = 10;
    static final String[][] PANELS = {
            {"panel.textures", "panel.uv", "panel.element", "panel.outliner", "panel.timeline", "panel.history"},
            {"panel.textures", "panel.paint", "panel.color", "panel.outliner", "panel.timeline", "panel.history"},
            {"anim.states", "panel.keyframe", "panel.bone", "panel.outliner", "panel.timeline", "panel.history"},
            {"fx.panel.library", "fx.panel.layers", "fx.panel.props", "fx.panel.circle", "fx.panel.timeline",
                    "panel.history"}};

    final AtelierDoc doc;
    final AtelierView.Camera camera = new AtelierView.Camera();
    final AtelierPaint paint = new AtelierPaint();
    final AtelierPreview preview;
    final AtelierAnim anim;
    final AtelierPrefs prefs = AtelierPrefs.get();
    final AtelierWidgets ui = new AtelierWidgets(self());
    final AtelierActions act;
    final AtelierBars bars;
    final AtelierSide side;
    final AtelierTree tree;
    final AtelierViewport view;
    final AtelierOverlays over;
    /** Disposition des panneaux (ancrage, onglets, flottants), ses gestes, et la vue scindée. */
    final AtelierDock dock;
    final AtelierDockUi dockUi;
    final AtelierViews views;
    AtelierMesh mesh;
    int meshVersion = -1;
    int tab, tool, step, background;
    boolean wire, player = true;
    int ticks, mouseX, mouseY;
    /** Pointeur imposé pour le dessin (survols, info-bulles) ; négatif : le vrai curseur. */
    int probeX = -1, probeY = -1;
    /** Bas des barres du haut, puis rectangle des panneaux et de la vue. */
    final int top = AtelierTheme.MENU + AtelierTheme.TABS + AtelierTheme.TOOLS;
    final int[] px = new int[AtelierDock.SLOTS], py = new int[AtelierDock.SLOTS], pw = new int[AtelierDock.SLOTS],
            ph = new int[AtelierDock.SLOTS];
    int vx, vy, vw, vh, bodyTop, bodyBottom;
    String status = "";
    int statusColor = AtelierTheme.TEXT_DIM, statusAt;
    // Saisie en cours : champ numérique (champ × 3 + axe), renommage ou recherche ; -1 : aucune.
    int editing = -1;
    String buffer = "";
    int drag, dragAxis, split;
    double startX, startY;
    boolean moved;
    boolean closing;

    AtelierScreenState(AtelierDoc doc) {
        super(Component.translatable(K + "title"));
        this.doc = doc;
        this.preview = new AtelierPreview(doc.id);
        this.anim = new AtelierAnim(self(), doc, this.preview);
        this.act = new AtelierActions(self());
        this.bars = new AtelierBars(self());
        this.side = new AtelierSide(self());
        this.tree = new AtelierTree(self());
        this.view = new AtelierViewport(self());
        this.over = new AtelierOverlays(self());
        this.dock = new AtelierDock(self());
        this.views = new AtelierViews(self());
        this.dockUi = new AtelierDockUi(self(), this.dock);
        // Caméra laissée à la dernière fermeture de ce modèle.
        prefs.restore(doc.id, camera);
        // Brouillon annoncé à l'ouverture seulement, pas à chaque retour sur l'onglet.
        boolean known = AtelierTabs.open().contains(doc);
        AtelierTabs.add(doc);
        if (doc.dirty && !known) {
            say("draft_loaded", AtelierTheme.AMBER);
        }
    }

    private AtelierScreen self() {
        return (AtelierScreen) this;
    }

    // ---------------------------------------------------------------- accès (auto-test, composants)

    /** Impose la position du pointeur vue par le dessin ; une valeur négative rend le vrai curseur. */
    public void probe(int x, int y) {
        probeX = x;
        probeY = y;
    }

    /** Repère des poignées : 0 global, 1 local. */
    public int space() {
        return prefs.space;
    }

    /** Fait défiler les faces de l'onglet UV et règle la face active des cubes choisis (UV par face). */
    public void uvFace(int index) {
        side.pickFace(index);
    }

    public void uvFaceMode(boolean faces) {
        side.faceMode(faces);
    }

    public void uvFaceAdjust(int du, int dv, int dw, int dh, int turns) {
        side.faceAdjust(du, dv, dw, dh, turns);
    }

    public void uvFaceToggle() {
        side.faceToggle();
    }

    public AtelierDoc doc() {
        return doc;
    }

    public AtelierView.Camera camera() {
        return camera;
    }

    public AtelierPaint paint() {
        return paint;
    }

    public AtelierPreview preview() {
        return preview;
    }

    public AtelierAnim anim() {
        return anim;
    }

    public AtelierMesh mesh() {
        return mesh;
    }

    public String status() {
        return status;
    }

    public int tool() {
        return tool;
    }

    public void tool(int value) {
        tool = value;
    }

    public void wire(boolean value) {
        wire = value;
    }

    public void help(boolean value) {
        over.help = value;
    }

    public void tab(int value) {
        if (tab == AtelierFx.TAB && value != AtelierFx.TAB) {
            com.arcadia.dungeon.client.fx.FxPreview.stop();
        }
        tab = Math.max(0, Math.min(AtelierFx.TAB, value));
        editing = -1;
        over.closeMenus();
        if (value != 2 && anim.entityShown()) {
            anim.entity(false);
        }
    }

    Font font() {
        return this.font;
    }

    /** Titre du panneau d'un emplacement (en Peinture avec l'éditeur d'image : Calques, Réglages). */
    String screenTitle(int slot) {
        return (tab == 1 && self().image.on ? AtelierImageDraw.title(self(), slot, PANELS[tab][slot])
                : tr(PANELS[tab][slot])).getString();
    }

    Component tr(String key) {
        return Component.translatable(K + key);
    }

    String t(String key) {
        return tr(key).getString();
    }

    /**
     * Libellé d'une action (menus, palette, écran des raccourcis). « search » cherche dans l'arbre de ce modèle : la
     * clé {@code search} seule (« Rechercher un modèle ») est celle de la liste des modèles.
     */
    String actionLabel(String id) {
        return t("search".equals(id) ? "search_tree" : id);
    }

    int mouseX() {
        return mouseX;
    }

    int mouseY() {
        return mouseY;
    }

    void hot(int x, int y, int w, int h, String name, Runnable action) {
        ui.hot(x, y, w, h, name, action, null, "");
    }

    void hot(int x, int y, int w, int h, String name, Runnable action, String tip, String key) {
        ui.hot(x, y, w, h, name, action, tip, key);
    }

    float hover(String name, int x, int y, int w, int h) {
        return ui.hover(name, x, y, w, h);
    }

    int button(GuiGraphics g, int x, int y, Component label, boolean on, Runnable action) {
        return ui.button(g, x, y, label, on, action);
    }

    void flowStart(int left, int y, int right) {
        ui.flowStart(left, y, right);
    }

    int flowX() {
        return ui.flowX();
    }

    void flow(GuiGraphics g, int gap, Component label, boolean on, Runnable action) {
        ui.flow(g, gap, label, on, action);
    }

    void flowIcon(GuiGraphics g, int gap, int icon, Component label, boolean on, Runnable action) {
        ui.flowIcon(g, gap, icon, label, on, action);
    }

    /** Message : gardé dans la barre d'état et montré en notification. */
    void status(String text, int color) {
        status = text;
        statusColor = color;
        statusAt = ticks;
        if (over != null) {
            over.toast(text, color);
        }
    }

    void say(String key, int color, Object... args) {
        status(Component.translatable(K + "status." + key, args).getString(), color);
    }

    void popup(String key, List<String> items, Consumer<String> pick) {
        over.popup(t(key), items, pick);
    }

    void contextMenu(List<AtelierUi.Item> items) {
        over.context(items, mouseX, mouseY);
    }

    /** Réglages d'interface par défaut (panneaux, échelle, touches) : l'auto-test repart d'un état connu. */
    public static void resetPrefs() {
        AtelierPrefs.reset();
    }

    /** Échelle d'interface voulue dans les réglages (0 : automatique). */
    public static int scalePref() {
        return AtelierPrefs.get().scale;
    }

    /**
     * Attend les écritures en file puis oublie les réglages en mémoire : ils seront relus du disque à la prochaine
     * ouverture (auto-test : fichier de réglages abîmé exprès).
     */
    public static void reloadPrefs() {
        AtelierPrefs.forget();
    }

    /** Échelle d'interface des réglages : 0 automatique (selon la fenêtre), sinon l'échelle voulue. */
    public static void scalePref(int scale) {
        AtelierPrefs.get().scale = Math.max(0, Math.min(8, scale));
    }

    // Opérations publiques (auto-test) : voir AtelierActions.

    public void nudge(int mode, double dx, double dy, double dz) {
        act.nudge(mode, dx, dy, dz);
    }

    public void addCube() {
        act.addCube();
    }

    public void addBone() {
        act.addBone();
    }

    public void delete() {
        act.delete();
    }

    public boolean rename(String name) {
        return act.rename(name);
    }

    public boolean reparent(Sel what, String parent) {
        return act.reparent(what, parent);
    }

    public void undo() {
        if (!(tab == AtelierFx.TAB && self().fx.run("undo"))) {
            act.undo();
        }
    }

    public void redo() {
        if (!(tab == AtelierFx.TAB && self().fx.run("redo"))) {
            act.redo();
        }
    }

    public void selectAll() {
        act.selectAll();
    }

    public void hideSelected() {
        act.hideSelected();
    }

    public void paintPixel(int x, int y) {
        side.stroke.paintPixel(x, y);
    }

    public boolean paintAt(double mx, double my) {
        return view.paintAt(mx, my);
    }

    public void playPreview(boolean on, int which) {
        act.playPreview(on, which);
    }

    public String importFile(String name) {
        return act.importFile(name);
    }

    public void export() {
        act.export();
    }

    public void publish() {
        act.publish();
    }

    public void resetDefault() {
        act.resetDefault();
    }

    /** Restaure une version de l'historique du serveur (nom rendu par {@code ModelHistoryList}). */
    public void restoreVersion(String stamp) {
        act.restore(stamp);
    }

    /** Exécute une action de l'Atelier par son identifiant (celles des menus et des raccourcis) ; faux si inconnue. */
    public boolean run(String action) {
        return act.run(action);
    }

    /** Cadre la sélection, ou tout le modèle si rien n'est choisi. */
    public void frame() {
        view.frame();
    }

    /** Vue sans poignées ni arêtes de sélection, le temps d'une capture pilotée. */
    public void bare(boolean on) {
        view.bare = on;
    }

    /** Comme {@link #frame()}, sans transition. */
    public void frameNow() {
        view.frameNow();
    }

    public int tab() {
        return tab;
    }
}
