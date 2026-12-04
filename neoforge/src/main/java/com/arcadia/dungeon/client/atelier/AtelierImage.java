package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.image.Blend;
import com.arcadia.dungeon.core.image.ImageOps;
import com.arcadia.dungeon.core.image.Layer;
import com.arcadia.dungeon.core.image.Layers;
import com.arcadia.dungeon.core.image.Mask;
import com.arcadia.dungeon.core.image.Region;

import java.util.ArrayList;
import java.util.List;

/**
 * Éditeur d'image de l'Atelier (mode Peinture, vue agrandie) : la texture en grand avec ses calques, sa sélection et
 * ses outils ; la vue 3D devient un aperçu réduit mis à jour en direct. Chaque geste est une étape d'annulation ;
 * l'image du modèle reste la composition des calques, aplatie à la publication.
 */
public final class AtelierImage {

    public static final String[] TOOLS = {"brush", "pencil", "eraser", "fill", "gradient", "line", "rect", "ellipse",
            "pipette", "stamp", "select_rect", "select_ellipse", "lasso", "wand", "move"};
    public static final int BRUSH = 0, PENCIL = 1, ERASER = 2, FILL = 3, GRADIENT = 4, LINE = 5, RECT = 6, ELLIPSE = 7,
            PIPETTE = 8, STAMP = 9, SEL_RECT = 10, SEL_ELLIPSE = 11, LASSO = 12, WAND = 13, MOVE = 14;
    static final int DRAG = 91, PAN = 92;

    final AtelierScreen s;
    final AtelierDoc doc;
    public boolean on;
    public int tool = BRUSH;
    public int tolerance = 16;
    public boolean contiguous = true;
    public boolean showIslands = true;
    public boolean symmetryV;
    public int[] palette = AtelierPaint.PALETTE;
    final AtelierCanvas canvas = new AtelierCanvas();
    Mask mask;
    static Region clipboard;
    // Geste en cours.
    int startX, startY, lastX, lastY;
    final List<int[]> lasso = new ArrayList<>();
    private int[] base;
    private Region floating;
    private int stampSrcX = -1, stampSrcY = -1, stampDx, stampDy;
    private int[] stampFrom;
    private int selMode;
    /**
     * Outil du geste en cours, mémorisé à l'appui (-1 : aucun geste) : un raccourci qui change {@link #tool} pendant
     * le glisser ne vaut que pour le geste suivant.
     */
    private int held = -1;
    /** Image et calques du document au début du geste : s'ils ont été remplacés (annulation, import), le geste s'arrête. */
    private int[] heldPixels;
    private Layers heldLayers;
    /** Annulations faites au début du geste : Ctrl+Z en plein trait arrête le geste. */
    private int heldRestores;
    private boolean broken;
    /** Rectangle (bornes hautes exclues) de la forme ou du morceau posé au dernier mouvement, à remettre d'abord. */
    private int[] dirty;

    public final AtelierImageOps ops;

    AtelierImage(AtelierScreen screen) {
        this.s = screen;
        this.doc = screen.doc;
        this.ops = new AtelierImageOps(this);
    }

    public Mask mask() {
        if (mask == null || mask.width != doc.width() || mask.height != doc.height()) {
            mask = new Mask(doc.width(), doc.height());
        }
        return mask;
    }

    public Layers layers() {
        return AtelierLayers.ensure(doc);
    }

    /** Outil du geste en cours, ou l'outil choisi s'il n'y a pas de geste. */
    int gestureTool() {
        return held >= 0 ? held : tool;
    }

    /** Nom affiché d'un calque : les noms internes (fond, import) sont traduits, les autres montrés tels quels. */
    String layerLabel(String name) {
        return Layers.background(name) ? s.t("img.background")
                : Layers.IMPORTED.equals(name) ? s.t("img.layer_import") : name;
    }

    /** Une étape d'annulation de l'image, nommée. */
    void step(String label) {
        doc.label(s.t(label));
        doc.pushPaint();
        doc.label("");
    }

    int[] target() {
        return doc.paintTarget();
    }

    // ---------------------------------------------------------------- gestes de la souris

