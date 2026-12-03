package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.ToIntFunction;

/**
 * Vignettes de l'écran d'accueil de l'Atelier : le vrai maillage texturé de chaque modèle, vu de trois quarts et
 * cadré sur sa boîte englobante. Un maillage n'est construit qu'une fois par modèle (refait si la version publiée,
 * le modèle par défaut ou l'état « brouillon » change), et seulement quelques-uns par image pour ne pas figer
 * l'ouverture. Un brouillon montre le brouillon : sa texture est une texture dynamique, libérée par {@link #close}.
 */
final class AtelierThumbs {

    /** Temps de construction permis par image, au-delà du premier maillage (nanosecondes). */
    private static final long BUDGET_NS = 3_000_000L;
    private static final float PITCH = 16;
    private static final float TAN_V = (float) Math.tan(Math.toRadians(22.5));
    private static final ToIntFunction<AtelierMesh.Quad> WHITE = q -> 0xFFFFFFFF;

    /** Vignette d'un modèle ; {@code mesh} est {@code null} si le modèle n'a aucune donnée lisible. */
    static final class Thumb {
        final ModelDefinition model;
        final AtelierMesh mesh;
        final ResourceLocation texture;
        final boolean dynamic;
        final boolean draft;
        final long fingerprint;
        final int generation;
        /** Centre de la boîte englobante, son plancher et sa demi-largeur au sol (pixels du modèle). */
        float cx, cy, cz, floor, spread;
        /** Les huit coins de la boîte, relatifs au centre (blocs). */
        final float[] corners = new float[24];

        Thumb(ModelDefinition model, AtelierMesh mesh, ResourceLocation texture, boolean dynamic, boolean draft,
              long fingerprint, int generation) {
            this.model = model;
            this.mesh = mesh;
            this.texture = texture;
            this.dynamic = dynamic;
            this.draft = draft;
            this.fingerprint = fingerprint;
            this.generation = generation;
        }
    }

    private final Map<String, Thumb> cache = new HashMap<>();
    /** Brouillons lus hors du fil de rendu, en attente de leur vignette (vide : brouillon illisible). */
    private final Map<String, Optional<AtelierDoc>> read = new HashMap<>();
    private final Set<String> pending = new HashSet<>();
    private final AtelierView.Camera camera = new AtelierView.Camera();
    private final Matrix4f turn = new Matrix4f();
    private final Vector3f point = new Vector3f();
    private long frameStart;
    private int built;

    /** À appeler une fois par image, avant les demandes. */
    void frame() {
        frameStart = System.nanoTime();
        built = 0;
    }

    /**
     * Vignette du modèle : celle du cache si elle est à jour, sinon elle est construite si le budget de l'image le
     * permet. Rend {@code null} (ou l'ancienne vignette) tant que la construction attend son tour.
     */
    Thumb get(String id, boolean draft) {
        Thumb known = cache.get(id);
        long fingerprint = ModelLibrary.fingerprint(id);
        int generation = ModelLibrary.generation(id);
        if (known != null && known.draft == draft && known.fingerprint == fingerprint
                && known.generation == generation) {
            return known;
        }
        if (draft && !read.containsKey(id)) {
            // Brouillon (géométrie et image) lu et décodé hors du fil de rendu ; la vignette suit à l'image d'après.
            if (pending.add(id)) {
                AtelierIo.ask(() -> Optional.ofNullable(AtelierClient.readDraft(id)), doc -> {
                    pending.remove(id);
                    read.put(id, doc == null ? Optional.empty() : doc);
                });
            }
            return known;
        }
        if (built > 0 && System.nanoTime() - frameStart > BUDGET_NS) {
            return known;
        }
        built++;
        Thumb fresh = build(id, draft, fingerprint, generation);
        if (known != null && known.dynamic && !fresh.dynamic) {
            Minecraft.getInstance().getTextureManager().release(known.texture);
        }
        cache.put(id, fresh);
        return fresh;
    }

    private Thumb build(String id, boolean draft, long fingerprint, int generation) {
        ModelDefinition model = null;
        ResourceLocation texture = null;
        boolean dynamic = false;
        AtelierMesh mesh = null;
        try {
            if (draft) {
                Optional<AtelierDoc> loaded = read.remove(id);
                AtelierDoc doc = loaded == null ? null : loaded.orElse(null);
                if (doc != null) {
                    model = doc.model();
                    texture = upload(id, doc);
                    dynamic = true;
                }
            }
            if (model == null) {
                model = ModelLibrary.definition(id);
                texture = ModelLibrary.texture(id);
            }
            if (model != null) {
                mesh = AtelierMesh.build(model);
            }
        } catch (RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("atelier event=thumb_failed id={} : {}", id, e.toString());
            mesh = null;
        }
        Thumb thumb = new Thumb(model, mesh != null && !mesh.quads.isEmpty() ? mesh : null, texture, dynamic, draft,
                fingerprint, generation);
        if (thumb.mesh != null) {
            bounds(thumb);
        }
        return thumb;
    }

