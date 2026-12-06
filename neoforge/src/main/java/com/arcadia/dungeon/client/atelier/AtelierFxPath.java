package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.client.fx.FxPaths;
import com.arcadia.dungeon.client.fx.FxPreview;
import com.arcadia.dungeon.core.fx.FxColorTrack;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxPath;
import com.arcadia.dungeon.core.fx.FxProp;
import com.arcadia.dungeon.core.fx.FxTrail;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * Trajectoire et traînée dans le mode Effets : sections « Trajectoire » (préréglage, lisse, fermée, orientée, vers la
 * cible, tours, point choisi et ses coordonnées) et « Traînée » (source, os, durée, fin de largeur, effacement,
 * couleur de fin) du panneau Propriétés ; courbe et poignées dessinées sur la vue 3D, points tirés à la souris (au
 * sol à leur hauteur, Maj : en hauteur).
 */
final class AtelierFxPath {

    private static final int ROW = AtelierFxUi.ROW;
    private static final int PICK = 7;
    /** Hauteur de la cible d'aperçu au-dessus de l'effet (poitrine), comme {@code FxPreview}. */
    private static final double TARGET_Y = 1.2;
    private final AtelierFxProps props;
    private final AtelierFx fx;
    private final AtelierScreen s;
    /** Point choisi de la trajectoire (poignée allumée, coordonnées, ajout et retrait), -1 : aucun. */
    int point = -1;
    private final float[] tmp = new float[3];
    private final Vector3f origin = new Vector3f();
    private final Vector3f dir = new Vector3f();

    AtelierFxPath(AtelierFxProps props, AtelierFx fx) {
        this.props = props;
        this.fx = fx;
        this.s = fx.s;
    }

    // ---------------------------------------------------------------- panneau

    /** Sections trajectoire (toute forme visible) et traînée (calque traînée) ; rend le y suivant. */
    int draw(GuiGraphics g, int x, int y, int w, FxLayer l, AtelierFxProps.Edit edit, boolean on) {
        if (l.type.kind == FxLayerType.Kind.SCREEN || l.type.kind == FxLayerType.Kind.AUDIO) {
            return y;
        }
        y = fold(g, x, y, w, "path");
        if (AtelierFxUi.open("path")) {
            y = path(g, x, y, w, l, edit, on);
        }
        if (l.type == FxLayerType.TRAIL) {
            y = fold(g, x, y, w, "trail");
            if (AtelierFxUi.open("trail")) {
                y = trail(g, x, y, w, l, edit, on);
            }
        }
        return y;
    }

    private int path(GuiGraphics g, int x, int y, int w, FxLayer l, AtelierFxProps.Edit edit, boolean on) {
        FxPath p = l.path;
        String title = s.t("fx.path.on");
        y = toggle(g, x, y, w, "fx.path.on", title, p != null, on, () -> edit.run(title, "",
                c -> FxEdit.path(c, c.path == null ? FxPath.preset("arc") : null)));
        if (p == null) {
            point = -1;
            return y;
        }
        point = Math.min(point, p.count() - 1);
        if (props.row(y)) {
            List<String> shown = FxPath.PRESETS.stream().map(v -> s.t("fx.path.preset." + v)).toList();
            String label = s.t("fx.path.preset");
            Runnable open = () -> s.popup("fx.path.preset", shown, picked -> edit.run(label, "",
                    c -> FxEdit.path(c, FxPath.preset(FxPath.PRESETS.get(shown.indexOf(picked))))));
            y = AtelierFxUi.choice(s, g, x, y, w, "fxchoose:path", label, s.t("fx.path.pick"),
                    on ? open : () -> { });
        } else {
            y += ROW;
        }
        for (String flag : FxPath.FLAGS) {
            boolean value = switch (flag) {
                case "smooth" -> p.smooth;
                case "closed" -> p.closed;
                case "orient" -> p.orient;
                default -> p.target;
            };
            String label = s.t("fx.path." + flag);
            y = toggle(g, x, y, w, "fx.path." + flag, label, value, on, () -> edit.run(label, "",
                    c -> FxEdit.path(c, c.path.with(flag, String.valueOf(!value)))));
        }
        String loops = s.t("fx.path.loops");
        y = props.slider(g, x, y, w, "t:loops", loops, p.loops, FxPath.MIN_LOOPS, FxPath.MAX_LOOPS, 4, false,
                v -> edit.run(loops, "t:loops", c -> FxEdit.path(c, c.path.with("loops", String.valueOf(v)))), on);
        if (props.row(y) && on) {
            String[] names = {"<", ">", "+", "-"};
            int[] icons = {AtelierIcons.CHEVRON_LEFT, AtelierIcons.CHEVRON_RIGHT, AtelierIcons.PLUS,
                    AtelierIcons.MINUS};
            String label = s.t("fx.path.point") + " " + (point < 0 ? "-" : (point + 1) + "/" + p.count());
            y = AtelierFxUi.segments(s, g, x, y, w, label, names, icons, -1, i -> pointButton(i, p, edit));
        } else {
            y += ROW;
        }
        if (point >= 0) {
            String[] axes = {"x", "y", "z"};
            for (int a = 0; a < 3; a++) {
                int axis = a;
                int i = point;
                float v = axis == 0 ? p.x(i) : axis == 1 ? p.y(i) : p.z(i);
                String label = s.t("fx.path.axis." + axes[a]);
                y = props.slider(g, x, y, w, "t:" + axes[a], label, v, -FxPath.REACH, FxPath.REACH, 8, false,
                        n -> edit.run(label, "t:" + axes[axis], c -> FxEdit.path(c, moveAxis(c.path, i, axis, n))),
                        on);
            }
        }
        if (props.row(y)) {
            g.drawString(s.font(), AtelierUi.fit(s.font(), s.t("fx.path.hint"), w - 4), x + 2, y + 3,
                    AtelierTheme.TEXT_OFF, false);
        }
        return y + ROW;
    }

