package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;
import com.arcadia.dungeon.core.model.UvLayout;
import com.arcadia.dungeon.core.model.UvLayout.Island;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dépliage UV à la main : faces choisies (clé {@code os|cube|FACE}), gestes sur elles (déplacer, redimensionner,
 * tourner par quarts, retourner, accrocher, aligner, répartir, copier-coller un placement, densité de texels), UV
 * boîte ou par face, dépliage automatique d'une sélection, îles verrouillées, chevauchements, déplacement des pixels
 * avec l'île. Chaque geste est une étape d'annulation.
 */
public final class AtelierUvTools {

    private final AtelierScreen s;
    private final AtelierDoc doc;
    /** Les faces choisies : l'ensemble est tenu par le document, qui le fait suivre les cubes quand l'arbre change. */
    public final Set<String> faces;
    /** Les pixels suivent l'île quand on la déplace. */
    public boolean movePixels;
    private FaceUv clip;

    AtelierUvTools(AtelierScreen screen) {
        this.s = screen;
        this.doc = screen.doc;
        this.faces = doc.uvFaces;
        this.faces.clear();
    }

    public static String key(Island i) {
        return i.bone() + "|" + i.cube() + "|" + i.face().name();
    }

    /** Îles et chevauchements du modèle, refaits seulement quand il change ({@link AtelierDoc#modelVersion}). */
    private List<Island> islandCache = List.of();
    private List<Island[]> overlapCache = List.of();
    private int islandsAt = -1, overlapsAt = -1;
    private Object islandsOf, overlapsOf;

    /** Les îles du modèle courant, en lecture seule (gardées tant que le modèle ne change pas). */
    List<Island> cached() {
        if (islandsAt != doc.modelVersion || islandsOf != doc.model()) {
            islandCache = List.copyOf(UvLayout.islands(doc.model()));
            islandsAt = doc.modelVersion;
            islandsOf = doc.model();
        }
        return islandCache;
    }

    /** Les paires d'îles qui se chevauchent, en lecture seule (gardées tant que le modèle ne change pas). */
    List<Island[]> overlaps() {
        if (overlapsAt != doc.modelVersion || overlapsOf != doc.model()) {
            overlapCache = List.copyOf(UvLayout.overlaps(cached()));
            overlapsAt = doc.modelVersion;
            overlapsOf = doc.model();
        }
        return overlapCache;
    }

    /** Copie modifiable des îles du modèle courant. */
    public List<Island> islands() {
        return new ArrayList<>(cached());
    }

    public List<Island> selected() {
        List<Island> out = new ArrayList<>();
        for (Island i : cached()) {
            if (faces.contains(key(i))) {
                out.add(i);
            }
        }
        return out;
    }

    /** Île sous ce pixel de texture (la dernière dessinée l'emporte), ou {@code null}. */
    public Island at(double u, double v) {
        Island hit = null;
        for (Island i : cached()) {
            if (u >= i.u0() && u < i.u1() && v >= i.v0() && v < i.v1()) {
                hit = i;
            }
        }
        return hit;
    }

    /** Choisit une face (ajoutée à la sélection si {@code add}) et son cube dans l'arbre. */
    public void pick(Island i, boolean add) {
        if (!add) {
            faces.clear();
        }
        if (i != null && !faces.remove(key(i)) || i != null && !add) {
            faces.add(key(i));
            doc.selection.clear();
            doc.selection.add(new AtelierDoc.Sel(i.bone(), i.cube()));
        }
    }

    public void selectAll() {
        faces.clear();
        cached().forEach(i -> faces.add(key(i)));
    }

    // ---------------------------------------------------------------- application

