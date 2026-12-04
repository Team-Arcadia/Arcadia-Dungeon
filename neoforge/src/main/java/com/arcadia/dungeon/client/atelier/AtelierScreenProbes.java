package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;

import java.util.ArrayList;
import java.util.List;

/**
 * Repères et états de l'Atelier lus par l'auto-test et les outils MCP : milieu des boutons et des rangées de la
 * dernière image, fenêtres ouvertes, raccourcis, onglets. Rien ici ne dessine ni ne modifie le modèle.
 */
abstract class AtelierScreenProbes extends AtelierScreenState {

    /** Dépliage UV à la main (Édition agrandie) et éditeur d'image (Peinture agrandie). */
    final AtelierUvTools uvt;
    final AtelierImage image;
    /** Mode Effets (onglet 3) : créateur d'effets en données. */
    final AtelierFx fx;

    AtelierScreenProbes(AtelierDoc doc) {
        super(doc);
        uvt = new AtelierUvTools((AtelierScreen) this);
        image = new AtelierImage((AtelierScreen) this);
        fx = new AtelierFx((AtelierScreen) this);
    }

    public AtelierFx fx() {
        return fx;
    }

    public AtelierUvTools uvTools() {
        return uvt;
    }

    public AtelierImage image() {
        return image;
    }

    /** Lance une action de l'Atelier par son identifiant (MCP, auto-test) ; faux si elle n'existe pas. */
    public boolean runAction(String id) {
        return act.run(id);
    }

    /** Zoom de la planche agrandie du mode en cours ({@code z} ≤ 0 : tout voir), centré sur un pixel. */
    public void zoomCanvas(float z, int cx, int cy) {
        AtelierImageActions.canvas((AtelierScreen) this).zoomTo(z, cx, cy);
    }

    /** Zoom effectif de la planche agrandie du mode en cours (pixels d'écran par pixel de texture). */
    public float canvasZoom() {
        return AtelierImageActions.canvas((AtelierScreen) this).scale();
    }

    /** Pixel de texture visé dans la vue 3D à ce point de l'écran, ou {@code null}. */
    public int[] texelAt(double mx, double my) {
        AtelierMesh.Hit hit = view.pick(mx, my);
        return hit == null ? null : side.stroke.texel(hit);
    }

    /** Recentre la caméra sur le point du modèle visé à cet endroit de l'écran, à la distance {@code d} ; faux si rien. */
    public boolean aimAt(double mx, double my, float d) {
        AtelierMesh.Hit hit = view.pick(mx, my);
        if (hit == null) {
            return false;
        }
        org.joml.Vector3f o = new org.joml.Vector3f(), dir = new org.joml.Vector3f();
        camera.ray(mx, my, o, dir);
        camera.tx = (o.x + dir.x * hit.t()) / 16;
        camera.ty = (o.y + dir.y * hit.t()) / 16;
        camera.tz = (o.z + dir.z * hit.t()) / 16;
        cameraDistance(d);
        return true;
    }

    /** Planche du panneau du bas à gauche : {@code x, y, zoom}, ou {@code null} si elle est repliée. */
    public float[] plankBox() {
        return side.plankBox();
    }

    /** Un cran de molette vers l'avant sur la planche, à ce point de l'écran. */
    public void plankZoom(double mx, double my) {
        side.plankScrolled(mx, my, 1);
    }

    /** Coin du pixel (0, 0) de la planche agrandie à l'écran et son zoom : {@code x, y, zoom}. */
    public float[] canvasBox() {
        return AtelierImageActions.canvas((AtelierScreen) this).box();
    }

    /** Distance de la caméra 3D (en blocs) ; la change si {@code d} ≥ 0 (bornée). */
    public float cameraDistance(float d) {
        if (d >= 0) {
            camera.dist = Math.max(AtelierView.Camera.MIN_DIST, Math.min(40, d));
        }
        return camera.dist;
    }

    // Repères d'écran de la dernière image, pour que l'auto-test passe par les vrais clics, glisser et touches.

    /** Milieu d'un bouton (son libellé affiché) ou d'une zone nommée ({@code field:<champ>:<axe>}…), sinon {@code null}. */
    public int[] hotAt(String name) {
        for (AtelierWidgets.Hot hot : ui.hots) {
            if (hot.name().equals(name)) {
                return new int[] {hot.x() + hot.w() / 2, hot.y() + hot.h() / 2};
            }
        }
        return null;
    }

    /** Toutes les zones cliquables de la dernière image : {@code x, y, largeur, hauteur}. */
    public List<int[]> hotRects() {
        List<int[]> out = new ArrayList<>();
        for (AtelierWidgets.Hot hot : ui.hots) {
            if (hot.name().startsWith("split:")) {
                // Les séparateurs chevauchent exprès deux panneaux.
                continue;
            }
            out.add(new int[] {hot.x(), hot.y(), hot.w(), hot.h()});
        }
        return out;
    }

    public int[] rowAt(Sel sel) {
        return tree.rowAt(sel);
    }

    /** Vrai si un menu (barre de menus ou menu contextuel) est ouvert. */
    public boolean menuOpen() {
        return over.menuOpen();
    }

    public void closeMenus() {
        over.closeMenus();
    }

    /** Vrai si l'emplacement de Structure montre bien l'arbre (ni replié, ni remplacé par « Réglages »). */
    public boolean treeLive() {
        return tree.live();
    }

    public boolean popupOpen() {
        return over.popupOpen();
    }

    public List<String> popupItems() {
        return over.popupItems();
    }

    public int[] popupItemAt(String item) {
        return over.popupItemAt(item);
    }

