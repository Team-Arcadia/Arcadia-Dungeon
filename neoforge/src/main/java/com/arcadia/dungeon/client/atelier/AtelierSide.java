package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.client.ui.Draw;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * Panneaux des barres latérales hors Structure : Textures, UV ou planche de peinture (gauche), Élément ou Couleur
 * (droite). Tient aussi la peinture sur la planche et le glisser des champs numériques.
 */
final class AtelierSide {

    static final String[] FIELDS = {"position", "size", "rotation", "pivot", "size"};

    private final AtelierScreen s;
    private final AtelierDoc doc;
    private int uvFace = -1;
    // Couleur de peinture en teinte, saturation, valeur (carré et barre du panneau Couleur).
    private float hue, sat, val;
    private int hsvOf;
    /** Geste de peinture en cours. */
    final AtelierStroke stroke;
    /** Champ numérique pressé (champ × 3 + axe), en attente : glisser = modifier, relâcher sur place = saisir. */
    int fieldPress = -1;
    private int dragCode = -1;
    private double fieldApplied;
    private boolean fieldPushed;
    /** Modèle au début du glisser d'un champ, pour savoir au relâché si quelque chose a vraiment changé. */
    private com.arcadia.dungeon.core.model.ModelDefinition fieldBefore;

    AtelierSide(AtelierScreen screen) {
        this.s = screen;
        this.doc = screen.doc;
        this.stroke = new AtelierStroke(screen);
    }

    // ---------------------------------------------------------------- textures et planche

    /** Panneau Textures : la texture du modèle (vignette, nom, taille) et son agrandissement. */
    void textures(GuiGraphics g) {
        if (!s.panel(g, 0)) {
            return;
        }
        Font font = s.font();
        int x = s.px[0] + 6, y = s.py[0] + AtelierTheme.HEAD + 4, w = s.pw[0] - 12;
        g.enableScissor(s.px[0], s.py[0], s.px[0] + s.pw[0], s.py[0] + s.ph[0] - 1);
        AtelierUi.well(g, x, y, 32, 32, 0, 0);
        // Vignette cadrée sur le contenu peint (pas sur la toile entière), centrée dans son carré.
        int[] r = AtelierUvPanel.content(doc);
        if (r == null) {
            r = new int[] {0, 0, doc.width(), doc.height()};
        }
        int cw = r[2] - r[0], ch = r[3] - r[1];
        float fit = 30f / Math.max(cw, ch);
        int dw = Math.max(1, Math.round(cw * fit)), dh = Math.max(1, Math.round(ch * fit));
        g.blit(AtelierView.TEXTURE, x + 1 + (30 - dw) / 2, y + 1 + (30 - dh) / 2, dw, dh, r[0], r[1], cw, ch,
                doc.width(), doc.height());
        String name = doc.id + ".png";
        if (font.width(name) > w - 38 && s.inPanel(0) && s.mouseY < y + 10) {
            s.ui.tip = name;
        }
        g.drawString(font, AtelierUi.fit(font, name, w - 38), x + 38, y + 1, AtelierTheme.TEXT, false);
        g.drawString(font, AtelierUi.fit(font, doc.width() + " × " + doc.height() + " px", w - 38), x + 38, y + 11,
                AtelierTheme.TEXT_DIM, false);
        g.disableScissor();
        if (y + 35 <= s.py[0] + s.ph[0] && font.width(s.t("paint.grow")) + 8 <= w - 38) {
            s.ui.button(g, x + 38, y + 21, s.tr("paint.grow"), false, () -> s.act.run("paint.grow"));
        }
    }

    /** Planche du panneau du bas à gauche : zoom par paliers jusqu'à 64×, vers le curseur, grille de pixels. */
    final AtelierCanvas plankCanvas = new AtelierCanvas();
    private String focusKey = "";

    /** Zoom et origine de la planche du panneau du bas à gauche : {@code x, y, zoom}, ou {@code null} s'il est replié. */
    float[] plankBox() {
        if (s.tab == 2 || s.folded(1)) {
            return null;
        }
        int headroom = s.tab == 0 ? AtelierUvPanel.TABS + 2 : 4, foot = 18;
        int y = s.py[1] + AtelierTheme.HEAD + headroom;
        int w = s.pw[1] - 12, h = s.ph[1] - AtelierTheme.HEAD - headroom - foot - 2;
        if (w <= 0 || h <= 0) {
            return null;
        }
        plankCanvas.place(s.px[1] + 6, y, w, h, doc.width(), doc.height());
        focusKey = AtelierUvPanel.refocus(s, plankCanvas, uvFace, focusKey);
        return plankCanvas.box();
    }