    /** Remplace la face de chaque face choisie par {@code f(île, uv)} ; le cube passe en UV par face si besoin. */
    public boolean editFaces(String label, java.util.function.BiFunction<Island, FaceUv, FaceUv> f) {
        List<Island> sel = selected();
        if (sel.isEmpty()) {
            return false;
        }
        if (label != null) {
            doc.label(s.t(label));
            doc.push();
            doc.label("");
        }
        Map<String, Island> byKey = new LinkedHashMap<>();
        sel.forEach(i -> byKey.put(key(i), i));
        mapCubes((k, c) -> {
            Map<Face, FaceUv> next = new EnumMap<>(Face.class);
            next.putAll(UvLayout.faces(c));
            boolean changed = false;
            for (Face face : Face.values()) {
                Island i = byKey.get(k + "|" + face.name());
                if (i != null && next.containsKey(face)) {
                    next.put(face, f.apply(i, next.get(face)));
                    changed = true;
                }
            }
            return changed ? UvLayout.withFaces(c, next) : c;
        });
        return true;
    }

    /** Applique {@code f(clé os/cube, cube)} à tous les cubes, sans étape d'annulation. */
    void mapCubes(java.util.function.BiFunction<String, Cube, Cube> f) {
        doc.mapBones(bone -> {
            List<Cube> cubes = new ArrayList<>();
            boolean changed = false;
            for (int i = 0; i < bone.cubes().size(); i++) {
                Cube c = bone.cubes().get(i), n = f.apply(bone.name() + "|" + i, c);
                changed |= n != c;
                cubes.add(n);
            }
            return changed ? AtelierDocOps.with(bone, cubes) : bone;
        });
        doc.dirty = true;
    }

    public boolean move(double du, double dv) {
        return editFaces("uv.move", (i, f) -> UvLayout.move(f, du, dv));
    }

    /** Déplace les faces choisies ; avec {@link #movePixels}, leurs pixels suivent (même étape d'annulation). */
    public boolean moveFaces(double du, double dv) {
        List<Island> before = selected();
        if (!movePixels || before.isEmpty()) {
            return move(du, dv);
        }
        doc.label(s.t("uv.move"));
        doc.pushPaint();
        doc.label("");
        editFaces(null, (i, f) -> UvLayout.move(f, du, dv));
        AtelierUvPixels.followPixels(this, doc, before);
        return true;
    }

    public boolean rotate(int quarters) {
        return editFaces("uv.rotate", (i, f) -> UvLayout.rotate(f, quarters));
    }

    public boolean flip(boolean horizontal) {
        return editFaces("uv.flip", (i, f) -> UvLayout.flip(f, horizontal));
    }

    public boolean resize(double w, double h) {
        return editFaces("uv.resize", (i, f) -> UvLayout.resize(f, w, h));
    }

    public boolean snap() {
        List<Island> others = islands();
        others.removeIf(i -> faces.contains(key(i)));
        return editFaces("uv.snap", (i, f) -> UvLayout.snapTo(UvLayout.snap(f), others, 2));
    }

    public boolean align(String mode) {
        List<Island> sel = selected();
        List<double[]> rects = new ArrayList<>();
        sel.forEach(i -> rects.add(new double[] {i.u0(), i.v0(), i.u1(), i.v1()}));
        double[][] d = UvLayout.align(rects, mode);
        Map<String, double[]> by = new LinkedHashMap<>();
        for (int k = 0; k < sel.size(); k++) {
            by.put(key(sel.get(k)), d[k]);
        }
        return editFaces("uv.align", (i, f) -> UvLayout.move(f, by.get(key(i))[0], by.get(key(i))[1]));
    }

    public boolean distribute(boolean horizontal) {
        List<Island> sel = selected();
        List<double[]> rects = new ArrayList<>();
        sel.forEach(i -> rects.add(new double[] {i.u0(), i.v0(), i.u1(), i.v1()}));
        double[][] d = UvLayout.distribute(rects, horizontal);
        Map<String, double[]> by = new LinkedHashMap<>();
        for (int k = 0; k < sel.size(); k++) {
            by.put(key(sel.get(k)), d[k]);
        }
        return editFaces("uv.distribute", (i, f) -> UvLayout.move(f, by.get(key(i))[0], by.get(key(i))[1]));
    }

