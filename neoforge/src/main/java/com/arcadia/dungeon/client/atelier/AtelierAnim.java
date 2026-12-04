package com.arcadia.dungeon.client.atelier;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.GuiGraphics;

import java.util.List;

/**
 * Onglet « Animer » de l'Atelier : une ligne de temps en bas de la vue (barre de lecture, règle, section des
 * événements, pistes d'os ou courbes, bibliothèque d'effets et de sons), la liste des états du modèle (joué par le
 * code, ou par un clip), la pose dans la vue 3D par rotation d'os et par poignées de cinématique inverse. Chaque geste
 * pose des clés à la tête de lecture (clé automatique) et vaut une étape d'annulation. Le résultat est un clip en
 * données ({@link com.arcadia.dungeon.core.anim.AnimClip}) : publié, il remplace l'animation codée de son état chez
 * tous les joueurs ; retiré, le code reprend.
 *
 * <p>Cette classe est la façade appelée par l'écran ; les accès de l'auto-test et du MCP sont dans
 * {@link AtelierAnimAccess}. Le travail est réparti entre {@link AtelierAnimClip} (état et édition du clip),
 * {@link AtelierAnimPose} (poses, cinématique inverse, vue 3D), {@link AtelierAnimPanels} (barre d'outils, panneaux,
 * menus), {@link AtelierAnimTimeline} (ligne de temps), {@link AtelierAnimEvents} (événements) et
 * {@link AtelierAnimInput} (souris, clavier, raccourcis).
 */
public final class AtelierAnim extends AtelierAnimAccess {

    /** Hauteur par défaut du dock de la ligne de temps ; l'utilisateur la change par le séparateur. */
    static final int DOCK = 150;

    /** Actions à raccourci de l'onglet Animer (réassignables) ; exécutées par {@link #run(String)}. */
    static final List<AtelierKeys.Def> KEYS = AtelierAnimInput.KEYS;

    AtelierAnim(AtelierScreen screen, AtelierDoc doc, AtelierPreview preview) {
        super(screen, doc, preview);
    }

    // ---------------------------------------------------------------- vie de l'écran

    /** Brouillons des clips : écrits à la fermeture et régulièrement, relus à l'ouverture. */
    void saveWork() {
        ed.files.saveWork();
    }

    void close() {
        ed.close();
    }

    void advance() {
        ed.advance();
    }

    // ---------------------------------------------------------------- vue 3D

    AtelierMesh mesh(AtelierMesh rest) {
        return poses.mesh(rest);
    }

    /** Passe 3D : le modèle posé (l'entité vivante est dessinée par l'écran quand l'aperçu est actif). */
    void renderView(GuiGraphics g, PoseStack pose, AtelierMesh rest) {
        poses.renderView(g, pose, rest);
    }

    /** Par-dessus la vue : pelures d'oignon, poignées, poignées de cinématique inverse, dépôt d'un événement. */
    void overlay(GuiGraphics g, AtelierMesh rest, AtelierView.Camera camera, double handle) {
        poses.overlay(g, rest, camera, handle);
    }

    /** Point d'écran d'une poignée d'axe de l'os sélectionné (auto-test). */
    public float[] axisPoint(AtelierView.Camera camera, int axis, double handle) {
        return poses.axisPoint(camera, axis, handle);
    }

    // ---------------------------------------------------------------- panneaux, menus

    /** Outils du mode Animation, dans la barre d'outils de l'écran ; le reste est dans les menus. */
    void toolbar(GuiGraphics g) {
        panels.toolbar(g);
    }

    /** Menu « Animation » : clip de l'état (cuisson du code, fichiers, publication) et aides de la vue. */
    List<AtelierUi.Item> menuAnimation() {
        return panels.menuAnimation();
    }

    /** Menu « Clip » : couches (mode, poids, masque) puis événements (son, effet, secousse). */
    List<AtelierUi.Item> menuClip() {
        return panels.menuClip();
    }

