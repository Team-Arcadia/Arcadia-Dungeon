package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.anim.AnimCurve;
import com.arcadia.dungeon.core.model.ModelDefinition;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Pistes d'os de la ligne de temps : la hiérarchie du modèle, repliable os par os ; chaque os porte le résumé de ses
 * clés (et, replié, de celles de ses enfants), ses canaux Rot/Pos/Éch se déplient à la demande (repliés par défaut).
 * Les pistes vides (sans clé ni enfant à clé) sont masquées par défaut ; le filtre garde les os dont le nom contient
 * le texte, avec leurs parents. L'os choisi est celui du panneau Structure.
 */
final class AtelierAnimRows {

    /** Une rangée : os, groupe de canaux (-1 : la rangée de l'os), profondeur, vrai si l'os a des enfants montrés. */
    record Row(String bone, int group, int depth, boolean parent) {}

    private final AtelierAnimTimeline tl;
    private final AtelierAnimClip ed;
    final Set<String> folded = new HashSet<>(), opened = new HashSet<>();
    boolean hideEmpty = true;
    String filter = "";
    /** Première rangée montrée ; la liste suit l'os choisi quand il change. */
    int scroll;
    private String followed = "";

    AtelierAnimRows(AtelierAnimTimeline tl) {
        this.tl = tl;
        this.ed = tl.ed;
    }

    void channels(String bone, boolean open) {
        if (open) {
            opened.add(bone);
        } else {
            opened.remove(bone);
        }
    }

    private boolean keyed(String bone) {
        AnimCurve[] cs = ed.layer().bones.get(bone);
        for (int ch = 0; cs != null && ch < 9; ch++) {
            if (cs[ch] != null && !cs[ch].isEmpty()) {
                return true;
            }
        }
        return false;
    }

    List<Row> rows() {
        List<ModelDefinition.Bone> bones = ed.doc.model().bones();
        Map<String, List<String>> kids = new HashMap<>();
        Set<String> names = new LinkedHashSet<>();
        bones.forEach(b -> names.add(b.name()));
        List<String> roots = new ArrayList<>();
        for (ModelDefinition.Bone b : bones) {
            String parent = b.parent() == null ? "" : b.parent();
            if (names.contains(parent) && !parent.equals(b.name())) {
                kids.computeIfAbsent(parent, k -> new ArrayList<>()).add(b.name());
            } else {
                roots.add(b.name());
            }
        }
        // Os animés absents du modèle (clip importé) : à la racine, en fin de liste.
        for (String bone : ed.layer().bones.keySet()) {
            if (!names.contains(bone)) {
                roots.add(bone);
            }
        }
        Map<String, Boolean> show = new HashMap<>();
        for (String root : roots) {
            visible(root, kids, show, 0);
        }
        List<Row> out = new ArrayList<>();
        for (String root : roots) {
            add(root, kids, show, 0, out);
        }
        return out;
    }

    /** Vrai si l'os ou un descendant est à montrer (filtre, pistes vides, os choisi) ; rempli dans {@code show}. */
    private boolean visible(String bone, Map<String, List<String>> kids, Map<String, Boolean> show, int depth) {
        boolean any = false;
        for (String kid : kids.getOrDefault(bone, List.of())) {
            any |= depth < 64 && visible(kid, kids, show, depth + 1);
        }
        boolean self = (filter.isEmpty() || bone.toLowerCase(Locale.ROOT).contains(filter))
                && (!hideEmpty || keyed(bone) || bone.equals(ed.bone));
        show.put(bone, self || any);
        return self || any;
    }

    private void add(String bone, Map<String, List<String>> kids, Map<String, Boolean> show, int depth, List<Row> out) {
        if (!show.getOrDefault(bone, false) || depth > 64) {
            return;
        }
        List<String> mine = new ArrayList<>();
        for (String kid : kids.getOrDefault(bone, List.of())) {
            if (show.getOrDefault(kid, false)) {
                mine.add(kid);
            }
        }
        out.add(new Row(bone, -1, depth, !mine.isEmpty()));
        if (opened.contains(bone)) {
            for (int grp = 0; grp < 3; grp++) {
                out.add(new Row(bone, grp, depth + 1, false));
            }
        }
        if (!folded.contains(bone)) {
            for (String kid : mine) {
                add(kid, kids, show, depth + 1, out);
            }
        }
    }

    int top() {
        return tl.bonesTop();
    }

    int capacity() {
        return Math.max(1, (tl.bottom() - top()) / AtelierAnimTimeline.LINE);
    }

    /** Première rangée montrée : la liste suit l'os choisi quand il change, sinon garde son défilement. */
    int first(List<Row> rows) {
        int cap = capacity();
        int at = indexOf(rows, ed.bone);
        if (at >= 0 && !ed.bone.equals(followed)) {
            if (at < scroll) {
                scroll = at;
            } else if (at >= scroll + cap) {
                scroll = at - cap + 1;
            }
            followed = ed.bone;
        }
        scroll = Math.max(0, Math.min(scroll, rows.size() - cap));
        return scroll;
    }