    public void copy() {
        List<Island> sel = selected();
        if (!sel.isEmpty()) {
            Island i = sel.get(0);
            clip = UvLayout.faces(doc.cube(new AtelierDoc.Sel(i.bone(), i.cube()))).get(i.face());
        }
    }

    public boolean paste() {
        FaceUv c = clip;
        return c != null && editFaces("uv.paste", (i, f) -> c);
    }

    /** Densité {@code target} (pixels de texture par pixel de modèle) ; ≤ 0 : la médiane du modèle. */
    public boolean density(double target) {
        double t = target > 0 ? target : UvLayout.medianDensity(cached());
        return t > 0 && editFaces("uv.density", (i, f) -> UvLayout.toDensity(f, i, t));
    }

    /** UV boîte ↔ UV par face pour les cubes des faces choisies (ou les cubes choisis dans l'arbre). */
    public boolean toggleBox() {
        Set<String> cubes = cubesOfSelection();
        if (cubes.isEmpty()) {
            return false;
        }
        doc.label(s.t("uv.box"));
        doc.push();
        doc.label("");
        int tw = doc.width(), th = doc.height();
        mapCubes((k, c) -> !cubes.contains(k) ? c : c.boxUv() ? UvLayout.toFaces(c) : AtelierFaceUv.toBox(c, tw, th));
        return true;
    }

    public Set<String> cubesOfSelection() {
        Set<String> out = new LinkedHashSet<>();
        for (String f : faces) {
            out.add(f.substring(0, f.lastIndexOf('|')));
        }
        if (out.isEmpty()) {
            doc.selection.forEach(sel -> {
                if (sel.cube() >= 0) {
                    out.add(sel.bone() + "|" + sel.cube());
                }
            });
        }
        return out;
    }

    /** Verrouille (ou libère) les cubes de la sélection : « ranger » ne les bouge plus. */
    public void toggleLock() {
        Set<String> cubes = cubesOfSelection();
        boolean all = !cubes.isEmpty() && doc.uvLocked.containsAll(cubes);
        if (all) {
            doc.uvLocked.removeAll(cubes);
        } else {
            doc.uvLocked.addAll(cubes);
        }
    }

