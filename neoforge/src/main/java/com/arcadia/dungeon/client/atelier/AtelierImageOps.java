package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.image.ImageOps;
import com.arcadia.dungeon.core.image.Mask;
import com.arcadia.dungeon.core.image.Region;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelTemplates;
import com.arcadia.dungeon.core.model.UvLayout;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Commandes de l'éditeur d'image sur le calque actif et la sélection : sélections (tout, rien, inverser, île d'UV),
 * copier-couper-coller, retourner, tourner, redimensionner, réglages (teinte-saturation-luminosité, contraste),
 * remplacement de couleur, contour, tramage, bruit, palette, import et export PNG, taille de la texture. Une étape
 * d'annulation par commande.
 */
public final class AtelierImageOps {

    private final AtelierImage im;
    private final AtelierDoc doc;

    AtelierImageOps(AtelierImage image) {
        this.im = image;
        this.doc = image.doc;
    }

    static List<int[]> bresenham(int x0, int y0, int x1, int y1) {
        List<int[]> out = new ArrayList<>();
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        for (int guard = 0; guard < 8192; guard++) {
            out.add(new int[] {x0, y0});
            if (x0 == x1 && y0 == y1) {
                break;
            }
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
        }
        return out;
    }

    private Mask sel() {
        Mask m = im.mask();
        return m.empty() ? null : m;
    }

    private int w() {
        return doc.width();
    }

    private int h() {
        return doc.height();
    }

    // ---------------------------------------------------------------- sélection

    public void selectAll() {
        im.mask().rect(0, 0, w() - 1, h() - 1, Mask.REPLACE);
    }

    public void deselect() {
        im.mask().clear();
    }

    public void invert() {
        im.mask().invert();
    }

    /** Sélectionne les îles d'UV des faces choisies (ou des cubes choisis dans l'arbre). */
    public int selectIslands(boolean add) {
        Mask m = im.mask();
        if (!add) {
            m.clear();
        }
        java.util.Set<String> cubes = im.s.uvt.cubesOfSelection();
        int n = 0;
        for (UvLayout.Island i : UvLayout.islands(doc.model())) {
            boolean face = im.s.uvt.faces.contains(AtelierUvTools.key(i));
            if (face || im.s.uvt.faces.isEmpty() && cubes.contains(i.bone() + "|" + i.cube())) {
                if (i.width() >= 1 && i.height() >= 1) {
                    m.rect((int) i.u0(), (int) i.v0(), (int) Math.ceil(i.u1()) - 1, (int) Math.ceil(i.v1()) - 1, Mask.ADD);
                    n++;
                }
            }
        }
        return n;
    }

    // ---------------------------------------------------------------- presse-papiers et transformations

    public void copy() {
        AtelierImage.clipboard = Region.copy(im.target(), w(), h(), sel());
    }

    public void cut() {
        copy();
        erase("img.cut");
    }

    /** Efface la sélection (ou tout le calque) sans toucher au presse-papiers. */
    public void clear() {
        erase("img.clear");
    }

    private void erase(String label) {
        im.step(label);
        Region.clear(im.target(), w(), h(), sel());
        AtelierLayers.whole(doc);
    }

    /** Colle le presse-papiers à sa place d'origine (ou en {@code x, y}) sur le calque actif. */
    public boolean paste(Integer x, Integer y) {
        Region r = AtelierImage.clipboard;
        if (r == null) {
            return false;
        }
        im.step("img.paste");
        r.at(x == null ? r.x() : x, y == null ? r.y() : y).paste(im.target(), w(), h(), AtelierLayers.alphaLock(doc));
        AtelierLayers.whole(doc);
        return true;
    }

    private static final java.util.Set<String> TRANSFORMS = java.util.Set.of("flip_h", "flip_v", "rotate", "scale");
    private static final java.util.Set<String> ADJUSTS = java.util.Set.of("hsl", "contrast", "replace", "outline",
            "dither", "noise");

    /** Côté d'un morceau après mise à l'échelle : au moins 1, sans débordement (facteur démesuré ou non numérique). */
    private static long scaled(int side, double factor) {
        double v = side * factor;
        return Double.isNaN(v) ? 1 : Math.max(1, Math.round(Math.min(v, Integer.MAX_VALUE)));
    }

    /** Vrai si {@code scale} par ce facteur reste sous la borne de mise à l'échelle ({@link ImageOps#scalable}). */
    public boolean scaleFits(double factor) {
        int[] b = im.mask().bounds();
        return ImageOps.scalable(scaled(b[2] - b[0], factor), scaled(b[3] - b[1], factor));
    }

    /** Transforme la sélection en place : {@code flip_h}, {@code flip_v}, {@code rotate}, {@code scale} (facteur). */
    public boolean transform(String op, double factor) {
        Mask m = sel();
        Region r = Region.copy(im.target(), w(), h(), m);
        // Tout refus se décide avant l'étape d'annulation et l'effacement : sélection vide, commande inconnue,
        // agrandissement au-delà de la borne de mise à l'échelle.
        if (r.w() == 0 || r.h() == 0 || !TRANSFORMS.contains(op)) {
            return false;
        }
        long nw = scaled(r.w(), factor), nh = scaled(r.h(), factor);
        if (op.equals("scale") && !ImageOps.scalable(nw, nh)) {
            return false;
        }
        im.step("img." + op);
        Region.clear(im.target(), w(), h(), m);
        Region out = switch (op) {
            case "flip_h" -> r.flip(true);
            case "flip_v" -> r.flip(false);
            case "rotate" -> r.rotate();
            default -> r.resize((int) nw, (int) nh);
        };
        out.paste(im.target(), w(), h(), false);
        if (m != null) {
            im.mask().rect(out.x(), out.y(), out.x() + out.w() - 1, out.y() + out.h() - 1, Mask.REPLACE);
        }
        AtelierLayers.whole(doc);
        return true;
    }

    // ---------------------------------------------------------------- réglages

    /** Réglage nommé sur le calque actif dans la sélection ; rend le nombre de pixels changés. */
    public int adjust(String op, float a, float b, float c, int from, int to) {
        if (!ADJUSTS.contains(op)) {
            // Refusé avant l'étape d'annulation.
            throw new IllegalArgumentException(op);
        }
        // Calcul sur une copie : un réglage qui ne change aucun pixel ne pose pas d'étape d'annulation vide.
        int[] t = im.target().clone();
        int n = switch (op) {
            case "hsl" -> ImageOps.hsl(t, w(), h(), sel(), a, b, c);
            case "contrast" -> ImageOps.contrast(t, w(), h(), sel(), a);
            case "replace" -> ImageOps.replace(t, w(), h(), sel(), from, to, im.tolerance);
            case "outline" -> ImageOps.outline(t, w(), h(), sel(), from);
            case "dither" -> ImageOps.dither(t, w(), h(), sel(), im.palette, a <= 0 ? 1 : a);
            default -> ImageOps.noise(t, w(), h(), sel(), Math.max(1, Math.round(a)), doc.textureVersion);
        };
        if (n == 0) {
            return 0;
        }
        im.step("img." + op);
        System.arraycopy(t, 0, im.target(), 0, t.length);
        AtelierLayers.whole(doc);
        return n;
    }

    // ---------------------------------------------------------------- palette

    public int[] extractPalette(int max) {
        im.palette = ImageOps.palette(doc.pixels(), Math.max(1, Math.min(64, max)));
        if (im.palette.length == 0) {
            im.palette = AtelierPaint.PALETTE;
        }
        return im.palette;
    }

    private static Path paletteFile(String name) {
        return AtelierClient.dir("palettes").resolve(name + ".hex");
    }

    public void savePalette(String name) {
        String text = ImageOps.paletteText(im.palette);
        AtelierIo.later(() -> {
            try {
                AtelierIo.write(paletteFile(name), text.getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                com.arcadia.dungeon.ArcadiaDungeon.LOGGER.warn("atelier event=palette_failed : {}", e.toString());
            }
        });
    }

    /** Relit une palette {@code palettes/<nom>.hex} ; faux si absente ou vide. */
    public boolean loadPalette(String name) {
        int[] p = readPalette(name);
        if (p != null && p.length > 0) {
            im.palette = p;
        }
        return p != null && p.length > 0;
    }

    private static int[] readPalette(String name) {
        try {
            Path file = paletteFile(name);
            if (!Files.isRegularFile(file) || Files.size(file) > 16 * 1024) {
                return null;
            }
            return ImageOps.parsePalette(Files.readString(file));
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** Relit la palette hors du fil de rendu, puis rend le résultat sur le fil du client. */
    public void loadPaletteLater(String name, java.util.function.Consumer<Boolean> done) {
        AtelierIo.ask(() -> readPalette(name), p -> {
            if (p != null && p.length > 0) {
                im.palette = p;
            }
            done.accept(p != null && p.length > 0);
        });
    }

    // ---------------------------------------------------------------- fichiers et taille

    /**
     * Import de {@code import/<id>.png} : lecture et décodage hors du fil de rendu, pose sur le fil du client si
     * l'écran et la taille de la texture sont toujours les mêmes.
     */
    public void importLater(boolean asLayer, java.util.function.Consumer<Boolean> done) {
        int w = w(), h = h();
        AtelierIo.ask(() -> AtelierView.pixels(importFile(), w, h), px -> {
            boolean same = net.minecraft.client.Minecraft.getInstance().screen == im.s && w == w() && h == h();
            done.accept(px != null && same && place(px, asLayer));
        });
    }

    private boolean place(int[] px, boolean asLayer) {
        if (asLayer) {
            return im.layerAdd(px, com.arcadia.dungeon.core.image.Layers.IMPORTED);
        }
        doc.replace(doc.model(), px);
        return true;
    }

    /** Importe un PNG de la taille de la texture : il remplace l'image, ou devient un calque. */
    public boolean importPng(byte[] png, boolean asLayer) {
        int[] px = AtelierView.pixels(png, w(), h());
        if (px == null) {
            return false;
        }
        return place(px, asLayer);
    }

    /** PNG du fichier {@code import/<id>.png}, ou {@code null}. */
    public byte[] importFile() {
        try {
            Path file = AtelierClient.dir("import").resolve(doc.id + ".png");
            return Files.isRegularFile(file) && Files.size(file) <= 4L * 1024 * 1024 ? Files.readAllBytes(file) : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** Écrit l'image aplatie dans {@code export/<id>.png} (hors du fil de rendu) ; rend le chemin. */
    public Path exportPng() {
        Path file = AtelierClient.dir("export").resolve(doc.id + ".png");
        int[] px = doc.pixels().clone();
        int w = w(), h = h();
        // Encodage et écriture hors du fil de rendu : seule la copie des pixels est faite ici.
        AtelierIo.later(() -> {
            try {
                AtelierIo.write(file, AtelierView.png(px, w, h));
            } catch (IOException e) {
                com.arcadia.dungeon.ArcadiaDungeon.LOGGER.warn("atelier event=png_export_failed : {}", e.toString());
            }
        });
        return file;
    }

    /**
     * Nouvelle taille de texture : avec {@code scaleUv}, UV et pixels suivent (agrandissement de la texture) ; sans,
     * la toile s'agrandit ou se rogne depuis le coin haut-gauche et les UV restent en place.
     */
    public boolean resize(int nw, int nh, boolean scaleUv) {
        if (!ModelTemplates.validTexture(nw, nh)) {
            return false;
        }
        if (scaleUv) {
            return AtelierUv.resize(doc, nw, nh);
        }
        int[] px = new int[nw * nh], old = doc.pixels();
        for (int y = 0; y < Math.min(nh, h()); y++) {
            System.arraycopy(old, y * w(), px, y * nw, Math.min(nw, w()));
        }
        doc.replace(new ModelDefinition(nw, nh, doc.model().bones()), px);
        im.mask = null;
        return true;
    }
}
