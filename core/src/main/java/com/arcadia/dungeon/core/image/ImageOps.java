package com.arcadia.dungeon.core.image;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

/**
 * Réglages et outils de l'éditeur d'image sur un tableau ARGB {@code w × h} : teinte-saturation-luminosité, contraste,
 * remplacement de couleur, contour automatique, tramage, bruit, dégradé, pot à tolérance, ellipse, palette. Chaque
 * fonction ne touche que les pixels permis par le masque ({@code null} ou vide : partout) et garde l'alpha d'origine si
 * {@code alphaLock}. Rend le nombre de pixels changés.
 */
public final class ImageOps {

    private ImageOps() {}

    private static boolean allowed(Mask mask, int x, int y) {
        return mask == null || mask.allows(x, y);
    }

    /** Écrit {@code c} au pixel {@code i} ; verrou d'alpha : seuls les pixels déjà visibles changent, alpha gardé. */
    public static boolean put(int[] px, int i, int c, boolean alphaLock) {
        int old = px[i];
        int next = alphaLock ? (old >>> 24 == 0 ? old : old & 0xFF000000 | c & 0xFFFFFF) : c;
        px[i] = next;
        return next != old;
    }

    // ---------------------------------------------------------------- couleurs

    public static float[] toHsl(int argb) {
        float r = (argb >> 16 & 255) / 255f, g = (argb >> 8 & 255) / 255f, b = (argb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), l = (max + min) / 2, h = 0, s = 0;
        if (max != min) {
            float d = max - min;
            s = l > 0.5f ? d / (2 - max - min) : d / (max + min);
            h = max == r ? (g - b) / d + (g < b ? 6 : 0) : max == g ? (b - r) / d + 2 : (r - g) / d + 4;
            h *= 60;
        }
        return new float[] {h, s, l};
    }

    private static float hue(float p, float q, float t) {
        t = t < 0 ? t + 1 : t > 1 ? t - 1 : t;
        return t < 1f / 6 ? p + (q - p) * 6 * t : t < 0.5f ? q : t < 2f / 3 ? p + (q - p) * (2f / 3 - t) * 6 : p;
    }

    public static int fromHsl(float h, float s, float l, int alpha) {
        float r, g, b;
        if (s <= 0) {
            r = g = b = l;
        } else {
            float q = l < 0.5f ? l * (1 + s) : l + s - l * s, p = 2 * l - q, hh = (h % 360 + 360) % 360 / 360f;
            r = hue(p, q, hh + 1f / 3);
            g = hue(p, q, hh);
            b = hue(p, q, hh - 1f / 3);
        }
        return alpha << 24 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
    }

