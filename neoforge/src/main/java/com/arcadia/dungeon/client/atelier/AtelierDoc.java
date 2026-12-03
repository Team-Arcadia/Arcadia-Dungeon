package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;
import com.arcadia.dungeon.core.model.ModelLimits;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Document de l'Atelier : le modèle en cours (donnée immuable, remplacée à chaque modification), sa texture (pixels
 * ARGB), la sélection et la pile d'annulation commune au modèle et à la peinture ({@value #MAX_UNDO} étapes et une
 * borne en octets d'images, voir {@link AtelierHistory} ; la texture n'est recopiée que si elle a changé). Rien ici
 * ne dépend du jeu.
 */
public final class AtelierDoc {

    public static final int MAX_UNDO = 128;

    /** Élément choisi : un os ({@code cube} = -1) ou un cube de cet os. */
    public record Sel(String bone, int cube) {}

    public final String id;
    private ModelDefinition model;
    private int[] pixels;
    /**
     * Calques de l'éditeur d'image, ou {@code null} (un seul calque : {@link #pixels}). Quand il y en a,
     * {@link #pixels} est leur composition, recalculée sur la zone retouchée ; la publication l'envoie aplatie.
     */
    public com.arcadia.dungeon.core.image.Layers layers;
    private final com.arcadia.dungeon.core.image.ImageHistory<ModelDefinition> history = AtelierHistory.create();
    /** Nom de la prochaine étape d'annulation gardée. */
    private String pending = "";
    /** Ce qui reste à renvoyer à l'écran : rectangle peint, ou l'image entière. */
    public final AtelierTouched touched = new AtelierTouched();
    public final Set<Sel> selection = new LinkedHashSet<>();
    public final Set<String> locked = new LinkedHashSet<>();
    /** Cubes ({@code os|indice}) dont l'île d'UV est verrouillée : « ranger » ne les bouge pas. */
    public final Set<String> uvLocked = new LinkedHashSet<>();
    /**
     * Faces choisies du dépliage UV ({@code os|indice|FACE}), tenues ici pour suivre leur cube comme
     * {@link #uvLocked} quand l'arbre change (voir {@link #follow}).
     */
    public final Set<String> uvFaces = new LinkedHashSet<>();
    private final AtelierClipboard clipboard = new AtelierClipboard();
    public boolean mirrorX;
    /** Compteurs : le maillage et la texture affichés ne sont refaits que quand ils changent. */
    public int modelVersion;
    public int textureVersion;
    public boolean dirty;
    /** Empreinte de la version publiée dont part ce document (0 : modèle par défaut) ; envoyée à la publication. */
    public long base;
    /** Nom affiché du modèle (champ {@code name} de son JSON), vide s'il n'en a pas. */
    public String displayName = "";

    public AtelierDoc(String id, ModelDefinition model, int[] pixels) {
        this.id = id;
        this.model = model;
        this.pixels = pixels;
    }

    public ModelDefinition model() {
        return model;
    }

    public int[] pixels() {
        return pixels;
    }

    public int width() {
        return model.textureWidth();
    }

    public int height() {
        return model.textureHeight();
    }

    // ---------------------------------------------------------------- annulation

    /** À appeler avant toute modification : garde l'état courant. */
    public void push() {
        history.push(model, pixels, layers, pending);
        dirty = true;
    }

    /** Début d'un trait de peinture : l'état gardé conserve l'ancienne image, on peint sur une copie. */
    public void pushPaint() {
        push();
        pixels = pixels.clone();
    }

    /** Nombre d'annulations et de rétablissements faits : un geste en cours s'arrête dès qu'il change. */
    public int restores() {
        return restores;
    }

    private int restores;

    public boolean undo() {
        return swap(true);
    }

    public boolean redo() {
        return swap(false);
    }

    /** Nomme la prochaine étape d'annulation (chaîne vide : sans nom). */
    public void label(String name) {
        pending = name;
    }

    /** Libellés des étapes à annuler, la plus récente d'abord (vide : étape sans nom). */
    public List<String> undoLabels() {
        return history.undoLabels();
    }

    private boolean swap(boolean back) {
        com.arcadia.dungeon.core.image.ImageHistory.State<ModelDefinition> state =
                history.step(back, model, pixels, layers);
        if (state == null) {
            return false;
        }
        restores++;
        boolean texture = state.image() || state.pixels() != pixels;
        layers = state.layers();
        ModelDefinition before = model;
        model = state.model();
        follow(before);
        pixels = state.pixels();
        modelVersion++;
        if (texture) {
            touchTexture();
        }
        selection.removeIf(sel -> cube(sel) == null && (sel.cube >= 0 || model.bone(sel.bone) == null));
        dirty = true;
        return true;
    }

