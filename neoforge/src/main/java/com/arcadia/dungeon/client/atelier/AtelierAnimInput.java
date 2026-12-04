package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimCurve;
import com.arcadia.dungeon.core.anim.IkRig;
import net.minecraft.client.gui.screens.Screen;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * Entrées de l'onglet « Animer » : table des actions à raccourci réassignables, clics et glissers sur les pistes
 * d'os (clés) et les courbes (clés, poignées de Bézier), dans la vue (os, poignées d'axe, poignées de cinématique
 * inverse), et menus contextuels. Le reste de la ligne de temps (règle, événements, bibliothèque, panoramique,
 * molette) est dans {@link AtelierAnimTrackInput}.
 */
final class AtelierAnimInput {

    /** Actions à raccourci : l'identifiant est la clé de traduction du libellé ; touche 0 : aucune par défaut. */
    static final List<AtelierKeys.Def> KEYS = List.of(
            def("anim.play", GLFW.GLFW_KEY_SPACE, 0),
            def("anim.key", GLFW.GLFW_KEY_K, 0),
            def("anim.curves", GLFW.GLFW_KEY_F3, 0),
            def("anim.delete_keys", GLFW.GLFW_KEY_DELETE, 0),
            def("anim.first", GLFW.GLFW_KEY_HOME, 0),
            def("anim.last", GLFW.GLFW_KEY_END, 0),
            def("anim.prev_tick", GLFW.GLFW_KEY_LEFT, 0),
            def("anim.next_tick", GLFW.GLFW_KEY_RIGHT, 0),
            def("anim.onion", GLFW.GLFW_KEY_O, 0),
            def("anim.interp_next", GLFW.GLFW_KEY_T, 0),
            def("anim.marker", GLFW.GLFW_KEY_M, 0),
            def("anim.copy", GLFW.GLFW_KEY_C, AtelierKeys.CTRL),
            def("anim.paste", GLFW.GLFW_KEY_V, AtelierKeys.CTRL),
            def("anim.paste_mirror", GLFW.GLFW_KEY_V, AtelierKeys.CTRL | AtelierKeys.SHIFT),
            def("anim.duplicate", GLFW.GLFW_KEY_D, AtelierKeys.CTRL),
            def("anim.event_search", GLFW.GLFW_KEY_E, 0),
            def("anim.view_all", GLFW.GLFW_KEY_BACKSLASH, 0),
            def("anim.copy_pose", 0, 0),
            def("anim.mirror_pose", 0, 0),
            def("anim.loop", 0, 0),
            def("anim.entity", 0, 0),
            def("anim.tool.0", 0, 0),
            def("anim.tool.1", 0, 0),
            def("anim.tool.2", 0, 0));

    private final AtelierAnimClip ed;
    private final AtelierAnimPose poses;
    private final AtelierAnimTimeline tl;
    private final AtelierAnimPanels panels;
    final AtelierAnimTrackInput track;
    private double lastX, lastY;
    private boolean dragPushed;
    private final Vector3f planeNormal = new Vector3f();
    private final double[] planePoint = new double[3];

    AtelierAnimInput(AtelierAnimClip ed, AtelierAnimPose poses, AtelierAnimTimeline tl, AtelierAnimPanels panels) {
        this.ed = ed;
        this.poses = poses;
        this.tl = tl;
        this.panels = panels;
        this.track = new AtelierAnimTrackInput(ed, tl, poses);
    }

    private static AtelierKeys.Def def(String id, int key, int mods) {
        return new AtelierKeys.Def(id, key, mods, AtelierKeys.ANIM);
    }

    // ---------------------------------------------------------------- actions nommées, clavier

    /** Vrai si Suppr, copier, coller et dupliquer visent les événements choisis plutôt que les clés. */
    private boolean onEvents() {
        ed.events.prune();
        return ed.events.focus && !ed.events.selected.isEmpty();
    }

