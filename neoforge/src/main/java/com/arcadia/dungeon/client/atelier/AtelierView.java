package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.io.IOException;

/**
 * Vue 3D de l'Atelier : caméra en orbite (perspective ou orthographique), passe 3D dans un rectangle de l'écran,
 * traits en 2D par-dessus, et la texture du brouillon (une seule texture dynamique, mise à jour en place, fermée à
 * la fermeture de l'écran).
 */
public final class AtelierView {

    public static final ResourceLocation TEXTURE = ArcadiaDungeon.id("dynamic/atelier_draft");
    private static DynamicTexture texture;
    private static int shownVersion = -1;
    private static AtelierDoc shownDoc;

    private AtelierView() {}

    /** Caméra en orbite autour d'un point ; distances en blocs (16 pixels de modèle). */
    public static final class Camera {
        public float yaw = 205;
        public float pitch = 18;
        public float dist = 4.2f;
        /** Distance la plus proche (en blocs) : un pixel d'une texture de 512 couvre alors une bonne part de la vue. */
        public static final float MIN_DIST = 0.03f;
        public float tx;
        public float ty = 0.9f;
        public float tz;
        public boolean ortho;
        final Matrix4f proj = new Matrix4f();
        final Matrix4f view = new Matrix4f();
        private final Matrix4f pv = new Matrix4f();
        private final Matrix4f inverse = new Matrix4f();
        private int screenW = 1;
        private int screenH = 1;

        /** Calcule les matrices pour un rectangle de l'écran (coordonnées d'interface). */
        public void setup(int x, int y, int w, int h, int screenW, int screenH) {
            this.screenW = screenW;
            this.screenH = screenH;
            float aspect = (float) screenW / screenH;
            float fov = (float) Math.toRadians(45);
            // Le champ vertical vaut pour la hauteur du rectangle : on l'élargit à tout l'écran, puis on recentre.
            float half = (float) Math.tan(fov / 2) * screenH / h;
            Matrix4f base = new Matrix4f();
            if (ortho) {
                float hh = dist * (float) Math.tan(fov / 2) * screenH / h;
                base.setOrtho(-hh * aspect, hh * aspect, -hh, hh, -200, 400);
            } else {
                // Plan de coupe proche suivant la distance : on peut venir viser un seul pixel d'une texture 512.
                float near = Math.max(MIN_DIST / 40, Math.min(0.05f, dist * 0.01f));
                base.setPerspective(2 * (float) Math.atan(half), aspect, near, Math.max(20, Math.min(400, dist * 400)));
            }
            float ox = (x + w / 2f) / (screenW / 2f) - 1;
            float oy = 1 - (y + h / 2f) / (screenH / 2f);
            proj.identity().translate(ox, oy, 0).mul(base);
            view.identity().translate(0, 0, -dist).rotateX((float) Math.toRadians(pitch))
                    .rotateY((float) Math.toRadians(yaw)).translate(-tx, -ty, -tz);
            proj.mul(view, pv);
            pv.invert(inverse);
        }

        /** Point du modèle (pixels) vers l'écran ; {@code null} derrière la caméra. */
        public float[] project(double px, double py, double pz) {
            Vector4f v = pv.transform(new Vector4f((float) px / 16, (float) py / 16, (float) pz / 16, 1));
            if (v.w < 0.01f) {
                return null;
            }
            return new float[] {(v.x / v.w + 1) / 2 * screenW, (1 - v.y / v.w) / 2 * screenH};
        }

        /** Rayon sous la souris, en pixels du modèle. */
        public void ray(double mx, double my, Vector3f origin, Vector3f dir) {
            float nx = (float) (mx / screenW * 2 - 1);
            float ny = (float) (1 - my / screenH * 2);
            Vector4f near = inverse.transform(new Vector4f(nx, ny, -1, 1));
            Vector4f far = inverse.transform(new Vector4f(nx, ny, 1, 1));
            near.div(near.w);
            far.div(far.w);
            origin.set(near.x * 16, near.y * 16, near.z * 16);
            dir.set(far.x - near.x, far.y - near.y, far.z - near.z).normalize();
        }

        public void orbit(float dx, float dy) {
            yaw += dx * 0.5f;
            pitch = Math.max(-89, Math.min(89, pitch + dy * 0.5f));
        }