    public int undoSize() {
        return history.undoSize();
    }

    /**
     * À la fin d'un geste tiré qui n'a touché que le modèle : si le geste est revenu à son point de départ, l'étape
     * d'annulation gardée à son premier pas est retirée (elle serait vide). Vrai si elle l'a été.
     */
    public boolean dropEmptyStep() {
        return history.dropUnchanged(model, pixels);
    }

    /** Octets d'images tenus pour annuler et rétablir (borne : {@link AtelierHistory#MAX_BYTES}). */
    public long undoBytes() {
        return history.bytes(pixels);
    }

    /** Tableau où peindre : le calque actif s'il y a des calques (copié s'il est gardé par l'annulation), sinon l'image. */
    public int[] paintTarget() {
        return layers == null ? pixels : layers.editable(layers.active());
    }

    /** Toute l'image a changé (un coup de pinceau passe par {@link #touched}, qui ne renvoie que son rectangle). */
    public void touchTexture() {
        textureVersion++;
        touched.whole++;
        dirty = true;
    }

    // ---------------------------------------------------------------- lecture

    public Cube cube(Sel sel) {
        Bone bone = model.bone(sel.bone);
        return bone == null || sel.cube < 0 || sel.cube >= bone.cubes().size() ? null : bone.cubes().get(sel.cube);
    }

    public Sel primary() {
        Sel last = null;
        for (Sel sel : selection) {
            last = sel;
        }
        return last;
    }

    public void select(Sel sel, boolean add) {
        if (!add) {
            selection.clear();
        }
        if (sel != null && !selection.remove(sel)) {
            selection.add(sel);
        } else if (sel != null && !add) {
            selection.add(sel);
        }
    }

    /** Centre de la sélection (pivot d'un os, milieu d'un cube), en pixels du modèle. */
    public double[] center() {
        return AtelierDocOps.center(model, selection);
    }

    // ---------------------------------------------------------------- écriture (aides)

    private void set(List<Bone> bones) {
        ModelDefinition before = model;
        model = new ModelDefinition(model.textureWidth(), model.textureHeight(), bones);
        modelVersion++;
        follow(before);
    }

    /**
     * Après un changement de modèle : les verrous d'île et les faces choisies, repérés par « os|indice », suivent
     * leur cube. Un cube resté le même objet garde sa marque à sa nouvelle place (suppression d'un voisin, changement
     * d'os, os renommé, annulation) ; un cube refait sur place la garde si son os a toujours autant de cubes ; sinon
     * la marque tombe. Les os verrouillés qui n'existent plus sont oubliés.
     */
    private void follow(ModelDefinition before) {
        if (before == model) {
            return;
        }
        if (!locked.isEmpty()) {
            locked.removeIf(name -> model.bone(name) == null);
        }
        if (uvLocked.isEmpty() && uvFaces.isEmpty()) {
            return;
        }
        java.util.Map<Cube, String> places = new java.util.IdentityHashMap<>();
        for (Bone bone : model.bones()) {
            for (int i = 0; i < bone.cubes().size(); i++) {
                places.putIfAbsent(bone.cubes().get(i), bone.name() + "|" + i);
            }
        }
        java.util.Map<String, String> moved = new java.util.HashMap<>();
        for (Set<String> marks : List.of(uvLocked, uvFaces)) {
            List<String> next = new ArrayList<>();
            for (String mark : marks) {
                // Clé d'un verrou : « os|indice » ; d'une face : « os|indice|FACE ».
                int bar = mark.indexOf('|'), end = mark.indexOf('|', bar + 1);
                String key = end < 0 ? mark : mark.substring(0, end);
                String to = moved.computeIfAbsent(key, k -> place(before, k, places));
                if (!to.isEmpty()) {
                    next.add(end < 0 ? to : to + mark.substring(end));
                }
            }
            marks.clear();
            marks.addAll(next);
        }
    }

    /** Nouvelle clé « os|indice » du cube qui était à {@code key} dans {@code before} ; vide s'il n'est plus là. */
    private String place(ModelDefinition before, String key, java.util.Map<Cube, String> places) {
        int bar = key.indexOf('|');
        int index;
        try {
            index = bar < 0 ? -1 : Integer.parseInt(key.substring(bar + 1));
        } catch (NumberFormatException e) {
            index = -1;
        }
        Bone was = bar < 0 ? null : before.bone(key.substring(0, bar));
        if (was == null || index < 0 || index >= was.cubes().size()) {
            return "";
        }
        Cube cube = was.cubes().get(index);
        Bone now = model.bone(was.name());
        if (now != null && index < now.cubes().size() && now.cubes().get(index) == cube) {
            return key;
        }
        String found = places.get(cube);
        if (found != null) {
            return found;
        }
        return now != null && now.cubes().size() == was.cubes().size() ? key : "";
    }

