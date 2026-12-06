package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierDoc.Sel;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Vue 3D de l'Atelier : fond en dégradé d'encre, grille cuivrée qui s'efface avec la distance, modèle, contours de
 * sélection et de survol, poignées de transformation (espace global ou local), repère d'axes, boutons de vue, cadre
 * de sélection, visée, zoom vers le curseur et recadrage animé de la caméra.
 */
final class AtelierViewport {

    private final AtelierScreen s;
    private final AtelierDoc doc;
    private final AtelierView.Camera camera;
    private final AtelierViewDecor decor;
    private double applied;
    private boolean dragPushed;
    // Recadrage animé : départ, arrivée (tx, ty, tz, distance) et instant de départ ; 0 : aucun.
    private final float[] from = new float[4], to = new float[4];
    private long tweenAt;

    AtelierViewport(AtelierScreen screen) {
        this.s = screen;
        this.doc = screen.doc;
        this.camera = screen.camera;
        this.decor = new AtelierViewDecor(screen);
    }

    // ---------------------------------------------------------------- rendu

    /** Fin d'un glissement de poignée : revenu au départ, son étape d'annulation (vide) est retirée. */
    private void settle() {
        if (dragPushed && s.drag != AtelierScreen.GIZMO) {
            dragPushed = false;
            if (applied == 0) {
                doc.dropEmptyStep();
            }
        }
    }

    /**
     * Boîte englobante de chaque cube tel qu'il est affiché (rotation et pivot des os et du cube compris), d'après
     * le maillage : {@code minX, minY, minZ, maxX, maxY, maxZ} en pixels du modèle.
     */
    private Map<Sel, double[]> shown() {
        Map<Sel, double[]> out = new HashMap<>();
        if (s.mesh == null) {
            return out;
        }
        for (AtelierMesh.Quad q : s.mesh.quads) {
            double[] b = out.computeIfAbsent(new Sel(q.bone(), q.cube()),
                    k -> new double[] {1e9, 1e9, 1e9, -1e9, -1e9, -1e9});
            float[] p = q.p();
            for (int i = 0; i < 12; i++) {
                b[i % 3] = Math.min(b[i % 3], p[i]);
                b[3 + i % 3] = Math.max(b[3 + i % 3], p[i]);
            }
        }
        return out;
    }

    /** Boîte affichée d'un cube ; sans face au maillage (cube sans UV), sa boîte brute dans le repère du modèle. */
    private static double[] box(Map<Sel, double[]> shown, Sel sel, com.arcadia.dungeon.core.model.ModelDefinition.Cube cube) {
        double[] b = shown.get(sel);
        return b != null ? b : new double[] {cube.from().x(), cube.from().y(), cube.from().z(),
                cube.from().x() + cube.size().x(), cube.from().y() + cube.size().y(), cube.from().z() + cube.size().z()};
    }