    boolean press(double mx, double my, int button, boolean shift, boolean alt, boolean ctrl) {
        if (!canvas.inside(mx, my)) {
            return false;
        }
        if (button == 2) {
            s.drag = PAN;
            return true;
        }
        int[] p = canvas.pixel(mx, my);
        if (button != 0 || p == null) {
            return true;
        }
        if (ctrl) {
            // Clic sur une île d'UV : son cube devient la sélection de l'arbre.
            s.uvt.pick(s.uvt.at(p[0] + 0.5, p[1] + 0.5), shift);
            return true;
        }
        startX = lastX = p[0];
        startY = lastY = p[1];
        selMode = shift ? Mask.ADD : alt ? Mask.SUBTRACT : Mask.REPLACE;
        held = tool;
        broken = false;
        dirty = null;
        if (begin(p, alt)) {
            heldPixels = doc.pixels();
            heldLayers = doc.layers;
            heldRestores = doc.restores();
            s.drag = DRAG;
        } else {
            held = -1;
        }
        return true;
    }

    /** Début du geste de l'outil {@link #held} ; faux si le clic suffit (pot, pipette, baguette, source du tampon). */
    private boolean begin(int[] p, boolean alt) {
        AtelierPaint paint = s.paint;
        int w = doc.width(), h = doc.height();
        switch (held) {
            case BRUSH, PENCIL, ERASER -> {
                if (alt) {
                    paint.pick(doc, p[0], p[1]);
                    return false;
                }
                step("img.tool." + TOOLS[held]);
                withPaint(() -> stamp(p[0], p[1]));
            }
            case FILL -> {
                step("img.tool.fill");
                ImageOps.fill(target(), w, h, mask(), p[0], p[1], paint.color, tolerance, AtelierLayers.alphaLock(doc));
                AtelierLayers.whole(doc);
                return false;
            }
            case PIPETTE -> {
                paint.pick(doc, p[0], p[1]);
                return false;
            }
            case STAMP -> {
                if (alt) {
                    stampSrcX = p[0];
                    stampSrcY = p[1];
                    return false;
                }
                if (stampSrcX < 0) {
                    s.say("img.stamp_source", AtelierTheme.TEXT_DIM);
                    return false;
                }
                step("img.tool.stamp");
                stampDx = stampSrcX - p[0];
                stampDy = stampSrcY - p[1];
                stampFrom = target().clone();
                stampAt(p[0], p[1]);
            }
            case WAND -> {
                mask().wand(doc.pixels(), p[0], p[1], tolerance, contiguous, selMode);
                return false;
            }
            case MOVE -> {
                step("img.tool.move");
                int[] t = target();
                Mask m = mask().empty() ? null : mask();
                floating = Region.copy(t, w, h, m);
                // L'image sans le morceau sert de fond au glisser ; rien ne change tant que la souris n'a pas bougé.
                base = t.clone();
                if (!alt) {
                    Region.clear(base, w, h, m);
                }
                dirty = new int[] {floating.x(), floating.y(), floating.x() + floating.w(), floating.y() + floating.h()};
            }
            case LASSO -> {
                lasso.clear();
                lasso.add(p);
            }
            case GRADIENT, LINE, RECT, ELLIPSE -> {
                step("img.tool." + TOOLS[held]);
                base = target().clone();
            }
            default -> {
            }
        }
        return true;
    }

    /**
     * Vrai si le geste ne peut plus continuer : l'image ou les calques du document ont été remplacés depuis l'appui
     * (annuler ou rétablir en plein trait, import, nouvelle taille, autre commande). Le geste est alors abandonné
     * jusqu'au relâché : il ne peint pas dans l'état restauré.
     */
    private boolean interrupted() {
        if (!broken && (held < 0 || doc.pixels() != heldPixels || doc.layers != heldLayers
                || doc.restores() != heldRestores)) {
            broken = true;
            base = null;
            floating = null;
            stampFrom = null;
            dirty = null;
            lasso.clear();
        }
        return broken;
    }

    void drag(double mx, double my, double dx, double dy) {
        if (s.drag == PAN) {
            canvas.pan(dx, dy);
            return;
        }
        if (interrupted()) {
            return;
        }
        float[] b = canvas.box();
        int x = (int) Math.floor((mx - b[0]) / b[2]), y = (int) Math.floor((my - b[1]) / b[2]);
        switch (held) {
            case BRUSH, PENCIL, ERASER -> withPaint(() -> {
                lineStamps(lastX, lastY, x, y);
            });
            case STAMP -> {
                for (int[] q : AtelierImageOps.bresenham(lastX, lastY, x, y)) {
                    stampAt(q[0], q[1]);
                }
            }
            case MOVE -> {
                int[] t = target(), was = dirty;
                restore(t, was);
                Region at = floating.at(floating.x() + x - startX, floating.y() + y - startY);
                at.paste(t, doc.width(), doc.height(), AtelierLayers.alphaLock(doc));
                dirty = new int[] {at.x(), at.y(), at.x() + at.w(), at.y() + at.h()};
                refresh(was, dirty);
            }
            case LASSO -> {
                if (lasso.size() < Mask.MAX_POLYGON_POINTS && (x != lastX || y != lastY)) {
                    lasso.add(new int[] {x, y});
                }
            }
            case GRADIENT, LINE, RECT, ELLIPSE -> shape(x, y);
            default -> {
            }
        }
        lastX = x;
        lastY = y;
    }