    /** Oublie les marques d'un modèle remplacé par un autre (import) : os verrouillés, îles verrouillées, faces. */
    public void forgetMarks() {
        locked.clear();
        uvLocked.clear();
        uvFaces.clear();
    }

    void mapBones(UnaryOperator<Bone> f) {
        List<Bone> out = new ArrayList<>();
        for (Bone bone : model.bones()) {
            out.add(f.apply(bone));
        }
        set(out);
    }

    /** Applique {@code f} à chaque cube choisi (les os choisis : à tous leurs cubes si {@code wholeBones}). */
    private void mapSelected(boolean wholeBones, UnaryOperator<Cube> f) {
        set(AtelierDocOps.mapSelected(model, selection, locked, wholeBones, f));
    }

    /** Applique {@code f} aux cubes choisis, en une étape d'annulation (UV par face). */
    public void editCubes(UnaryOperator<Cube> f) {
        push();
        mapCubes(f);
    }

    /** Comme {@link #editCubes}, sans étape d'annulation : l'appelant a déjà fait {@link #push()} (geste tiré). */
    public void mapCubes(UnaryOperator<Cube> f) {
        mapSelected(false, f);
        dirty = true;
    }

    // ---------------------------------------------------------------- arbre

    /** Nouvel os sous {@code parent} ; {@code null} (rien de changé) au plafond {@link ModelLimits#MAX_BONES}. */
    public Sel addBone(String parent) {
        if (!room(1, 0)) {
            return null;
        }
        push();
        Bone p = model.bone(parent);
        String name = AtelierDocOps.freeName(model, "bone", true, null);
        List<Bone> bones = new ArrayList<>(model.bones());
        bones.add(new Bone(name, p == null ? "" : p.name(), p == null ? new Vec3(0, 0, 0) : p.pivot(), Vec3.ZERO, false,
                true, List.of()));
        set(AtelierDocOps.order(bones));
        Sel sel = new Sel(name, -1);
        select(sel, false);
        return sel;
    }

    /** Vrai si le modèle peut encore recevoir {@code bones} os et {@code cubes} cubes sans passer les plafonds. */
    public boolean room(int bones, int cubes) {
        return model.bones().size() + bones <= ModelLimits.MAX_BONES
                && model.cubeCount() + cubes <= ModelLimits.MAX_CUBES;
    }

    /**
     * Nouveau cube de 2 pixels de côté au pivot de l'os, UV rangé dans une place libre de la texture ; {@code null}
     * (rien de changé) sans os où le mettre ou au plafond {@link ModelLimits#MAX_CUBES}.
     */
    public Sel addCube(String boneName) {
        Bone target = model.bone(boneName);
        if (target == null && !model.bones().isEmpty()) {
            target = model.bones().get(0);
        }
        if (target == null || !room(0, 1)) {
            return null;
        }
        push();
        String into = target.name();
        Vec3 pivot = target.pivot();
        int[] uv = AtelierUv.free(model, 2, 2, 2);
        Cube cube = Cube.box(AtelierDocOps.freeName(model, "cube", false, into), new Vec3(pivot.x() - 1, pivot.y(), pivot.z() - 1),
                new Vec3(2, 2, 2), 0, uv[0], uv[1]);
        int[] index = {0};
        mapBones(bone -> {
            if (!bone.name().equals(into)) {
                return bone;
            }
            List<Cube> cubes = new ArrayList<>(bone.cubes());
            cubes.add(cube);
            index[0] = cubes.size() - 1;
            return AtelierDocOps.with(bone, cubes);
        });
        Sel sel = new Sel(into, index[0]);
        select(sel, false);
        return sel;
    }