    /** Teinte décalée de {@code dh} degrés, saturation et luminosité décalées de {@code ds}, {@code dl} (-1 à 1). */
    public static int hsl(int[] px, int w, int h, Mask mask, float dh, float ds, float dl) {
        int changed = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = px[i];
                if (c >>> 24 == 0 || !allowed(mask, x, y)) {
                    continue;
                }
                float[] v = toHsl(c);
                int next = fromHsl(v[0] + dh, clamp(v[1] + ds), clamp(v[2] + dl), c >>> 24);
                if (next != c) {
                    px[i] = next;
                    changed++;
                }
            }
        }
        return changed;
    }

    private static float clamp(float v) {
        return Math.max(0, Math.min(1, v));
    }

    /** Contraste : {@code amount} de -1 (gris) à 1 (fort) ; 0 ne change rien. */
    public static int contrast(int[] px, int w, int h, Mask mask, float amount) {
        float f = amount >= 0 ? 1 + amount * 3 : 1 + amount;
        int changed = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = px[i];
                if (c >>> 24 == 0 || !allowed(mask, x, y)) {
                    continue;
                }
                int out = c & 0xFF000000;
                for (int shift = 16; shift >= 0; shift -= 8) {
                    int v = Math.round((((c >> shift & 255) - 128) * f) + 128);
                    out |= Math.max(0, Math.min(255, v)) << shift;
                }
                if (out != c) {
                    px[i] = out;
                    changed++;
                }
            }
        }
        return changed;
    }

    /** Remplace les pixels proches de {@code from} (tolérance 0 à 255) par {@code to} (alpha d'origine gardé). */
    public static int replace(int[] px, int w, int h, Mask mask, int from, int to, int tolerance) {
        int changed = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (px[i] >>> 24 != 0 && allowed(mask, x, y) && Mask.distance(px[i], from) <= tolerance
                        && put(px, i, px[i] & 0xFF000000 | to & 0xFFFFFF, false)) {
                    changed++;
                }
            }
        }
        return changed;
    }

    /** Contour automatique : chaque pixel transparent qui touche (quatre côtés) un pixel visible prend {@code color}. */
    public static int outline(int[] px, int w, int h, Mask mask, int color) {
        int[] src = px.clone();
        int changed = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (src[y * w + x] >>> 24 != 0 || !allowed(mask, x, y)) {
                    continue;
                }
                boolean edge = x > 0 && src[y * w + x - 1] >>> 24 != 0 || x < w - 1 && src[y * w + x + 1] >>> 24 != 0
                        || y > 0 && src[(y - 1) * w + x] >>> 24 != 0 || y < h - 1 && src[(y + 1) * w + x] >>> 24 != 0;
                if (edge) {
                    px[y * w + x] = color;
                    changed++;
                }
            }
        }
        return changed;
    }

    private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};

    /** Tramage ordonné (Bayer 4 × 4) vers la palette donnée ({@code strength} 0 à 1 : amplitude de la trame). */
    public static int dither(int[] px, int w, int h, Mask mask, int[] palette, float strength) {
        if (palette.length == 0) {
            return 0;
        }
        int changed = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = px[i];
                if (c >>> 24 == 0 || !allowed(mask, x, y)) {
                    continue;
                }
                int offset = Math.round((BAYER[(y & 3) * 4 + (x & 3)] / 16f - 0.5f) * 64 * strength);
                int shifted = 0;
                for (int shift = 16; shift >= 0; shift -= 8) {
                    shifted |= Math.max(0, Math.min(255, (c >> shift & 255) + offset)) << shift;
                }
                int best = nearest(palette, shifted);
                if (put(px, i, c & 0xFF000000 | best & 0xFFFFFF, false)) {
                    changed++;
                }
            }
        }
        return changed;
    }

    public static int nearest(int[] palette, int c) {
        int best = palette[0], bestD = Integer.MAX_VALUE;
        for (int p : palette) {
            int dr = (p >> 16 & 255) - (c >> 16 & 255), dg = (p >> 8 & 255) - (c >> 8 & 255), db = (p & 255) - (c & 255);
            int d = dr * dr + dg * dg + db * db;
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    /** Bruit : chaque canal décalé au hasard de ±{@code amount} (0 à 255), graine fixée (reproductible). */
    public static int noise(int[] px, int w, int h, Mask mask, int amount, long seed) {
        amount = Math.max(0, Math.min(255, amount));
        Random random = new Random(seed);
        int changed = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = px[i];
                int d = random.nextInt(2 * amount + 1) - amount;
                if (c >>> 24 == 0 || !allowed(mask, x, y)) {
                    continue;
                }
                int out = c & 0xFF000000;
                for (int shift = 16; shift >= 0; shift -= 8) {
                    out |= Math.max(0, Math.min(255, (c >> shift & 255) + d)) << shift;
                }
                if (out != c) {
                    px[i] = out;
                    changed++;
                }
            }
        }
        return changed;
    }

    /** Dégradé linéaire de {@code c0} en ({@code x0, y0}) à {@code c1} en ({@code x1, y1}). */
    public static int gradient(int[] px, int w, int h, Mask mask, int x0, int y0, int x1, int y1, int c0, int c1,
                               boolean alphaLock) {
        double dx = x1 - x0, dy = y1 - y0, len = Math.max(1e-9, dx * dx + dy * dy);
        int changed = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!allowed(mask, x, y)) {
                    continue;
                }
                double t = Math.max(0, Math.min(1, ((x - x0) * dx + (y - y0) * dy) / len));
                if (put(px, y * w + x, lerp(c0, c1, (float) t), alphaLock)) {
                    changed++;
                }
            }
        }
        return changed;
    }

    public static int lerp(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            out |= Math.round((a >> shift & 255) * (1 - t) + (b >> shift & 255) * t) << shift;
        }
        return out;
    }

    /** Pot de peinture à tolérance (quatre côtés), borné par le masque. */
    public static int fill(int[] px, int w, int h, Mask mask, int x, int y, int color, int tolerance, boolean alphaLock) {
        if (x < 0 || y < 0 || x >= w || y >= h || !allowed(mask, x, y)) {
            return 0;
        }
        Mask zone = new Mask(w, h).wand(px, x, y, tolerance, true, Mask.REPLACE);
        int changed = 0;
        for (int yy = 0; yy < h; yy++) {
            for (int xx = 0; xx < w; xx++) {
                if (zone.contains(xx, yy) && allowed(mask, xx, yy) && put(px, yy * w + xx, color, alphaLock)) {
                    changed++;
                }
            }
        }
        return changed;
    }

    /** Ellipse inscrite dans le rectangle (pleine ou en contour d'un pixel). */
    public static int ellipse(int[] px, int w, int h, Mask mask, int x0, int y0, int x1, int y1, int color,
                              boolean filled, boolean alphaLock) {
        Mask shape = new Mask(w, h).ellipse(x0, y0, x1, y1, Mask.REPLACE);
        int changed = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                if (!shape.contains(x, y) || !allowed(mask, x, y)) {
                    continue;
                }
                boolean edge = !shape.contains(x - 1, y) || !shape.contains(x + 1, y) || !shape.contains(x, y - 1)
                        || !shape.contains(x, y + 1);
                if ((filled || edge) && put(px, y * w + x, color, alphaLock)) {
                    changed++;
                }
            }
        }
        return changed;
    }

    /** Les {@code max} couleurs visibles les plus fréquentes, de la plus fréquente à la moins fréquente. */
    public static int[] palette(int[] px, int max) {
        Map<Integer, Integer> counts = new HashMap<>();
        for (int c : px) {
            if (c >>> 24 != 0) {
                counts.merge(c | 0xFF000000, 1, Integer::sum);
            }
        }
        List<Map.Entry<Integer, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> b.getValue() != a.getValue().intValue() ? b.getValue() - a.getValue()
                : Integer.compare(a.getKey(), b.getKey()));
        int[] out = new int[Math.min(max, sorted.size())];
        for (int i = 0; i < out.length; i++) {
            out[i] = sorted.get(i).getKey();
        }
        return out;
    }

    /** Palette en texte : une couleur {@code RRGGBB} par ligne (format {@code .hex}). */
    public static String paletteText(int[] palette) {
        StringBuilder out = new StringBuilder();
        for (int c : palette) {
            out.append(String.format(Locale.ROOT, "%06x", c & 0xFFFFFF)).append('\n');
        }
        return out.toString();
    }

    /** Relit une palette texte (lignes {@code RRGGBB} ou {@code #RRGGBB}, au plus 256) ; lignes illisibles ignorées. */
    public static int[] parsePalette(String text) {
        List<Integer> out = new ArrayList<>();
        for (String line : text.split("\\R")) {
            String s = line.trim();
            s = s.startsWith("#") ? s.substring(1) : s;
            if (s.length() == 6 && out.size() < 256) {
                try {
                    out.add(0xFF000000 | Integer.parseInt(s, 16));
                } catch (NumberFormatException ignored) {
                    // ligne ignorée
                }
            }
        }
        return out.stream().mapToInt(Integer::intValue).toArray();
    }

    /** Damier de test : cases de {@code cell} pixels, deux tons, pour voir les étirements des UV sur le modèle. */
    public static int[] checker(int w, int h, int cell) {
        int[] out = new int[w * h];
        int c = Math.max(1, cell);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                out[y * w + x] = ((x / c + y / c) & 1) == 0 ? 0xFFE8E2D4 : 0xFF3A4152;
            }
        }
        return out;
    }

    /**
     * Pose {@code color} dans l'union de rectangles {@code x0, y0, x1, y1} (bornes hautes exclues, rognés à l'image),
     * dans la sélection. Le coût est celui de l'image plus le nombre de rectangles, quels que soient leur taille et
     * leurs recouvrements : un pinceau large sur beaucoup de points ne repasse pas sur les mêmes pixels. Rend la
     * boîte englobante parcourue (bornes hautes exclues), ou {@code null} si rien n'est dans l'image.
     */
    public static int[] boxes(int[] px, int w, int h, Mask mask, Iterable<int[]> boxes, int color, boolean alphaLock) {
        int[] acc = new int[(w + 1) * (h + 1)];
        int bx0 = w, by0 = h, bx1 = 0, by1 = 0;
        for (int[] b : boxes) {
            int x0 = Math.max(0, b[0]), y0 = Math.max(0, b[1]), x1 = Math.min(w, b[2]), y1 = Math.min(h, b[3]);
            if (x1 <= x0 || y1 <= y0) {
                continue;
            }
            acc[y0 * (w + 1) + x0]++;
            acc[y0 * (w + 1) + x1]--;
            acc[y1 * (w + 1) + x0]--;
            acc[y1 * (w + 1) + x1]++;
            bx0 = Math.min(bx0, x0);
            by0 = Math.min(by0, y0);
            bx1 = Math.max(bx1, x1);
            by1 = Math.max(by1, y1);
        }
        if (bx1 <= bx0) {
            return null;
        }
        // Somme cumulée sur la boîte : une case positive est couverte par au moins un rectangle.
        int[] above = new int[w + 1];
        for (int y = by0; y < by1; y++) {
            int run = 0;
            for (int x = bx0; x < bx1; x++) {
                run += acc[y * (w + 1) + x];
                above[x] += run;
                if (above[x] > 0 && allowed(mask, x, y)) {
                    put(px, y * w + x, color, alphaLock);
                }
            }
        }
        return new int[] {bx0, by0, bx1, by1};
    }

    /** Plus grande image qu'une mise à l'échelle peut produire (pixels). */
    public static final int MAX_SCALED_PIXELS = 1024 * 1024;

    /** Vrai si une image de {@code nw × nh} peut sortir de {@link #scale}. */
    public static boolean scalable(long nw, long nh) {
        return nw >= 1 && nh >= 1 && nw <= MAX_SCALED_PIXELS && nh <= MAX_SCALED_PIXELS && nw * nh <= MAX_SCALED_PIXELS;
    }

    /** Mise à l'échelle au plus proche voisin ; refuse une taille nulle ou au-delà de {@link #MAX_SCALED_PIXELS}. */
    public static int[] scale(int[] px, int w, int h, int nw, int nh) {
        if (!scalable(nw, nh)) {
            throw new IllegalArgumentException("taille d'image hors bornes : " + nw + " × " + nh);
        }
        int[] out = new int[nw * nh];
        for (int y = 0; y < nh; y++) {
            for (int x = 0; x < nw; x++) {
                out[y * nw + x] = px[(int) Math.min(h - 1, (long) y * h / nh) * w + (int) Math.min(w - 1, (long) x * w / nw)];
            }
        }
        return out;
    }
}