    private void pointButton(int i, FxPath p, AtelierFxProps.Edit edit) {
        switch (i) {
            case 0 -> point = point <= 0 ? p.count() - 1 : point - 1;
            case 1 -> point = (point + 1) % p.count();
            case 2 -> {
                int at = Math.max(0, point < 0 ? p.count() - 1 : point);
                edit.run(s.t("fx.path.add"), "", c -> FxEdit.path(c, c.path.insert(Math.min(at, c.path.count() - 1))));
                point = Math.min(FxPath.MAX_POINTS - 1, at + 1);
            }
            default -> {
                if (point >= 0) {
                    int at = point;
                    edit.run(s.t("fx.path.remove"), "", c -> FxEdit.path(c, c.path.remove(at)));
                    point = Math.max(0, point - 1);
                }
            }
        }
    }

    static FxPath moveAxis(FxPath p, int i, int axis, float v) {
        if (i < 0 || i >= p.count()) {
            return p;
        }
        return p.move(i, axis == 0 ? v : p.x(i), axis == 1 ? v : p.y(i), axis == 2 ? v : p.z(i));
    }

    private int trail(GuiGraphics g, int x, int y, int w, FxLayer l, AtelierFxProps.Edit edit, boolean on) {
        FxTrail t = l.trail;
        if (props.row(y) && on) {
            String label = s.t("fx.trail.source");
            String[] names = {s.t("fx.trail.source.layer"), s.t("fx.trail.source.bone")};
            y = AtelierFxUi.segments(s, g, x, y, w, label, names, null, t.followsBone() ? 1 : 0,
                    i -> edit.run(label, "", c -> FxEdit.trail(c, i == 0 ? c.trail.with("bone", "")
                            : c.trail.with("bone", c.trail.bone().isEmpty() ? firstBone() : c.trail.bone()))));
        } else {
            y += ROW;
        }
        if (t.followsBone()) {
            List<String> bones = bones();
            String label = s.t("fx.trail.bone");
            if (bones.isEmpty() || !props.row(y)) {
                y = props.text(g, x, y, w, "trail_bone", label, t.bone());
            } else {
                Consumer<String> set = b -> edit.run(label, "", c -> FxEdit.trail(c, c.trail.with("bone", b)));
                y = AtelierFxUi.choice(s, g, x, y, w, "fxchoose:trail_bone", label, t.bone(),
                        on ? () -> s.popup("fx.trail.bone", bones, set) : () -> { });
            }
        }
        for (var p : FxTrail.NUMBERS) {
            String name = p.name();
            String label = s.t("fx.trail." + name);
            y = props.slider(g, x, y, w, "r:" + name, label, t.number(name), p.min(), p.max(),
                    p.integer() ? p.max() - p.min() : 1, p.integer(),
                    v -> edit.run(label, "r:" + name, c -> FxEdit.trail(c, c.trail.with(name, v))), on);
        }
        if (on) {
            y = props.text(g, x, y, w, "trail_color_end", s.t("fx.trail.color_end"), t.colorEnd() == 0 ? ""
                    : FxColorTrack.format(t.colorEnd()));
        }
        return y;
    }

    /** Os du modèle ouvert (celui qui sert de mannequin), dans l'ordre du modèle. */
    private List<String> bones() {
        List<String> out = new ArrayList<>();
        s.doc.model().bones().forEach(b -> {
            if (com.arcadia.dungeon.core.fx.FxBindings.bone(b.name())) {
                out.add(b.name());
            }
        });
        return out;
    }