    /** Pixel de texture sous la souris sur la planche, ou {@code null}. */
    int[] plankPixel(double mx, double my) {
        return plankBox() == null ? null : plankCanvas.pixel(mx, my);
    }

    /** Molette sur la planche : zoom vers le curseur ; faux si la souris n'y est pas. */
    boolean plankScrolled(double mx, double my, double amount) {
        if (plankBox() == null || !plankCanvas.inside(mx, my)) {
            return false;
        }
        plankCanvas.zoomAt(mx, my, amount);
        return true;
    }

    /**
     * Panneau du bas à gauche. Édition : UV (onglets des six faces, planche avec les rectangles UV de la sélection).
     * Peinture : la planche à plat, sur laquelle on peint, avec son zoom.
     */
    void plank(GuiGraphics g) {
        if (!s.panel(g, 1)) {
            return;
        }
        float[] box = plankBox();
        if (box == null) {
            return;
        }
        Font font = s.font();
        AtelierCanvas c = plankCanvas;
        int x = c.rx, y = c.ry;
        int w, h;
        // Le cadre couvre toute la place de la planche : l'image (ou la face choisie) y est centrée, aucun cadre vide
        // ne reste collé en haut à gauche.
        AtelierUi.well(g, x - 1, y - 1, c.rw + 2, c.rh + 2, 0, 0);
        c.draw(g, true);
        int footY = s.py[1] + s.ph[1] - 17;
        if (s.tab != 0) {
            int[] at = c.pixel(s.mouseX(), s.mouseY());
            c.brush(g, at, s.paint.size, AtelierTheme.AMBER);
            String zoom = Math.round(c.scale() * 100) + " %" + (at == null ? "" : "  " + at[0] + ", " + at[1]);
            g.drawString(font, AtelierUi.fit(font, zoom, c.rw), x, footY + 4, AtelierTheme.TEXT_DIM, false);
            return;
        }
        w = Math.round(doc.width() * c.scale());
        h = Math.round(doc.height() * c.scale());
        x = Math.round(box[0]);
        y = Math.round(box[1]);
        int room = s.pw[1] - 12;
        // Onglets des faces nommées en clair, sur deux rangées.
        AtelierUvPanel.tabs(s, g, c.rx, c.ry - AtelierUvPanel.TABS, c.rw, uvFace, f -> uvFace = f);
        // Rectangles UV des cubes choisis ; la face de l'onglet actif en bleu plein.
        g.enableScissor(c.rx, c.ry, c.rx + c.rw, c.ry + c.rh);
        for (AtelierMesh.Quad q : s.mesh.quads) {
            if (!doc.selection.contains(new Sel(q.bone(), q.cube()))) {
                continue;
            }
            float u0 = 1, v0 = 1, u1 = 0, v1 = 0;
            for (int i = 0; i < 4; i++) {
                u0 = Math.min(u0, q.uv()[i * 2]);
                u1 = Math.max(u1, q.uv()[i * 2]);
                v0 = Math.min(v0, q.uv()[i * 2 + 1]);
                v1 = Math.max(v1, q.uv()[i * 2 + 1]);
            }
            g.renderOutline(x + Math.round(u0 * w), y + Math.round(v0 * h), Math.max(1, Math.round((u1 - u0) * w)),
                    Math.max(1, Math.round((v1 - v0) * h)), face(q) == uvFace ? AtelierTheme.ARCANE
                            : AtelierTheme.ARCANE_SOFT);
        }
        g.disableScissor();
        AtelierUvPixels.overlay(s, g, c);
        AtelierUvPanel.hint(s, g, c);
        if (font.width(s.t("uv_pack")) + 8 <= room) {
            s.ui.button(g, c.rx, footY, s.tr("uv_pack"), false, () -> s.act.run("uv_pack"));
        }
    }

