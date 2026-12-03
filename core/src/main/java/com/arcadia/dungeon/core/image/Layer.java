package com.arcadia.dungeon.core.image;

/**
 * Un calque de l'éditeur d'image : ses pixels ARGB (même taille que la texture), son nom, sa visibilité, son opacité,
 * son mode de fusion et son verrou d'alpha. Les pixels sont copiés à la première retouche après une étape
 * d'annulation ({@link Layers#editable(int)}) : une étape ne garde que des références.
 */
public final class Layer {

    public String name;
    int[] pixels;
    public boolean visible = true;
    public float opacity = 1f;
    public Blend blend = Blend.NORMAL;
    public boolean alphaLock;
    /** Vrai quand {@link #pixels} est partagé avec une étape d'annulation : à copier avant d'écrire. */
    boolean shared;
    /** Identité du calque, gardée par ses copies d'annulation : sert à retrouver ses pixels d'une étape à l'autre. */
    final long id;

    private static final java.util.concurrent.atomic.AtomicLong NEXT = new java.util.concurrent.atomic.AtomicLong();

    public Layer(String name, int[] pixels) {
        this(name, pixels, NEXT.incrementAndGet());
    }

    private Layer(String name, int[] pixels, long id) {
        this.name = name;
        this.pixels = pixels;
        this.id = id;
    }

    /** Pixels en lecture ; pour écrire, passer par {@link Layers#editable(int)}. */
    public int[] pixels() {
        return pixels;
    }

    Layer copyMeta(int[] px) {
        Layer l = new Layer(name, px, id);
        l.visible = visible;
        l.opacity = opacity;
        l.blend = blend;
        l.alphaLock = alphaLock;
        return l;
    }

    /** Copie des réglages avec une autre identité et d'autres pixels (calque rendu par une annulation). */
    static Layer restored(long id, String name, int[] px, boolean visible, float opacity, Blend blend,
            boolean alphaLock) {
        Layer l = new Layer(name, px, id);
        l.visible = visible;
        l.opacity = opacity;
        l.blend = blend;
        l.alphaLock = alphaLock;
        return l;
    }
}