        /** Déplace le point visé dans le plan de l'écran. */
        public void pan(float dx, float dy) {
            float k = dist * 0.0022f;
            double yr = Math.toRadians(yaw);
            double pr = Math.toRadians(pitch);
            tx -= (float) (Math.cos(yr) * dx * k - Math.sin(yr) * Math.sin(pr) * dy * k);
            ty += (float) (Math.cos(pr) * dy * k);
            tz -= (float) (Math.sin(yr) * dx * k + Math.cos(yr) * Math.sin(pr) * dy * k);
        }

        public void zoom(double amount) {
            dist = (float) Math.max(MIN_DIST, Math.min(40, dist * Math.pow(0.88, amount)));
        }

        /** Reprend l'orientation, la cible, la distance et la projection d'une autre caméra. */
        public void copyFrom(Camera o) {
            yaw = o.yaw;
            pitch = o.pitch;
            dist = o.dist;
            tx = o.tx;
            ty = o.ty;
            tz = o.tz;
            ortho = o.ortho;
        }

        /** Vues fixes : 0 face, 1 côté, 2 dessus (orthographiques), 3 perspective. */
        public void preset(int which) {
            ortho = which != 3;
            yaw = which == 0 ? 180 : which == 1 ? 90 : which == 2 ? 180 : 205;
            pitch = which == 2 ? 89 : which == 3 ? 18 : 0;
        }
    }

    // ---------------------------------------------------------------- passe 3D

    /** Ouvre la passe 3D dans un rectangle : projection de la caméra, profondeur vidée, découpe. */
    public static PoseStack begin(GuiGraphics g, Camera camera, int x, int y, int w, int h) {
        g.flush();
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(camera.proj, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        g.enableScissor(x, y, x + w, y + h);
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        Lighting.setupForEntityInInventory();
        PoseStack pose = new PoseStack();
        pose.mulPose(camera.view);
        return pose;
    }

    /** Ferme la passe 3D : tout est dessiné, la profondeur est rendue à l'interface. */
    public static void end(GuiGraphics g) {
        g.flush();
        RenderSystem.clear(org.lwjgl.opengl.GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        g.disableScissor();
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        Lighting.setupFor3DItems();
    }

    /** Trait en 2D (coordonnées d'interface). */
    public static void line(GuiGraphics g, float x0, float y0, float x1, float y1, float width, int color) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 0.01f) {
            return;
        }
        PoseStack pose = g.pose();
        pose.pushPose();
        pose.translate(x0, y0, 0);
        pose.mulPose(com.mojang.math.Axis.ZP.rotation((float) Math.atan2(dy, dx)));
        pose.translate(0, -width / 2, 0);
        pose.scale(length, width, 1);
        g.fill(0, 0, 1, 1, color);
        pose.popPose();
    }

    /** Segment du modèle (pixels) projeté puis tracé ; ignoré si un bout passe derrière la caméra. */
    public static void line3(GuiGraphics g, Camera camera, double x0, double y0, double z0, double x1, double y1,
                             double z1, float width, int color) {
        float[] a = camera.project(x0, y0, z0);
        float[] b = camera.project(x1, y1, z1);
        if (a != null && b != null) {
            line(g, a[0], a[1], b[0], b[1], width, color);
        }
    }

    // ---------------------------------------------------------------- texture du brouillon

    private static int shownWhole = -1;

    /**
     * Met la texture affichée à jour si l'image du document a changé (envoi en place, pas de nouvelle texture). Après
     * un coup de pinceau, seul le rectangle touché est recopié et renvoyé à la carte graphique ; l'image entière ne
     * repart que si elle a changé en entier (autre document, annulation, import, nouvelle taille).
     */
    public static void sync(AtelierDoc doc) {
        if (doc == shownDoc && doc.textureVersion == shownVersion && texture != null && checker == shownChecker) {
            return;
        }
        int w = doc.width();
        int h = doc.height();
        NativeImage image = texture == null ? null : texture.getPixels();
        boolean whole = doc != shownDoc || doc.touched.whole != shownWhole || checker != shownChecker;
        shownChecker = checker;
        if (image == null || image.getWidth() != w || image.getHeight() != h) {
            // register ferme la texture précédente de même nom.
            texture = new DynamicTexture(new NativeImage(w, h, true));
            Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
            image = texture.getPixels();
            whole = true;
        }
        int[] rect = doc.touched.take(w, h);
        if (whole) {
            rect = new int[] {0, 0, w, h};
        }
        if (rect != null) {
            if (checker && (checkerPixels == null || checkerW != w || checkerH != h)) {
                // Le damier ne dépend que de la taille : calculé une fois, pas à chaque rectangle touché.
                checkerPixels = com.arcadia.dungeon.core.image.ImageOps.checker(w, h, Math.max(1, Math.min(w, h) / 32));
                checkerW = w;
                checkerH = h;
            }
            int[] px = checker ? checkerPixels : doc.pixels();
            for (int y = rect[1]; y < rect[3]; y++) {
                for (int x = rect[0]; x < rect[2]; x++) {
                    image.setPixelRGBA(x, y, swap(px[y * w + x]));
                }
            }
            texture.bind();
            image.upload(0, rect[0], rect[1], rect[0], rect[1], rect[2] - rect[0], rect[3] - rect[1], false, false);
            lastUpload = (rect[2] - rect[0]) * (rect[3] - rect[1]);
        }
        shownDoc = doc;
        shownVersion = doc.textureVersion;
        shownWhole = doc.touched.whole;
    }

