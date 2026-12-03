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
 * Disposition d'un éditeur à panneaux ({@link DockTree}) : placement des panneaux, des vues et des séparateurs dans
 * un rectangle de l'écran, glissement des séparateurs, et texte compact de la disposition ({@link #save},
 * {@link #parse}).
 */
public final class DockLayout extends DockTree {

    /** Disposition vide : la vue seule, aucun panneau ouvert. */
    public DockLayout(Set<String> allowed) {
        super(allowed);
    }

    // ---------------------------------------------------------------- placement

    /**
     * Place tout dans le rectangle {@code x, y, w, h} : les flottants sont d'abord ramenés dans ce rectangle (taille
     * minimale, jamais hors de l'écran), puis l'arbre est découpé en respectant les tailles minimales quand c'est
     * possible (sinon au prorata des minimums).
     */
    public Frame compute(int x, int y, int w, int h, Metrics m) {
        spans.clear();
        Map<String, int[]> panels = new LinkedHashMap<>();
        List<Stack> stacks = new ArrayList<>();
        List<Splitter> splitters = new ArrayList<>();
        int[] view = new int[4];
        place(root, x, y, Math.max(0, w), Math.max(0, h), "", m, panels, stacks, splitters, view);
        List<int[]> views = views(view, m, splitters);
        for (Map.Entry<String, int[]> e : floats.entrySet()) {
            int[] r = e.getValue();
            String shown = shownIn(e.getKey());
            // Le rectangle retenu n'est pas écrasé par le repli : déplié, la fenêtre retrouve sa hauteur.
            int[] out = r.clone();
            r[2] = Math.max(Math.min(m.panelW(), w), Math.min(r[2], w));
            r[3] = Math.max(Math.min(m.panelH(), h), Math.min(r[3], h));
            out[2] = r[2];
            out[3] = folded.contains(shown) ? m.head() : r[3];
            r[0] = out[0] = Math.max(x, Math.min(r[0], x + w - out[2]));
            r[1] = out[1] = Math.max(y, Math.min(r[1], y + h - out[3]));
            panels.put(shown, out);
        }
        return new Frame(panels, stacks, view, views, splitters, floating());
    }

    private void place(Node n, int x, int y, int w, int h, String path, Metrics m, Map<String, int[]> panels,
                       List<Stack> stacks, List<Splitter> splitters, int[] view) {
        if (n.view) {
            view[0] = x;
            view[1] = y;
            view[2] = w;
            view[3] = h;
            return;
        }
        if (n.panels != null) {
            boolean f = folded.contains(n.panels.get(n.active));
            stacks.add(new Stack(path, x, y, w, h, List.copyOf(n.panels), n.active, f));
            panels.put(n.panels.get(n.active), new int[] {x, y, w, h});
            return;
        }
        boolean columns = !n.vertical;
        int gap = m.gap();
        int total = Math.max(0, (columns ? w : h) - gap);
        int minA = min(n.a, columns, m), minB = min(n.b, columns, m);
        boolean foldA = !columns && foldedStack(n.a), foldB = !columns && foldedStack(n.b);
        int sa;
        if (foldA) {
            sa = Math.min(total, m.head());
        } else if (foldB) {
            sa = Math.max(0, total - m.head());
        } else {
            sa = clamp(want(n.size, total), minA, minB, total);
        }
        spans.put(path, new Span(columns ? x : y, total, minA, minB, n.size > 0 && n.size < 1, n.size <= -1));
        if (columns) {
            place(n.a, x, y, sa, h, path + "a", m, panels, stacks, splitters, view);
            place(n.b, x + sa + gap, y, total - sa, h, path + "b", m, panels, stacks, splitters, view);
            splitters.add(new Splitter(path, true, x + sa - 1, y, gap + 2, h));
        } else {
            place(n.a, x, y, w, sa, path + "a", m, panels, stacks, splitters, view);
            place(n.b, x, y + sa + gap, w, total - sa, path + "b", m, panels, stacks, splitters, view);
            if (!foldA && !foldB) {
                splitters.add(new Splitter(path, false, x, y + sa - 1, w, gap + 2));
            }
        }
    }

    private static int want(float size, int total) {
        if (size > 0 && size < 1) {
            return Math.round(size * total);
        }
        return size >= 1 ? Math.round(size) : total + Math.round(size);
    }

    private static int clamp(int wanted, int minA, int minB, int total) {
        if (minA + minB > total) {
            return minA + minB == 0 ? total / 2 : Math.round((float) total * minA / (minA + minB));
        }
        return Math.max(minA, Math.min(total - minB, wanted));
    }

    private boolean foldedStack(Node n) {
        return n.panels != null && folded.contains(n.panels.get(n.active));
    }

    /** Taille minimale d'un sous-arbre le long d'un axe ({@code columns} : largeur). */
    int min(Node n, boolean columns, Metrics m) {
        if (n.view) {
            return columns ? m.viewW() : m.viewH();
        }
        if (n.panels != null) {
            return columns ? m.panelW() : foldedStack(n) ? m.head() : m.panelH();
        }
        int a = min(n.a, columns, m), b = min(n.b, columns, m);
        return columns == !n.vertical ? a + m.gap() + b : Math.max(a, b);
    }

    private List<int[]> views(int[] v, Metrics m, List<Splitter> splitters) {
        List<int[]> out = new ArrayList<>();
        int gap = m.gap();
        int wa = Math.round((v[2] - gap) * gx), ha = Math.round((v[3] - gap) * gy);
        int x2 = v[0] + wa + gap, y2 = v[1] + ha + gap, wb = v[2] - wa - gap, hb = v[3] - ha - gap;
        spans.put("gx", new Span(v[0], Math.max(0, v[2] - gap), 0, 0, true, false));
        spans.put("gy", new Span(v[1], Math.max(0, v[3] - gap), 0, 0, true, false));
        switch (grid) {
            case "2h" -> {
                out.add(new int[] {v[0], v[1], wa, v[3]});
                out.add(new int[] {x2, v[1], wb, v[3]});
                splitters.add(new Splitter("gx", true, v[0] + wa - 1, v[1], gap + 2, v[3]));
            }
            case "2v" -> {
                out.add(new int[] {v[0], v[1], v[2], ha});
                out.add(new int[] {v[0], y2, v[2], hb});
                splitters.add(new Splitter("gy", false, v[0], v[1] + ha - 1, v[2], gap + 2));
            }
            case "3" -> {
                out.add(new int[] {v[0], v[1], wa, v[3]});
                out.add(new int[] {x2, v[1], wb, ha});
                out.add(new int[] {x2, y2, wb, hb});
                splitters.add(new Splitter("gx", true, v[0] + wa - 1, v[1], gap + 2, v[3]));
                splitters.add(new Splitter("gy", false, x2, v[1] + ha - 1, wb, gap + 2));
            }
            case "4" -> {
                out.add(new int[] {v[0], v[1], wa, ha});
                out.add(new int[] {x2, v[1], wb, ha});
                out.add(new int[] {v[0], y2, wa, hb});
                out.add(new int[] {x2, y2, wb, hb});
                splitters.add(new Splitter("gx", true, v[0] + wa - 1, v[1], gap + 2, v[3]));
                splitters.add(new Splitter("gy", false, v[0], v[1] + ha - 1, v[2], gap + 2));
            }
            default -> out.add(v.clone());
        }
        return out;
    }

    /**
     * Tire le séparateur {@code path} (du dernier {@link #compute}) jusqu'à la coordonnée {@code pos} ; rend la
     * nouvelle taille du premier côté, ou -1 si le séparateur n'existe pas.
     */
    public int dragSplit(String path, int pos) {
        Span s = spans.get(path);
        if (s == null) {
            return -1;
        }
        if (path.equals("gx") || path.equals("gy")) {
            float r = s.total() == 0 ? 0.5f : Math.max(0.15f, Math.min(0.85f, (float) (pos - s.start()) / s.total()));
            if (path.equals("gx")) {
                gx = r;
            } else {
                gy = r;
            }
            return Math.round(r * s.total());
        }
        Node n = at(path);
        if (n == null || !n.split()) {
            return -1;
        }
        int sa = clamp(pos - s.start(), s.minA(), s.minB(), s.total());
        n.size = s.ratio() ? s.total() == 0 ? 0.5f : Math.max(0.01f, Math.min(0.99f, (float) sa / s.total()))
                : s.fromEnd() ? Math.min(-1, sa - s.total()) : Math.max(1, sa);
        return sa;
    }

    private Node at(String path) {
        Node n = root;
        for (char c : path.toCharArray()) {
            if (!n.split()) {
                return null;
            }
            n = c == 'a' ? n.a : n.b;
        }
        return n;
    }

    // ---------------------------------------------------------------- texte

    /** Texte compact de la disposition : arbre ; flottants ; repliés ; grille ; modes des vues ; parts de la grille. */
    public String save() {
        StringBuilder out = new StringBuilder();
        write(root, out);
        out.append(';');
        List<String> f = new ArrayList<>();
        for (Map.Entry<String, int[]> e : floats.entrySet()) {
            int[] r = e.getValue();
            Node s = floatStacks.get(e.getKey());
            f.add(String.join("+", s.panels) + (s.active > 0 ? "@" + s.active : "") + ":" + r[0] + ":" + r[1] + ":" + r[2] + ":" + r[3]);
        }
        out.append(String.join(",", f)).append(';').append(String.join(",", folded)).append(';').append(grid)
                .append(';').append(String.join(",", modes)).append(';').append(num(gx)).append(',').append(num(gy));
        return out.toString();
    }

    private static void write(Node n, StringBuilder out) {
        if (n.view) {
            out.append('C');
        } else if (n.panels != null) {
            out.append("S(").append(String.join(",", n.panels));
            if (n.active > 0) {
                out.append('@').append(n.active);
            }
            out.append(')');
        } else {
            out.append(n.vertical ? "V(" : "H(").append(num(n.size)).append(',');
            write(n.a, out);
            out.append(',');
            write(n.b, out);
            out.append(')');
        }
    }

    private static String num(float v) {
        return Math.abs(v) >= 1 ? Integer.toString(Math.round(v)) : String.format(Locale.ROOT, "%.3f", v);
    }

    /**
     * Copie indépendante. Elle passe par le texte, comme une disposition relue ; si ce texte est refusé (arbre plus
     * profond ou texte plus long que ce que {@link #parse} accepte), l'arbre est recopié noeud par noeud.
     */
    public DockLayout copy() {
        DockLayout out = parse(save(), allowed);
        if (out == null) {
            out = new DockLayout(allowed);
            out.root = deep(root);
            for (Map.Entry<String, int[]> e : floats.entrySet()) {
                out.floats.put(e.getKey(), e.getValue().clone());
                Node s = floatStacks.get(e.getKey()).copy();
                s.panels = new ArrayList<>(s.panels);
                out.floatStacks.put(e.getKey(), s);
            }
            out.folded.addAll(folded);
            out.grid = grid;
            System.arraycopy(modes, 0, out.modes, 0, modes.length);
            out.gx = gx;
            out.gy = gy;
        }
        out.homes.putAll(homes);
        return out;
    }

    private static Node deep(Node n) {
        Node out = n.copy();
        if (n.panels != null) {
            out.panels = new ArrayList<>(n.panels);
        }
        if (n.split()) {
            out.a = deep(n.a);
            out.b = deep(n.b);
        }
        return out;
    }

    /**
     * Relit un texte de {@link #save} : {@code null} s'il est trop long, mal formé, sans vue ou avec deux vues. Les
     * panneaux hors de {@code allowed} et les doublons sont ignorés ; une pile vidée disparaît.
     */
    public static DockLayout parse(String text, Set<String> allowed) {
        if (text == null || text.length() > MAX_TEXT) {
            return null;
        }
        String[] parts = text.split(";", -1);
        if (parts.length != 6) {
            return null;
        }
        DockLayout out = new DockLayout(allowed);
        try {
            Parser p = new Parser(parts[0], out.allowed);
            Node root = p.node(0);
            if (p.pos != parts[0].length() || p.views != 1 || root == null) {
                return null;
            }
            out.root = root;
            for (String f : parts[1].isEmpty() ? new String[0] : parts[1].split(",")) {
                String[] r = f.split(":");
                if (r.length == 5) {
                    out.readFloat(r, p.seen);
                }
            }
            for (String f : parts[2].isEmpty() ? new String[0] : parts[2].split(",")) {
                if (allowed.contains(f)) {
                    out.folded.add(f);
                }
            }
            if (!out.grid(parts[3])) {
                return null;
            }
            String[] m = parts[4].split(",");
            for (int i = 0; i < Math.min(4, m.length); i++) {
                out.viewMode(i, m[i]);
            }
            String[] g = parts[5].split(",");
            if (g.length == 2) {
                out.gx = share(g[0]);
                out.gy = share(g[1]);
            }
            return out;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** Part de la grille entre 0,15 et 0,85 ; une valeur qui n'est pas un nombre (NaN) revient au milieu. */
    /** Fenêtre flottante relue : {@code a+b@1:x:y:w:h} ; les onglets inconnus ou déjà placés sont ignorés. */
    private void readFloat(String[] r, Set<String> seen) {
        String[] head = r[0].split("@", -1);
        Node s = new Node();
        s.panels = new ArrayList<>();
        for (String id : head[0].split("[+]")) {
            if (allowed.contains(id) && !seen.contains(id) && windowOf(id) == null && !s.panels.contains(id)) {
                s.panels.add(id);
            }
        }
        if (s.panels.isEmpty()) {
            return;
        }
        s.active = head.length == 2 ? Math.max(0, Math.min(s.panels.size() - 1, bound(head[1]))) : 0;
        floats.put(s.panels.get(0), new int[] {bound(r[1]), bound(r[2]), Math.max(1, bound(r[3])),
                Math.max(1, bound(r[4]))});
        floatStacks.put(s.panels.get(0), s);
    }

    private static float share(String v) {
        float f = Float.parseFloat(v);
        return Float.isNaN(f) ? 0.5f : Math.max(0.15f, Math.min(0.85f, f));
    }

    private static int bound(String v) {
        return Math.max(-100_000, Math.min(100_000, Integer.parseInt(v)));
    }

    /** Lecture récursive de l'arbre : {@code C}, {@code S(a,b@1)}, {@code H(taille,x,y)}, {@code V(taille,x,y)}. */
    private static final class Parser {
        final String s;
        final Set<String> allowed;
        final Set<String> seen = new LinkedHashSet<>();
        int pos, views;

        Parser(String s, Set<String> allowed) {
            this.s = s;
            this.allowed = allowed;
        }

        /** Noeud lu, ou {@code null} pour une pile vide (à retirer). */
        Node node(int depth) {
            if (depth > MAX_DEPTH || pos >= s.length()) {
                throw new IllegalArgumentException("profondeur");
            }
            char c = s.charAt(pos++);
            if (c == 'C') {
                views++;
                Node n = new Node();
                n.view = true;
                return n;
            }
            expect('(');
            if (c == 'S') {
                int end = s.indexOf(')', pos);
                String body = s.substring(pos, end);
                pos = end + 1;
                int active = 0;
                int at = body.indexOf('@');
                if (at >= 0) {
                    active = Integer.parseInt(body.substring(at + 1));
                    body = body.substring(0, at);
                }
                List<String> ids = new ArrayList<>();
                for (String id : body.split(",")) {
                    if (allowed.contains(id) && seen.add(id)) {
                        ids.add(id);
                    }
                }
                if (ids.isEmpty()) {
                    return null;
                }
                Node n = new Node();
                n.panels = ids;
                n.active = Math.max(0, Math.min(ids.size() - 1, active));
                return n;
            }
            if (c != 'H' && c != 'V') {
                throw new IllegalArgumentException("noeud");
            }
            int comma = s.indexOf(',', pos);
            float size = Float.parseFloat(s.substring(pos, comma));
            if (Float.isNaN(size) || size <= 0 && size > -1) {
                size = 0.5f;
            }
            pos = comma + 1;
            Node a = node(depth + 1);
            expect(',');
            Node b = node(depth + 1);
            expect(')');
            if (a == null || b == null) {
                return a == null ? b : a;
            }
            Node n = new Node();
            n.vertical = c == 'V';
            n.size = Math.abs(size) >= 1 ? Math.max(-4000, Math.min(4000, size)) : size;
            n.a = a;
            n.b = b;
            return n;
        }

        void expect(char c) {
            if (pos >= s.length() || s.charAt(pos++) != c) {
                throw new IllegalArgumentException("attendu " + c);
            }
        }
    }
}
