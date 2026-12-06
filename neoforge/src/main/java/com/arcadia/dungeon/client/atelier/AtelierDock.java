package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.ui.DockLayout;
import com.arcadia.dungeon.core.ui.DockTree.Zone;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Disposition des panneaux de l'Atelier, une par mode (Édition, Peinture, Animer), comme les fenêtres ancrables de
 * l'éditeur de salles : chaque panneau se déplace par son en-tête, s'ancre sur un bord, à côté d'un autre panneau ou
 * en onglet, se détache en flottant, se replie, se ferme et se rouvre par le menu Affichage ; la vue centrale se
 * scinde en 1 à 4 vues ({@link AtelierViews}). Les dispositions sont gardées dans les réglages (une par mode, plus
 * des dispositions nommées) ; trois préréglages et « Réinitialiser » les remettent d'aplomb. Les gestes de souris
 * et le dessin des en-têtes sont dans {@link AtelierDockUi}.
 *
 * <p>Chaque panneau garde son emplacement historique dans les tableaux {@code px, py, pw, ph} de l'écran (0 à 5) :
 * le code de chaque panneau ne change pas, seule sa place vient de l'arbre d'ancrage.
 */
public final class AtelierDock {

    /** Panneau de chaque emplacement, par mode ; {@code null} : pas de panneau à cet emplacement dans ce mode. */
    static final String[][] SLOT_IDS = {
            {"textures", "plank", "element", "structure", null, "history"},
            {"textures", "plank", "color", "structure", null, "history"},
            {"animations", "keyframe", "element", "structure", "timeline", "history"},
            {"fx_library", "fx_layers", "fx_props", "fx_circle", "fx_timeline", null}};
    /** Modes de l'Atelier : Édition, Peinture, Animer, Effets. */
    static final int MODES = 4;
    static final int SLOTS = 6;
    public static final List<String> PRESETS = List.of("blockbench", "paint_wide", "animation");
    public static final List<String> ALL_PANELS = List.of("textures", "plank", "element", "color", "structure",
            "animations", "keyframe", "timeline", "history", "fx_library", "fx_layers", "fx_props", "fx_circle",
            "fx_timeline");
    static final int MAX_NAMED = 12;
    public static final String NAME = "[a-z0-9_]{1,32}";
    static final DockLayout.Metrics METRICS = new DockLayout.Metrics(AtelierTheme.GAP, AtelierTheme.HEAD, 90,
            AtelierTheme.HEAD + 26, 120, 80);

    private final AtelierScreen s;
    private final DockLayout[] layouts = new DockLayout[MODES];
    DockLayout.Frame frame;
    /** Emplacement sans panneau montré (fermé, onglet caché, absent du mode). */
    final boolean[] hidden = new boolean[SLOTS];

    AtelierDock(AtelierScreen s) {
        this.s = s;
    }

    // ---------------------------------------------------------------- panneaux et modes

    public static List<String> panels(int tab) {
        List<String> out = new ArrayList<>();
        for (String id : SLOT_IDS[tab]) {
            if (id != null) {
                out.add(id);
            }
        }
        return out;
    }

    static Set<String> allowed(int tab) {
        return new LinkedHashSet<>(panels(tab));
    }

    int slotOf(String id) {
        String[] ids = SLOT_IDS[s.tab];
        for (int i = 0; i < ids.length; i++) {
            if (id.equals(ids[i])) {
                return i;
            }
        }
        return -1;
    }

    String idOf(int slot) {
        return slot < 0 || slot >= SLOTS ? null : SLOT_IDS[s.tab][slot];
    }

    /** Disposition du mode en cours. */
    public DockLayout current() {
        return layout(s.tab);
    }

    /**
     * Grande vue du compositeur d'actions (lot FX4) : la vue 3D sur toute la largeur, la ligne de temps dessous ;
     * disposition à part, jamais gardée dans les réglages.
     */
    static final String THEATER = "V(-118,C,S(fx_timeline));;;1;perspective,front,side,top;0.500,0.500";
    private DockLayout theater;

    private boolean theaterOn(int tab) {
        return tab == AtelierFx.TAB && s.fx != null && s.fx.act.on() && AtelierAct.theater;
    }

