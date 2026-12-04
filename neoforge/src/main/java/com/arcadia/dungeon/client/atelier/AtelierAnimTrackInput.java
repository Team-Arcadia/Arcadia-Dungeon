package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimCurve;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.anim.EventLanes;
import com.arcadia.dungeon.core.fx.FxBindings;
import net.minecraft.client.gui.screens.Screen;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * Souris dans la ligne de temps : règle (tête de lecture, repères et début de boucle tirés), section des événements
 * (blocs choisis et tirés en groupe, aimantés aux ticks et aux repères ; cadre de sélection ; double-clic ou « + »
 * pour ajouter), pistes d'os (clés choisies et tirées), courbes (clés et poignées de Bézier), bibliothèque (ligne
 * tirée sur une piste ou sur un os de la vue), clic du milieu (panoramique) et molette (défilement, Ctrl : zoom au
 * curseur, Maj : défilement dans le temps).
 */
final class AtelierAnimTrackInput {

    /** Gestes propres à la ligne de temps (valeurs de {@link AtelierAnimClip#drag}, après celles de 1 à 6). */
    static final int MARKER = 10, LOOP = 11, RECT = 12, BLOCKS = 13, LIBRARY = 14, PAN = 15;

    private final AtelierAnimClip ed;
    private final AtelierAnimTimeline tl;
    private final AtelierAnimPose poses;
    private double pressX, pressY, lastX, lastY;
    private boolean moved, pushed;
    private String marker = "";
    /** Bloc tiré : décalage entre le curseur et l'instant de l'événement saisi. */
    private int grabOffset, grabAt;
    private int lastEmptyTick = -1, lastEmptyType = -9, lastEmptyAt = -100;

    AtelierAnimTrackInput(AtelierAnimClip ed, AtelierAnimTimeline tl, AtelierAnimPose poses) {
        this.ed = ed;
        this.tl = tl;
        this.poses = poses;
    }

    /** Début d'un geste lancé par une zone cliquable (bloc, repère, ligne de la bibliothèque). */
    void beginPress() {
        pressX = lastX = ed.screen.mouseX();
        pressY = lastY = ed.screen.mouseY();
        moved = false;
        pushed = false;
    }

    private void pushOnce() {
        if (!pushed) {
            ed.push();
            pushed = true;
        }
    }

    // ---------------------------------------------------------------- appuis

    void pressMarker(String name) {
        beginPress();
        marker = name;
        ed.drag = MARKER;
    }

    void pressBlock(int index) {
        beginPress();
        if (index < 0 || index >= ed.clip.events.size()) {
            return;
        }
        AnimClip.Event e = ed.clip.events.get(index);
        boolean add = Screen.hasShiftDown() || Screen.hasControlDown();
        if (Screen.hasControlDown() && ed.events.selected.contains(e)) {
            ed.events.selected.remove(e);
            return;
        }
        if (!ed.events.selected.contains(e)) {
            ed.events.pick(e, add);
        }
        ed.events.focus = true;
        grabAt = e.at();
        grabOffset = Math.round(tl.tickAtExact(pressX)) - e.at();
        ed.events.beginMove();
        ed.drag = BLOCKS;
    }

    /** Appui gauche dans le dock (hors zones cliquables) ; vrai s'il est pris. */
    boolean click(double mx, double my) {
        if (!tl.inside(mx, my)) {
            return false;
        }
        beginPress();
        if (tl.library.inside(mx, my) || my < tl.ruler() || mx < tl.left() || mx >= tl.right()) {
            return true;
        }
        int tick = tl.tickAt(mx);
        tl.typing = tl.typing == 2 ? 0 : tl.typing;
        if (my < tl.body()) {
            if (tl.transport.loopShown() && my >= tl.body() - 5 && Math.abs(mx - tl.tickX(ed.clip.loopFrom)) <= 4) {
                ed.drag = LOOP;
            } else {
                ed.drag = 1;
                ed.playhead(tick);
            }
            return true;
        }
        int type = tl.track.typeAt(my);
        if (type != -1) {
            if (type == -2) {
                return true;
            }
            ed.events.focus = true;
            if (lastEmptyType == type && Math.abs(lastEmptyTick - tick) <= 2 && ed.screen.ticks - lastEmptyAt < 8) {
                lastEmptyType = -9;
                addPopup(type, tick);
                return true;
            }
            lastEmptyType = type;
            lastEmptyTick = tick;
            lastEmptyAt = ed.screen.ticks;
            if (!Screen.hasShiftDown() && !Screen.hasControlDown()) {
                ed.events.clearSelection();
            }
            ed.drag = RECT;
            return true;
        }
        return false;
    }