    /** Renomme un os (les enfants suivent) ou un cube ; faux si le nom est pris ou invalide. */
    public boolean rename(Sel sel, String wanted) {
        String name = ModelLimits.cleanName(wanted, "");
        if (name.isEmpty() || !ModelLimits.validName(name)) {
            return false;
        }
        if (sel.cube >= 0) {
            if (cube(sel) == null) {
                return false;
            }
            push();
            mapBones(bone -> {
                if (!bone.name().equals(sel.bone)) {
                    return bone;
                }
                List<Cube> cubes = new ArrayList<>(bone.cubes());
                Cube c = cubes.get(sel.cube);
                cubes.set(sel.cube, new Cube(name, c.from(), c.size(), c.inflate(), c.pivot(), c.rotation(), c.mirror(),
                        c.boxU(), c.boxV(), c.faces()));
                return AtelierDocOps.with(bone, cubes);
            });
            return true;
        }
        if (model.bone(sel.bone) == null || model.bone(name) != null) {
            return false;
        }
        push();
        mapBones(bone -> new Bone(bone.name().equals(sel.bone) ? name : bone.name(),
                bone.parent().equals(sel.bone) ? name : bone.parent(), bone.pivot(), bone.rotation(), bone.glow(),
                bone.visible(), bone.cubes()));
        selection.clear();
        selection.add(new Sel(name, -1));
        if (locked.remove(sel.bone)) {
            locked.add(name);
        }
        return true;
    }

    public void delete() {
        if (selection.isEmpty()) {
            return;
        }
        push();
        List<Bone> out = new ArrayList<>();
        for (Bone bone : model.bones()) {
            boolean gone = false;
            for (Sel sel : selection) {
                gone |= sel.cube < 0 && AtelierDocOps.descends(model, bone.name(), sel.bone);
            }
            if (gone || locked.contains(bone.name())) {
                if (!gone) {
                    out.add(bone);
                }
                continue;
            }
            List<Cube> cubes = new ArrayList<>();
            for (int i = 0; i < bone.cubes().size(); i++) {
                if (!selection.contains(new Sel(bone.name(), i))) {
                    cubes.add(bone.cubes().get(i));
                }
            }
            out.add(cubes.size() == bone.cubes().size() ? bone : AtelierDocOps.with(bone, cubes));
        }
        selection.clear();
        set(out);
    }

    /**
     * Duplique les cubes choisis (dans leur os) et les os choisis (avec leurs cubes, sans leurs enfants). Rend le
     * nombre d'éléments créés ; 0 s'il n'y a rien à dupliquer, -1 si les plafonds du format seraient passés (dans
     * les deux cas rien ne change et aucune étape d'annulation n'est gardée).
     */
    public int duplicate() {
        int moreBones = 0, moreCubes = 0;
        for (Sel sel : selection) {
            Bone bone = model.bone(sel.bone);
            if (sel.cube < 0 && bone != null) {
                moreBones++;
                moreCubes += bone.cubes().size();
            } else if (cube(sel) != null) {
                moreCubes++;
            }
        }
        if (moreBones + moreCubes == 0) {
            return 0;
        }
        if (!room(moreBones, moreCubes)) {
            return -1;
        }
        push();
        List<Sel> created = new ArrayList<>();
        List<Bone> out = new ArrayList<>();
        List<Bone> copies = new ArrayList<>();
        for (Bone bone : model.bones()) {
            List<Cube> cubes = new ArrayList<>(bone.cubes());
            for (int i = 0; i < bone.cubes().size(); i++) {
                if (selection.contains(new Sel(bone.name(), i))) {
                    cubes.add(bone.cubes().get(i));
                    created.add(new Sel(bone.name(), cubes.size() - 1));
                }
            }
            out.add(cubes.size() == bone.cubes().size() ? bone : AtelierDocOps.with(bone, cubes));
            if (selection.contains(new Sel(bone.name(), -1))) {
                copies.add(bone);
            }
        }
        set(out);
        for (Bone bone : copies) {
            String name = AtelierDocOps.freeName(model, bone.name() + "_copy", true, null);
            List<Bone> bones = new ArrayList<>(model.bones());
            bones.add(new Bone(name, bone.parent(), bone.pivot(), bone.rotation(), bone.glow(), bone.visible(),
                    bone.cubes()));
            set(AtelierDocOps.order(bones));
            created.add(new Sel(name, -1));
        }
        selection.clear();
        selection.addAll(created);
        return created.size();
    }

