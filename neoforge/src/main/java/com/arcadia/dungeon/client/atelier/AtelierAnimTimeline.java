package com.arcadia.dungeon.client.atelier;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Ligne de temps de l'onglet « Animer », dans un dock de hauteur variable :
 * <pre>
 * ┌ barre de lecture : Clés|Courbes · début ◂ ▶ ▸ fin · boucle · vitesse · durée · fin du clip ·· zoom − tout + ┐
 * │ filtre ⌕   │ règle : graduations, repères ▾, boucle ━, tête de lecture avec son tick          │ biblio-  │
 * │ ▾ Événements│ Effets ▭▭ ▭   Sons ▭▭▭   Secousse ▭  (sous-pistes quand les blocs se chevauchent)│ thèque   │
 * │ ▾ os       │ ◆   ◆  (résumé)  puis Rot/Pos/Éch dépliés à la demande, ou les courbes de l'os       │ Effets / │
 * └────────────┴──────────────────────────────────────────────────────────────────────────────────┴ Sons ────┘
 * </pre>
 * Cette classe tient la géométrie (zoom, premier tick montré, colonnes) et l'ordre du dessin ; chaque bande a sa
 * classe : {@link AtelierAnimTransport} (barre et règle), {@link AtelierAnimEventTrack} (événements),
 * {@link AtelierAnimRows} (pistes d'os), {@link AtelierAnimCurvesView} (courbes), {@link AtelierAnimLibrary}.
 */
public final class AtelierAnimTimeline {

    static final int HEAD = 18, RULER = 14, LINE = AtelierTheme.ROW, LANE = 11;
    static final float MAX_PER_TICK = 48;

    final AtelierAnimClip ed;
    final AtelierAnimPose poses;
    final AtelierAnimTransport transport;
    final AtelierAnimEventTrack track;
    final AtelierAnimRows rows;
    final AtelierAnimCurvesView curvesView;
    final AtelierAnimLibrary library;
    int x, y, w = 400, h = AtelierAnim.DOCK;
    /** Zoom (1 : tout le clip dans la largeur) et premier tick montré. */
    float zoom = 1, start;
    /** Saisie en cours dans la ligne de temps : 0 aucune, 1 recherche de la bibliothèque, 2 filtre des pistes. */
    int typing;

    AtelierAnimTimeline(AtelierAnimClip ed, AtelierAnimPose poses) {
        this.ed = ed;
        this.poses = poses;
        this.transport = new AtelierAnimTransport(this);
        this.track = new AtelierAnimEventTrack(this);
        this.rows = new AtelierAnimRows(this);
        this.curvesView = new AtelierAnimCurvesView(this);
        this.library = new AtelierAnimLibrary(this);
    }

    Font font() {
        return ed.screen.font();
    }

    // ---------------------------------------------------------------- géométrie

    boolean inside(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** Largeur de la colonne des en-têtes de piste : réduite quand le dock est étroit. */
    int labels() {
        return w < 360 ? 74 : 100;
    }

    /** Bord gauche de la zone des pistes. */
    int left() {
        return x + labels();
    }

    /** Bord droit (exclu) de la zone des pistes, avant la bibliothèque. */
    int right() {
        return x + w - 1 - library.width();
    }

    int ruler() {
        return y + HEAD;
    }

    int body() {
        return ruler() + RULER;
    }

    int bottom() {
        return y + h - 1;
    }

    /** Haut des pistes d'os (ou des courbes), sous la section des événements. */
    int bonesTop() {
        return body() + track.height() + 1;
    }

    float perTick() {
        return Math.min(MAX_PER_TICK, Math.max(0.05f, (right() - left() - 10) * zoom / Math.max(1, ed.clip.length)));
    }

    /** Ticks montrés dans la largeur des pistes. */
    float visible() {
        return (right() - left() - 10) / perTick();
    }

    int tickX(float tick) {
        return left() + 5 + Math.round((tick - start) * perTick());
    }

    float tickAtExact(double mx) {
        return (float) ((mx - left() - 5) / perTick() + start);
    }

    int tickAt(double mx) {
        return Math.max(0, Math.min(ed.clip.length, Math.round(tickAtExact(mx))));
    }

    /** Vrai si le point est dans la zone des pistes (règle comprise). */
    boolean inTracks(double mx, double my) {
        return mx >= left() && mx < right() && my >= ruler() && my < bottom();
    }

    // ---------------------------------------------------------------- zoom, défilement dans le temps

    /** Zoom et premier tick ramenés dans les bornes : jamais au-delà du clip, ni plus serré que 48 px par tick. */
    void clampView() {
        float most = Math.max(1, MAX_PER_TICK * Math.max(1, ed.clip.length) / Math.max(1, right() - left() - 10));
        zoom = Math.max(1, Math.min(most, zoom));
        start = Math.max(0, Math.min(start, ed.clip.length - visible()));
        if (zoom <= 1.0001f) {
            start = 0;
        }
    }

    /** Zoom par un facteur, le tick sous {@code mx} restant sous le curseur. */
    public void zoomAt(double mx, float factor) {
        float tick = tickAtExact(mx);
        zoom *= factor;
        clampView();
        start = tick - (float) ((mx - left() - 5) / perTick());
        clampView();
    }

    /** « Tout voir » : le clip entier dans la largeur. */
    public void fit() {
        zoom = 1;
        start = 0;
    }

    public float zoom() {
        return zoom;
    }

    public float firstTick() {
        return start;
    }

    /** Glisse la fenêtre de temps de {@code pixels} (panoramique). */
    void pan(double pixels) {
        start -= (float) (pixels / perTick());
        clampView();
    }

    /** Pendant la lecture, la fenêtre suit la tête de lecture quand elle sort à droite ou à gauche. */
    private void follow() {
        if (zoom > 1.0001f && ed.playing && (ed.playhead > start + visible() || ed.playhead < start)) {
            start = ed.playhead - visible() * 0.1f;
            clampView();
        }
    }

    // ---------------------------------------------------------------- dessin

    void draw(GuiGraphics g, int x, int y, int w, int h) {
        this.x = x;
        this.y = y;
        this.w = w;
        this.h = h;
        clampView();
        follow();
        ed.events.prune();
        track.layout();
        AtelierUi.glass(g, x, y, w, h);
        g.fill(x + 1, y + 1, x + w - 1, ruler(), AtelierTheme.HEADER);
        transport.bar(g);
        int lab = left(), ry = ruler();
        g.fill(x + 1, ry, lab, bottom(), AtelierTheme.HEADER);
        // Pistes : règle, événements, os ou courbes, repères et tête de lecture, coupés à la zone des pistes.
        g.enableScissor(lab, ry, right(), bottom());
        transport.rulerBack(g);
        track.content(g);
        if (ed.curves) {
            curvesView.content(g);
        } else {
            rows.content(g);
        }
        transport.rulerFront(g);
        int[] rect = ed.screen.anim.input.track.rect();
        if (rect != null) {
            g.fill(rect[0], rect[1], rect[2], rect[3], AtelierTheme.ARCANE_SOFT);
            g.renderOutline(rect[0], rect[1], rect[2] - rect[0], rect[3] - rect[1], AtelierTheme.ARCANE_EDGE);
        }
        g.disableScissor();
        // En-têtes : coin du filtre, noms des pistes, coupés à leur colonne.
        g.enableScissor(x + 1, ry, lab, bottom());
        transport.corner(g);
        track.labels(g);
        if (ed.curves) {
            curvesView.labels(g);
        } else {
            rows.labels(g);
        }
        g.disableScissor();
        g.fill(lab - 1, ry, lab, bottom(), AtelierTheme.SEPARATOR);
        g.fill(x + 1, body() - 1, right(), body(), AtelierTheme.SEPARATOR);
        g.fill(x + 1, bonesTop() - 1, right(), bonesTop(), AtelierTheme.EDGE_BOTTOM);
        library.draw(g);
        library.ghost(g);
    }

    // ---------------------------------------------------------------- points de l'auto-test

    /** Point d'écran d'une clé de l'os sélectionné sur sa piste (auto-test), ou {@code null}. */
    int[] keyPoint(int tick) {
        int y = rows.yOf(ed.bone);
        return y < 0 || ed.curves ? null : new int[] {tickX(tick), y + LINE / 2};
    }

    int[] rulerPoint(int tick) {
        return new int[] {tickX(tick), ruler() + 7};
    }

    /** Rangées d'os montrées (os, puis canaux dépliés en {@code os#groupe}) ; auto-test. */
    public java.util.List<String> rowNames() {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (AtelierAnimRows.Row r : rows.rows()) {
            out.add(r.group() < 0 ? r.bone() : r.bone() + "#" + r.group());
        }
        return out;
    }

    /** Déplie (ou replie) les canaux Rot/Pos/Éch d'un os ; auto-test. */
    public void channels(String bone, boolean open) {
        rows.channels(bone, open);
    }
}