    DockLayout layout(int tab) {
        if (theaterOn(tab)) {
            if (theater == null) {
                theater = DockLayout.parse(THEATER, allowed(tab));
            }
            if (theater != null) {
                return theater;
            }
        }
        if (layouts[tab] == null) {
            String saved = s.prefs.layouts == null ? null : s.prefs.layouts[tab];
            DockLayout read = DockLayout.parse(saved, allowed(tab));
            layouts[tab] = read != null ? read : DockLayout.parse(preset("blockbench", tab), allowed(tab));
        }
        return layouts[tab];
    }

    /** Garde la disposition du mode dans les réglages et refait les menus (cases des panneaux). */
    void changed() {
        if (theaterOn(s.tab)) {
            // La grande vue n'est jamais gardée : la disposition du mode reste celle de l'utilisateur.
            s.act.dropMenus();
            return;
        }
        s.prefs.layouts[s.tab] = current().save();
        s.prefs.save();
        s.act.dropMenus();
    }

    // ---------------------------------------------------------------- préréglages et dispositions nommées

    /** Texte d'un préréglage pour un mode ; « blockbench » reprend les largeurs mémorisées des colonnes. */
    String preset(String name, int tab) {
        String second = tab == 1 ? "color" : "element";
        String views = ";;;1;perspective,front,side,top;0.500,0.500";
        if (tab == AtelierFx.TAB) {
            // Effets : bibliothèque et calques à gauche, ligne de temps sous la vue, propriétés et cercle à droite.
            AtelierPrefs p = s.prefs;
            return String.format(Locale.ROOT, "H(%d,V(0.42,S(fx_library),S(fx_layers)),H(-%d,V(-%d,C,S(fx_timeline)),"
                    + "V(0.6,S(fx_props),S(fx_circle))))", p.left, Math.max(170, p.right), Math.max(110, p.dock))
                    + views;
        }
        return switch (name) {
            case "paint_wide" -> tab == 2
                    ? "H(-170,V(-150,C,S(timeline)),V(0.45,S(element,animations),S(keyframe,structure,history)))"
                    + ";;;2h;perspective,front,side,top;0.500,0.500"
                    : "H(-170,C,V(0.45,S(" + second + ",textures),S(plank,structure,history)));;;2h;"
                    + "perspective,image,side,top;0.420,0.500";
            case "animation" -> tab == 2
                    ? "V(-150,H(150,V(0.5,S(animations),S(keyframe)),H(-150,C,V(0.4,S(element),S(structure)))),"
                    + "S(timeline,history));;;2h;perspective,side,front,top;0.500,0.500"
                    : "V(-110,H(150,S(textures,plank),H(-150,C,S(" + second + ",structure))),S(history));;;2h;"
                    + "perspective,front,side,top;0.500,0.500";
            default -> {
                AtelierPrefs p = s.prefs;
                int top0 = p.top[tab][0] > 0 ? p.top[tab][0] : tab == 2 ? s.anim.statesHeight() : 52;
                int top1 = p.top[tab][1] > 0 ? p.top[tab][1] : tab == 0 ? 138 : tab == 1 ? 156 : 62;
                String left = tab == 2 ? "S(animations),S(keyframe)" : "S(textures),S(plank)";
                String center = tab == 2 ? "V(-" + Math.max(AtelierAnim.DOCK, p.dock) + ",C,S(timeline))" : "C";
                yield String.format(Locale.ROOT, "H(%d,V(%d,%s),H(-%d,%s,V(%d,S(%s),S(structure))))", p.left, top0,
                        left, p.right, center, top1, second) + views;
            }
        };
    }

    /** Applique un préréglage au mode en cours ; faux s'il n'existe pas. */
    public boolean applyPreset(String name) {
        if (!PRESETS.contains(name)) {
            return false;
        }
        return applyText(preset(name, s.tab));
    }

    /** « Réinitialiser la disposition » : le préréglage d'origine du mode, largeurs par défaut. */
    public boolean reset() {
        AtelierPrefs fresh = new AtelierPrefs();
        s.prefs.left = fresh.left;
        s.prefs.right = fresh.right;
        s.prefs.dock = fresh.dock;
        s.prefs.top[s.tab] = new int[2];
        return applyPreset("blockbench");
    }

    /** Applique un texte de disposition au mode en cours ; faux s'il est invalide. */
    public boolean applyText(String text) {
        DockLayout read = DockLayout.parse(text, allowed(s.tab));
        if (read == null) {
            return false;
        }
        layouts[s.tab] = read;
        s.views.reset(read);
        changed();
        return true;
    }