    void release() {
        int tool = held;
        boolean stopped = interrupted();
        held = -1;
        Mask m = mask();
        switch (stopped ? -1 : tool) {
            case SEL_RECT -> m.rect(startX, startY, lastX, lastY, selMode);
            case SEL_ELLIPSE -> m.ellipse(startX, startY, lastX, lastY, selMode);
            case LASSO -> {
                int[] xs = new int[lasso.size()], ys = new int[lasso.size()];
                for (int i = 0; i < lasso.size(); i++) {
                    xs[i] = lasso.get(i)[0];
                    ys[i] = lasso.get(i)[1];
                }
                m.polygon(xs, ys, selMode);
            }
            case MOVE -> {
                if (floating != null && !m.empty()) {
                    // La sélection suit le morceau déplacé.
                    Mask moved = new Mask(m.width, m.height);
                    for (int y = 0; y < m.height; y++) {
                        for (int x = 0; x < m.width; x++) {
                            if (m.contains(x, y)) {
                                moved.rect(x + lastX - startX, y + lastY - startY, x + lastX - startX,
                                        y + lastY - startY, Mask.ADD);
                            }
                        }
                    }
                    mask = moved;
                }
            }
            default -> {
            }
        }
        lasso.clear();
        floating = null;
        base = null;
        stampFrom = null;
        dirty = null;
        heldPixels = null;
        heldLayers = null;
        broken = false;
        s.paint.mask = null;
    }

    /** Remet l'image d'avant le geste dans ce rectangle du calque (bornes hautes exclues). */
    private void restore(int[] t, int[] r) {
        if (r == null) {
            return;
        }
        int w = doc.width(), x0 = Math.max(0, r[0]), x1 = Math.min(w, r[2]);
        for (int y = Math.max(0, r[1]); y < Math.min(doc.height(), r[3]) && x1 > x0; y++) {
            System.arraycopy(base, y * w + x0, t, y * w + x0, x1 - x0);
        }
    }

