package com.arcadia.dungeon.core.image;

import java.util.ArrayList;
import java.util.List;

/**
 * Ce qu'il faut pour retrouver une image ancienne (image composée et calques) à partir de la suivante : les zones
 * changées de chaque tableau ({@link PixelPatch}), les réglages des calques et leur ordre. Les calques se retrouvent
 * d'une étape à l'autre par leur identité ({@link Layer#id}) ; un calque disparu ou d'une autre taille est gardé
 * entier. {@link #apply} n'écrit jamais dans les tableaux donnés.
 */
final class ImageDelta {

    /** Une image : tableau composé et calques ({@code null} : pas de calques). */
    record Image(int[] pixels, Layers layers) {}

    /** Un calque de l'image ancienne : ses réglages et la différence avec le calque de même identité. */
    private record Saved(long id, String name, boolean visible, float opacity, Blend blend, boolean alphaLock,
            boolean matched, PixelPatch patch) {}

    private final PixelPatch composite;
    /** Calques de l'image ancienne, du fond vers le haut ; {@code null} si elle n'en avait pas. */
    private final Saved[] layers;
    private final int width, height, active;
    /** Vrai si l'image ancienne est la même que la suivante (étape qui n'a touché que le modèle). */
    private final boolean empty;

    private ImageDelta(PixelPatch composite, Saved[] layers, int width, int height, int active, boolean empty) {
        this.composite = composite;
        this.layers = layers;
        this.width = width;
        this.height = height;
        this.active = active;
        this.empty = empty;
    }

    /** Différence pour retrouver ({@code oldPixels}, {@code oldLayers}) depuis ({@code nowPixels}, {@code nowLayers}). */
    static ImageDelta between(int[] oldPixels, Layers oldLayers, int[] nowPixels, Layers nowLayers) {
        PixelPatch composite = PixelPatch.diff(oldPixels, nowPixels);
        if (oldLayers == null) {
            return new ImageDelta(composite, null, 0, 0, 0, composite.empty() && nowLayers == null);
        }
        boolean sameSize = nowLayers != null && nowLayers.width == oldLayers.width
                && nowLayers.height == oldLayers.height;
        boolean same = composite.empty() && sameSize && nowLayers.size() == oldLayers.size()
                && nowLayers.active() == oldLayers.active();
        Saved[] saved = new Saved[oldLayers.size()];
        for (int k = 0; k < saved.length; k++) {
            Layer l = oldLayers.get(k);
            Layer match = sameSize ? find(nowLayers, l.id) : null;
            PixelPatch patch = PixelPatch.diff(l.pixels, match == null ? null : match.pixels);
            saved[k] = new Saved(l.id, l.name, l.visible, l.opacity, l.blend, l.alphaLock, match != null, patch);
            if (same) {
                Layer at = nowLayers.get(k);
                same = at.id == l.id && patch.empty() && at.visible == l.visible && at.opacity == l.opacity
                        && at.blend == l.blend && at.alphaLock == l.alphaLock && at.name.equals(l.name);
            }
        }
        return new ImageDelta(composite, saved, oldLayers.width, oldLayers.height, oldLayers.active(), same);
    }

    private static Layer find(Layers layers, long id) {
        for (Layer l : layers.all()) {
            if (l.id == id) {
                return l;
            }
        }
        return null;
    }

    /** Vrai si cette étape ne change pas l'image. */
    boolean empty() {
        return empty;
    }

    /**
     * L'image ancienne, reconstruite depuis ({@code nowPixels}, {@code nowLayers}). Les tableaux de calques repris
     * sans changement sont partagés et marqués comme tels des deux côtés (copiés à leur prochaine retouche).
     */
    Image apply(int[] nowPixels, Layers nowLayers) {
        if (empty) {
            return new Image(nowPixels, nowLayers == null ? null : nowLayers.snapshot());
        }
        int[] pixels = composite.apply(nowPixels);
        if (layers == null) {
            return new Image(pixels, null);
        }
        List<Layer> list = new ArrayList<>(layers.length);
        for (Saved s : layers) {
            int[] px;
            boolean shared = false;
            if (s.matched()) {
                Layer now = find(nowLayers, s.id());
                if (now == null) {
                    throw new IllegalStateException("calque introuvable pour l'annulation");
                }
                if (s.patch().empty()) {
                    px = now.pixels;
                    now.shared = true;
                    shared = true;
                } else {
                    px = s.patch().apply(now.pixels);
                }
            } else {
                px = s.patch().apply(null);
            }
            Layer l = Layer.restored(s.id(), s.name(), px, s.visible(), s.opacity(), s.blend(), s.alphaLock());
            l.shared = shared;
            list.add(l);
        }
        return new Image(pixels, Layers.of(width, height, list, active));
    }

    /** Octets gardés par cette différence. */
    long bytes() {
        long total = composite.bytes();
        if (layers != null) {
            for (Saved s : layers) {
                total += s.patch().bytes() + 64;
            }
        }
        return total;
    }
}