    private static int indexOf(List<Row> rows, String bone) {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).group() < 0 && rows.get(i).bone().equals(bone)) {
                return i;
            }
        }
        return -1;
    }

    /** Rangée sous {@code my}, ou {@code null}. */
    Row rowAt(double my) {
        List<Row> rows = rows();
        if (my < top() || my >= tl.bottom()) {
            return null;
        }
        int i = first(rows) + (int) ((my - top()) / AtelierAnimTimeline.LINE);
        return i < rows.size() && i - first(rows) < capacity() ? rows.get(i) : null;
    }

    /** Haut de la rangée de l'os à l'écran, ou -1. */
    int yOf(String bone) {
        List<Row> rows = rows();
        int i = indexOf(rows, bone), f = first(rows);
        return i < f || i >= f + capacity() ? -1 : top() + (i - f) * AtelierAnimTimeline.LINE;
    }

    /** Ticks des clés d'une rangée (couche éditée) ; pour un os replié, celles de ses descendants aussi. */
    TreeSet<Integer> ticks(Row row, boolean deep) {
        TreeSet<Integer> out = new TreeSet<>();
        AnimCurve[] cs = ed.layer().bones.get(row.bone());
        int from = row.group() < 0 ? 0 : row.group() * 3, to = row.group() < 0 ? 9 : from + 3;
        for (int ch = from; cs != null && ch < to; ch++) {
            if (cs[ch] != null) {
                cs[ch].keys().forEach(k -> out.add(k.tick));
            }
        }
        if (deep) {
            for (ModelDefinition.Bone b : ed.doc.model().bones()) {
                if (row.bone().equals(b.parent()) && !b.name().equals(row.bone())) {
                    out.addAll(ticks(new Row(b.name(), -1, 0, false), true));
                }
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- dessin

    void content(GuiGraphics g) {
        List<Row> rows = rows();
        int f = first(rows), line = AtelierAnimTimeline.LINE, l = tl.left(), r = tl.right();
        for (int i = f; i < rows.size() && i - f < capacity(); i++) {
            Row row = rows.get(i);
            int ly = top() + (i - f) * line;
            if ((i & 1) == 1) {
                g.fill(l, ly, r, ly + line, AtelierTheme.STRIPE);
            }
            boolean mine = row.bone().equals(ed.bone);
            if (mine && row.group() < 0) {
                g.fill(l, ly, r, ly + line, AtelierTheme.alpha(AtelierTheme.ARCANE_ROW, 0.6f));
            }
            for (int t : ticks(row, false)) {
                int kx = tl.tickX(t), ky = ly + line / 2;
                if (mine && ed.selected.contains(t)) {
                    AtelierUi.diamond(g, kx, ky, 3, AtelierTheme.ARCANE);
                    AtelierUi.diamond(g, kx, ky, 2, AtelierTheme.TEXT);
                } else {
                    AtelierUi.diamond(g, kx, ky, 3, row.group() >= 0 ? AtelierTheme.alpha(AtelierTheme.BRONZE, 0.7f)
                            : AtelierTheme.BRONZE);
                }
            }
            if (row.parent() && folded.contains(row.bone())) {
                for (int t : ticks(row, true)) {
                    g.fill(tl.tickX(t), ly + line - 3, tl.tickX(t) + 1, ly + line - 1, AtelierTheme.TEXT_FAINT);
                }
            }
        }
    }

    void labels(GuiGraphics g) {
        AtelierScreen s = ed.screen;
        List<Row> rows = rows();
        int x = tl.x + 1, w = tl.labels() - 2, line = AtelierAnimTimeline.LINE;
        if (rows.isEmpty()) {
            AtelierUi.label(g, tl.font(), ed.tr(hideEmpty ? "anim.no_track" : "anim.no_bone").getString(), x + 4,
                    top(), w - 6, line, AtelierTheme.TEXT_DIM);
            return;
        }
        int f = first(rows);
        for (int i = f; i < rows.size() && i - f < capacity(); i++) {
            Row row = rows.get(i);
            int ly = top() + (i - f) * line, indent = x + 2 + Math.min(5, row.depth()) * 6;
            boolean sub = row.group() >= 0;
            boolean on = sub ? row.bone().equals(ed.bone) && row.group() == ed.group : row.bone().equals(ed.bone);
            String name = sub ? "track:" + row.bone() + ":" + row.group() : "bone:" + row.bone();
            AtelierUi.row(g, x, ly, w, line, s.hover(name, x, ly, w, line), on);
            String label = sub ? ed.tr("anim.group." + AtelierAnimClip.GROUPS[row.group()] + ".short").getString()
                    : row.bone();
            int room = x + w - 12 - (indent + 9);
            AtelierUi.label(g, tl.font(), label, indent + 9, ly, room, line, on ? AtelierTheme.TEXT
                    : AtelierTheme.TEXT_DIM);
            String bone = row.bone();
            if (sub) {
                int grp = row.group();
                s.hot(x, ly, w, line, name, () -> {
                    tl.poses.selectBone(bone);
                    ed.group = grp;
                }, ed.tr("anim.group." + AtelierAnimClip.GROUPS[grp]).getString(), "");
                continue;
            }
            s.hot(x, ly, w, line, name, () -> tl.poses.selectBone(bone),
                    tl.font().width(bone) > room ? bone : null, "");
            if (row.parent()) {
                boolean shut = folded.contains(bone);
                s.ui.iconButton(g, indent, ly + 2, 8, shut ? AtelierIcons.CHEVRON_RIGHT : AtelierIcons.CHEVRON_DOWN,
                        ed.tr(shut ? "anim.tl_unfold" : "anim.tl_fold").getString() + " · " + bone, false,
                        () -> {
                            if (!folded.remove(bone)) {
                                folded.add(bone);
                            }
                        });
            }
            boolean open = opened.contains(bone);
            s.ui.iconButton(g, x + w - 11, ly + 2, 8, open ? AtelierIcons.CHEVRON_UP : AtelierIcons.MORE,
                    ed.tr("anim.channels").getString() + " · " + bone, open, () -> channels(bone, !open));
        }
    }
}