    /** Recompose et renvoie à l'écran l'union de deux rectangles ({@code null} : aucun) : pas toute la texture. */
    private void refresh(int[] a, int[] b) {
        if (a == null && b == null) {
            return;
        }
        int[] r = a == null ? b : b == null ? a
                : new int[] {Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[2], b[2]), Math.max(a[3], b[3])};
        AtelierLayers.touch(doc, r[0], r[1], r[2], r[3]);
    }

    /** Rectangle couvert par des coups de pinceau entre deux coins, reflets compris. */
    private int[] strokeBox(int x0, int y0, int x1, int y1) {
        int size = held == PENCIL ? 1 : s.paint.size, lo = (size - 1) / 2, hi = size / 2;
        int[] r = {Math.min(x0, x1) - lo, Math.min(y0, y1) - lo, Math.max(x0, x1) + hi + 1, Math.max(y0, y1) + hi + 1};
        if (s.paint.mirror) {
            int a = doc.width() - r[2], b = doc.width() - r[0];
            r[0] = Math.min(r[0], a);
            r[2] = Math.max(r[2], b);
        }
        if (s.paint.radial > 1) {
            // Copies tournées : toute l'image peut changer.
            return new int[] {0, 0, doc.width(), doc.height()};
        }
        if (symmetryV) {
            int a = doc.height() - r[3], b = doc.height() - r[1];
            r[1] = Math.min(r[1], a);
            r[3] = Math.max(r[3], b);
        }
        return r;
    }

    /**
     * Ligne, rectangle, ellipse ou dégradé posés en direct sur l'image d'avant le geste. Seul le rectangle de la
     * forme précédente est remis, et seule l'union de l'ancienne et de la nouvelle forme est recomposée et renvoyée
     * à l'écran (le dégradé couvre la sélection, ou toute l'image sans sélection).
     */
    private void shape(int x, int y) {
        int[] t = target(), was = dirty;
        restore(t, was);
        int w = doc.width(), h = doc.height(), c = s.paint.color;
        boolean lock = AtelierLayers.alphaLock(doc);
        switch (held) {
            case GRADIENT -> {
                ImageOps.gradient(t, w, h, mask(), startX, startY, x, y, c, s.paint.secondary, lock);
                dirty = mask().bounds();
            }
            case ELLIPSE -> {
                ImageOps.ellipse(t, w, h, mask(), startX, startY, x, y, c, false, lock);
                dirty = new int[] {Math.min(startX, x), Math.min(startY, y), Math.max(startX, x) + 1,
                        Math.max(startY, y) + 1};
            }
            default -> {
                withPaint(() -> {
                    if (held == LINE) {
                        lineStamps(startX, startY, x, y);
                    } else {
                        s.paint.rect(doc, startX, startY, x, y);
                    }
                });
                dirty = strokeBox(startX, startY, x, y);
            }
        }
        refresh(was, dirty);
    }

    /** Peint avec le pinceau partagé, borné à la sélection le temps de l'appel seulement. */
    private void withPaint(Runnable r) {
        AtelierPaint p = s.paint;
        int was = p.tool, size = p.size;
        p.tool = held == ERASER ? AtelierPaint.ERASER : AtelierPaint.PENCIL;
        if (held == PENCIL) {
            p.size = 1;
        }
        p.mask = mask();
        try {
            r.run();
        } finally {
            p.tool = was;
            p.size = size;
            // La sélection ne borne que l'éditeur d'image : jamais laissée sur le pinceau de la vue 3D.
            p.mask = null;
        }
    }

    private void stamp(int x, int y) {
        s.paint.stamp(doc, x, y);
        if (symmetryV) {
            s.paint.stamp(doc, x, doc.height() - 1 - y);
        }
    }

    private void lineStamps(int x0, int y0, int x1, int y1) {
        for (int[] q : AtelierImageOps.bresenham(x0, y0, x1, y1)) {
            stamp(q[0], q[1]);
        }
    }

    private void stampAt(int x, int y) {
        int w = doc.width(), h = doc.height(), size = s.paint.size;
        int[] t = target();
        boolean lock = AtelierLayers.alphaLock(doc);
        for (int j = y - (size - 1) / 2; j <= y + size / 2; j++) {
            for (int i = x - (size - 1) / 2; i <= x + size / 2; i++) {
                int sx = i + stampDx, sy = j + stampDy;
                if (i >= 0 && j >= 0 && i < w && j < h && sx >= 0 && sy >= 0 && sx < w && sy < h && mask().allows(i, j)) {
                    ImageOps.put(t, j * w + i, stampFrom[sy * w + sx], lock);
                }
            }
        }
        AtelierLayers.touch(doc, x - size, y - size, x + size + 1, y + size + 1);
    }

    // ---------------------------------------------------------------- calques

    // Une commande refusée (pile pleine, dernier calque, rien dessous) ne pose pas d'étape d'annulation.

    public boolean layerAdd(int[] pixels, String name) {
        if (layers().size() >= Layers.MAX_LAYERS || pixels != null && pixels.length != doc.width() * doc.height()) {
            return false;
        }
        step("img.layer_add");
        boolean ok = layers().add(name == null ? s.t("img.layer") + " " + (layers().size() + 1) : name, pixels);
        AtelierLayers.whole(doc);
        return ok;
    }

    public boolean layerDelete() {
        if (layers().size() <= 1) {
            return false;
        }
        step("img.layer_delete");
        boolean ok = layers().remove(layers().active());
        AtelierLayers.whole(doc);
        return ok;
    }

    public boolean layerMove(int dir) {
        if (!layers().movable(layers().active(), layers().active() + dir)) {
            return false;
        }
        step("img.layer_move");
        boolean ok = layers().move(layers().active(), layers().active() + dir);
        AtelierLayers.whole(doc);
        return ok;
    }

    public boolean layerMerge() {
        if (layers().active() <= 0) {
            return false;
        }
        step("img.layer_merge");
        boolean ok = layers().mergeDown(layers().active());
        AtelierLayers.whole(doc);
        return ok;
    }

    /** Réglages du calque actif : mode de fusion, opacité, visibilité, verrou d'alpha. */
    public void layerSet(Blend blend, Float opacity, Boolean visible, Boolean alphaLock) {
        step("img.layer_set");
        Layer l = layers().current();
        if (blend != null) {
            l.blend = blend;
        }
        if (opacity != null) {
            l.opacity = Layers.opacity(opacity);
        }
        if (visible != null) {
            l.visible = visible;
        }
        if (alphaLock != null) {
            l.alphaLock = alphaLock;
        }
        AtelierLayers.whole(doc);
    }

    public void layerSelect(int index) {
        layers().active(index);
    }
}