    public List<String> named() {
        return new ArrayList<>(s.prefs.named.keySet());
    }

    /** Enregistre la disposition du mode sous un nom ; faux si le nom est invalide ou s'il y en a déjà 12. */
    public boolean saveNamed(String name) {
        if (name == null || !name.matches(NAME) || !s.prefs.named.containsKey(name)
                && s.prefs.named.size() >= MAX_NAMED) {
            return false;
        }
        s.prefs.named.put(name, current().save());
        s.prefs.save();
        s.act.dropMenus();
        return true;
    }

    public boolean loadNamed(String name) {
        String text = s.prefs.named.get(name);
        return text != null && applyText(text);
    }

    public boolean deleteNamed(String name) {
        if (s.prefs.named.remove(name) == null) {
            return false;
        }
        s.prefs.save();
        s.act.dropMenus();
        return true;
    }

    // ---------------------------------------------------------------- gestes simples (menus, MCP, auto-test)

    /** Ancre un panneau du mode ; {@code target} : panneau, « view » ou « root ». */
    public boolean dock(String panel, String target, String zone) {
        boolean ok = current().dock(panel, target, Zone.parse(zone));
        if (ok) {
            changed();
        }
        return ok;
    }

    public boolean floatPanel(String panel, int x, int y, int w, int h) {
        boolean ok = current().floatPanel(panel, x, y, w, h);
        if (ok) {
            changed();
        }
        return ok;
    }

    /** Détache en flottant au milieu de la vue, à une taille raisonnable. */
    public boolean floatPanel(String panel) {
        int w = 170, h = Math.max(90, Math.min(220, (s.bodyBottom - s.bodyTop) / 2));
        return floatPanel(panel, s.vx + Math.max(0, (s.vw - w) / 2), s.vy + Math.max(0, (s.vh - h) / 3), w, h);
    }

    public boolean close(String panel) {
        boolean ok = current().close(panel);
        if (ok) {
            changed();
        }
        return ok;
    }

    public boolean open(String panel) {
        boolean ok = current().open(panel);
        if (ok) {
            current().fold(panel, false);
            changed();
        }
        return ok;
    }

    /** Ouvre un panneau fermé, ferme un panneau ouvert. */
    boolean toggle(String panel) {
        if (!allowed(s.tab).contains(panel)) {
            return false;
        }
        return current().isOpen(panel) ? close(panel) : open(panel);
    }

    public boolean fold(String panel, boolean value) {
        boolean ok = current().fold(panel, value);
        if (ok) {
            changed();
        }
        return ok;
    }

    public boolean activate(String panel) {
        boolean ok = current().activate(panel);
        if (ok) {
            changed();
        }
        return ok;
    }

    public boolean grid(String value) {
        boolean ok = current().grid(value);
        if (ok) {
            s.views.reset(current());
            changed();
        }
        return ok;
    }

    public boolean viewMode(int slot, String mode) {
        boolean ok = current().viewMode(slot, mode);
        if (ok) {
            s.views.mode(slot, mode);
            changed();
        }
        return ok;
    }

    // ---------------------------------------------------------------- mise en page

    /** Place panneaux et vues dans le corps de l'écran ; un emplacement sans panneau montré a un rectangle nul. */
    void layout() {
        frame = current().compute(0, s.bodyTop, s.width, s.bodyBottom - s.bodyTop, METRICS);
        for (int slot = 0; slot < SLOTS; slot++) {
            String id = idOf(slot);
            int[] r = id == null ? null : frame.panels().get(id);
            hidden[slot] = r == null;
            s.px[slot] = r == null ? 0 : r[0];
            s.py[slot] = r == null ? 0 : r[1];
            s.pw[slot] = r == null ? 0 : r[2];
            s.ph[slot] = r == null ? 0 : r[3];
        }
        s.views.layout(frame.views(), current());
    }

    boolean floating(int slot) {
        String id = idOf(slot);
        return id != null && !hidden[slot] && current().isFloating(id);
    }

    /** Rectangle de la pile du panneau (en-tête compris), ou {@code null}. */
    DockLayout.Stack stackOf(String id) {
        for (DockLayout.Stack st : frame.stacks()) {
            if (st.panels().contains(id)) {
                return st;
            }
        }
        return null;
    }
}