    /**
     * Dépliage automatique : les cubes {@code cubes} (clés {@code os|cube}) repassent en UV boîte, rangés dans la
     * place libre autour des autres îles ; leurs pixels suivent. Faux si la place manque.
     */
    public boolean unwrap(Set<String> cubes, String label) {
        Set<String> keys = new LinkedHashSet<>();
        cubes.forEach(k -> keys.add(k.replace('|', '/')));
        Map<String, int[]> placed = UvLayout.pack(doc.model(), keys, doc.width(), doc.height());
        if (placed == null || placed.isEmpty()) {
            return false;
        }
        doc.label(s.t(label));
        doc.pushPaint();
        doc.label("");
        int tw = doc.width(), th = doc.height();
        Map<String, Cube[]> moved = new LinkedHashMap<>();
        mapCubes((k, c) -> {
            int[] at = placed.get(k.replace('|', '/'));
            if (at == null) {
                return c;
            }
            Cube n = new Cube(c.name(), c.from(), c.size(), c.inflate(), c.pivot(), c.rotation(), c.mirror(), at[0],
                    at[1], Map.of());
            moved.put(k, new Cube[] {c, n});
            return n;
        });
        // Pixels encore sous une île après le rangement : ceux-là ne sont pas effacés.
        boolean[] covered = new boolean[tw * th];
        for (Island i : cached()) {
            for (int y = Math.max(0, (int) Math.floor(i.v0())); y < Math.min(th, (int) Math.ceil(i.v1())); y++) {
                for (int x = Math.max(0, (int) Math.floor(i.u0())); x < Math.min(tw, (int) Math.ceil(i.u1())); x++) {
                    covered[y * tw + x] = true;
                }
            }
        }
        // Chaque calque suit les cubes (pas seulement le calque actif) ; sans calques : l'image.
        int count = doc.layers == null ? 1 : doc.layers.size();
        for (int layer = 0; layer < count; layer++) {
            int[] target = doc.layers == null ? doc.paintTarget() : doc.layers.editable(layer);
            int[] before = target.clone();
            for (Cube[] pair : moved.values()) {
                // Les anciens pixels partent, sauf là où une île se trouve encore.
                for (FaceUv from : UvLayout.faces(pair[0]).values()) {
                    int x1 = Math.min(tw, (int) Math.ceil(Math.max(from.u0(), from.u1())));
                    int y1 = Math.min(th, (int) Math.ceil(Math.max(from.v0(), from.v1())));
                    for (int y = Math.max(0, (int) Math.floor(Math.min(from.v0(), from.v1()))); y < y1; y++) {
                        for (int x = Math.max(0, (int) Math.floor(Math.min(from.u0(), from.u1()))); x < x1; x++) {
                            if (!covered[y * tw + x]) {
                                target[y * tw + x] = 0;
                            }
                        }
                    }
                }
            }
            for (Cube[] pair : moved.values()) {
                Map<Face, FaceUv> from = UvLayout.faces(pair[0]), to = UvLayout.faces(pair[1]);
                for (Face f : Face.values()) {
                    if (from.containsKey(f) && to.containsKey(f)) {
                        AtelierUvPixels.copyRect(before, target, tw, th, from.get(f), to.get(f));
                    }
                }
            }
        }
        AtelierLayers.whole(doc);
        return true;
    }

    /** « Ranger » en respectant les îles verrouillées : seuls les cubes libres bougent. */
    public boolean packUnlocked() {
        Set<String> all = new LinkedHashSet<>();
        for (Bone bone : doc.model().bones()) {
            for (int i = 0; i < bone.cubes().size(); i++) {
                if (!doc.uvLocked.contains(bone.name() + "|" + i)) {
                    all.add(bone.name() + "|" + i);
                }
            }
        }
        // Placement neuf : on libère d'abord la place des cubes à ranger (ils ne se gênent pas eux-mêmes).
        return unwrap(all, "uv_pack");
    }


    // ---------------------------------------------------------------- vue agrandie (mode UV)

    public boolean on;
    final AtelierCanvas canvas = new AtelierCanvas();
    static final int DRAG = 93;
    /** Document, taille de la vue et de la texture du dernier cadrage ; {@code null} : à recadrer au prochain dessin. */
    private String framed;

    /** Recadre la planche sur le contenu au prochain dessin (ouverture, « Ajuster à la vue »). */
    void reframe() {
        framed = null;
    }

    /**
     * Cadre la planche sur l'emprise de toutes les îles (texture entière si le modèle est vide), une seule fois par
     * ouverture, document ou taille : jamais pendant un glisser ni après une retouche.
     */
    void frame() {
        String key = System.identityHashCode(doc) + "|" + canvas.rw + "x" + canvas.rh + "|" + canvas.tw + "x" + canvas.th;
        if (key.equals(framed)) {
            return;
        }
        framed = key;
        double[] r = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (Island i : cached()) {
            r[0] = Math.min(r[0], i.u0());
            r[1] = Math.min(r[1], i.v0());
            r[2] = Math.max(r[2], i.u1());
            r[3] = Math.max(r[3], i.v1());
        }
        canvas.frame(r[2] > r[0] && r[3] > r[1] ? r : null);
    }
    private List<Island> dragFrom = List.of();
    private int pressU, pressV, lastDu, lastDv;
    private boolean resizing, pushed;