    /** Clic du milieu : panoramique de la ligne de temps (temps et pistes). */
    boolean middle(double mx, double my) {
        if (!tl.inside(mx, my) || tl.library.inside(mx, my)) {
            return false;
        }
        beginPress();
        ed.drag = PAN;
        return true;
    }

    // ---------------------------------------------------------------- glissers

    /** Suite d'un geste de la ligne de temps ; faux si le geste n'est pas d'ici. */
    boolean dragged(double mx, double my) {
        int drag = ed.drag;
        if (drag < MARKER) {
            return false;
        }
        moved |= Math.abs(mx - pressX) + Math.abs(my - pressY) > 2;
        switch (drag) {
            case PAN -> {
                tl.pan(mx - lastX);
                tl.rows.scroll -= (int) Math.round((my - lastY) / AtelierAnimTimeline.LINE);
            }
            case MARKER -> {
                int at = EventLanes.snap(tl.tickAtExact(mx), magnets(), 4 / tl.perTick(), ed.clip.length);
                Integer was = ed.clip.markers.get(marker);
                if (moved && was != null && was != at) {
                    pushOnce();
                    ed.clip.markers.put(marker, at);
                    ed.changed(true);
                }
            }
            case LOOP -> {
                int at = Math.max(0, Math.min(ed.clip.length - 1, tl.tickAt(mx)));
                if (at != ed.clip.loopFrom) {
                    pushOnce();
                    ed.clip.loopFrom = at;
                    ed.changed(true);
                }
            }
            case BLOCKS -> {
                if (moved) {
                    int target = Screen.hasAltDown() ? Math.round(tl.tickAtExact(mx)) - grabOffset
                            : EventLanes.snap(tl.tickAtExact(mx) - grabOffset, magnets(), 4 / tl.perTick(),
                            ed.clip.length);
                    if (target != grabAt || pushed) {
                        pushOnce();
                        ed.events.moveTo(target - grabAt);
                    }
                }
            }
            case RECT -> rectangle(mx, my);
            default -> {
            }
        }
        lastX = mx;
        lastY = my;
        return true;
    }

