package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.UvLayout.Island;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pixels et dessin du dépliage UV : copie d'un rectangle de face vers un autre, pixels qui suivent une île tirée,
 * surlignage des îles (choisies, verrouillées, qui se chevauchent) sur une planche.
 */
final class AtelierUvPixels {

    private AtelierUvPixels() {}

    /**
     * Copie les pixels d'un rectangle de face vers un autre (au plus proche si la taille change), de sorte que la
     * face montre la même image après : le retournement (u0 &gt; u1, v0 &gt; v1) et la rotation par quarts de chaque
     * rectangle comptent, comme le maillage les applique ({@code ModelBakery} : coins décalés d'un cran par quart).
     */
    static void copyRect(int[] src, int[] dst, int tw, int th, FaceUv from, FaceUv to) {
        double fdu = from.u1() - from.u0(), fdv = from.v1() - from.v0();
        double tdu = to.u1() - to.u0(), tdv = to.v1() - to.v0();
        int x = (int) Math.floor(Math.min(to.u0(), to.u1())), y = (int) Math.floor(Math.min(to.v0(), to.v1()));
        int w = (int) Math.round(Math.abs(tdu)), h = (int) Math.round(Math.abs(tdv));
        if (Math.round(Math.abs(fdu)) <= 0 || Math.round(Math.abs(fdv)) <= 0 || w <= 0 || h <= 0) {
            return;
        }
        int fromTurn = Math.floorMod(from.rotation() / 90, 4), toTurn = Math.floorMod(to.rotation() / 90, 4);
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                // Place du pixel dans le rectangle d'arrivée (0 à 1 de u0 vers u1, de v0 vers v1), ramenée à la face.
                double a = (x + i + 0.5 - to.u0()) / tdu, b = (y + j + 0.5 - to.v0()) / tdv;
                for (int k = 0; k < toTurn; k++) {
                    double n = 1 - b;
                    b = a;
                    a = n;
                }
                // Puis de la face au rectangle de départ.
                for (int k = 0; k < fromTurn; k++) {
                    double n = b;
                    b = 1 - a;
                    a = n;
                }
                int sx = (int) Math.floor(from.u0() + a * fdu), sy = (int) Math.floor(from.v0() + b * fdv);
                int dx = x + i, dy = y + j;
                if (sx >= 0 && sy >= 0 && sx < tw && sy < th && dx >= 0 && dy >= 0 && dx < tw && dy < th) {
                    dst[dy * tw + dx] = src[sy * tw + sx];
                }
            }
        }
    }

    /** Après un déplacement tiré : les pixels de chaque île choisie passent de l'ancien au nouveau rectangle. */
    static void followPixels(AtelierUvTools t, AtelierDoc doc, List<Island> before) {
        if (!t.movePixels || before.isEmpty()) {
            return;
        }
        int[] target = doc.paintTarget(), src = target.clone();
        int tw = doc.width(), th = doc.height();
        Map<String, Island> now = new LinkedHashMap<>();
        t.selected().forEach(i -> now.put(AtelierUvTools.key(i), i));
        for (Island b : before) {
            Island a = now.get(AtelierUvTools.key(b));
            if (a != null) {
                for (int y = (int) b.v0(); y < (int) Math.ceil(b.v1()); y++) {
                    for (int x = (int) b.u0(); x < (int) Math.ceil(b.u1()); x++) {
                        if (x >= 0 && y >= 0 && x < tw && y < th) {
                            target[y * tw + x] = 0;
                        }
                    }
                }
            }
        }
        for (Island b : before) {
            Island a = now.get(AtelierUvTools.key(b));
            if (a != null) {
                copyRect(src, target, tw, th, new FaceUv(b.u0(), b.v0(), b.u1(), b.v1(), 0),
                        new FaceUv(a.u0(), a.v0(), a.u1(), a.v1(), 0));
            }
        }
        AtelierLayers.whole(doc);
    }

    /** Chevauchements en rouge, faces choisies en ambre, îles verrouillées en bronze, sur une planche. */
    static void overlay(AtelierScreen s, net.minecraft.client.gui.GuiGraphics g, AtelierCanvas c) {
        AtelierUvTools t = s.uvt;
        // Îles et chevauchements gardés par version du modèle : rien n'est recalculé d'une image à l'autre.
        List<Island> all = t.cached();
        g.enableScissor(c.rx, c.ry, c.rx + c.rw, c.ry + c.rh);
        // Un seul lot de sommets pour tous les rectangles (sinon un envoi par rectangle).
        g.drawManaged(() -> {
            for (Island[] pair : t.overlaps()) {
                double u0 = Math.max(pair[0].u0(), pair[1].u0()), v0 = Math.max(pair[0].v0(), pair[1].v0());
                double u1 = Math.min(pair[0].u1(), pair[1].u1()), v1 = Math.min(pair[0].v1(), pair[1].v1());
                int[] r = c.screen(u0, v0, u1, v1);
                g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], AtelierTheme.alpha(AtelierTheme.DANGER, 0.45f));
            }
            for (Island i : all) {
                int[] r = c.screen(i.u0(), i.v0(), i.u1(), i.v1());
                String cube = i.bone() + "|" + i.cube();
                if (t.faces.contains(AtelierUvTools.key(i))) {
                    g.renderOutline(r[0], r[1], r[2], r[3], AtelierTheme.AMBER);
                } else if (s.doc.uvLocked.contains(cube)) {
                    g.renderOutline(r[0], r[1], r[2], r[3], AtelierTheme.BRONZE);
                }
            }
        });
        g.disableScissor();
    }
}
