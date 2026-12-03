package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Rectangles d'UV par face tirés à la souris sur la planche du panneau UV (mode Édition) : glisser l'intérieur
 * déplace le rectangle de la face, glisser un bord ou un coin le redimensionne. Les bords tombent toujours sur un
 * pixel de la texture, restent dans la texture et le rectangle garde au moins un pixel de côté. Le geste vaut pour
 * tous les cubes choisis en UV par face (même écart pour chacun) et ne fait qu'une étape d'annulation.
 */
public final class AtelierUvDrag {

    /** Geste de l'écran (suite de {@code AtelierScreenState.FIELD}). */
    static final int DRAG = 11;
    /** Distance, en pixels d'écran, à laquelle un bord se laisse attraper. */
    private static final int GRIP = 3;
    private static final int LEFT = 1, TOP = 2, RIGHT = 4, BOTTOM = 8, ALL = 15;

    private final AtelierScreen s;
    private final AtelierDoc doc;
    /** Bords tenus par le geste ; {@link #ALL} : le rectangle entier (déplacement). */
    private int held;
    private double grabU, grabV;
    /** Rectangle de départ de la face du cube principal : gauche, haut, droite, bas. */
    private double[] start;
    /** Écarts déjà appliqués aux quatre bords, et bornes du geste pour que tous les cubes restent valides. */
    private final double[] applied = new double[4], low = new double[4], high = new double[4];
    private boolean pushed;

    AtelierUvDrag(AtelierScreen screen) {
        this.s = screen;
        this.doc = screen.doc;
    }

    private Cube primary() {
        Sel sel = doc.primary();
        Cube cube = sel == null || sel.cube() < 0 ? null : doc.cube(sel);
        return cube == null || cube.boxUv() ? null : cube;
    }

    private static double[] rect(FaceUv f) {
        return new double[] {Math.min(f.u0(), f.u1()), Math.min(f.v0(), f.v1()), Math.max(f.u0(), f.u1()),
                Math.max(f.v0(), f.v1())};
    }

    /** Rectangle de la face active du cube principal, en pixels de texture ; {@code null} s'il n'y en a pas. */
    public double[] faceRect() {
        Cube cube = s.tab == 0 ? primary() : null;
        FaceUv f = cube == null ? null : cube.faces().get(s.side.face());
        return f == null ? null : rect(f);
    }

    /** Le même à l'écran : gauche, haut, droite, bas (auto-test, dessin) ; {@code null} si la planche est repliée. */
    public int[] screenRect() {
        double[] r = faceRect();
        float[] box = s.side.plankBox();
        return r == null || box == null ? null : screen(r, box);
    }

    private static int[] screen(double[] r, float[] box) {
        return new int[] {Math.round(box[0] + (float) r[0] * box[2]), Math.round(box[1] + (float) r[1] * box[2]),
                Math.round(box[0] + (float) r[2] * box[2]), Math.round(box[1] + (float) r[3] * box[2])};
    }

    /** Bords du rectangle (à l'écran) que la souris attrape ; {@link #ALL} à l'intérieur, 0 dehors. */
    private static int grip(int[] r, double mx, double my) {
        int gx = Math.min(GRIP, Math.max(1, (r[2] - r[0]) / 4)), gy = Math.min(GRIP, Math.max(1, (r[3] - r[1]) / 4));
        if (mx < r[0] - gx || mx > r[2] + gx || my < r[1] - gy || my > r[3] + gy) {
            return 0;
        }
        int edges = (Math.abs(mx - r[0]) <= gx ? LEFT : Math.abs(mx - r[2]) <= gx ? RIGHT : 0)
                | (Math.abs(my - r[1]) <= gy ? TOP : Math.abs(my - r[3]) <= gy ? BOTTOM : 0);
        return edges == 0 ? ALL : edges;
    }

    /**
     * Clic gauche sur la planche : attrape la face de l'onglet actif, sinon la face du cube principal qui est sous la
     * souris (son onglet devient l'actif). Vrai si un geste commence.
     */
    boolean press(double mx, double my) {
        Cube cube = s.tab == 0 ? primary() : null;
        float[] box = cube == null ? null : s.side.plankBox();
        // Hors de la planche (rectangle projeté plus loin que sa découpe, planche zoomée) : le clic n'est pas pour elle.
        if (box == null || !s.side.plankCanvas.inside(mx, my)) {
            return false;
        }
        Face active = s.side.face();
        FaceUv own = cube.faces().get(active);
        int edges = own == null ? 0 : grip(screen(rect(own), box), mx, my);
        for (int i = 0; edges == 0 && i < Face.values().length; i++) {
            FaceUv other = cube.faces().get(Face.values()[i]);
            edges = other == null ? 0 : grip(screen(rect(other), box), mx, my);
            if (edges != 0) {
                s.side.pickFace(i);
            }
        }
        if (edges == 0) {
            return false;
        }
        s.side.pickFace(s.side.face().ordinal());
        held = edges;
        grabU = (mx - box[0]) / box[2];
        grabV = (my - box[1]) / box[2];
        start = faceRect();
        pushed = false;
        java.util.Arrays.fill(applied, 0);
        bounds();
        s.drag = DRAG;
        return true;
    }