    /** Exécute une action de {@link #KEYS} ; faux si l'identifiant n'est pas de cet onglet. */
    boolean run(String id) {
        switch (id) {
            case "anim.play" -> ed.playing = !ed.playing;
            case "anim.key" -> ed.keySelected();
            case "anim.curves" -> ed.curves = !ed.curves;
            case "anim.delete_keys" -> {
                if (onEvents()) {
                    ed.events.delete();
                } else {
                    ed.deleteKeys();
                }
            }
            case "anim.first" -> ed.playhead(0);
            case "anim.last" -> ed.playhead(ed.clip.length);
            case "anim.prev_tick" -> ed.playhead(ed.tick() - 1);
            case "anim.next_tick" -> ed.playhead(ed.tick() + 1);
            case "anim.onion" -> ed.onion = !ed.onion;
            case "anim.interp_next" -> ed.interp(-1);
            case "anim.marker" -> ed.marker();
            case "anim.copy" -> {
                if (onEvents()) {
                    ed.events.copy();
                } else if (ed.copyKeys() == 0) {
                    poses.copyPose();
                }
            }
            case "anim.paste" -> {
                if (ed.events.focus && ed.events.paste(ed.tick()) > 0) {
                    return true;
                }
                if (ed.pasteKeys() == 0) {
                    poses.pastePose(false);
                }
            }
            case "anim.paste_mirror" -> {
                if (ed.pasteKeys() == 0) {
                    poses.pastePose(true);
                }
            }
            case "anim.duplicate" -> duplicate();
            case "anim.event_search" -> tl.library.search();
            case "anim.view_all" -> tl.fit();
            case "anim.copy_pose" -> poses.copyPose();
            case "anim.mirror_pose" -> poses.mirrorPose();
            case "anim.loop" -> ed.loop = !ed.loop;
            case "anim.entity" -> ed.entity(!ed.entity);
            case "anim.tool.0" -> ed.tool = 0;
            case "anim.tool.1" -> ed.tool = 1;
            case "anim.tool.2" -> ed.tool = 2;
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Ctrl+D : copie des événements choisis, ou des clés choisies, juste après elles. */
    private void duplicate() {
        if (onEvents()) {
            ed.events.duplicate();
            return;
        }
        if (ed.selected.isEmpty() || ed.copyKeys() == 0) {
            return;
        }
        float head = ed.playhead;
        ed.playhead = Math.min(ed.clip.length, ed.selected.last() + 2);
        ed.pasteKeys();
        ed.playhead(head);
    }

    /**
     * Touches fixes de l'onglet, hors actions nommées : virgule et point (tick précédent, suivant) et Ctrl+Maj+Z
     * (rétablir). Vrai si la touche est prise.
     */
    boolean keyPressed(int key) {
        if (key == GLFW.GLFW_KEY_COMMA && !Screen.hasControlDown()) {
            ed.playhead(ed.tick() - 1);
        } else if (key == GLFW.GLFW_KEY_PERIOD && !Screen.hasControlDown()) {
            ed.playhead(ed.tick() + 1);
        } else if (key == GLFW.GLFW_KEY_Z && Screen.hasControlDown() && Screen.hasShiftDown()) {
            ed.redo();
        } else {
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- souris

    /** Os de la piste sous le curseur (une rangée de canaux vaut son os), ou {@code null}. */
    private AtelierAnimRows.Row rowAt(double my) {
        return my < tl.bonesTop() ? null : tl.rows.rowAt(my);
    }

    /** Clic dans la ligne de temps ou dans la vue (os, poignée d'axe, poignée IK). Vrai si le clic est pris. */
    boolean click(double mx, double my, int button, AtelierMesh rest, AtelierView.Camera camera, double handle,
                  boolean inView) {
        if (button != 0) {
            return false;
        }
        lastX = mx;
        lastY = my;
        dragPushed = false;
        if (tl.inside(mx, my)) {
            if (track.click(mx, my) || my < tl.bonesTop()) {
                return true;
            }
            int tick = tl.tickAt(mx);
            ed.events.focus = false;
            if (ed.curves) {
                int[] grip = tl.curvesView.handleAt(mx, my);
                int[] key = grip == null ? tl.curvesView.keyAt(mx, my) : null;
                if (grip != null || key != null) {
                    tl.curvesView.freeze();
                    if (key != null) {
                        ed.selectKey(key[1], Screen.hasShiftDown());
                    }
                    ed.drag = grip != null ? 6 : 5;
                    ed.dragChannel = grip != null ? grip[0] : key[0];
                    ed.dragTick = grip != null ? grip[1] : key[1];
                    ed.dragSide = grip != null ? grip[2] : 0;
                    return true;
                }
                ed.drag = 1;
                ed.playhead(tick);
                return true;
            }
            AtelierAnimRows.Row row = rowAt(my);
            if (row != null && AtelierAnimTrackInput.keyOn(ed, row.bone(), tick)) {
                if (!row.bone().equals(ed.bone)) {
                    poses.selectBone(row.bone());
                }
                if (!ed.selected.contains(tick)) {
                    ed.selectKey(tick, Screen.hasShiftDown() || Screen.hasControlDown());
                }
                ed.drag = 2;
                ed.dragTick = tick;
                return true;
            }
            ed.selected.clear();
            ed.drag = 1;
            ed.playhead(tick);
            return true;
        }
        if (!inView || ed.entity) {
            return false;
        }
        return view(mx, my, rest, camera, handle);
    }

    /** Clic dans la vue : poignée IK, poignée d'axe, sinon l'os sous le curseur. */
    private boolean view(double mx, double my, AtelierMesh rest, AtelierView.Camera camera, double handle) {
        if (ed.tool == 2) {
            for (IkRig.Chain chain : poses.rig().chains) {
                double[] t = poses.tip(chain);
                float[] p = t == null ? null : camera.project(t[0], t[1], t[2]);
                if (p != null && Math.abs(p[0] - mx) < 7 && Math.abs(p[1] - my) < 7) {
                    ed.drag = 4;
                    ed.dragChain = chain;
                    ed.bone = chain.bones().get(chain.bones().size() - 1);
                    Vector3f o = new Vector3f();
                    camera.ray(mx, my, o, planeNormal);
                    System.arraycopy(t, 0, planePoint, 0, 3);
                    return true;
                }
            }
        } else {
            for (int a = 0; a < 3; a++) {
                float[] p = poses.axisPoint(camera, a, handle);
                if (p != null && Math.abs(p[0] - mx) < 7 && Math.abs(p[1] - my) < 7) {
                    ed.drag = 3;
                    ed.dragAxis = a;
                    return true;
                }
            }
        }
        Vector3f o = new Vector3f(), d = new Vector3f();
        camera.ray(mx, my, o, d);
        AtelierMesh.Hit hit = poses.mesh(rest).pick(o, d, q -> true);
        if (hit != null) {
            poses.selectBone(hit.quad().bone());
            return true;
        }
        return false;
    }

    boolean dragged(double mx, double my, AtelierView.Camera camera) {
        int drag = ed.drag;
        if (drag == 0) {
            return false;
        }
        if (track.dragged(mx, my)) {
            return true;
        }
        int tick = tl.tickAt(mx);
        if (drag == 1) {
            ed.playhead(tick);
            return true;
        }
        if (!dragPushed && (drag != 2 || tick != ed.dragTick)) {
            ed.push();
            dragPushed = true;
        }
        if (drag == 2) {
            ed.moveKeys(tick - ed.dragTick);
            ed.dragTick = ed.selected.contains(tick) ? tick : ed.dragTick;
        } else if (drag == 3) {
            // 0,5° par pixel (ou 0,05 pixel de modèle en déplacement) ; Maj = cinq fois plus fin.
            double amount = ((mx - lastX) - (my - lastY)) * (ed.tool == 0 ? 0.5 : 0.05) * (Screen.hasShiftDown() ? 0.2 : 1);
            ed.nudge(ed.tool * 3 + ed.dragAxis, amount);
        } else if (drag == 4) {
            Vector3f o = new Vector3f(), d = new Vector3f();
            camera.ray(mx, my, o, d);
            float denom = d.dot(planeNormal);
            if (Math.abs(denom) > 1.0e-5) {
                float t = (float) (((planePoint[0] - o.x) * planeNormal.x + (planePoint[1] - o.y) * planeNormal.y
                        + (planePoint[2] - o.z) * planeNormal.z) / denom);
                poses.ik(ed.dragChain, o.x + d.x * t, o.y + d.y * t, o.z + d.z * t);
            }
        } else {
            AnimCurve c = ed.layer().curve(ed.bone, ed.dragChannel, false);
            AnimCurve.Key k = c == null ? null : c.at(ed.dragTick);
            double[] range = tl.curvesView.range();
            if (k != null && drag == 5) {
                k.value -= (my - lastY) * (range[1] - range[0]) / tl.curvesView.span();
                c.recalc();
                ed.changed(true);
            } else if (k != null) {
                bezier(c, k, mx, my, range);
            }
        }
        lastX = mx;
        lastY = my;
        return true;
    }

    /** Poignée de Bézier tirée : la clé passe en poignées libres, le côté tiré suit le curseur sans croiser sa voisine. */
    private void bezier(AnimCurve c, AnimCurve.Key k, double mx, double my, double[] range) {
        int i = c.keys().indexOf(k);
        double t = tl.tickAtExact(mx) - k.tick;
        double v = tl.curvesView.valueAt(my, range) - k.value;
        k.handle = AnimCurve.FREE;
        if (ed.dragSide == 0) {
            k.lt = Math.max(i > 0 ? c.keys().get(i - 1).tick - k.tick : 0, Math.min(0, t));
            k.lv = v;
        } else {
            k.rt = Math.min(i < c.keys().size() - 1 ? c.keys().get(i + 1).tick - k.tick : 0, Math.max(0, t));
            k.rv = v;
        }
        ed.changed(true);
    }

    boolean released() {
        if (track.released()) {
            return true;
        }
        boolean was = ed.drag != 0;
        ed.drag = 0;
        ed.dragChain = null;
        return was;
    }

    // ---------------------------------------------------------------- menus contextuels

    /**
     * Clic droit : menu d'un état de la liste, de la règle, d'un bloc ou d'une piste d'événements, d'une clé ou d'une
     * piste d'os. Chaque menu de la ligne de temps propose d'ajouter un événement à l'instant visé.
     */
    boolean contextClick(double mx, double my) {
        String state = panels.stateAt(mx, my);
        if (state != null) {
            if (!state.equals(ed.state)) {
                ed.state(state);
            }
            ed.screen.contextMenu(panels.stateMenu());
            return true;
        }
        if (!tl.inside(mx, my) || my < tl.ruler() || tl.library.inside(mx, my)) {
            return false;
        }
        boolean header = mx < tl.left();
        int tick = tl.tickAt(mx);
        if (my < tl.body()) {
            if (header) {
                return false;
            }
            ed.playhead(tick);
            ed.screen.contextMenu(panels.rulerMenu());
            return true;
        }
        int type = tl.track.typeAt(my);
        if (type != -1) {
            int block = header ? -1 : tl.track.blockAt(mx, my);
            if (block >= 0) {
                if (!ed.events.selected.contains(ed.clip.events.get(block))) {
                    ed.events.select(block, false);
                }
                ed.screen.contextMenu(panels.blockMenu(ed.clip.events.get(block).at()));
            } else {
                ed.events.focus = true;
                ed.screen.contextMenu(panels.laneMenu(header ? ed.tick() : tick));
            }
            return true;
        }
        if (ed.curves) {
            int[] key = header ? null : tl.curvesView.keyAt(mx, my);
            if (key != null && !ed.selected.contains(key[1])) {
                ed.selectKey(key[1], false);
            }
            if (key == null && !header) {
                ed.playhead(tick);
            }
            ed.screen.contextMenu(key != null ? panels.keyMenu(key[1]) : panels.trackMenu(tick));
            return true;
        }
        AtelierAnimRows.Row row = rowAt(my);
        if (row == null) {
            ed.screen.contextMenu(panels.trackMenu(tick));
            return true;
        }
        if (!row.bone().equals(ed.bone)) {
            poses.selectBone(row.bone());
        }
        ed.events.focus = false;
        if (!header && AtelierAnimTrackInput.keyOn(ed, row.bone(), tick)) {
            if (!ed.selected.contains(tick)) {
                ed.selectKey(tick, false);
            }
            ed.screen.contextMenu(panels.keyMenu(tick));
        } else if (header) {
            ed.screen.contextMenu(panels.boneMenu(row.bone(), tl.rows));
        } else {
            ed.playhead(tick);
            ed.screen.contextMenu(panels.trackMenu(tick));
        }
        return true;
    }

    /** Entrées « ajouter un événement ici » d'un menu de la ligne de temps. */
    static List<AtelierUi.Item> addItems(AtelierAnimClip ed, int tick) {
        List<AtelierUi.Item> out = new ArrayList<>();
        for (int t = 0; t < 3; t++) {
            int type = t;
            out.add(new AtelierUi.Item(ed.tr("anim.lane.add." + t).getString(),
                    () -> ed.screen.anim.input.track.addPopup(type, tick)));
        }
        return out;
    }
}
