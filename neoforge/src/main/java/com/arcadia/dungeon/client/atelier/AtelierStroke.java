package com.arcadia.dungeon.client.atelier;

/**
 * Geste de peinture de l'Atelier : du premier pixel touché (planche ou modèle dans la vue) au relâchement, avec
 * l'étape d'annulation, le trait continu, la ligne et le rectangle posés à la fin. Dans la vue 3D, le trajet de la
 * souris entre deux évènements est rééchantillonné au demi-pixel d'écran et deux points voisins sur la même face sont
 * reliés en ligne de texture : un geste rapide ne laisse pas de trous.
 */
final class AtelierStroke {

    private final AtelierScreen s;
    private final AtelierDoc doc;
    private int lastPx = -1, lastPy = -1, firstPx, firstPy;
    private double lastMx = Double.NaN, lastMy;
    private AtelierMesh.Quad lastQuad;

    AtelierStroke(AtelierScreen screen) {
        this.s = screen;
        this.doc = screen.doc;
    }

    int[] plankPixel(double mx, double my) {
        return s.tab == 1 ? s.side.plankPixel(mx, my) : null;
    }

    /** Pixel de texture sous un point d'une face touchée (bornes de l'image respectées). */
    int[] texel(AtelierMesh.Hit hit) {
        return new int[] {Math.max(0, Math.min(doc.width() - 1, (int) Math.floor(hit.u() * doc.width()))),
                Math.max(0, Math.min(doc.height() - 1, (int) Math.floor(hit.v() * doc.height())))};
    }

    /** Un coup de l'outil de peinture au pixel donné (une étape d'annulation). */
    void paintPixel(int x, int y) {
        pushPaint();
        if (s.paint.tool == AtelierPaint.FILL) {
            s.paint.fill(doc, x, y);
        } else {
            s.paint.stamp(doc, x, y);
        }
    }

    private void pushPaint() {
        doc.label(s.t("paint." + AtelierPaint.TOOLS[s.paint.tool]));
        doc.pushPaint();
        doc.label("");
    }

    void beginPaint(int x, int y) {
        AtelierPaint paint = s.paint;
        lastMx = s.mouseX();
        lastMy = s.mouseY();
        lastQuad = null;
        if (paint.tool == AtelierPaint.PIPETTE) {
            paint.pick(doc, x, y);
            return;
        }
        pushPaint();
        s.drag = AtelierScreen.PAINT;
        firstPx = lastPx = x;
        firstPy = lastPy = y;
        if (paint.tool == AtelierPaint.FILL) {
            paint.fill(doc, x, y);
            s.drag = 0;
        } else if (paint.tool <= AtelierPaint.ERASER) {
            paint.stamp(doc, x, y);
        }
    }

    void dragPaint(double mx, double my) {
        AtelierPaint paint = s.paint;
        int[] p = plankPixel(mx, my);
        if (p == null && s.inView(mx, my)) {
            dragInView(mx, my);
            return;
        }
        if (p != null) {
            if (paint.tool <= AtelierPaint.ERASER) {
                paint.line(doc, lastPx, lastPy, p[0], p[1]);
            }
            lastPx = p[0];
            lastPy = p[1];
        }
        lastMx = mx;
        lastMy = my;
    }

    /** Trajet de la souris dans la vue : points tous les demi-pixels d'écran, reliés sur une même face. */
    private void dragInView(double mx, double my) {
        AtelierPaint paint = s.paint;
        double fromX = Double.isNaN(lastMx) ? mx : lastMx, fromY = Double.isNaN(lastMx) ? my : lastMy;
        int steps = (int) Math.min(512, Math.ceil(Math.hypot(mx - fromX, my - fromY) * 2));
        for (int i = steps == 0 ? 0 : 1; i <= steps; i++) {
            double t = steps == 0 ? 1 : (double) i / steps;
            AtelierMesh.Hit hit = s.view.pick(fromX + (mx - fromX) * t, fromY + (my - fromY) * t);
            if (hit == null) {
                lastQuad = null;
                continue;
            }
            int[] p = texel(hit);
            if (paint.tool <= AtelierPaint.ERASER) {
                boolean near = hit.quad() == lastQuad && Math.abs(p[0] - lastPx) + Math.abs(p[1] - lastPy) <= 64;
                if (near) {
                    paint.line(doc, lastPx, lastPy, p[0], p[1]);
                } else {
                    paint.stamp(doc, p[0], p[1]);
                }
            }
            lastQuad = hit.quad();
            lastPx = p[0];
            lastPy = p[1];
        }
        lastMx = mx;
        lastMy = my;
    }

    void endPaint() {
        if (s.paint.tool == AtelierPaint.LINE) {
            s.paint.line(doc, firstPx, firstPy, lastPx, lastPy);
        } else if (s.paint.tool == AtelierPaint.RECT) {
            s.paint.rect(doc, firstPx, firstPy, lastPx, lastPy);
        }
        lastMx = Double.NaN;
    }
}