    /** Change de parent : un os sous un autre (jamais sous lui-même ou un descendant), un cube vers un autre os. */
    public boolean reparent(Sel what, String newParent) {
        if (what.cube >= 0) {
            Cube cube = cube(what);
            if (cube == null || model.bone(newParent) == null || newParent.equals(what.bone)) {
                return false;
            }
            push();
            int[] index = {0};
            mapBones(bone -> {
                List<Cube> cubes = new ArrayList<>(bone.cubes());
                if (bone.name().equals(what.bone)) {
                    cubes.remove(what.cube);
                } else if (bone.name().equals(newParent)) {
                    cubes.add(cube);
                    index[0] = cubes.size() - 1;
                } else {
                    return bone;
                }
                return AtelierDocOps.with(bone, cubes);
            });
            selection.clear();
            selection.add(new Sel(newParent, index[0]));
            return true;
        }
        Bone bone = model.bone(what.bone);
        if (bone == null || !newParent.isEmpty() && (model.bone(newParent) == null || AtelierDocOps.descends(model, newParent, what.bone))
                || bone.parent().equals(newParent)) {
            return false;
        }
        push();
        List<Bone> bones = new ArrayList<>();
        for (Bone b : model.bones()) {
            bones.add(b.name().equals(what.bone)
                    ? new Bone(b.name(), newParent, b.pivot(), b.rotation(), b.glow(), b.visible(), b.cubes()) : b);
        }
        set(AtelierDocOps.order(bones));
        return true;
    }

    /** Bascule d'un os : 0 visible, 1 lumineux, 2 verrouillé (ce dernier ne touche pas au modèle). */
    public void toggle(String name, int what) {
        if (what == 2) {
            if (!locked.remove(name)) {
                locked.add(name);
            }
            return;
        }
        push();
        mapBones(b -> !b.name().equals(name) ? b : new Bone(b.name(), b.parent(), b.pivot(), b.rotation(),
                what == 1 != b.glow(), what == 0 != b.visible(), b.cubes()));
    }

    // ---------------------------------------------------------------- transformations

    /**
     * Applique un déplacement à la sélection. {@code mode} : 0 déplacer (os : pivot, cubes et descendants), 1
     * redimensionner, 2 tourner (degrés), 3 pivot seul. L'appelant a déjà fait {@link #push()}.
     */
    public void transform(int mode, double dx, double dy, double dz) {
        set(AtelierDocOps.transform(model, selection, locked, mode, dx, dy, dz));
        if (mode != 0 && mode != 1 && mode != 3) {
            set(AtelierDocOps.rotateBones(model, selection, locked, dx, dy, dz));
        }
        if (mirrorX) {
            mirror();
        }
    }

    /**
     * Valeur numérique de l'élément principal. {@code field} : 0 position, 1 taille, 2 rotation, 3 pivot, 4
     * gonflement ; {@code axis} 0 à 2.
     */
    public double value(int field, int axis) {
        Sel sel = primary();
        return sel == null ? 0 : AtelierDocOps.value(model.bone(sel.bone), cube(sel), field, axis);
    }

    /** Saisie d'un champ numérique : écart appliqué à la sélection (une étape d'annulation). */
    public void setValue(int field, int axis, double wanted) {
        if (!Double.isFinite(wanted) || primary() == null) {
            return;
        }
        double delta = AtelierDocOps.clamp(wanted) - value(field, axis);
        if (delta == 0) {
            return;
        }
        push();
        if (field == 4) {
            mapSelected(true, c -> new Cube(c.name(), c.from(), c.size(), Math.max(-8, Math.min(8, c.inflate() + delta)),
                    c.pivot(), c.rotation(), c.mirror(), c.boxU(), c.boxV(), c.faces()));
            return;
        }
        transform(field, axis == 0 ? delta : 0, axis == 1 ? delta : 0, axis == 2 ? delta : 0);
    }

    // ---------------------------------------------------------------- miroir, presse-papiers

    /**
     * Symétrie X en direct : chaque os choisi nommé {@code *_r} ou {@code *_l} impose sa pose et la forme de ses
     * cubes à son jumeau (les cubes de même rang gardent leur nom et leur UV).
     */
    private void mirror() {
        for (Sel sel : List.copyOf(selection)) {
            List<Bone> bones = AtelierDocOps.mirror(model, sel.bone, locked);
            if (bones != null) {
                set(bones);
            }
        }
    }

    public int copy() {
        return clipboard.copy(this);
    }

    /** Colle les cubes copiés dans l'os de l'élément principal (ou le premier os). */
    public int paste() {
        return clipboard.paste(this);
    }

    // ---------------------------------------------------------------- texture

    /** Remplace le modèle et l'image d'un coup (import, « nouveau à partir de », rangement des UV, taille). */
    public void replace(ModelDefinition next, int[] nextPixels) {
        push();
        ModelDefinition before = model;
        model = next;
        pixels = nextPixels;
        follow(before);
        // L'image entière change (import, rangement, taille) : les calques sont aplatis dans la nouvelle image.
        layers = null;
        modelVersion++;
        touchTexture();
        selection.clear();
    }
}
