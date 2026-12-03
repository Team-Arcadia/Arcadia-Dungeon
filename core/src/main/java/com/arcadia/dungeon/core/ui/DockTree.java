package com.arcadia.dungeon.core.ui;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Disposition d'un éditeur à panneaux, sur le modèle des fenêtres ancrables : un arbre d'ancrage (partages côte à côte
 * ou l'un sur l'autre, piles d'onglets, une seule vue centrale), des panneaux flottants (ordre d'empilement = ordre
 * d'ajout), des panneaux repliés, et la grille de la vue centrale (1 à 4 vues, chacune avec son mode). Un panneau
 * absent de l'arbre et des flottants est fermé. Java pur : le client calcule les rectangles avec {@link #compute}
 * puis dessine ; le texte de {@link #save} est borné et relu par {@link #parse} avec une liste fermée de panneaux.
 *
 * <p>Taille d'un partage ({@code size}) : entre 0 et 1, part du premier enfant ; à partir de 1, largeur (ou hauteur)
 * en pixels du premier enfant ; à partir de -1 vers le bas, celle du second. Un glissement garde la même sorte, ce
 * qui garde une colonne à sa largeur quand la fenêtre change de taille.
 *
 * <p>Cette classe tient l'état, la lecture et les opérations ; {@link DockLayout} ajoute le placement et le texte.
 */
public abstract class DockTree {

    /** Cible « vue centrale » et cible « bords de la fenêtre » pour {@link #dock}. */
    public static final String VIEW = "view", ROOT = "root";
    public static final int MAX_TEXT = 2000;
    static final int MAX_DEPTH = 16;
    public static final List<String> GRIDS = List.of("1", "2h", "2v", "3", "4");
    public static final List<String> VIEW_MODES = List.of("perspective", "front", "side", "top", "image");

    /** Zone d'ancrage autour d'une cible ; {@code TAB} : dans sa pile, en onglet. */
    public enum Zone {
        LEFT, RIGHT, TOP, BOTTOM, TAB;

        public static Zone parse(String name) {
            for (Zone z : values()) {
                if (z.name().equalsIgnoreCase(name)) {
                    return z;
                }
            }
            return null;
        }
    }

    /** Tailles minimales et écarts, en pixels d'interface. */
    public record Metrics(int gap, int head, int panelW, int panelH, int viewW, int viewH) {}

    /** Pile d'onglets placée : rectangle, panneaux dans l'ordre, onglet actif, repliée ou non. */
    public record Stack(String path, int x, int y, int w, int h, List<String> panels, int active, boolean folded) {}

    /** Séparateur à tirer ; {@code columns} : enfants côte à côte (barre verticale, tirée en x). */
    public record Splitter(String path, boolean columns, int x, int y, int w, int h) {}

    /** Résultat de {@link #compute} : rectangle de chaque panneau montré, piles, vue, vues de la grille, séparateurs. */
    public record Frame(Map<String, int[]> panels, List<Stack> stacks, int[] view, List<int[]> views,
                        List<Splitter> splitters, List<String> floating) {}

    static final class Node {
        Node a, b;
        boolean vertical;
        float size;
        List<String> panels;
        int active;
        boolean view;

        boolean split() {
            return panels == null && !view;
        }

        void become(Node o) {
            a = o.a;
            b = o.b;
            vertical = o.vertical;
            size = o.size;
            panels = o.panels;
            active = o.active;
            view = o.view;
        }

        Node copy() {
            Node n = new Node();
            n.become(this);
            return n;
        }
    }

    record Span(int start, int total, int minA, int minB, boolean ratio, boolean fromEnd) {}

    final Set<String> allowed;
    Node root;
    /** Fenêtres flottantes par panneau hôte (le premier de ses onglets), de l'arrière vers l'avant. */
    final LinkedHashMap<String, int[]> floats = new LinkedHashMap<>();
    /** Onglets de chaque fenêtre flottante (même clé que {@link #floats}) : une pile hors de l'arbre. */
    final Map<String, Node> floatStacks = new HashMap<>();
    final Set<String> folded = new LinkedHashSet<>();
    String grid = "1";
    final String[] modes = {"perspective", "front", "side", "top"};
    float gx = 0.5f, gy = 0.5f;
    /** Dernière place d'un panneau fermé : voisin et zone, pour le rouvrir au même endroit. */
    final Map<String, String[]> homes = new HashMap<>();
    final Map<String, Span> spans = new HashMap<>();

    /** Disposition vide : la vue seule, aucun panneau ouvert. */
    protected DockTree(Set<String> allowed) {
        this.allowed = Set.copyOf(allowed);
        root = new Node();
        root.view = true;
    }

    // ---------------------------------------------------------------- lecture

    public Set<String> allowed() {
        return allowed;
    }

    public boolean isOpen(String panel) {
        return windowOf(panel) != null || stackOf(root, panel) != null;
    }

    public boolean isFloating(String panel) {
        return windowOf(panel) != null;
    }

    /** Hôte de la fenêtre flottante qui porte le panneau (en onglet ou seul), ou {@code null}. */
    String windowOf(String panel) {
        if (floats.containsKey(panel)) {
            return panel;
        }
        for (Map.Entry<String, Node> e : floatStacks.entrySet()) {
            if (e.getValue().panels.contains(panel)) {
                return e.getKey();
            }
        }
        return null;
    }

    String shownIn(String host) {
        return floatStacks.get(host).panels.get(floatStacks.get(host).active);
    }

    /** Vrai si le panneau se voit : flottant, ou onglet actif de sa pile. */
    public boolean isShown(String panel) {
        String w = windowOf(panel);
        if (w != null) {
            return shownIn(w).equals(panel);
        }
        Node s = stackOf(root, panel);
        return s != null && s.panels.get(s.active).equals(panel);
    }

    public boolean isFolded(String panel) {
        return folded.contains(panel);
    }

    public String grid() {
        return grid;
    }

    public int viewCount() {
        return switch (grid) {
            case "2h", "2v" -> 2;
            case "3" -> 3;
            case "4" -> 4;
            default -> 1;
        };
    }

    public String viewMode(int slot) {
        return modes[Math.max(0, Math.min(3, slot))];
    }

    /** Panneaux ouverts dans l'ordre de l'arbre (gauche à droite, haut en bas), puis les flottants. */
    public List<String> open() {
        List<String> out = new ArrayList<>();
        collect(root, out);
        for (String host : floats.keySet()) {
            out.addAll(floatStacks.get(host).panels);
        }
        return out;
    }

    /** Onglet montré de chaque fenêtre flottante, de l'arrière vers l'avant. */
    public List<String> floating() {
        List<String> out = new ArrayList<>();
        for (String host : floats.keySet()) {
            out.add(shownIn(host));
        }
        return out;
    }

    /** Rectangle de la fenêtre flottante qui porte le panneau, ou {@code null}. */
    public int[] floatRect(String panel) {
        String w = windowOf(panel);
        return w == null ? null : floats.get(w).clone();
    }

    /** Panneaux de la pile du panneau (lui compris, fenêtre flottante comprise), ou liste vide s'il est fermé. */
    public List<String> stackmates(String panel) {
        String w = windowOf(panel);
        if (w != null) {
            return List.copyOf(floatStacks.get(w).panels);
        }
        Node s = stackOf(root, panel);
        return s == null ? List.of() : List.copyOf(s.panels);
    }

    private static void collect(Node n, List<String> out) {
        if (n.split()) {
            collect(n.a, out);
            collect(n.b, out);
        } else if (n.panels != null) {
            out.addAll(n.panels);
        }
    }

    // ---------------------------------------------------------------- opérations

    /**
     * Ancre {@code panel} autour de {@code target} (un panneau ancré, {@link #VIEW} ou {@link #ROOT}) ; {@code TAB} le
     * met en onglet dans la pile d'un panneau, ancré ou flottant. Faux si le geste n'a pas de sens (panneau inconnu,
     * cible absente, bord d'un flottant, onglet sur la vue ou sur les bords) : rien n'a changé.
     */
    public boolean dock(String panel, String target, Zone zone) {
        if (!allowed.contains(panel) || zone == null || panel.equals(target)) {
            return false;
        }
        boolean edge = ROOT.equals(target), center = VIEW.equals(target);
        String window = edge || center ? null : windowOf(target);
        if (window != null) {
            if (zone != Zone.TAB) {
                return false;
            }
            Node s = floatStacks.get(window);
            if (!s.panels.contains(panel)) {
                remove(panel);
                window = windowOf(target);
                s = floatStacks.get(window);
                s.panels.add(panel);
            }
            s.active = s.panels.indexOf(panel);
            return activate(panel);
        }
        if ((edge || center) && zone == Zone.TAB || !edge && !center && (!allowed.contains(target)
                || stackOf(root, target) == null)) {
            return false;
        }
        if (zone == Zone.TAB && stackOf(root, target).panels.contains(panel)) {
            activate(panel);
            return true;
        }
        remove(panel);
        if (zone == Zone.TAB) {
            Node s = stackOf(root, target);
            s.panels.add(panel);
            s.active = s.panels.size() - 1;
            return true;
        }
        Node at = edge ? root : center ? viewNode(root) : stackOf(root, target);
        Node moved = at.copy();
        Node fresh = stack(panel);
        boolean first = zone == Zone.LEFT || zone == Zone.TOP;
        float share = edge ? 0.22f : 0.32f;
        at.view = false;
        at.panels = null;
        at.active = 0;
        at.vertical = zone == Zone.TOP || zone == Zone.BOTTOM;
        at.a = first ? fresh : moved;
        at.b = first ? moved : fresh;
        at.size = first ? share : 1 - share;
        return true;
    }

    /** Détache le panneau en flottant au rectangle donné (il quitte l'arbre). */
    public boolean floatPanel(String panel, int x, int y, int w, int h) {
        if (!allowed.contains(panel)) {
            return false;
        }
        remove(panel);
        floats.put(panel, new int[] {x, y, Math.max(1, w), Math.max(1, h)});
        floatStacks.put(panel, stack(panel));
        return true;
    }

    /** Déplace ou redimensionne un panneau flottant ; faux s'il n'est pas flottant. */
    public boolean moveFloat(String panel, int x, int y, int w, int h) {
        String win = windowOf(panel);
        int[] r = win == null ? null : floats.get(win);
        if (r == null) {
            return false;
        }
        r[0] = x;
        r[1] = y;
        r[2] = Math.max(1, w);
        r[3] = Math.max(1, h);
        return true;
    }

    /** Ferme le panneau en retenant sa place ; faux s'il était déjà fermé. */
    public boolean close(String panel) {
        if (!isOpen(panel)) {
            return false;
        }
        homes.put(panel, home(panel));
        remove(panel);
        return true;
    }

    /** Rouvre un panneau fermé à sa dernière place connue (sinon au bord droit) ; s'il est ouvert, le montre. */
    public boolean open(String panel) {
        if (!allowed.contains(panel)) {
            return false;
        }
        if (isOpen(panel)) {
            activate(panel);
            return true;
        }
        String[] home = homes.remove(panel);
        if (home != null) {
            if (home[0].equals("float") && home.length == 6) {
                return floatPanel(panel, Integer.parseInt(home[2]), Integer.parseInt(home[3]),
                        Integer.parseInt(home[4]), Integer.parseInt(home[5]));
            }
            if (dock(panel, home[0], Zone.parse(home[1]))) {
                return true;
            }
        }
        return dock(panel, ROOT, Zone.RIGHT);
    }

    /** Onglet montré dans sa pile, ou flottant passé au premier plan. */
    public boolean activate(String panel) {
        String w = windowOf(panel);
        if (w != null) {
            floats.put(w, floats.remove(w));
            Node f = floatStacks.get(w);
            f.active = f.panels.indexOf(panel);
            return true;
        }
        Node s = stackOf(root, panel);
        if (s == null) {
            return false;
        }
        s.active = s.panels.indexOf(panel);
        return true;
    }

    public boolean fold(String panel, boolean value) {
        if (!allowed.contains(panel)) {
            return false;
        }
        if (value) {
            folded.add(panel);
        } else {
            folded.remove(panel);
        }
        return true;
    }

    /** Grille de la vue centrale : 1, 2h (côte à côte), 2v (l'une sur l'autre), 3 ou 4 vues. */
    public boolean grid(String value) {
        if (!GRIDS.contains(value)) {
            return false;
        }
        grid = value;
        return true;
    }

    public boolean viewMode(int slot, String mode) {
        if (slot < 0 || slot > 3 || !VIEW_MODES.contains(mode)) {
            return false;
        }
        modes[slot] = mode;
        return true;
    }

    /** Retire le panneau de l'arbre ou des flottants ; une pile vidée disparaît et son voisin prend la place. */
    void remove(String panel) {
        String w = windowOf(panel);
        if (w != null) {
            unfloat(w, panel);
            return;
        }
        Node s = stackOf(root, panel);
        if (s == null) {
            return;
        }
        int at = s.panels.indexOf(panel);
        s.panels.remove(at);
        // Un onglet retiré avant l'actif décale les indices : l'actif doit rester le même panneau.
        if (at < s.active) {
            s.active--;
        }
        s.active = Math.max(0, Math.min(s.active, s.panels.size() - 1));
        if (s.panels.isEmpty()) {
            Node parent = parentOf(root, s);
            if (parent != null) {
                parent.become(parent.a == s ? parent.b : parent.a);
            }
        }
    }

    /** Retire un onglet d'une fenêtre flottante ; vidée, elle disparaît ; privée de son hôte, elle change de clé. */
    private void unfloat(String host, String panel) {
        Node s = floatStacks.get(host);
        int at = s.panels.indexOf(panel);
        s.panels.remove(at);
        s.active = Math.max(0, Math.min(at < s.active ? s.active - 1 : s.active, s.panels.size() - 1));
        if (s.panels.isEmpty()) {
            floats.remove(host);
            floatStacks.remove(host);
        } else if (host.equals(panel)) {
            String next = s.panels.get(0);
            LinkedHashMap<String, int[]> order = new LinkedHashMap<>();
            floats.forEach((k, v) -> order.put(k.equals(host) ? next : k, v));
            floats.clear();
            floats.putAll(order);
            floatStacks.remove(host);
            floatStacks.put(next, s);
        }
    }

    private String[] home(String panel) {
        String w = windowOf(panel);
        List<String> mates = w == null ? List.of() : floatStacks.get(w).panels;
        if (mates.size() > 1) {
            return new String[] {mates.get(mates.get(0).equals(panel) ? 1 : 0), "tab"};
        }
        int[] r = w == null ? null : floats.get(w);
        if (r != null) {
            return new String[] {"float", "", "" + r[0], "" + r[1], "" + r[2], "" + r[3]};
        }
        Node s = stackOf(root, panel);
        for (String other : s.panels) {
            if (!other.equals(panel)) {
                return new String[] {other, "tab"};
            }
        }
        Node parent = parentOf(root, s);
        if (parent == null) {
            return new String[] {ROOT, "right"};
        }
        Node sibling = parent.a == s ? parent.b : parent.a;
        String near = firstLeaf(sibling);
        boolean first = parent.a == s;
        String zone = parent.vertical ? first ? "top" : "bottom" : first ? "left" : "right";
        return new String[] {near, zone};
    }

    private static String firstLeaf(Node n) {
        if (n.view) {
            return VIEW;
        }
        if (n.panels != null) {
            return n.panels.get(0);
        }
        return firstLeaf(n.a);
    }

    private static Node stack(String panel) {
        Node n = new Node();
        n.panels = new ArrayList<>(List.of(panel));
        return n;
    }

    static Node stackOf(Node n, String panel) {
        if (n.split()) {
            Node found = stackOf(n.a, panel);
            return found != null ? found : stackOf(n.b, panel);
        }
        return n.panels != null && n.panels.contains(panel) ? n : null;
    }

    private static Node viewNode(Node n) {
        if (n.view) {
            return n;
        }
        if (n.split()) {
            Node found = viewNode(n.a);
            return found != null ? found : viewNode(n.b);
        }
        return null;
    }

    private static Node parentOf(Node n, Node child) {
        if (!n.split()) {
            return null;
        }
        if (n.a == child || n.b == child) {
            return n;
        }
        Node found = parentOf(n.a, child);
        return found != null ? found : parentOf(n.b, child);
    }
}
