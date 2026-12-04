package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.anim.EventLanes;
import com.arcadia.dungeon.core.fx.FxBindings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Événements du clip sur la ligne de temps de l'onglet « Animer » : choix (multiple, par identité des événements du
 * clip), ajout à un instant, déplacement de groupe aimanté, suppression, copier, coller, dupliquer, réglage d'un
 * événement (effet, attache, os, instant), et l'aller-retour vers l'onglet Effets (« Modifier l'effet »,
 * « Nouvel effet ») qui garde le clip ouvert. Chaque changement est une étape d'annulation du clip. Le panneau de
 * gauche de l'événement choisi est dessiné par {@link AtelierAnimEventPanel}.
 */
public final class AtelierAnimEvents {

    /** Pistes de la section : effets, sons, secousses (les repères vont avec les effets). */
    static final String[] TYPES = {AnimEvents.FX, AnimEvents.SOUND, AnimEvents.SHAKE};
    private static final List<AnimClip.Event> CLIPBOARD = new ArrayList<>();

    /** Retour depuis l'onglet Effets : état du clip, tick où poser un effet neuf (-1 : aucun), effet ouvert alors. */
    static String backState;
    static int backPlace = -1;
    static String backFrom = "";

    final AtelierAnimClip ed;
    final Set<AnimClip.Event> selected = Collections.newSetFromMap(new IdentityHashMap<>());
    /** Vrai quand le dernier geste visait les événements : Suppr, copier, coller, dupliquer s'y appliquent. */
    boolean focus;
    final AtelierAnimEventPanel panel;
    /** Déplacement en cours : rangs dans le clip et instants de départ. */
    private int[] moving = new int[0], from = new int[0];

    AtelierAnimEvents(AtelierAnimClip ed) {
        this.ed = ed;
        this.panel = new AtelierAnimEventPanel(this);
    }

    static int typeIndex(AnimClip.Event e) {
        return AnimEvents.SOUND.equals(e.type()) ? 1 : AnimEvents.SHAKE.equals(e.type()) ? 2 : 0;
    }

