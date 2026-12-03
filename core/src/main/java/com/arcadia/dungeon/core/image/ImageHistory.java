package com.arcadia.dungeon.core.image;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;

/**
 * Piles d'annulation et de rétablissement d'un document (un modèle de type {@code M}, une image composée et ses
 * calques), avec le libellé de chaque étape. Une étape tout juste gardée tient des références (aucune copie) ; elle
 * est « scellée » dès que l'étape suivante commence ou qu'on annule : elle ne garde plus alors que les zones de
 * l'image qui ont changé depuis ({@link ImageDelta}). Chaque étape scellée se lit à partir de l'état juste
 * au-dessus d'elle (l'état courant pour la plus récente). Deux bornes : un nombre d'étapes, et des octets d'images
 * en tout pour annuler et rétablir ; au-delà, les étapes les plus anciennes partent.
 *
 * <p>Aucun tableau donné ou rendu n'est écrit ici : annuler rend des tableaux neufs, ou des tableaux de calques
 * partagés marqués comme tels (copiés à leur prochaine retouche).
 */
public final class ImageHistory<M> {

    /** État rendu par une annulation : modèle, image, calques, libellé ; {@code image} faux si l'image n'a pas changé. */
    public record State<M>(M model, int[] pixels, Layers layers, String name, boolean image) {}

    private static final class Entry<M> {
        final M model;
        final String name;
        /** Étape pas encore scellée : l'image telle qu'elle était (références partagées). */
        int[] pixels;
        Layers layers;
        /** Étape scellée : les zones changées par rapport à l'état juste au-dessus. */
        ImageDelta delta;

        Entry(M model, String name, int[] pixels, Layers layers, ImageDelta delta) {
            this.model = model;
            this.name = name;
            this.pixels = pixels;
            this.layers = layers;
            this.delta = delta;
        }
    }

    private final int maxSteps;
    private final long maxBytes;
    private final Deque<Entry<M>> undo = new ArrayDeque<>();
    private final Deque<Entry<M>> redo = new ArrayDeque<>();

    public ImageHistory(int maxSteps, long maxBytes) {
        this.maxSteps = Math.max(1, maxSteps);
        this.maxBytes = maxBytes;
    }

    /**
     * Garde l'état courant avant une modification : ce qui était rétablissable ne l'est plus. Les calques sont gardés
     * par un {@link Layers#snapshot()} (pixels partagés, copiés à leur prochaine retouche).
     */
    public void push(M model, int[] pixels, Layers layers, String name) {
        seal(pixels, layers);
        undo.push(new Entry<>(model, name, pixels, layers == null ? null : layers.snapshot(), null));
        if (undo.size() > maxSteps) {
            undo.removeLast();
        }
        redo.clear();
        trim(pixels);
    }

    /**
     * Annule ({@code back}) ou rétablit à partir de l'état courant donné : l'état repris est rendu et l'état courant
     * passe sur l'autre pile, sous le libellé de l'étape ; {@code null} s'il n'y a rien à reprendre.
     */
    public State<M> step(boolean back, M model, int[] pixels, Layers layers) {
        Deque<Entry<M>> from = back ? undo : redo, to = back ? redo : undo;
        if (from.isEmpty()) {
            return null;
        }
        seal(pixels, layers);
        Entry<M> entry = from.pop();
        ImageDelta.Image image = entry.delta.apply(pixels, layers);
        to.push(new Entry<>(model, entry.name, null, null,
                ImageDelta.between(pixels, layers, image.pixels(), image.layers())));
        if (layers != null) {
            // L'ancienne pile peut encore être tenue (geste en cours) : ses tableaux, peut-être gardés par l'étape
            // inverse ou repris par la nouvelle pile, seront copiés avant toute écriture.
            layers.snapshot();
        }
        trim(image.pixels());
        return new State<>(entry.model, image.pixels(), image.layers(), entry.name, !entry.delta.empty());
    }

    /** Scelle l'étape la plus récente à partir de l'état courant : elle ne garde plus que les zones changées. */
    private void seal(int[] pixels, Layers layers) {
        Entry<M> top = undo.peek();
        if (top != null && top.delta == null) {
            top.delta = ImageDelta.between(top.pixels, top.layers, pixels, layers);
            top.pixels = null;
            top.layers = null;
        }
    }

    public int undoSize() {
        return undo.size();
    }

    public int redoSize() {
        return redo.size();
    }

    /**
     * Fin d'un geste revenu à son point de départ : retire l'étape gardée à son premier pas si le modèle et l'image
     * (même tableau) sont redevenus ceux de cette étape. Vrai si elle a été retirée.
     */
    public boolean dropUnchanged(M model, int[] pixels) {
        Entry<M> top = undo.peek();
        if (top == null || top.delta != null || top.pixels != pixels || !Objects.equals(top.model, model)) {
            return false;
        }
        undo.pop();
        return true;
    }

    /** Libellés des étapes à annuler, la plus récente d'abord (vide : étape sans nom). */
    public List<String> undoLabels() {
        List<String> out = new ArrayList<>();
        for (Entry<M> entry : undo) {
            out.add(entry.name);
        }
        return out;
    }

    /** Octets d'images tenus par les deux piles, hors l'image {@code live} (un tableau partagé compte une fois). */
    public long bytes(int[] live) {
        IdentityHashMap<int[], Boolean> seen = new IdentityHashMap<>();
        long total = 0;
        for (Deque<Entry<M>> pile : List.of(undo, redo)) {
            for (Entry<M> entry : pile) {
                if (entry.delta != null) {
                    total += entry.delta.bytes();
                    continue;
                }
                if (entry.pixels != live && seen.put(entry.pixels, Boolean.TRUE) == null) {
                    total += 4L * entry.pixels.length;
                }
                if (entry.layers != null) {
                    for (int[] layer : entry.layers.arrays()) {
                        if (seen.put(layer, Boolean.TRUE) == null) {
                            total += 4L * layer.length;
                        }
                    }
                }
            }
        }
        return total;
    }

    /** Retire les étapes les plus anciennes (annulation d'abord, puis rétablissement) tant que la borne est dépassée. */
    private void trim(int[] live) {
        while (undo.size() + redo.size() > 1 && bytes(live) > maxBytes) {
            if (undo.size() > 1 || redo.isEmpty()) {
                undo.removeLast();
            } else {
                redo.removeLast();
            }
        }
    }
}