    /** Texture dynamique d'un brouillon ; enregistrer sous le même nom ferme la précédente. */
    private static ResourceLocation upload(String id, AtelierDoc doc) {
        int w = doc.width();
        int h = doc.height();
        int[] px = doc.pixels();
        NativeImage image = new NativeImage(w, h, true);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                image.setPixelRGBA(x, y, AtelierView.swap(px[y * w + x]));
            }
        }
        ResourceLocation location = ArcadiaDungeon.id("dynamic/atelier_thumb/" + id);
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
        return location;
    }

    private static void bounds(Thumb t) {
        float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
        float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
        for (AtelierMesh.Quad q : t.mesh.quads) {
            for (int i = 0; i < 12; i++) {
                float v = q.p()[i];
                min[i % 3] = Math.min(min[i % 3], v);
                max[i % 3] = Math.max(max[i % 3], v);
            }
        }
        t.cx = (min[0] + max[0]) / 2;
        t.cy = (min[1] + max[1]) / 2;
        t.cz = (min[2] + max[2]) / 2;
        t.floor = min[1];
        t.spread = Math.max(max[0] - min[0], max[2] - min[2]) * 0.75f + 4;
        for (int i = 0; i < 8; i++) {
            t.corners[i * 3] = ((i & 1) == 0 ? min[0] : max[0]) / 16 - t.cx / 16;
            t.corners[i * 3 + 1] = ((i & 2) == 0 ? min[1] : max[1]) / 16 - t.cy / 16;
            t.corners[i * 3 + 2] = ((i & 4) == 0 ? min[2] : max[2]) / 16 - t.cz / 16;
        }
    }

    /**
     * Dessine la vignette dans un rectangle de l'écran : léger sol (quadrillage cuivré), puis le maillage dans sa
     * propre passe 3D, découpée au rectangle. Le fond est dessiné par l'appelant.
     */
    void draw(GuiGraphics g, Thumb t, int x, int y, int w, int h, float yaw, int screenW, int screenH) {
        if (t == null || t.mesh == null || w < 4 || h < 4) {
            return;
        }
        camera.ortho = false;
        camera.yaw = yaw;
        camera.pitch = PITCH;
        camera.tx = t.cx / 16;
        camera.ty = t.cy / 16;
        camera.tz = t.cz / 16;
        // Distance qui fait tenir les huit coins de la boîte dans le champ du rectangle, avec une marge.
        turn.identity().rotateX((float) Math.toRadians(PITCH)).rotateY((float) Math.toRadians(yaw));
        float tanH = TAN_V * w / h;
        float need = 0.4f;
        for (int i = 0; i < 8; i++) {
            turn.transformDirection(t.corners[i * 3], t.corners[i * 3 + 1], t.corners[i * 3 + 2], point);
            need = Math.max(need, Math.max(Math.abs(point.y) / TAN_V, Math.abs(point.x) / tanH) + point.z);
        }
        camera.dist = need * 1.14f;
        camera.setup(x, y, w, h, screenW, screenH);

        g.enableScissor(x, y, x + w, y + h);
        float s = t.spread;
        for (int i = -2; i <= 2; i++) {
            int color = AtelierTheme.alpha(AtelierTheme.BRONZE, i == 0 ? 0.26f : 0.11f);
            float o = s * i / 2;
            AtelierView.line3(g, camera, t.cx + o, t.floor, t.cz - s, t.cx + o, t.floor, t.cz + s, 1, color);
            AtelierView.line3(g, camera, t.cx - s, t.floor, t.cz + o, t.cx + s, t.floor, t.cz + o, 1, color);
        }
        g.disableScissor();

        PoseStack pose = AtelierView.begin(g, camera, x, y, w, h);
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        t.mesh.draw(pose.last(), g.bufferSource().getBuffer(RenderType.entityCutoutNoCull(t.texture)), WHITE);
        AtelierView.end(g);
    }

    /** Fermeture de l'écran : les textures dynamiques des brouillons sont libérées, le cache est vidé. */
    void close() {
        for (Thumb t : cache.values()) {
            if (t.dynamic && t.texture != null) {
                Minecraft.getInstance().getTextureManager().release(t.texture);
            }
        }
        cache.clear();
    }
}