    /** Face d'un cube d'après sa normale : 0 nord, 1 est, 2 sud, 3 ouest, 4 dessus, 5 dessous. */
    static int face(AtelierMesh.Quad q) {
        float ax = Math.abs(q.nx()), ay = Math.abs(q.ny()), az = Math.abs(q.nz());
        if (ay >= ax && ay >= az) {
            return q.ny() > 0 ? 4 : 5;
        }
        return az >= ax ? (q.nz() < 0 ? 0 : 2) : q.nx() > 0 ? 1 : 3;
    }

    /** Clic droit sur la planche : agrandir, importer un PNG, réorganiser les UV. */
    boolean context(double mx, double my) {
        if (s.tab == 2 || !s.inPanel(1) || my < s.py[1] + AtelierTheme.HEAD) {
            return false;
        }
        List<AtelierUi.Item> items = new java.util.ArrayList<>(List.of(s.act.item("paint.grow"),
                s.act.item("paint.png"), s.act.item("uv_pack")));
        if (s.tab == 0) {
            items.add(AtelierUi.Item.separator());
            items.addAll(faceItems());
        }
        s.contextMenu(items);
        return true;
    }

    // ---------------------------------------------------------------- UV par face

    private AtelierUi.Item faceItem(String key, Runnable action) {
        return new AtelierUi.Item(s.t(key), action);
    }

    /** Face de l'onglet actif (nord par défaut). */
    public com.arcadia.dungeon.core.model.ModelDefinition.Face face() {
        return com.arcadia.dungeon.core.model.ModelDefinition.Face.values()[Math.max(0, uvFace)];
    }

    public void pickFace(int index) {
        uvFace = Math.max(-1, Math.min(5, index));
    }

    /** Passe les cubes choisis en UV par face (six rectangles, ceux du dépliage en boîte) ou les rend à la boîte. */
    public void faceMode(boolean faces) {
        doc.label(s.t(faces ? "uv.to_faces" : "uv.to_box"));
        doc.editCubes(c -> faces ? AtelierFaceUv.toFaces(c) : AtelierFaceUv.toBox(c, doc.width(), doc.height()));
        doc.label("");
    }

    /** Déplace, redimensionne ou tourne la face active des cubes choisis (pixels, quarts de tour). */
    public void faceAdjust(int du, int dv, int dw, int dh, int turns) {
        doc.label(s.t("uv.face_edit"));
        doc.editCubes(c -> AtelierFaceUv.adjust(c, face(), du, dv, dw, dh, turns, doc.width(), doc.height()));
        doc.label("");
    }

    /** Pose le rectangle exact de la face active des cubes choisis. */
    public void faceSet(double u0, double v0, double u1, double v1, int rotation) {
        doc.label(s.t("uv.face_edit"));
        doc.editCubes(c -> AtelierFaceUv.set(c, face(), u0, v0, u1, v1, rotation, doc.width(), doc.height()));
        doc.label("");
    }

    public void faceToggle() {
        doc.label(s.t("uv.face_toggle"));
        doc.editCubes(c -> AtelierFaceUv.toggle(c, face()));
        doc.label("");
    }

    /** Entrées du clic droit sur la planche : mode d'UV de la sélection, puis réglage de la face de l'onglet actif. */
    List<AtelierUi.Item> faceItems() {
        Sel sel = doc.primary();
        var cube = sel == null || sel.cube() < 0 ? null : doc.cube(sel);
        List<AtelierUi.Item> out = new java.util.ArrayList<>();
        if (cube == null) {
            return out;
        }
        if (cube.boxUv()) {
            out.add(faceItem("uv.to_faces", () -> faceMode(true)));
            return out;
        }
        out.add(faceItem("uv.to_box", () -> faceMode(false)));
        if (uvFace < 0) {
            uvFace = 0;
        }
        out.add(AtelierUi.Item.separator());
        out.add(faceItem("uv.face_left", () -> faceAdjust(-1, 0, 0, 0, 0)));
        out.add(faceItem("uv.face_right", () -> faceAdjust(1, 0, 0, 0, 0)));
        out.add(faceItem("uv.face_up", () -> faceAdjust(0, -1, 0, 0, 0)));
        out.add(faceItem("uv.face_down", () -> faceAdjust(0, 1, 0, 0, 0)));
        out.add(faceItem("uv.face_wider", () -> faceAdjust(0, 0, 1, 0, 0)));
        out.add(faceItem("uv.face_narrower", () -> faceAdjust(0, 0, -1, 0, 0)));
        out.add(faceItem("uv.face_taller", () -> faceAdjust(0, 0, 0, 1, 0)));
        out.add(faceItem("uv.face_shorter", () -> faceAdjust(0, 0, 0, -1, 0)));
        out.add(faceItem("uv.face_turn", () -> faceAdjust(0, 0, 0, 0, 1)));
        out.add(faceItem("uv.face_toggle", this::faceToggle));
        return out;
    }