    void draw(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int vx = s.vx, vy = s.vy, vw = s.vw, vh = s.vh;
        settle();
        tween();
        int[] bg = s.background == 0 ? new int[] {AtelierTheme.INK, AtelierTheme.INK_LOW}
                : s.background == 1 ? new int[] {0xFF6B7078, 0xFF3A3E45} : new int[] {0xFFD8D4CC, 0xFFA8A49C};
        g.fillGradient(vx, vy, vx + vw, vy + vh, bg[0], bg[1]);
        camera.setup(vx, vy, vw, vh, s.width, s.height);
        g.enableScissor(vx, vy, vx + vw, vy + vh);
        decor.grid(g);
        g.disableScissor();
        PoseStack pose = AtelierView.begin(g, camera, vx, vy, vw, vh);
        AtelierMesh mesh = s.mesh;
        if (s.preview.active()) {
            s.preview.render(g, pose, partial);
        } else if (s.tab == 2) {
            s.anim.renderView(g, pose, mesh);
        } else if (s.tab == AtelierFx.TAB) {
            // Mannequin : le modèle ouvert (lanceur animé dans le compositeur d'actions), puis l'effet autour de lui.
            if (s.fx.act.on() && s.fx.act.view.caster(g, pose, partial)) {
                g.flush();
            } else if (!s.wire) {
                PoseStack body = new PoseStack();
                body.mulPose(pose.last().pose());
                body.scale(1 / 16f, 1 / 16f, 1 / 16f);
                mesh.draw(body.last(), g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(AtelierView.TEXTURE)),
                        q -> 0xFFB8BCC4);
            }
            s.fx.renderView(g, pose, partial);
        } else if (!s.wire) {
            pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
            mesh.draw(pose.last(), g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(AtelierView.TEXTURE)),
                    q -> s.tab == 0 && doc.selection.contains(new Sel(q.bone(), q.cube())) ? 0xFFCFE4FF : 0xFFFFFFFF);
        }
        AtelierView.end(g);
        if (!s.preview.active() && s.tab == AtelierFx.TAB) {
            s.fx.distortView();
        }
        g.enableScissor(vx, vy, vx + vw, vy + vh);
        if (bare) {
            // Capture pilotée : le modèle seul, ni poignées ni arêtes de sélection.
        } else if (!s.preview.active() && s.tab == 2) {
            s.anim.overlay(g, mesh, camera, handle());
        } else if (s.tab == AtelierFx.TAB) {
            s.fx.overlay(g);
        } else if (!s.preview.active()) {
            edges(g, mouseX, mouseY);
            if (s.tab == 0) {
                gizmo(g, mouseX, mouseY);
            }
        }
        if (s.drag == AtelierScreen.MARQUEE) {
            int x0 = (int) Math.min(s.startX, mouseX), y0 = (int) Math.min(s.startY, mouseY);
            int w = Math.abs(mouseX - (int) s.startX), h = Math.abs(mouseY - (int) s.startY);
            g.fill(x0, y0, x0 + w, y0 + h, AtelierTheme.alpha(AtelierTheme.ARCANE, 0.12f));
            g.renderOutline(x0, y0, w, h, AtelierTheme.ARCANE);
        }
        decor.compass(g);
        g.disableScissor();
        int x = vx + vw - 4 * 15 - 3, y = vy + 4;
        if (vw > 90) {
            x = s.ui.iconButton(g, x, y, 14, AtelierIcons.FRAME, s.t("frame"), false, () -> s.act.run("frame"));
            x = s.ui.iconButton(g, x, y, 14, AtelierIcons.IMAGE, s.t("background"), false, () -> s.act.run("background"));
            x = s.ui.iconButton(g, x, y, 14, AtelierIcons.GRID, s.t("wire"), s.wire, () -> s.act.run("wire"));
            s.ui.iconButton(g, x, y, 14, AtelierIcons.PERSON, s.t("player"), s.player, () -> s.act.run("player"));
        }
        if (s.drag == AtelierScreen.GIZMO && dragPushed) {
            // Valeur du glissement, près du curseur.
            String value = AtelierBars.trim(applied) + (s.tool == 2 ? "°" : "");
            int w = s.font().width(value) + 8;
            AtelierUi.floating(g, mouseX + 10, mouseY - 14, w, 12);
            g.drawString(s.font(), value, mouseX + 14, mouseY - 12, AtelierTheme.AMBER, false);
        }
    }

    /** Arêtes : toutes en fil de fer ; contour bleu arcane des cubes choisis, blanc à 50 % du cube survolé. */
    private void edges(GuiGraphics g, int mouseX, int mouseY) {
        Sel over = null;
        if (s.tab == 0 && s.drag == 0 && !s.over.blocking() && s.inView(mouseX, mouseY) && s.ui.at(mouseX, mouseY) == null) {
            AtelierMesh.Hit hit = pick(mouseX, mouseY);
            over = hit == null ? null : new Sel(hit.quad().bone(), hit.quad().cube());
        }
        for (AtelierMesh.Quad q : s.mesh.quads) {
            Sel sel = new Sel(q.bone(), q.cube());
            boolean chosen = s.tab == 0 && (doc.selection.contains(sel) || doc.selection.contains(new Sel(q.bone(), -1)));
            boolean hovered = !chosen && sel.equals(over);
            if (!s.wire && !chosen && !hovered) {
                continue;
            }
            int color = chosen ? AtelierTheme.ARCANE : hovered ? 0x80FFFFFF : s.background == 2 ? 0xC0202830 : 0xC0C8D0E0;
            float[] p = q.p();
            for (int i = 0; i < 4; i++) {
                int j = (i + 1) % 4;
                AtelierView.line3(g, camera, p[i * 3], p[i * 3 + 1], p[i * 3 + 2], p[j * 3], p[j * 3 + 1], p[j * 3 + 2],
                        chosen ? 1.2f : hovered ? 1f : 0.6f, color);
            }
        }
    }

    // ---------------------------------------------------------------- poignées

    /** Longueur d'une poignée en pixels du modèle : à peu près constante à l'écran. */
    double handle() {
        return camera.dist * 2.6;
    }

    private static Quaternionf turn(Vec3 r) {
        return new Quaternionf().rotationZYX((float) Math.toRadians(r.z()), (float) Math.toRadians(r.y()),
                (float) Math.toRadians(r.x()));
    }

    /** Directions des trois poignées : axes du monde, ou ceux de l'élément choisi en espace local (déplacement). */
    private double[][] dirs() {
        double[][] out = {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
        Sel sel = doc.primary();
        if (s.prefs.space != 1 || s.tool != 0 || sel == null) {
            return out;
        }
        List<Vec3> chain = new ArrayList<>();
        Bone bone = doc.model().bone(sel.bone());
        for (int guard = 0; bone != null && guard < 64; guard++) {
            chain.add(0, bone.rotation());
            bone = doc.model().bone(bone.parent());
        }
        Quaternionf q = new Quaternionf();
        for (Vec3 r : chain) {
            q.mul(turn(r));
        }
        if (sel.cube() >= 0 && doc.cube(sel) != null) {
            q.mul(turn(doc.cube(sel).rotation()));
        }
        for (int a = 0; a < 3; a++) {
            Vector3f v = q.transform(new Vector3f((float) out[a][0], (float) out[a][1], (float) out[a][2]));
            out[a] = new double[] {v.x, v.y, v.z};
        }
        return out;
    }

    /** Point d'écran à {@code units} pixels de modèle du centre de la sélection le long d'une poignée. */
    float[] gizmoPoint(int axis, double units) {
        double[] c = doc.center(), d = dirs()[axis];
        return camera.project(c[0] + d[0] * units, c[1] + d[1] * units, c[2] + d[2] * units);
    }

    private void gizmo(GuiGraphics g, int mouseX, int mouseY) {
        if (doc.selection.isEmpty()) {
            return;
        }
        int over = s.drag == 0 && !s.over.blocking() ? axisAt(mouseX, mouseY) : -1;
        float[] origin = gizmoPoint(0, 0);
        for (int a = 0; a < 3 && origin != null; a++) {
            float[] end = gizmoPoint(a, handle());
            if (end == null) {
                continue;
            }
            boolean dragged = s.drag == AtelierScreen.GIZMO && s.dragAxis == a;
            int color = dragged || over == a ? AtelierTheme.AMBER : AtelierTheme.alpha(AtelierTheme.AXIS[a], 0.85f);
            AtelierView.line(g, origin[0], origin[1], end[0], end[1], dragged ? 3f : 2f, color);
            int r = s.tool == 2 ? 3 : 2;
            AtelierUi.soft(g, (int) end[0] - r, (int) end[1] - r, 2 * r + 1, 2 * r + 1, color);
        }
    }

    private int axisAt(double mx, double my) {
        if (doc.selection.isEmpty()) {
            return -1;
        }
        float[] origin = gizmoPoint(0, 0);
        for (int a = 0; a < 3 && origin != null; a++) {
            float[] end = gizmoPoint(a, handle());
            if (end == null) {
                continue;
            }
            double dx = end[0] - origin[0], dy = end[1] - origin[1];
            double l2 = dx * dx + dy * dy;
            double t = l2 < 1 ? 1 : Math.max(0.25, Math.min(1, ((mx - origin[0]) * dx + (my - origin[1]) * dy) / l2));
            if (Math.hypot(mx - origin[0] - t * dx, my - origin[1] - t * dy) < 5) {
                return a;
            }
        }
        return -1;
    }

    void dragGizmo(double mx, double my) {
        float[] origin = gizmoPoint(s.dragAxis, 0), unitPoint = gizmoPoint(s.dragAxis, 1);
        if (origin == null || unitPoint == null) {
            return;
        }
        double ax = unitPoint[0] - origin[0], ay = unitPoint[1] - origin[1];
        double perUnit = Math.max(0.05, Math.hypot(ax, ay));
        double total = s.tool == 2 ? mx - s.startX : ((mx - s.startX) * ax + (my - s.startY) * ay) / (perUnit * perUnit);
        double unit = s.tool == 2 ? (Screen.hasShiftDown() ? 1 : 5) : AtelierScreen.STEPS[s.step];
        double snapped = Math.round(total / unit) * unit;
        double delta = snapped - applied;
        if (delta == 0) {
            return;
        }
        double[] d = dirs()[s.dragAxis];
        if (!dragPushed) {
            doc.label(s.t("tool." + s.tool));
            doc.push();
            doc.label("");
            dragPushed = true;
        }
        applied = snapped;
        doc.transform(s.tool, d[0] * delta, d[1] * delta, d[2] * delta);
    }

    // ---------------------------------------------------------------- souris

    AtelierMesh.Hit pick(double mx, double my) {
        if (s.mesh == null) {
            return null;
        }
        Vector3f o = new Vector3f(), d = new Vector3f();
        camera.ray(mx, my, o, d);
        return s.mesh.pick(o, d, q -> !doc.locked.contains(q.bone()));
    }

    /** Peint sur le modèle à un point de l'écran (lancer de rayon jusqu'à la face, puis son pixel). */
    boolean paintAt(double mx, double my) {
        AtelierMesh.Hit hit = pick(mx, my);
        if (hit != null) {
            int[] p = s.side.stroke.texel(hit);
            s.side.stroke.paintPixel(p[0], p[1]);
        }
        return hit != null;
    }

    /** Clic gauche dans la vue : peinture, poignée, choix d'un cube, ou début d'un cadre de sélection. */
    void click(double mx, double my) {
        if (s.preview.active()) {
            return;
        }
        AtelierMesh.Hit hit = pick(mx, my);
        if (s.tab == 1) {
            if (hit != null) {
                int[] p = s.side.stroke.texel(hit);
                s.side.stroke.beginPaint(p[0], p[1]);
            }
            return;
        }
        int axis = axisAt(mx, my);
        if (axis >= 0) {
            settle();
            s.drag = AtelierScreen.GIZMO;
            s.dragAxis = axis;
            applied = 0;
            dragPushed = false;
        } else if (hit != null) {
            doc.select(new Sel(hit.quad().bone(), hit.quad().cube()), Screen.hasControlDown() || Screen.hasShiftDown());
        } else {
            s.drag = AtelierScreen.MARQUEE;
        }
    }

    /** Fin du cadre : les cubes dont le milieu projeté tombe dedans ; un simple clic dans le vide désélectionne. */
    void marquee(double mx, double my, boolean moved) {
        boolean add = Screen.hasControlDown() || Screen.hasShiftDown();
        if (!add) {
            doc.selection.clear();
        }
        if (Math.abs(mx - s.startX) + Math.abs(my - s.startY) <= 4) {
            return;
        }
        Map<Sel, double[]> shown = shown();
        for (Bone bone : doc.model().bones()) {
            for (int i = 0; i < bone.cubes().size(); i++) {
                // Milieu du cube là où il est affiché : la rotation et le pivot des os comptent.
                double[] b = box(shown, new Sel(bone.name(), i), bone.cubes().get(i));
                float[] p = camera.project((b[0] + b[3]) / 2, (b[1] + b[4]) / 2, (b[2] + b[5]) / 2);
                if (p != null && bone.visible() && !doc.locked.contains(bone.name())
                        && p[0] >= Math.min(s.startX, mx) && p[0] <= Math.max(s.startX, mx)
                        && p[1] >= Math.min(s.startY, my) && p[1] <= Math.max(s.startY, my)) {
                    doc.selection.add(new Sel(bone.name(), i));
                }
            }
        }
    }

    /** Menu du clic droit sans glisser. */
    List<AtelierUi.Item> menu() {
        List<AtelierUi.Item> items = new ArrayList<>();
        for (String id : new String[] {"frame", "center", "", "view.0", "view.1", "view.2", "view.3", "", "wire"}) {
            items.add(id.isEmpty() ? AtelierUi.Item.separator() : s.act.item(id));
        }
        if (s.tab == 0) {
            items.add(s.act.item("add_cube"));
        }
        return items;
    }

    // ---------------------------------------------------------------- caméra

    /** Point du plan de visée (face à la caméra, par le point regardé) sous la souris, en pixels du modèle. */
    private double[] under(double mx, double my) {
        Vector3f o = new Vector3f(), d = new Vector3f(), co = new Vector3f(), f = new Vector3f();
        camera.ray(mx, my, o, d);
        camera.ray(s.vx + s.vw / 2.0, s.vy + s.vh / 2.0, co, f);
        float denom = d.dot(f);
        if (Math.abs(denom) < 1e-4f) {
            return null;
        }
        float t = new Vector3f(camera.tx * 16, camera.ty * 16, camera.tz * 16).sub(o).dot(f) / denom;
        return new double[] {o.x + d.x * t, o.y + d.y * t, o.z + d.z * t};
    }

    /** Molette : zoom qui garde sous le curseur le point visé. */
    void zoom(double mx, double my, double amount) {
        tweenAt = 0;
        camera.setup(s.vx, s.vy, s.vw, s.vh, s.width, s.height);
        double[] before = under(mx, my);
        camera.zoom(amount);
        camera.setup(s.vx, s.vy, s.vw, s.vh, s.width, s.height);
        double[] after = under(mx, my);
        if (before != null && after != null) {
            camera.tx += (float) (before[0] - after[0]) / 16;
            camera.ty += (float) (before[1] - after[1]) / 16;
            camera.tz += (float) (before[2] - after[2]) / 16;
        }
    }

    void center() {
        double[] c = doc.center();
        camera.tx = (float) c[0] / 16;
        camera.ty = (float) c[1] / 16;
        camera.tz = (float) c[2] / 16;
    }

    /** Cadre la sélection (ou tout le modèle) : centre et distance d'après sa boîte englobante, en 250 ms. */
    void frame() {
        double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
        Map<Sel, double[]> shown = shown();
        for (Bone bone : doc.model().bones()) {
            for (int i = 0; i < bone.cubes().size(); i++) {
                if (!doc.selection.isEmpty() && !doc.selection.contains(new Sel(bone.name(), i))
                        && !doc.selection.contains(new Sel(bone.name(), -1))) {
                    continue;
                }
                // Boîte du cube là où il est affiché : la rotation et le pivot des os comptent.
                double[] b = box(shown, new Sel(bone.name(), i), bone.cubes().get(i));
                for (int k = 0; k < 3; k++) {
                    lo[k] = Math.min(lo[k], b[k]);
                    hi[k] = Math.max(hi[k], b[3 + k]);
                }
            }
        }
        double[] c = doc.center();
        double radius = 8;
        if (lo[0] <= hi[0]) {
            c = new double[] {(lo[0] + hi[0]) / 2, (lo[1] + hi[1]) / 2, (lo[2] + hi[2]) / 2};
            radius = Math.max(4, Math.sqrt(Math.pow(hi[0] - lo[0], 2) + Math.pow(hi[1] - lo[1], 2)
                    + Math.pow(hi[2] - lo[2], 2)) / 2);
        }
        float[] now = {camera.tx, camera.ty, camera.tz, camera.dist};
        System.arraycopy(now, 0, from, 0, 4);
        to[0] = (float) c[0] / 16;
        to[1] = (float) c[1] / 16;
        to[2] = (float) c[2] / 16;
        to[3] = (float) Math.max(0.4, Math.min(40, radius / 16 / Math.tan(Math.toRadians(22.5)) * 1.25));
        tweenAt = Util.getMillis();
    }

    /** Cadre une sphère (blocs) en 250 ms ou tout de suite ; {@code yaw} et {@code pitch} posés aussi. */
    void frameOn(double cx, double cy, double cz, double radius, float yaw, float pitch, boolean now) {
        camera.yaw = yaw;
        camera.pitch = pitch;
        System.arraycopy(new float[] {camera.tx, camera.ty, camera.tz, camera.dist}, 0, from, 0, 4);
        to[0] = (float) cx;
        to[1] = (float) cy;
        to[2] = (float) cz;
        to[3] = (float) Math.max(0.4, Math.min(40, radius / Math.tan(Math.toRadians(22.5)) * 1.05));
        // Tout de suite : le recadrage, déjà échu, se pose à la prochaine image.
        tweenAt = now ? 1 : Util.getMillis();
    }

    /** Vrai le temps d'une capture pilotée : la vue ne dessine ni poignées ni arêtes de sélection. */
    boolean bare;

    /** Cadre tout de suite, sans transition (captures pilotées : l'image suivante doit déjà être cadrée). */
    void frameNow() {
        frame();
        camera.tx = to[0];
        camera.ty = to[1];
        camera.tz = to[2];
        camera.dist = to[3];
        tweenAt = 0;
    }

    /** Avance le recadrage (sortie douce, horloge réelle) ; un déplacement de vue à la souris l'interrompt. */
    /** Vrai pendant le dessin d'une vue scindée qui n'a pas la main : sa caméra ne suit pas le cadrage animé. */
    boolean still;

    private void tween() {
        if (tweenAt == 0 || still) {
            return;
        }
        if (s.drag == AtelierScreen.PAN) {
            tweenAt = 0;
            return;
        }
        float t = Math.min(1f, (Util.getMillis() - tweenAt) / 250f);
        float e = 1 - (1 - t) * (1 - t) * (1 - t);
        camera.tx = from[0] + (to[0] - from[0]) * e;
        camera.ty = from[1] + (to[1] - from[1]) * e;
        camera.tz = from[2] + (to[2] - from[2]) * e;
        camera.dist = from[3] + (to[3] - from[3]) * e;
        if (t >= 1) {
            tweenAt = 0;
        }
    }
}