    /** Bout de lame, sinon os d'arme ou de main du modèle ouvert, sinon le premier, sinon « weapon ». */
    String firstBone() {
        List<String> bones = bones();
        // Le bout d'une lame d'abord : c'est lui qui trace le coup.
        for (String b : bones) {
            if (b.contains("blade") || b.contains("tip") || b.contains("sword")) {
                return b;
            }
        }
        for (String b : AtelierAnimFx.WEAPON_BONES) {
            if (bones.contains(b)) {
                return b;
            }
        }
        return bones.isEmpty() ? "weapon" : bones.get(0);
    }

    /** Saisie validée : couleur de fin ({@code trail_color_end}) ou os tapé ({@code trail_bone}). */
    void commit(String field, String value) {
        Draft d = fx.draft();
        String v = value.strip();
        UnaryOperator<FxLayer> op;
        try {
            if (field.equals("trail_bone")) {
                op = c -> FxEdit.trail(c, c.trail.with("bone", v));
                op.apply(FxEdit.trail(com.arcadia.dungeon.core.fx.FxPresets.layer(FxLayerType.TRAIL, 10, ""), null));
            } else {
                if (!v.isEmpty() && FxColorTrack.parse(v) == null) {
                    throw new IllegalArgumentException();
                }
                op = c -> FxEdit.trail(c, c.trail.with("color_end", v));
            }
        } catch (IllegalArgumentException e) {
            s.say("bad_number", AtelierTheme.DANGER);
            return;
        }
        FxLayer l = d.selected();
        if (l != null && l.type == FxLayerType.TRAIL) {
            props.layerEdit(d, d.layer, s.t("fx.section.trail"), op);
        }
    }

    private int fold(GuiGraphics g, int x, int y, int w, String key) {
        return AtelierFxUi.fold(s, g, x, y + 2, w, key, s.t("fx.section." + key), props.row(y + 2));
    }

    private int toggle(GuiGraphics g, int x, int y, int w, String id, String label, boolean value, boolean on,
                       Runnable flip) {
        return props.row(y) ? AtelierFxUi.toggle(s, g, x, y, w, id, label, value, on ? flip : () -> { }) : y + ROW;
    }

    // ---------------------------------------------------------------- vue 3D

    /** Point {@code i} de la trajectoire du calque choisi, en pixels du repère de l'Atelier, dans {@link #tmp}. */
    private void world(FxLayer l, float local, int i, float u) {
        if (i >= 0) {
            FxPaths.previewPoint(l.path, i, tmp);
        } else {
            FxPaths.previewSample(l.path, u, tmp);
        }
        // Décalage du calque : droite du lanceur tourné vers +z = -x.
        tmp[0] = (tmp[0] - l.prop(FxProp.X, local)) * 16;
        tmp[1] = (tmp[1] + l.prop(FxProp.Y, local)) * 16;
        tmp[2] = (tmp[2] + l.prop(FxProp.Z, local)) * 16;
    }

    private float local(FxLayer l) {
        return Math.max(0, Math.min(l.span(), fx.time() - l.start));
    }

    /** Courbe, poignées et point courant du calque choisi, par-dessus la vue. */
    void overlay(GuiGraphics g) {
        FxLayer l = fx.draft().selected();
        if (l == null || l.path == null) {
            return;
        }
        float local = local(l);
        // Cible d'aperçu active : le trajet joué (étiré jusqu'à elle) en trait plein ; la courbe de base, qu'on
        // modifie par ses poignées, reste en trait pâle devant le lanceur.
        boolean aimed = l.path.target && FxPreview.hasTarget();
        float[] prev = null;
        for (int k = 0; k <= 48; k++) {
            world(l, local, -1, k / 48f);
            float[] p = s.camera.project(tmp[0], tmp[1], tmp[2]);
            if (p != null && prev != null) {
                AtelierFxUi.line(g, prev[0], prev[1], p[0], p[1], 1.2f,
                        AtelierTheme.alpha(AtelierTheme.ARCANE, aimed ? 0.35f : 0.8f));
            }
            prev = p;
        }
        if (aimed) {
            prev = null;
            for (int k = 0; k <= 48; k++) {
                FxPaths.previewTargetSample(l.path, k / 48f, FxPreview.targetX(), TARGET_Y, FxPreview.targetZ(), tmp);
                tmp[0] = (tmp[0] - l.prop(FxProp.X, local)) * 16;
                tmp[1] = (tmp[1] + l.prop(FxProp.Y, local)) * 16;
                tmp[2] = (tmp[2] + l.prop(FxProp.Z, local)) * 16;
                float[] p = s.camera.project(tmp[0], tmp[1], tmp[2]);
                if (p != null && prev != null) {
                    AtelierFxUi.line(g, prev[0], prev[1], p[0], p[1], 1.8f, AtelierTheme.alpha(AtelierTheme.ARCANE, 0.95f));
                }
                prev = p;
            }
        }
        for (int i = 0; i < l.path.count(); i++) {
            world(l, local, i, 0);
            float[] p = s.camera.project(tmp[0], tmp[1], tmp[2]);
            if (p == null) {
                continue;
            }
            int c = i == point ? AtelierTheme.AMBER : AtelierTheme.TEXT;
            int r = i == point ? 4 : 3;
            g.fill(Math.round(p[0]) - r - 1, Math.round(p[1]) - r - 1, Math.round(p[0]) + r + 1,
                    Math.round(p[1]) + r + 1, 0xC0000000);
            g.fill(Math.round(p[0]) - r, Math.round(p[1]) - r, Math.round(p[0]) + r, Math.round(p[1]) + r, c);
        }
        // Cible ou direction : un trait vers l'avant (+z), la courbe s'y étire quand le jeu fournit une cible.
        if (l.path.target && !aimed) {
            float[] a = s.camera.project(0, 8, 0);
            float[] b = s.camera.project(0, 8, Math.max(2, l.path.reach()) * 16);
            if (a != null && b != null) {
                AtelierFxUi.line(g, a[0], a[1], b[0], b[1], 1, AtelierTheme.alpha(AtelierTheme.AMBER, 0.45f));
            }
        }
    }