    public int[] menuFor(String label) {
        return over.menuFor(label);
    }

    public int[] menuItemAt(String label) {
        return over.menuItemAt(label);
    }

    public float[] gizmoPoint(int axis, double units) {
        return view.gizmoPoint(axis, units);
    }

    public double handleLength() {
        return view.handle();
    }

    /** Rectangle de la vue 3D : {@code x, y, largeur, hauteur}. */
    public int[] viewRect() {
        return new int[] {vx, vy, vw, vh};
    }

    public int treeWidth() {
        return pw[0];
    }

    public boolean confirmOpen() {
        return over.confirmOpen();
    }

    /** Vrai d'un envoi au serveur lancé jusqu'à sa réponse, encodage de la texture (hors du fil de rendu) compris. */
    public boolean publishing() {
        return act.publishing();
    }

    /** Répond à la fenêtre de confirmation ouverte. */
    public void confirm(boolean yes) {
        over.answer(yes);
    }

    public void palette(boolean open) {
        over.palette(open);
    }

    public boolean paletteOpen() {
        return over.paletteOpen();
    }

    /** Identifiants des actions proposées par la palette de commandes, dans l'ordre affiché. */
    public List<String> paletteResults() {
        return over.paletteResults();
    }

    /** Réassigne une action ; faux si elle n'existe pas. */
    public boolean rebind(String id, int key, int mods) {
        if (AtelierKeys.def(id) == null) {
            return false;
        }
        AtelierKeys.bind(id, key, mods);
        return true;
    }

    public String keyLabel(String id) {
        return AtelierKeys.label(id);
    }

    public boolean wire() {
        return wire;
    }

    public boolean panelFolded(int index) {
        String id = dock.idOf(index);
        return id != null && dock.current().isFolded(id);
    }

    /** Disposition des panneaux (auto-test, MCP). */
    public AtelierDock dock() {
        return dock;
    }

    /** Rectangle d'un panneau montré du mode ({@code x, y, w, h}), ou {@code null}. */
    public int[] panelRect(String id) {
        int slot = dock.slotOf(id);
        return slot < 0 || dock.hidden[slot] ? null : new int[] {px[slot], py[slot], pw[slot], ph[slot]};
    }

    /** Rectangles des vues de la vue scindée. */
    public List<int[]> viewRects() {
        List<int[]> out = new ArrayList<>();
        for (int i = 0; i < views.count(); i++) {
            out.add(views.rect(i));
        }
        return out;
    }

    public int activeView() {
        return views.active;
    }

    /** Mode d'une vue de la vue scindée ; chaîne vide si l'indice n'est pas une des quatre vues. */
    public String viewModeOf(int slot) {
        return views.mode(slot);
    }

    /**
     * Milieu du carré d'ancrage proposé pour {@code target} (panneau ancré, « view » ou « root ») et {@code zone}
     * pendant qu'on tire {@code panel}, ou {@code null} : là où lâcher l'en-tête pour obtenir cet ancrage.
     */
    public int[] dropPoint(String panel, String target, String zone) {
        int[] at;
        if (target.equals("root")) {
            at = new int[] {2, bodyTop + 2};
        } else if (target.equals("view")) {
            int[] v = dock.frame.view();
            at = new int[] {v[0] + v[2] / 2, v[1] + v[3] / 2};
        } else {
            var st = dock.stackOf(target);
            if (st == null) {
                return null;
            }
            at = new int[] {st.x() + st.w() / 2, st.y() + st.h() / 2};
        }
        for (AtelierDockUi.Target t : dockUi.targets(at[0], at[1], panel)) {
            boolean same = t.id().equals(target) || !target.equals("root") && !target.equals("view")
                    && dock.current().stackmates(target).contains(t.id());
            if (same && t.zone().name().equalsIgnoreCase(zone)) {
                return new int[] {t.square()[0] + t.square()[2] / 2, t.square()[1] + t.square()[3] / 2};
            }
        }
        return null;
    }

    /** Donne la main à une vue de la vue scindée. */
    public void activateView(int slot) {
        views.activate(slot);
    }

    public boolean undoListOpen() {
        return over.undoListOpen();
    }

    /** Milieu de la rangée d'une action dans l'écran des raccourcis (défile jusqu'à elle), ou {@code null}. */
    public int[] keysRowAt(String id) {
        List<AtelierKeys.Def> defs = AtelierKeys.defs();
        int[] b = over.keysBox();
        for (int i = 0; over.keysOn && i < defs.size(); i++) {
            if (defs.get(i).id().equals(id)) {
                if (i < over.keysScroll || i >= over.keysScroll + b[4]) {
                    over.keysScroll = Math.max(0, Math.min(i, defs.size() - b[4]));
                }
                return new int[] {b[0] + b[2] / 2, b[1] + 22 + (i - over.keysScroll) * AtelierTheme.ROW + AtelierTheme.ROW / 2};
            }
        }
        return null;
    }

    /** Milieu d'une rangée de la liste d'historique ouverte (0 : l'étape la plus récente), ou {@code null}. */
    public int[] undoRowAt(int line) {
        int[] b = over.undoBox();
        return over.undoListOpen() && line >= 0 && line < Math.min(b[4], over.undoCount())
                ? new int[] {b[0] + b[2] / 2, b[1] + 22 + line * AtelierTheme.ROW + AtelierTheme.ROW / 2} : null;
    }

    /** Modèles ouverts en onglets, dans l'ordre de la barre. */
    public List<String> openTabs() {
        List<String> out = new ArrayList<>();
        for (AtelierDoc open : AtelierTabs.open()) {
            out.add(open.id);
        }
        return out;
    }
}