    /** Instants qui aimantent : début, fin, début de boucle, repères, tête de lecture, autres événements. */
    private int[] magnets() {
        List<Integer> out = new ArrayList<>(List.of(0, ed.clip.length, ed.clip.loopFrom, ed.tick()));
        out.addAll(ed.clip.markers.values());
        for (AnimClip.Event e : ed.clip.events) {
            if (!ed.events.selected.contains(e)) {
                out.add(e.at());
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Cadre de sélection : chaque bloc qui le touche est choisi (en plus du choix d'avant avec Maj). */
    private void rectangle(double mx, double my) {
        if (!moved) {
            return;
        }
        double x0 = Math.min(pressX, mx), x1 = Math.max(pressX, mx), y0 = Math.min(pressY, my), y1 = Math.max(pressY, my);
        if (!Screen.hasShiftDown() && !Screen.hasControlDown()) {
            ed.events.clearSelection();
        }
        for (int i = 0; i < ed.clip.events.size() && i < tl.track.lane.length; i++) {
            int[] r = tl.track.rect(i);
            if (r[0] <= x1 && r[2] >= x0 && r[1] <= y1 && r[3] >= y0) {
                ed.events.selected.add(ed.clip.events.get(i));
            }
        }
    }

    /** Cadre en cours (x0, y0, x1, y1), ou {@code null}. */
    int[] rect() {
        if (ed.drag != RECT || !moved) {
            return null;
        }
        int mx = ed.screen.mouseX(), my = ed.screen.mouseY();
        return new int[] {(int) Math.min(pressX, mx), (int) Math.min(pressY, my), (int) Math.max(pressX, mx),
                (int) Math.max(pressY, my)};
    }

    /** Fin d'un geste de la ligne de temps ; faux si le geste n'est pas d'ici. */
    boolean released() {
        int drag = ed.drag;
        if (drag < MARKER) {
            return false;
        }
        double mx = ed.screen.mouseX(), my = ed.screen.mouseY();
        ed.drag = 0;
        switch (drag) {
            case MARKER -> {
                if (!moved) {
                    ed.playhead(ed.clip.markers.getOrDefault(marker, ed.tick()));
                }
            }
            case BLOCKS -> ed.events.endMove();
            case RECT -> {
                if (!moved) {
                    ed.playhead(tl.tickAt(pressX));
                }
            }
            case LIBRARY -> drop(mx, my);
            default -> {
            }
        }
        return true;
    }

    /** Ligne de la bibliothèque lâchée : sur une piste (à l'instant visé), sur un os de la vue, ou cliquée. */
    private void drop(double mx, double my) {
        String id = tl.library.dragId;
        String type = AtelierAnimLibrary.type(tl.library.dragTab);
        tl.library.dragId = null;
        if (id == null) {
            return;
        }
        if (!moved) {
            ed.events.add(type, id, ed.tick(), ed.bone);
        } else if (tl.inTracks(mx, my) && my >= tl.body()) {
            int at = EventLanes.snap(tl.tickAtExact(mx), magnets(), 4 / tl.perTick(), ed.clip.length);
            ed.events.add(type, id, at, ed.bone);
        } else if (ed.screen.inView(mx, my)) {
            String bone = boneUnder(mx, my);
            String event = id;
            if (bone != null && AnimEvents.dataFx(id) && FxBindings.bone(bone)) {
                event = AnimEvents.DATA_FX + AtelierAnimFx.effect(id) + "@" + FxBindings.BONE + bone;
            }
            ed.events.add(type, event, ed.tick(), bone != null ? bone : ed.bone);
        }
    }

    /** Os du modèle posé sous un point de la vue 3D, ou {@code null}. */
    String boneUnder(double mx, double my) {
        AtelierMesh rest = ed.screen.mesh;
        if (rest == null) {
            return null;
        }
        Vector3f o = new Vector3f(), d = new Vector3f();
        ed.screen.camera.ray(mx, my, o, d);
        AtelierMesh.Hit hit = poses.mesh(rest).pick(o, d, q -> true);
        return hit == null ? null : hit.quad().bone();
    }

    // ---------------------------------------------------------------- molette, ajout

    /** Molette : bibliothèque, sinon Ctrl zoom au curseur, Maj défilement dans le temps, sinon défilement des pistes. */
    boolean scrolled(double mx, double my, double delta) {
        if (!tl.inside(mx, my)) {
            return false;
        }
        if (tl.library.scrolled(mx, my, delta)) {
            return true;
        }
        if (Screen.hasControlDown()) {
            tl.zoomAt(Math.max(tl.left(), Math.min(tl.right(), mx)), delta > 0 ? 1.25f : 0.8f);
        } else if (Screen.hasShiftDown()) {
            tl.pan(delta * 24);
        } else {
            tl.rows.scroll -= (int) Math.signum(delta);
        }
        return true;
    }

    /** Fenêtre de choix pour ajouter un événement de cette sorte (0 effet, 1 son, 2 secousse) à {@code tick}. */
    void addPopup(int type, int tick) {
        AtelierAnimExtras extras = ed.extras;
        switch (type) {
            case 0 -> extras.fxPopup(tick);
            case 1 -> ed.screen.popup("anim.event.sound", AtelierAnimExtras.sounds(),
                    id -> ed.events.add(AnimEvents.SOUND, id, tick, ed.bone));
            default -> ed.screen.popup("anim.event.shake", AnimEvents.SHAKE_IDS,
                    id -> ed.events.add(AnimEvents.SHAKE, id, tick, ed.bone));
        }
    }

    /** Clé de la feuille sous le curseur, sur la piste d'un os : vrai si l'os y a une clé à ce tick. */
    static boolean keyOn(AtelierAnimClip ed, String bone, int tick) {
        AnimCurve[] cs = ed.layer().bones.get(bone);
        for (int ch = 0; cs != null && ch < 9; ch++) {
            if (cs[ch] != null && cs[ch].at(tick) != null) {
                return true;
            }
        }
        return false;
    }
}