    // ---------------------------------------------------------------- élément

    /** Panneau Élément (os en mode Animation) : position, taille et gonflement, pivot, rotation de la sélection. */
    void element(GuiGraphics g) {
        if (!s.panel(g, 2)) {
            return;
        }
        Font font = s.font();
        int x = s.px[2] + 6, y = s.py[2] + AtelierTheme.HEAD + 4, w = s.pw[2] - 12, bottom = s.py[2] + s.ph[2];
        Sel sel = doc.primary();
        String what = sel == null ? s.t("none") : sel.cube() < 0 ? sel.bone() : sel.bone() + " / " + doc.cube(sel).name();
        if (font.width(what) > w && s.inPanel(2) && s.mouseY >= y - 2 && s.mouseY < y + 10) {
            s.ui.tip = what;
        }
        g.drawString(font, AtelierUi.fit(font, what, w), x, y, sel == null ? AtelierTheme.TEXT_DIM : AtelierTheme.TEXT,
                false);
        if (sel == null) {
            return;
        }
        y += 12;
        // Ordre des lignes de la référence : position, taille, pivot, rotation.
        for (int f : s.tab == 2 ? new int[] {3} : new int[] {0, 1, 3, 2}) {
            if (f == 1 && sel.cube() < 0 || y + 23 > bottom) {
                continue;
            }
            g.drawString(font, AtelierUi.fit(font, s.t("field." + FIELDS[f]), w), x, y, AtelierTheme.TEXT_DIM, false);
            boolean four = f == 1;
            int fw = four ? (w - 6) / 4 : (w - 4) / 3;
            for (int a = 0; a < 3; a++) {
                field(g, x + a * (fw + 2), y + 9, fw, f, a);
            }
            if (four) {
                field(g, x + 3 * (fw + 2), y + 9, fw, 4, 0);
            }
            y += 25;
        }
        if (sel.cube() >= 0 && s.tab != 2 && y + 9 <= bottom) {
            var cube = doc.cube(sel);
            var faceUv = cube.boxUv() ? null : cube.faces().get(face());
            String info = Component.translatable(AtelierScreen.K + (cube.boxUv() ? "uv_box" : "uv_faces"),
                    cube.boxU(), cube.boxV()).getString() + (cube.boxUv() ? "" : " · " + s.t("face." + Math.max(0,
                    uvFace)) + " " + (faceUv == null ? s.t("uv.face_hidden") : (int) faceUv.u0() + "," + (int) faceUv.v0()
                    + " → " + (int) faceUv.u1() + "," + (int) faceUv.v1() + " · " + faceUv.rotation() + "°"));
            g.drawString(font, AtelierUi.fit(font, info, w), x, y, AtelierTheme.TEXT_OFF, false);
        }
    }

    /** Champ numérique : puits de 14 px, coin de la couleur de son axe ; ambre pendant le glissement. */
    private void field(GuiGraphics g, int x, int y, int w, int field, int axis) {
        Font font = s.font();
        int code = field * 3 + axis, h = AtelierTheme.FIELD_H;
        String name = "field:" + field + ":" + axis;
        boolean typing = s.editing == code, dragging = s.drag == AtelierScreen.FIELD && dragCode == code;
        AtelierUi.well(g, x, y, w, h, s.tab == 2 ? 0 : s.ui.hover(name, x, y, w, h), typing ? 1 : dragging ? 3 : 0);
        int corner = field == 4 ? AtelierTheme.TEXT_DIM : AtelierTheme.AXIS[axis];
        g.fill(x + w - 4, y + 1, x + w - 1, y + 2, corner);
        g.fill(x + w - 2, y + 2, x + w - 1, y + 4, corner);
        if (typing) {
            g.drawString(font, font.plainSubstrByWidth(s.buffer + "_", w - 5), x + 3, y + 3, AtelierTheme.TEXT, false);
        } else {
            String value = AtelierUi.fit(font, AtelierBars.trim(doc.value(field, axis)), w - 6);
            g.drawString(font, value, x + w - 4 - font.width(value), y + 3, dragging ? AtelierTheme.AMBER
                    : AtelierTheme.TEXT, false);
        }
        if (s.tab != 2) {
            s.ui.hot(x, y, w, h, name, () -> fieldPress = code, null, "");
        }
    }

