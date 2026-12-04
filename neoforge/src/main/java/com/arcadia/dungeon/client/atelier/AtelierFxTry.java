package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.client.atelier.AtelierFxSession.Draft;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.client.fx.FxLibrary;
import com.arcadia.dungeon.core.fx.FxEdit;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.net.SkillFx;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Sorties du mode Effets vers le reste de l'Atelier et le jeu : « Essayer en jeu » (l'Atelier se retire, le brouillon
 * est joué aux pieds du joueur sur ce seul client, puis l'Atelier revient sur le mode Effets) et la peinture d'un
 * motif avec l'éditeur d'image de l'Atelier (un document d'image sans géométrie ; « Appliquer au motif » le rend à
 * l'effet et revient au mode Effets).
 */
final class AtelierFxTry {

    /** Côté d'un motif neuf, en pixels. */
    static final int MOTIF_SIDE = 64;
    private static final String MOTIF_PREFIX = "fxmotif_";

    /** Motif peint en cours : effet, rang du motif, document d'où l'on vient. */
    private record Link(String effect, int index, AtelierDoc back) {}

    private static final Map<AtelierDoc, Link> MOTIFS = new HashMap<>();
    private static boolean listening;
    private static String trying;
    private static long until;
    private static AtelierDoc tryBack;

    private AtelierFxTry() {}

    // ---------------------------------------------------------------- essai en jeu