    private int indexOf(AnimClip.Event e) {
        List<AnimClip.Event> list = ed.clip.events;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i) == e) {
                return i;
            }
        }
        return -1;
    }

    /** Oublie les événements choisis qui ne sont plus dans le clip (annuler, autre état). */
    void prune() {
        selected.removeIf(e -> indexOf(e) < 0);
    }

    void sort() {
        ed.clip.events.sort((a, b) -> Integer.compare(a.at(), b.at()));
    }

    // ---------------------------------------------------------------- choix

    /** Événements choisis, dans l'ordre du clip. */
    public List<AnimClip.Event> selection() {
        prune();
        List<AnimClip.Event> out = new ArrayList<>();
        for (AnimClip.Event e : ed.clip.events) {
            if (selected.contains(e)) {
                out.add(e);
            }
        }
        return out;
    }

    /** Choisit l'événement de ce rang du clip ({@code add} : l'ajoute au choix) ; faux hors des rangs. */
    public boolean select(int index, boolean add) {
        if (index < 0 || index >= ed.clip.events.size()) {
            return false;
        }
        pick(ed.clip.events.get(index), add);
        return true;
    }

    void pick(AnimClip.Event e, boolean add) {
        if (!add) {
            selected.clear();
        }
        selected.add(e);
        focus = true;
    }

    public void clearSelection() {
        selected.clear();
    }

    // ---------------------------------------------------------------- ajout, suppression, presse-papiers

    /** Pose un événement à {@code tick} ({@code bone} : os de départ) et le choisit seul ; faux s'il est refusé. */
    public boolean add(String type, String id, int tick, String bone) {
        if (AnimEvents.problem(type, id) != null || ed.clip.events.size() >= AnimJson.MAX_EVENTS) {
            ed.screen.say("anim.event.refused", AtelierTheme.DANGER);
            return false;
        }
        int at = Math.max(0, Math.min(ed.clip.length, tick));
        ed.push();
        AnimClip.Event e = new AnimClip.Event(at, type, id, bone == null ? "" : bone);
        ed.clip.events.add(e);
        sort();
        ed.changed(true);
        pick(e, false);
        ed.screen.say("anim.event.added", AtelierTheme.SUCCESS, ed.fx.text(e), at);
        return true;
    }

    /** Retire les événements choisis ; rend leur nombre. */
    public int delete() {
        List<AnimClip.Event> gone = selection();
        if (gone.isEmpty()) {
            return 0;
        }
        ed.push();
        ed.clip.events.removeIf(selected::contains);
        selected.clear();
        ed.changed(true);
        return gone.size();
    }

    public int copy() {
        List<AnimClip.Event> list = selection();
        if (list.isEmpty()) {
            return 0;
        }
        CLIPBOARD.clear();
        int first = list.get(0).at();
        for (AnimClip.Event e : list) {
            CLIPBOARD.add(new AnimClip.Event(e.at() - first, e.type(), e.id(), e.bone()));
        }
        return list.size();
    }

    /** Colle les événements copiés à partir de {@code tick} ; ils deviennent le choix. Rend leur nombre. */
    public int paste(int tick) {
        return insert(CLIPBOARD, tick);
    }

    /** Copie des événements choisis posée juste après eux (écart de deux ticks) ; rend leur nombre. */
    public int duplicate() {
        List<AnimClip.Event> list = selection();
        if (list.isEmpty()) {
            return 0;
        }
        int first = list.get(0).at(), last = list.get(list.size() - 1).at();
        List<AnimClip.Event> rel = new ArrayList<>();
        for (AnimClip.Event e : list) {
            rel.add(new AnimClip.Event(e.at() - first, e.type(), e.id(), e.bone()));
        }
        return insert(rel, last + 2);
    }

    private int insert(List<AnimClip.Event> rel, int tick) {
        int room = AnimJson.MAX_EVENTS - ed.clip.events.size();
        if (rel.isEmpty() || room <= 0) {
            return 0;
        }
        ed.push();
        selected.clear();
        int n = 0;
        for (AnimClip.Event r : rel) {
            if (n >= room) {
                break;
            }
            AnimClip.Event e = new AnimClip.Event(Math.min(ed.clip.length, tick + r.at()), r.type(), r.id(), r.bone());
            ed.clip.events.add(e);
            selected.add(e);
            n++;
        }
        sort();
        focus = true;
        ed.changed(true);
        return n;
    }

    // ---------------------------------------------------------------- déplacement, réglages

    /** Début d'un glisser des événements choisis : leurs instants de départ sont gardés. */
    void beginMove() {
        List<AnimClip.Event> list = selection();
        moving = new int[list.size()];
        from = new int[list.size()];
        for (int i = 0; i < list.size(); i++) {
            moving[i] = indexOf(list.get(i));
            from[i] = list.get(i).at();
        }
    }

    /** Décale le groupe glissé de {@code delta} ticks depuis son départ (borné au clip) ; rend le décalage appliqué. */
    int moveTo(int delta) {
        int shift = EventLanes.clampShift(from, delta, ed.clip.length);
        for (int i = 0; i < moving.length; i++) {
            AnimClip.Event old = ed.clip.events.get(moving[i]);
            if (old.at() != from[i] + shift) {
                replace(moving[i], new AnimClip.Event(from[i] + shift, old.type(), old.id(), old.bone()));
            }
        }
        ed.changed(true);
        return shift;
    }

    void endMove() {
        moving = new int[0];
        sort();
    }

    /** Décale les événements choisis de {@code delta} ticks (une étape d'annulation) ; rend le décalage appliqué. */
    public int shift(int delta) {
        if (selection().isEmpty()) {
            return 0;
        }
        ed.push();
        beginMove();
        int done = moveTo(delta);
        endMove();
        return done;
    }

    private void replace(int index, AnimClip.Event now) {
        AnimClip.Event old = ed.clip.events.set(index, now);
        if (selected.remove(old)) {
            selected.add(now);
        }
    }

    /** Remplace l'événement {@code e} par {@code now} (une étape d'annulation), choisi à sa place. */
    void edit(AnimClip.Event e, AnimClip.Event now) {
        int i = indexOf(e);
        if (i < 0 || AnimEvents.problem(now.type(), now.id()) != null) {
            ed.screen.say("anim.event.refused", AtelierTheme.DANGER);
            return;
        }
        ed.push();
        replace(i, new AnimClip.Event(Math.max(0, Math.min(ed.clip.length, now.at())), now.type(), now.id(),
                now.bone()));
        sort();
        ed.changed(true);
    }

    /** Attache d'un effet en données changée ({@code feet} : forme courte sans attache). */
    void anchor(AnimClip.Event e, String anchor) {
        String effect = AnimEvents.DATA_FX + AtelierAnimFx.effect(e.id());
        String id = anchor.equals(FxBindings.FEET) ? effect : effect + "@" + anchor;
        edit(e, new AnimClip.Event(e.at(), e.type(), id, e.bone()));
    }

    // ---------------------------------------------------------------- onglet Effets, aller et retour

    /** « Modifier l'effet » : l'effet de l'événement choisi s'ouvre dans l'onglet Effets ; faux sans effet en données. */
    public boolean editEffect() {
        List<AnimClip.Event> list = selection();
        AnimClip.Event e = list.isEmpty() ? null : list.get(0);
        if (e == null || !AnimEvents.dataFx(e.id())) {
            return false;
        }
        link(-1);
        ed.screen.fx.panels.open(AtelierAnimFx.effect(e.id()));
        ed.screen.tab(AtelierFx.TAB);
        ed.screen.fx.act.on(false);
        return true;
    }

    /** « Nouvel effet » : création dans l'onglet Effets ; au retour, l'effet créé est posé à {@code tick}. */
    public void newEffect(int tick) {
        link(Math.max(0, Math.min(ed.clip.length, tick)));
        ed.screen.tab(AtelierFx.TAB);
        ed.screen.fx.act.on(false);
        ed.screen.fx.panels.action("fx.new");
    }

    private void link(int place) {
        backState = ed.state;
        backPlace = place;
        AtelierFxSession.Draft d = AtelierFxSession.current();
        backFrom = d == null ? "" : d.id;
    }

    /** Vrai tant qu'un retour vers le clip est proposé dans l'onglet Effets. */
    static boolean linked() {
        return backState != null;
    }

    /** Retour au clip : onglet Animer, même état ; l'effet créé entre-temps est posé à l'instant gardé. */
    public boolean back() {
        String state = backState;
        int place = backPlace;
        backState = null;
        backPlace = -1;
        if (state == null) {
            return false;
        }
        ed.screen.tab(2);
        if (!state.equals(ed.state) && ed.states.contains(state)) {
            ed.state(state);
        }
        AtelierFxSession.Draft d = AtelierFxSession.current();
        if (place >= 0 && d != null && !d.id.equals(backFrom)) {
            add(AnimEvents.FX, AnimEvents.DATA_FX + d.id, place, ed.bone);
        }
        return true;
    }

    // ---------------------------------------------------------------- géométrie (auto-test)

    /** Milieu du bloc de l'événement de ce rang du clip, ou {@code null} s'il n'est pas à l'écran. */
    public int[] blockPoint(int index) {
        return ed.screen.anim.timeline.track.blockPoint(index);
    }

    /** Point d'une piste d'événements ({@code fx}, {@code sound}, {@code shake}) à ce tick, ou {@code null}. */
    public int[] lanePoint(String type, int tick) {
        return ed.screen.anim.timeline.track.lanePoint(type, tick);
    }

    /** Milieu de la ligne de la bibliothèque pour cet identifiant (onglet ouvert au besoin), ou {@code null}. */
    public int[] libraryPoint(String id) {
        return ed.screen.anim.timeline.library.itemPoint(id);
    }

    /** Ouvre ou referme la bibliothèque ; onglet 0 effets, 1 sons. */
    public void library(boolean open, int tab) {
        ed.screen.anim.timeline.library.show(open, tab);
    }

    /** Panneau de gauche de l'événement choisi ; faux s'il n'y a rien à montrer (le panneau Image clé reprend). */
    boolean panel(net.minecraft.client.gui.GuiGraphics g, int x, int y, int w, int h) {
        prune();
        return focus && !selected.isEmpty() && panel.draw(g, x, y, w, h);
    }

    /** Durée de l'événement en ticks (longueur de son bloc). */
    public static int duration(AnimClip.Event e) {
        return AtelierAnimDurations.of(e);
    }
}