    /** Poignée {@code i} du calque choisi en pixels de l'écran, {@code null} sans elle (auto-test). */
    float[] handleScreen(int i) {
        FxLayer l = fx.draft().selected();
        if (l == null || l.path == null || i < 0 || i >= l.path.count()) {
            return null;
        }
        world(l, local(l), i, 0);
        return s.camera.project(tmp[0], tmp[1], tmp[2]);
    }

    /** Clic gauche dans la vue : prend la poignée la plus proche et commence à la tirer ; faux si aucune. */
    boolean press(double mx, double my) {
        Draft d = fx.draft();
        FxLayer l = d.selected();
        if (l == null || l.path == null || d.flag(d.layer, AtelierFxSession.LOCKED)) {
            return false;
        }
        float local = local(l);
        int best = -1;
        double bestD = PICK * PICK;
        for (int i = 0; i < l.path.count(); i++) {
            world(l, local, i, 0);
            float[] p = s.camera.project(tmp[0], tmp[1], tmp[2]);
            double dd = p == null ? Double.MAX_VALUE : (p[0] - mx) * (p[0] - mx) + (p[1] - my) * (p[1] - my);
            if (dd < bestD) {
                bestD = dd;
                best = i;
            }
        }
        if (best < 0) {
            return false;
        }
        point = best;
        int index = d.layer;
        int i = best;
        world(l, local, i, 0);
        float px = tmp[0], py = tmp[1], pz = tmp[2];
        float ox = -l.prop(FxProp.X, local), oy = l.prop(FxProp.Y, local), oz = l.prop(FxProp.Z, local);
        String label = s.t("fx.path.drag");
        fx.begin((x, y) -> {
            s.camera.ray(x, y, origin, dir);
            float hx, hy, hz;
            if (Screen.hasShiftDown()) {
                // En hauteur : plan vertical face à la caméra passant par le point.
                float nx = dir.x, nz = dir.z;
                float len = (float) Math.sqrt(nx * nx + nz * nz);
                if (len < 1e-4f) {
                    return;
                }
                nx /= len;
                nz /= len;
                float den = dir.x * nx + dir.z * nz;
                if (Math.abs(den) < 1e-5f) {
                    return;
                }
                float k = ((px - origin.x) * nx + (pz - origin.z) * nz) / den;
                hx = px;
                hy = origin.y + dir.y * k;
                hz = pz;
            } else {
                // Au sol, à la hauteur du point.
                if (Math.abs(dir.y) < 1e-5f) {
                    return;
                }
                float k = (py - origin.y) / dir.y;
                if (k < 0) {
                    return;
                }
                hx = origin.x + dir.x * k;
                hy = py;
                hz = origin.z + dir.z * k;
            }
            // Retour au repère de la courbe : x à droite du lanceur (-x de la vue), sans le décalage du calque.
            float lx = -(hx / 16 - ox);
            float ly = hy / 16 - oy;
            float lz = hz / 16 - oz;
            d.change(label, "t:drag", e -> FxEdit.setLayer(e, index, FxEdit.path(e.layers().get(index),
                    e.layers().get(index).path.move(i, lx, ly, lz))));
        });
        return true;
    }
}