    static void start(AtelierScreen s, Draft d) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }
        listen();
        trying = d.id;
        FxLibrary.local(d.id, FxLibrary.draft(null, d.id, d.effect()));
        long now = mc.level.getGameTime();
        until = now + d.effect().life() + 30;
        tryBack = s.doc;
        mc.setScreen(null);
        var p = mc.player;
        FxEngine.receive(new SkillFx(FxEffectLimits.EFFECT_PREFIX + d.id, AtelierFx.classCode, p.getX(), p.getY(),
                p.getZ(), p.getYRot(), now * 31 + 7, p.getUUID(), now));
    }

    /** Vrai pendant un essai en jeu (l'Atelier reviendra seul). */
    public static boolean trying() {
        return trying != null;
    }

    private static void listen() {
        if (!listening) {
            listening = true;
            NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
        }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (trying == null) {
            return;
        }
        if (mc.level == null || mc.level.getGameTime() >= until) {
            FxLibrary.local(trying, null);
            trying = null;
            AtelierDoc back = tryBack;
            tryBack = null;
            if (mc.level != null && mc.screen == null && back != null) {
                AtelierScreen screen = new AtelierScreen(back);
                screen.tab(AtelierFx.TAB);
                mc.setScreen(screen);
            }
        }
    }

    // ---------------------------------------------------------------- motifs peints

    /** Motif neuf : transparent, un cercle fin pour repère. */
    static byte[] blankMotif() {
        int n = MOTIF_SIDE;
        int[] px = new int[n * n];
        double c = (n - 1) / 2.0;
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) {
                double r = Math.hypot(x - c, y - c);
                if (Math.abs(r - (n / 2.0 - 3)) < 0.75) {
                    px[y * n + x] = 0xFFFFFFFF;
                }
            }
        }
        return AtelierView.png(px, n, n);
    }

    /**
     * Planche neuve d'un calque image : 2 × 2 images d'un éclat doux qui grandit puis pâlit (de quoi voir l'animation
     * avant de peindre).
     */
    static byte[] blankSheet() {
        int n = MOTIF_SIDE;
        int half = n / 2;
        int[] px = new int[n * n];
        for (int f = 0; f < 4; f++) {
            int ox = f % 2 * half;
            int oy = f / 2 * half;
            double radius = half * (0.18 + 0.08 * f);
            for (int y = 0; y < half; y++) {
                for (int x = 0; x < half; x++) {
                    double r = Math.hypot(x - half / 2.0 + 0.5, y - half / 2.0 + 0.5) / radius;
                    double a = Math.max(0, 1 - r * r) * (1 - 0.18 * f);
                    if (a > 0) {
                        px[(oy + y) * n + ox + x] = (int) Math.round(a * 255) << 24 | 0xFFFFFF;
                    }
                }
            }
        }
        return AtelierView.png(px, n, n);
    }

    /**
     * Peindre ou importer l'image d'un calque image ou de particules libres : une forme intégrée reçoit d'abord un
     * motif neuf (planche 2 × 2) s'il reste de la place, puis l'éditeur d'image s'ouvre dessus.
     */
    static void paintImage(AtelierScreen s, Draft d, int layer) {
        if (layer < 0 || layer >= d.effect().layers().size()) {
            return;
        }
        FxLayer l = d.effect().layers().get(layer);
        int index = l.imageOrDefault().motif();
        if (index < 0) {
            index = d.effect().motifs().size();
            if (index >= FxEffectLimits.MAX_MOTIFS) {
                s.say("fx.motifs_full", AtelierTheme.WARNING, FxEffectLimits.MAX_MOTIFS);
                return;
            }
            int at = index;
            d.change(s.t("fx.image.paint"), "", e -> FxEdit.setLayer(FxEdit.motif(e, at, blankSheet()), layer,
                    FxEdit.image(e.layers().get(layer), e.layers().get(layer).imageOrDefault().with("motif", at)
                            .with("cols", 2).with("rows", 2))));
        }
        paintMotif(s, d, index, false);
    }

    /** Ouvre le motif {@code index} de l'effet dans l'éditeur d'image (un motif neuf s'il n'existe pas). */
    static void paintMotif(AtelierScreen s, Draft d, int index) {
        paintMotif(s, d, index, true);
    }

    /**
     * Ouvre le motif {@code index} dans l'éditeur d'image ; {@code radial} : symétrie radiale d'office (cercles).
     * Un PNG déposé dans {@code import/<document>.png} (carré, côté de 8 à 128 en puissance de deux) est repris
     * à l'ouverture : c'est l'import de l'éditeur d'image, à la taille du fichier.
     */
    static void paintMotif(AtelierScreen s, Draft d, int index, boolean radial) {
        List<byte[]> motifs = d.effect().motifs();
        byte[] png = index >= 0 && index < motifs.size() ? motifs.get(index) : blankMotif();
        String docId = MOTIF_PREFIX + index + "_" + d.id;
        byte[] imported = importFile(docId);
        if (imported != null) {
            png = imported;
            s.say("fx.image_imported", AtelierTheme.SUCCESS, docId + ".png");
        }
        int[] size = AtelierView.pngHeader(png);
        int side = size == null ? MOTIF_SIDE : size[0];
        int[] pixels = size == null ? null : AtelierView.pixels(png, side, side);
        if (pixels == null) {
            side = MOTIF_SIDE;
            pixels = AtelierView.pixels(blankMotif(), side, side);
        }
        String id = docId;
        AtelierDoc doc = AtelierTabs.find(id);
        if (doc == null) {
            doc = new AtelierDoc(id, new ModelDefinition(side, side, List.of()), pixels);
        } else if (imported != null && doc.width() == side && doc.height() == side) {
            doc.replace(doc.model(), pixels);
        }
        MOTIFS.put(doc, new Link(d.id, index, s.doc));
        AtelierScreen screen = new AtelierScreen(doc);
        screen.act.run("image.mode");
        // Symétrie radiale d'office : les motifs de cercle se peignent par parts (pas les images ni les planches).
        if (!radial) {
            screen.paint.radial = 0;
        } else if (screen.paint.radial == 0) {
            screen.paint.radial = 8;
        }
        Minecraft.getInstance().setScreen(screen);
    }

    /** PNG de motif déposé dans {@code import/<id>.png} (carré, côté permis), {@code null} sinon. */
    private static byte[] importFile(String id) {
        try {
            java.nio.file.Path file = AtelierClient.dir("import").resolve(id + ".png");
            if (!java.nio.file.Files.isRegularFile(file) || java.nio.file.Files.size(file)
                    > FxEffectLimits.MAX_MOTIF_BYTES * 4L) {
                return null;
            }
            byte[] png = java.nio.file.Files.readAllBytes(file);
            int[] size = AtelierView.pngHeader(png);
            boolean ok = size != null && size[0] == size[1] && size[0] >= FxEffectLimits.MIN_MOTIF_SIDE
                    && size[0] <= FxEffectLimits.MAX_MOTIF_SIDE && Integer.bitCount(size[0]) == 1;
            return ok ? png : null;
        } catch (java.io.IOException e) {
            return null;
        }
    }

    /** Vrai si l'id est celui d'un motif d'effet (son brouillon n'est pas un modèle de la liste). */
    static boolean motifId(String id) {
        return id != null && id.startsWith(MOTIF_PREFIX);
    }

    /** Vrai si le document est le motif d'un effet (Publier devient « Appliquer au motif »). */
    static boolean motifDoc(AtelierDoc doc) {
        return MOTIFS.containsKey(doc);
    }

    /** Rend le motif peint à son effet, ferme son onglet et revient au mode Effets. */
    static void applyMotif(AtelierScreen s) {
        Link link = MOTIFS.get(s.doc);
        if (link == null) {
            return;
        }
        byte[] png = AtelierView.png(s.doc.pixels(), s.doc.width(), s.doc.height());
        if (png == null || png.length > FxEffectLimits.MAX_MOTIF_BYTES) {
            s.say("fx.motif_heavy", AtelierTheme.DANGER, FxEffectLimits.MAX_MOTIF_BYTES / 1024);
            return;
        }
        Draft d = AtelierFxSession.open(link.effect());
        d.change(s.t("fx.motif.apply"), "", e -> FxEdit.motif(e, Math.min(link.index(), e.motifs().size()), png));
        MOTIFS.remove(s.doc);
        AtelierTabs.remove(s.doc);
        AtelierDoc back = link.back() != null && AtelierTabs.open().contains(link.back()) ? link.back()
                : AtelierTabs.open().isEmpty() ? null : AtelierTabs.open().get(0);
        if (back == null) {
            s.onClose();
            return;
        }
        AtelierScreen screen = new AtelierScreen(back);
        screen.tab(AtelierFx.TAB);
        Minecraft.getInstance().setScreen(screen);
    }
}