    /** Menu « Image clé » : clé au temps courant, poses (copier, coller, miroir, bibliothèque). */
    List<AtelierUi.Item> menuKeyframe() {
        return panels.menuKeyframe();
    }

    /** Hauteur voulue du panneau Animations (en-tête compris). */
    int statesHeight() {
        return panels.statesHeight();
    }

    /** Panneau Animations : les états du modèle, chacun avec sa source (code, clip, brouillon). */
    void states(GuiGraphics g, int x, int y, int w, int h) {
        panels.states(g, x, y, w, h);
    }

    /** Panneau Image clé, ou panneau de l'événement choisi sur la ligne de temps. */
    void keyPanel(GuiGraphics g, int x, int y, int w, int h) {
        if (!ed.events.panel(g, x, y, w, h)) {
            panels.keyPanel(g, x, y, w, h);
        }
    }

    // ---------------------------------------------------------------- ligne de temps

    /** Ligne de temps dans un dock de hauteur {@code h} (redimensionnable par l'utilisateur). */
    void dock(GuiGraphics g, int x, int y, int w, int h) {
        timeline.draw(g, x, y, w, h);
    }

    /** Point d'écran d'une clé de l'os sélectionné dans la feuille (auto-test), ou {@code null}. */
    public int[] keyPoint(int tick) {
        return timeline.keyPoint(tick);
    }

    public int[] rulerPoint(int tick) {
        return timeline.rulerPoint(tick);
    }

    /**
     * Point d'écran, dans la vue courbes, de la poignée de Bézier gauche (0) ou droite (1) de la clé choisie à ce
     * tick (auto-test) ; {@code null} hors de la vue courbes, sans clé choisie en interpolation courbe à ce tick, ou
     * sans clé voisine de ce côté.
     */
    public int[] bezierHandlePoint(int tick, int side) {
        return timeline.curvesView.handlePoint(tick, side);
    }

    // ---------------------------------------------------------------- souris, clavier

    /** Clic dans la ligne de temps ou dans la vue (os, poignée d'axe, poignée IK). Vrai si le clic est pris. */
    boolean click(double mx, double my, int button, AtelierMesh rest, AtelierView.Camera camera, double handle,
                  boolean inView) {
        return input.click(mx, my, button, rest, camera, handle, inView);
    }

    /** Clic du milieu dans la ligne de temps : panoramique. Vrai si le clic est pris. */
    boolean middle(double mx, double my) {
        return input.track.middle(mx, my);
    }

    boolean dragged(double mx, double my, AtelierView.Camera camera) {
        return input.dragged(mx, my, camera);
    }

    boolean released() {
        return input.released();
    }

    /** Clic droit : ouvre un menu contextuel (ligne de temps, liste des états) et rend vrai, sinon faux. */
    boolean contextClick(double mx, double my) {
        return input.contextClick(mx, my);
    }

    /** Molette sur la ligne de temps : défile, Ctrl zoome au curseur, Maj défile dans le temps. */
    boolean scrolled(double mx, double my, double delta) {
        return input.track.scrolled(mx, my, delta);
    }

    /** Exécute une action de {@link #KEYS} ; faux si l'identifiant n'est pas le sien. */
    boolean run(String id) {
        return input.run(id);
    }

    /** Touches fixes de l'onglet (hors actions réassignables de {@link #KEYS}) ; vrai si la touche est prise. */
    boolean keyPressed(int key) {
        return input.keyPressed(key);
    }

    /** Recherche de la bibliothèque ouverte : elle prend toutes les touches (Échap, Entrée, flèches, effacer). */
    boolean searchKey(int key) {
        return timeline.library.searchKey(key);
    }

    /** Caractère tapé dans la recherche de la bibliothèque ; faux si elle n'est pas ouverte. */
    boolean typed(char c) {
        return timeline.library.typed(c);
    }
}