    private static int lastUpload;
    /** Damier de test à la place de la texture (dépliage UV : voir les étirements sur le modèle). */
    public static boolean checker;
    private static boolean shownChecker;
    private static int[] checkerPixels;
    private static int checkerW, checkerH;

    /** Nombre de pixels du dernier envoi de la texture à la carte graphique (auto-test : un coup de pinceau n'envoie pas tout). */
    public static int lastUpload() {
        return lastUpload;
    }

    /** Fermeture de l'écran : la texture du brouillon est libérée. */
    public static void close() {
        // Le damier de test ne suit pas au document suivant.
        checker = false;
        checkerPixels = null;
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(TEXTURE);
            texture = null;
            shownDoc = null;
        }
    }

    /** ARGB ↔ ABGR (ordre des canaux des images du jeu). */
    static int swap(int c) {
        return c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF;
    }

    public static byte[] png(int[] pixels, int w, int h) {
        try (NativeImage image = new NativeImage(w, h, true)) {
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    image.setPixelRGBA(x, y, swap(pixels[y * w + x]));
                }
            }
            return image.asByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("image non encodée : " + e.getMessage(), e);
        }
    }

    /**
     * Largeur et hauteur annoncées par l'en-tête d'un PNG, sans le décoder ; {@code null} si ce n'est pas un PNG ou
     * si un côté dépasse la plus grande texture de modèle ({@link ModelLimits#MAX_TEXTURE}). Même lecture que
     * {@link ModelLimits#pngSize}, sans sa borne de poids (un brouillon local peut peser plus qu'un envoi au serveur).
     */
    public static int[] pngHeader(byte[] png) {
        if (png == null || png.length < 33) {
            return null;
        }
        long signature = 0;
        for (int i = 0; i < 8; i++) {
            signature = signature << 8 | png[i] & 0xFF;
        }
        if (signature != 0x89504E470D0A1A0AL || int32(png, 8) != 13 || int32(png, 12) != 0x49484452) {
            return null;
        }
        int width = int32(png, 16), height = int32(png, 20);
        if (width < 1 || height < 1 || width > ModelLimits.MAX_TEXTURE || height > ModelLimits.MAX_TEXTURE) {
            return null;
        }
        return new int[] {width, height};
    }

    private static int int32(byte[] data, int at) {
        return (data[at] & 0xFF) << 24 | (data[at + 1] & 0xFF) << 16 | (data[at + 2] & 0xFF) << 8 | data[at + 3] & 0xFF;
    }

    /** Pixels ARGB d'un PNG ; {@code null} s'il est illisible ou n'a pas les dimensions attendues (0 : libres). */
    public static int[] pixels(byte[] png, int w, int h) {
        // L'en-tête d'abord : un PNG d'un bit par pixel tient 20000 × 20000 en quelques Kio, et le décoder réserverait
        // plus d'un Gio hors du tas avant tout contrôle.
        int[] size = pngHeader(png);
        if (size == null || w > 0 && (size[0] != w || size[1] != h)) {
            return null;
        }
        try (NativeImage image = NativeImage.read(png)) {
            if (w > 0 && (image.getWidth() != w || image.getHeight() != h)) {
                return null;
            }
            int iw = image.getWidth();
            int[] out = new int[iw * image.getHeight()];
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < iw; x++) {
                    out[y * iw + x] = swap(image.getPixelRGBA(x, y));
                }
            }
            return out;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