    /** Début du glisser d'un champ (le gonflement se saisit seulement au clavier). */
    void beginFieldDrag() {
        if (fieldPress / 3 < 4) {
            s.drag = AtelierScreen.FIELD;
            dragCode = fieldPress;
            fieldApplied = 0;
            fieldPushed = false;
        }
        fieldPress = -1;
    }

    /** Glisser horizontal : un pas de grille tous les 4 px (Maj : dixième, Ctrl : pas entier), une seule étape d'annulation. */
    void dragField(double mx) {
        int field = dragCode / 3, axis = dragCode % 3;
        double unit = Screen.hasControlDown() ? 1 : AtelierScreen.STEPS[s.step] * (Screen.hasShiftDown() ? 0.1 : 1);
        double total = Math.round((mx - s.startX) / 4) * unit;
        double delta = total - fieldApplied;
        if (delta == 0) {
            return;
        }
        if (!fieldPushed) {
            fieldBefore = doc.model();
            doc.label(s.t("field." + FIELDS[field]));
            doc.push();
            doc.label("");
            fieldPushed = true;
        }
        fieldApplied = total;
        doc.transform(field, axis == 0 ? delta : 0, axis == 1 ? delta : 0, axis == 2 ? delta : 0);
    }

    /**
     * Fin du glisser d'un champ : si le modèle est revenu exactement à celui du départ, l'étape d'annulation ouverte
     * au premier pas ne contient rien et elle est retirée de la pile.
     */
    void endFieldDrag() {
        if (fieldPushed && fieldBefore != null && doc.model().equals(fieldBefore)) {
            doc.undo();
        }
        fieldPushed = false;
        fieldBefore = null;
    }

    // ---------------------------------------------------------------- couleur

    /** Rectangle du carré saturation/luminosité : {@code x, y, largeur, hauteur}. */
    private int[] svBox() {
        return new int[] {s.px[2] + 6, s.py[2] + AtelierTheme.HEAD + 30, s.pw[2] - 12 - 13, 60};
    }

    /** Panneau Couleur : pastille et code, carré saturation/luminosité, barre de teinte, récentes, palette. */
    void colors(GuiGraphics g) {
        if (!s.panel(g, 2)) {
            return;
        }
        Font font = s.font();
        AtelierPaint paint = s.paint;
        if (paint.color != hsvOf) {
            float[] hsv = AtelierUi.toHsv(paint.color);
            if (hsv[1] > 0.001f && hsv[2] > 0.001f) {
                hue = hsv[0];
            }
            sat = hsv[1];
            val = hsv[2];
            hsvOf = paint.color;
        }
        int x = s.px[2] + 6, y = s.py[2] + AtelierTheme.HEAD + 4, w = s.pw[2] - 12, bottom = s.py[2] + s.ph[2];
        AtelierUi.well(g, x, y, 22, 22, 0, 0);
        AtelierUi.soft(g, x + 1, y + 1, 20, 20, paint.color);
        g.drawString(font, String.format("#%06x", paint.color & 0xFFFFFF), x + 28, y + 2, AtelierTheme.TEXT, false);
        g.drawString(font, AtelierUi.fit(font, I18n.get(AtelierScreen.K + "color.hsv", Math.round(hue * 360),
                Math.round(sat * 100), Math.round(val * 100)), w - 28), x + 28, y + 12, AtelierTheme.TEXT_DIM, false);
        int[] sv = svBox();
        if (sv[1] + sv[3] > bottom) {
            return;
        }
        Draw.fillGradientH(g, sv[0], sv[1], sv[0] + sv[2], sv[1] + sv[3], 0xFFFFFFFF, AtelierUi.hsv(hue, 1, 1));
        g.fillGradient(sv[0], sv[1], sv[0] + sv[2], sv[1] + sv[3], 0x00000000, 0xFF000000);
        AtelierUi.edge(g, sv[0] - 1, sv[1] - 1, sv[2] + 2, sv[3] + 2, AtelierTheme.EDGE_TOP, AtelierTheme.EDGE_BOTTOM);
        int cx = sv[0] + Math.round(sat * (sv[2] - 1)), cy = sv[1] + Math.round((1 - val) * (sv[3] - 1));
        g.renderOutline(cx - 2, cy - 2, 5, 5, val > 0.5f ? 0xFF000000 : 0xFFFFFFFF);
        int hx = sv[0] + sv[2] + 5;
        for (int i = 0; i < 6; i++) {
            g.fillGradient(hx, sv[1] + i * sv[3] / 6, hx + 8, sv[1] + (i + 1) * sv[3] / 6, AtelierUi.hsv(i / 6f, 1, 1),
                    AtelierUi.hsv((i + 1) / 6f, 1, 1));
        }
        int hy = sv[1] + Math.round(hue * (sv[3] - 1));
        g.fill(hx - 1, hy, hx + 9, hy + 1, AtelierTheme.AMBER);
        y = sv[1] + sv[3] + 5;
        int cols = Math.max(1, Math.min(8, w / 15));
        for (int i = 0; i < paint.recents.size() && i < cols && y + 13 <= bottom; i++) {
            swatch(g, x + i * 15, y, paint.recents.get(i));
        }
        y += 17;
        for (int i = 0; i < AtelierPaint.PALETTE.length && y + i / cols * 15 + 13 <= bottom; i++) {
            swatch(g, x + i % cols * 15, y + i / cols * 15, AtelierPaint.PALETTE[i]);
        }
    }