    boolean press(double mx, double my, int button, boolean shift) {
        if (!canvas.inside(mx, my)) {
            return false;
        }
        if (button == 2) {
            s.drag = AtelierImage.PAN;
            return true;
        }
        if (button != 0) {
            return false;
        }
        int[] in = AtelierImageDraw.inset(s);
        if (mx >= in[0] && my >= in[1] && mx < in[0] + in[2] && my < in[1] + in[3]) {
            // Clic dans l'aperçu 3D : la face visée.
            AtelierMesh.Hit hit = s.view.pick(mx, my);
            Island found = null;
            if (hit != null) {
                Face face = Face.values()[AtelierSide.face(hit.quad())];
                for (Island i : islands()) {
                    if (i.bone().equals(hit.quad().bone()) && i.cube() == hit.quad().cube() && i.face() == face) {
                        found = i;
                    }
                }
            }
            pick(found, shift);
            return true;
        }
        float[] b = canvas.box();
        double u = (mx - b[0]) / b[2], v = (my - b[1]) / b[2];
        Island i = at(u, v);
        if (i == null) {
            if (!shift) {
                faces.clear();
            }
            return true;
        }
        if (!faces.contains(key(i)) || shift) {
            pick(i, shift);
        }
        dragFrom = selected();
        pressU = (int) Math.floor(u);
        pressV = (int) Math.floor(v);
        lastDu = lastDv = 0;
        pushed = false;
        // Coin bas-droit d'une face seule : redimensionner.
        resizing = dragFrom.size() == 1 && Math.abs(u - i.u1()) * b[2] <= 5 && Math.abs(v - i.v1()) * b[2] <= 5;
        s.drag = DRAG;
        return true;
    }

    void drag(double mx, double my) {
        float[] b = canvas.box();
        int du = (int) Math.floor((mx - b[0]) / b[2]) - pressU, dv = (int) Math.floor((my - b[1]) / b[2]) - pressV;
        if (du == lastDu && dv == lastDv) {
            return;
        }
        if (!pushed) {
            doc.label(s.t(resizing ? "uv.drag_size" : "uv.drag_move"));
            if (movePixels) {
                doc.pushPaint();
            } else {
                doc.push();
            }
            doc.label("");
            pushed = true;
        }
        int ddu = du - lastDu, ddv = dv - lastDv;
        if (resizing) {
            Island first = dragFrom.get(0);
            double w = Math.max(1, first.width() + du), h = Math.max(1, first.height() + dv);
            editFaces(null, (i, f) -> UvLayout.resize(f, w, h));
        } else {
            editFaces(null, (i, f) -> UvLayout.move(f, ddu, ddv));
        }
        lastDu = du;
        lastDv = dv;
    }

    void release(boolean ctrl) {
        if (pushed && ctrl && !resizing) {
            List<Island> others = islands();
            others.removeIf(i -> faces.contains(key(i)));
            editFaces(null, (i, f) -> UvLayout.snapTo(f, others, 3));
        }
        if (pushed && !resizing) {
            AtelierUvPixels.followPixels(this, doc, dragFrom);
        }
        pushed = false;
        dragFrom = List.of();
    }


    /** Texte d'une île pour l'info-bulle : os, cube, face, densité et écart à la médiane. */
    public String describe(Island i) {
        double ref = UvLayout.medianDensity(cached());
        Cube c = doc.cube(new AtelierDoc.Sel(i.bone(), i.cube()));
        return String.format(Locale.ROOT, "%s · %s · %s · %.2f px/px (%+.0f %%)", i.bone(),
                c == null || c.name().isEmpty() ? "#" + i.cube() : c.name(), s.t("face." + i.face().ordinal()),
                i.density(), 100 * UvLayout.deviation(i, ref));
    }

    /** Ensemble pour l'auto-test et le MCP : nombre de paires d'îles qui se chevauchent. */
    public int overlapCount() {
        return overlaps().size();
    }

    /** Damier de test sur le modèle (la texture n'est pas touchée). */
    public void checker(boolean on) {
        AtelierView.checker = on;
    }
}
