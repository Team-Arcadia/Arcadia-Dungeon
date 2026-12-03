package com.arcadia.dungeon.core.image;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * Pile de calques d'une texture (le premier est le fond). L'image du modèle est leur composition
 * ({@link #composite(int[], int, int, int, int)}) ; à la publication on aplatit ({@link #flatten()}). Au plus
 * {@value #MAX_LAYERS} calques ; une étape d'annulation ({@link #snapshot()}) ne copie aucun pixel : le calque est copié
 * à sa première retouche.
 */
public final class Layers {

    public static final int MAX_LAYERS = 16;
    /** Taille maximale de l'enregistrement compressé des calques d'un brouillon. */
    public static final int MAX_SAVED_BYTES = 8 * 1024 * 1024;
    private static final int MAGIC = 0x41444C59;

    public final int width, height;
    private final List<Layer> layers = new ArrayList<>();
    private int active;

    /** Noms internes du calque de fond et du calque importé : traduits à l'affichage, jamais montrés tels quels. */
    public static final String BACKGROUND = "background", IMPORTED = "import";
    /** Ancien nom interne du fond (brouillons déjà enregistrés). */
    public static final String LEGACY_BACKGROUND = "fond";

    public Layers(int width, int height, int[] base) {
        if (width < 1 || height < 1 || base.length != width * height) {
            throw new IllegalArgumentException("fond de mauvaise taille");
        }
        this.width = width;
        this.height = height;
        layers.add(new Layer(BACKGROUND, base.clone()));
    }

    /** Vrai si {@code name} est le nom interne du calque de fond (actuel ou ancien). */
    public static boolean background(String name) {
        return BACKGROUND.equals(name) || LEGACY_BACKGROUND.equals(name);
    }

    /** Opacité valide : entre 0 et 1, 1 si ce n'est pas un nombre. */
    public static float opacity(float value) {
        return Float.isNaN(value) ? 1f : Math.max(0f, Math.min(1f, value));
    }

    private Layers(int width, int height) {
        this.width = width;
        this.height = height;
    }

    public int size() {
        return layers.size();
    }

    public Layer get(int index) {
        return layers.get(index);
    }

    public List<Layer> all() {
        return Collections.unmodifiableList(layers);
    }

    public int active() {
        return active;
    }

    public void active(int index) {
        active = Math.max(0, Math.min(layers.size() - 1, index));
    }

    public Layer current() {
        return layers.get(active);
    }

    /** Pixels du calque {@code index} prêts à être écrits (copiés s'ils sont gardés par une étape d'annulation). */
    public int[] editable(int index) {
        Layer l = layers.get(index);
        if (l.shared) {
            l.pixels = l.pixels.clone();
            l.shared = false;
        }
        return l.pixels;
    }

    /** Ajoute un calque vide (ou rempli de {@code pixels}) au-dessus du calque actif ; faux si la pile est pleine. */
    public boolean add(String name, int[] pixels) {
        if (layers.size() >= MAX_LAYERS) {
            return false;
        }
        int[] px = pixels == null ? new int[width * height] : pixels;
        if (px.length != width * height) {
            throw new IllegalArgumentException("calque de mauvaise taille");
        }
        layers.add(active + 1, new Layer(name, px));
        active++;
        return true;
    }

    public boolean remove(int index) {
        if (layers.size() <= 1 || index < 0 || index >= layers.size()) {
            return false;
        }
        layers.remove(index);
        // Un calque retiré sous l'actif : l'actif descend d'un rang et reste le même calque.
        active(index < active ? active - 1 : active);
        return true;
    }

    /** Déplace un calque de {@code from} à {@code to} (indices dans la pile, 0 = fond). */
    public boolean move(int from, int to) {
        if (!movable(from, to)) {
            return false;
        }
        Layer l = layers.remove(from);
        layers.add(to, l);
        active = to;
        return true;
    }

    /** Vrai si {@link #move(int, int)} aboutirait. */
    public boolean movable(int from, int to) {
        return from >= 0 && from < layers.size() && to >= 0 && to < layers.size() && from != to;
    }

    /** Fusionne le calque {@code index} dans celui du dessous, avec son mode et son opacité. */
    public boolean mergeDown(int index) {
        if (index <= 0 || index >= layers.size()) {
            return false;
        }
        Layer top = layers.get(index);
        int[] under = editable(index - 1);
        if (top.visible) {
            for (int i = 0; i < under.length; i++) {
                under[i] = top.blend.apply(under[i], top.pixels[i], top.opacity);
            }
        }
        layers.remove(index);
        active = index - 1;
        return true;
    }

    /** Composition des calques visibles sur le rectangle donné (bornes hautes exclues), écrite dans {@code out}. */
    public void composite(int[] out, int x0, int y0, int x1, int y1) {
        x0 = Math.max(0, x0);
        y0 = Math.max(0, y0);
        x1 = Math.min(width, x1);
        y1 = Math.min(height, y1);
        for (int y = y0; y < y1; y++) {
            for (int x = x0; x < x1; x++) {
                int i = y * width + x, c = 0;
                for (Layer l : layers) {
                    if (l.visible) {
                        c = l.blend.apply(c, l.pixels[i], l.opacity);
                    }
                }
                out[i] = c;
            }
        }
    }

    /** L'image aplatie (tous les calques visibles composés). */
    public int[] flatten() {
        int[] out = new int[width * height];
        composite(out, 0, 0, width, height);
        return out;
    }

    // ---------------------------------------------------------------- annulation

    /** État gardé pour l'annulation : réglages copiés, pixels partagés jusqu'à leur prochaine retouche. */
    public Layers snapshot() {
        Layers copy = new Layers(width, height);
        for (Layer l : layers) {
            l.shared = true;
            Layer c = l.copyMeta(l.pixels);
            c.shared = true;
            copy.layers.add(c);
        }
        copy.active = active;
        return copy;
    }

    /** Pile rendue par une annulation ({@link ImageDelta}) : les calques donnés, l'actif borné. */
    static Layers of(int width, int height, List<Layer> list, int active) {
        Layers out = new Layers(width, height);
        out.layers.addAll(list);
        out.active(active);
        return out;
    }

    /** Octets de pixels tenus par cette pile. */
    public long bytes() {
        return 4L * width * height * layers.size();
    }

    /** Tableaux de pixels de la pile (pour compter la mémoire sans compter deux fois un tableau partagé). */
    public List<int[]> arrays() {
        List<int[]> out = new ArrayList<>();
        for (Layer l : layers) {
            out.add(l.pixels);
        }
        return out;
    }

    // ---------------------------------------------------------------- enregistrement

    /** Enregistrement compressé (borné à {@value #MAX_SAVED_BYTES} octets ; {@code null} au-delà). */
    public byte[] save() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes))) {
                out.writeInt(MAGIC);
                out.writeShort(width);
                out.writeShort(height);
                out.writeByte(layers.size());
                out.writeByte(active);
                for (Layer l : layers) {
                    out.writeUTF(l.name.length() > 32 ? l.name.substring(0, 32) : l.name);
                    out.writeBoolean(l.visible);
                    out.writeFloat(opacity(l.opacity));
                    out.writeByte(l.blend.ordinal());
                    out.writeBoolean(l.alphaLock);
                    for (int p : l.pixels) {
                        out.writeInt(p);
                    }
                }
            }
            return bytes.size() > MAX_SAVED_BYTES ? null : bytes.toByteArray();
        } catch (IOException e) {
            return null;
        }
    }

    /** Relit un enregistrement ; {@code null} s'il est abîmé, d'une autre taille ou hors bornes. */
    public static Layers load(byte[] data, int width, int height) {
        if (data == null || data.length > MAX_SAVED_BYTES) {
            return null;
        }
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data)))) {
            if (in.readInt() != MAGIC || in.readUnsignedShort() != width || in.readUnsignedShort() != height) {
                return null;
            }
            int count = in.readUnsignedByte(), active = in.readUnsignedByte();
            if (count < 1 || count > MAX_LAYERS) {
                return null;
            }
            Layers out = new Layers(width, height);
            for (int k = 0; k < count; k++) {
                Layer l = new Layer(in.readUTF(), new int[width * height]);
                l.visible = in.readBoolean();
                l.opacity = opacity(in.readFloat());
                l.blend = Blend.values()[Math.min(Blend.values().length - 1, in.readUnsignedByte())];
                l.alphaLock = in.readBoolean();
                for (int i = 0; i < l.pixels.length; i++) {
                    l.pixels[i] = in.readInt();
                }
                out.layers.add(l);
            }
            out.active(active);
            return out;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