    /** Couleur choisie dans le carré ou la barre de teinte, d'après la souris. */
    void pickColor(double mx, double my, boolean hueBar) {
        int[] sv = svBox();
        // Panneau très étroit : le carré peut ne faire qu'un pixel de large, jamais de division par zéro.
        double spanX = Math.max(1, sv[2] - 1), spanY = Math.max(1, sv[3] - 1);
        if (hueBar) {
            hue = (float) Math.max(0, Math.min(1, (my - sv[1]) / spanY));
        } else {
            sat = (float) Math.max(0, Math.min(1, (mx - sv[0]) / spanX));
            val = 1 - (float) Math.max(0, Math.min(1, (my - sv[1]) / spanY));
        }
        s.paint.color = AtelierUi.hsv(hue, sat, val);
        hsvOf = s.paint.color;
    }

    private void swatch(GuiGraphics g, int x, int y, int color) {
        AtelierUi.soft(g, x, y, 13, 13, color);
        float hover = s.ui.hover("swatch", x, y, 13, 13);
        if (color == s.paint.color) {
            AtelierUi.edge(g, x - 1, y - 1, 15, 15, AtelierTheme.ARCANE, AtelierTheme.ARCANE_EDGE);
        } else if (hover > 0.01f) {
            AtelierUi.edge(g, x - 1, y - 1, 15, 15, AtelierTheme.alpha(AtelierTheme.AMBER, hover),
                    AtelierTheme.alpha(AtelierTheme.AMBER, hover * 0.6f));
        }
        s.ui.hot(x, y, 13, 13, "swatch", () -> s.paint.color(color), null, "");
    }

    // ---------------------------------------------------------------- souris : couleur et peinture

    /** Clic gauche hors des zones nommées : carré de couleur, barre de teinte, planche de peinture. */
    boolean click(double mx, double my) {
        if (s.tab != 1) {
            return false;
        }
        int[] sv = svBox();
        // Le carré n'est cliquable que s'il est dessiné : panneau déplié et assez haut (voir colors()).
        if (!s.folded(2) && sv[2] > 0 && sv[1] + sv[3] <= s.py[2] + s.ph[2]) {
            boolean inY = my >= sv[1] && my < sv[1] + sv[3];
            if (inY && mx >= sv[0] && mx < sv[0] + sv[2] || inY && mx >= sv[0] + sv[2] + 3 && mx < sv[0] + sv[2] + 15) {
                s.drag = mx < sv[0] + sv[2] ? AtelierScreen.SV : AtelierScreen.HUE;
                pickColor(mx, my, s.drag == AtelierScreen.HUE);
                return true;
            }
        }
        int[] p = stroke.plankPixel(mx, my);
        if (p != null) {
            stroke.beginPaint(p[0], p[1]);
        }
        return p != null;
    }
}