    /** Bornes des écarts de chaque bord : tous les cubes choisis restent dans la texture, avec un pixel au moins. */
    private void bounds() {
        Face face = s.side.face();
        double minU = Double.MAX_VALUE, minV = Double.MAX_VALUE, maxU = 0, maxV = 0, minW = Double.MAX_VALUE,
                minH = Double.MAX_VALUE;
        for (Sel sel : doc.selection) {
            Cube c = sel.cube() < 0 ? null : doc.cube(sel);
            FaceUv f = c == null || c.boxUv() ? null : c.faces().get(face);
            if (f != null) {
                double[] r = rect(f);
                minU = Math.min(minU, r[0]);
                minV = Math.min(minV, r[1]);
                maxU = Math.max(maxU, r[2]);
                maxV = Math.max(maxV, r[3]);
                minW = Math.min(minW, r[2] - r[0]);
                minH = Math.min(minH, r[3] - r[1]);
            }
        }
        boolean move = held == ALL;
        low[0] = -minU;
        low[1] = -minV;
        high[2] = doc.width() - maxU;
        high[3] = doc.height() - maxV;
        // Déplacement : les quatre bords bougent ensemble ; redimensionnement : un bord ne croise pas l'autre.
        high[0] = move ? high[2] : Math.max(0, minW - 1);
        high[1] = move ? high[3] : Math.max(0, minH - 1);
        low[2] = move ? low[0] : -Math.max(0, minW - 1);
        low[3] = move ? low[1] : -Math.max(0, minH - 1);
    }

    /** Suite du geste : le bord tenu (ou tout le rectangle) suit la souris, au pixel de texture près. */
    void drag(double mx, double my) {
        float[] box = s.side.plankBox();
        if (box == null || start == null) {
            return;
        }
        double du = (mx - box[0]) / box[2] - grabU, dv = (my - box[1]) / box[2] - grabV;
        double[] want = new double[4];
        for (int edge = 0; edge < 4; edge++) {
            if ((held & 1 << edge) != 0) {
                // Le bord du cube principal tombe sur un pixel entier, puis reste dans les bornes du geste.
                double target = Math.round(start[edge] + (edge % 2 == 0 ? du : dv)) - start[edge];
                want[edge] = Math.max(low[edge], Math.min(high[edge], target));
            }
        }
        if (held == ALL) {
            // Le rectangle garde sa taille : l'écart du coin haut-gauche vaut pour les deux coins.
            want[2] = want[0] = Math.max(low[0], Math.min(high[2], want[0]));
            want[3] = want[1] = Math.max(low[1], Math.min(high[3], want[1]));
        }
        double[] step = new double[4];
        boolean any = false;
        for (int edge = 0; edge < 4; edge++) {
            step[edge] = want[edge] - applied[edge];
            any |= step[edge] != 0;
        }
        if (!any) {
            return;
        }
        if (!pushed) {
            doc.label(s.t(held == ALL ? "uv.drag_move" : "uv.drag_size"));
            doc.push();
            doc.label("");
            pushed = true;
        }
        Face face = s.side.face();
        int tw = doc.width(), th = doc.height();
        doc.mapCubes(c -> AtelierFaceUv.edges(c, face, step[0], step[1], step[2], step[3], tw, th));
        System.arraycopy(want, 0, applied, 0, 4);
    }

    void release() {
        if (pushed) {
            // Geste revenu au départ : pas d'étape d'annulation vide.
            doc.dropEmptyStep();
            pushed = false;
        }
        start = null;
        held = 0;
    }

    /** Poignées de la face active (coins et milieux des bords) ; ambre pendant le geste. */
    void draw(GuiGraphics g) {
        int[] r = s.folded(1) ? null : screenRect();
        if (r == null) {
            return;
        }
        boolean live = s.drag == DRAG;
        int color = live ? AtelierTheme.AMBER : AtelierTheme.ARCANE;
        if (live) {
            g.renderOutline(r[0], r[1], Math.max(1, r[2] - r[0]), Math.max(1, r[3] - r[1]), color);
        }
        int cx = (r[0] + r[2]) / 2, cy = (r[1] + r[3]) / 2;
        int[][] at = {{r[0], r[1]}, {cx, r[1]}, {r[2], r[1]}, {r[0], cy}, {r[2], cy}, {r[0], r[3]}, {cx, r[3]},
                {r[2], r[3]}};
        for (int[] p : at) {
            g.fill(p[0] - 1, p[1] - 1, p[0] + 2, p[1] + 2, color);
        }
    }
}
