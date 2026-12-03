package com.arcadia.dungeon.core.image;

import java.util.Arrays;

/**
 * Différence entre deux tableaux de pixels, gardée pour une annulation : seules les zones changées (blocs de
 * {@value #BLOCK} pixels consécutifs) de l'ancien tableau sont copiées. Si les tailles diffèrent, l'ancien tableau
 * entier est gardé tel quel. {@link #apply(int[])} rend toujours un tableau neuf (ou l'ancien tableau gardé) : le
 * tableau donné n'est jamais écrit, car il peut être partagé (image affichée, geste en cours, autre étape).
 */
final class PixelPatch {

    /** Taille d'une zone comparée (une demi-ligne d'une texture de 128, un huitième de ligne en 512). */
    static final int BLOCK = 64;

    static final PixelPatch NONE = new PixelPatch(null, new int[0], new int[0], -1);

    /** Ancien tableau entier (taille changée), ou {@code null}. */
    private final int[] full;
    /** Indices des blocs changés, croissants. */
    private final int[] blocks;
    /** Anciens pixels des blocs changés, à la suite. */
    private final int[] data;
    /** Longueur du tableau d'où vient la différence ({@code -1} : aucune différence). */
    private final int length;

    private PixelPatch(int[] full, int[] blocks, int[] data, int length) {
        this.full = full;
        this.blocks = blocks;
        this.data = data;
        this.length = length;
    }

    /** Ce qu'il faut pour retrouver {@code old} à partir de {@code now}. */
    static PixelPatch diff(int[] old, int[] now) {
        if (old == now) {
            return NONE;
        }
        if (now == null || old.length != now.length) {
            return new PixelPatch(old, new int[0], new int[0], old.length);
        }
        int n = old.length, count = (n + BLOCK - 1) / BLOCK, found = 0, size = 0;
        int[] changed = new int[count];
        for (int b = 0; b < count; b++) {
            int from = b * BLOCK, to = Math.min(n, from + BLOCK);
            if (Arrays.mismatch(old, from, to, now, from, to) >= 0) {
                changed[found++] = b;
                size += to - from;
            }
        }
        if (found == 0) {
            return NONE;
        }
        int[] data = new int[size];
        int at = 0;
        for (int k = 0; k < found; k++) {
            int from = changed[k] * BLOCK, len = Math.min(n, from + BLOCK) - from;
            System.arraycopy(old, from, data, at, len);
            at += len;
        }
        return new PixelPatch(null, Arrays.copyOf(changed, found), data, n);
    }

    boolean empty() {
        return length < 0;
    }

    /** Vrai si l'ancien tableau est gardé entier (il est alors rendu tel quel). */
    boolean whole() {
        return full != null;
    }

    /** L'ancien tableau : {@code now} copié puis corrigé sur les zones changées ({@code now} n'est pas écrit). */
    int[] apply(int[] now) {
        if (full != null) {
            return full;
        }
        int[] out = now.clone();
        if (length < 0) {
            return out;
        }
        if (now.length != length) {
            throw new IllegalStateException("différence appliquée à un tableau d'une autre taille");
        }
        int at = 0;
        for (int b : blocks) {
            int from = b * BLOCK, len = Math.min(length, from + BLOCK) - from;
            System.arraycopy(data, at, out, from, len);
            at += len;
        }
        return out;
    }

    /** Octets gardés par cette différence. */
    long bytes() {
        return full != null ? 4L * full.length : 4L * (data.length + blocks.length);
    }

    /** Tableau gardé entier, ou {@code null} (pour ne pas le compter deux fois). */
    int[] fullArray() {
        return full;
    }
}
