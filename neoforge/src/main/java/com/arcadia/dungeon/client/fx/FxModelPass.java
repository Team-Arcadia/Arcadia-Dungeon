package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.atelier.AtelierMesh;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.fx.FxLayer;
import com.arcadia.dungeon.core.fx.FxProp;
import com.arcadia.dungeon.core.fx.FxShape;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Calques « modèle » des effets en données : un modèle de l'Atelier connu de ce client (par défaut du mod, ou publié)
 * dessiné par son id, centré sur le point du calque, à l'échelle {@code size} (1 : taille réelle), tourné sur trois
 * axes, répété comme une forme ({@link FxShape}). Un id inconnu ne dessine rien (repli silencieux). Les copies sont
 * notées pendant le rendu des effets ({@value #MAX} par image au plus, tableaux fixes), puis dessinées d'un coup avant
 * le lot additif. Maillages cuits une fois par id et recuits quand le modèle change ({@link ModelLibrary#generation}).
 */
public final class FxModelPass {

    static final int MAX = 48;
    /** Au-delà, les copies ne sont plus dessinées (carré de la distance en blocs). */
    private static final double FAR = 48 * 48;

    private record Baked(AtelierMesh mesh, ResourceLocation texture, int generation, float cx, float cy, float cz) {}

    private static final Map<String, Baked> CACHE = new HashMap<>();
    private static final Baked NONE = new Baked(null, null, -1, 0, 0, 0);
    private static final Baked[] MODEL = new Baked[MAX];
    /** Par copie : position relative à la caméra puis axes x, y, z (échelle comprise). */
    private static final float[] PLACE = new float[MAX * 12];
    private static final int[] COLOR = new int[MAX];
    private static final Matrix4f M = new Matrix4f();
    private static final PoseStack POSE = new PoseStack();
    private static final Matrix3f N = new Matrix3f();
    private static final Matrix4f SAVED = new Matrix4f();
    private static int count;
    private static int drawn;

    private FxModelPass() {}

    /** Modèle cuit d'un id, {@code null} si ce client ne le connaît pas (rien n'est dessiné). */
    private static Baked baked(String id) {
        int generation = ModelLibrary.generation(id);
        Baked b = CACHE.get(id);
        if (b != null && b.generation == generation) {
            return b.mesh == null ? null : b;
        }
        Baked fresh = NONE;
        try {
            ModelDefinition model = ModelLibrary.exists(id) ? ModelLibrary.definition(id) : null;
            if (model != null) {
                AtelierMesh mesh = AtelierMesh.build(model);
                if (!mesh.quads.isEmpty()) {
                    float[] min = {Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE};
                    float[] max = {-Float.MAX_VALUE, -Float.MAX_VALUE, -Float.MAX_VALUE};
                    for (AtelierMesh.Quad q : mesh.quads) {
                        for (int i = 0; i < 12; i++) {
                            min[i % 3] = Math.min(min[i % 3], q.p()[i]);
                            max[i % 3] = Math.max(max[i % 3], q.p()[i]);
                        }
                    }
                    fresh = new Baked(mesh, ModelLibrary.texture(id), generation, (min[0] + max[0]) / 2,
                            (min[1] + max[1]) / 2, (min[2] + max[2]) / 2);
                }
            }
        } catch (RuntimeException e) {
            ArcadiaDungeon.LOGGER.warn("fx event=model_layer_failed id={} : {}", id, e.toString());
        }
        CACHE.put(id, fresh.mesh == null ? new Baked(null, null, generation, 0, 0, 0) : fresh);
        return fresh.mesh == null ? null : fresh;
    }

    /**
     * Note toutes les copies d'un calque modèle à {@code t} ticks de l'exemplaire ; {@code (px, py, pz)} : position du
     * calque, {@code (hx, hz)} : son cap.
     */
    static void add(FxLayer layer, float t, double px, double py, double pz, float hx, float hz, int argb,
                    FxDraw draw) {
        FxShape s = layer.shape;
        Baked model = baked(s.model);
        if (model == null || (argb >>> 24) == 0) {
            return;
        }
        float size = layer.prop(FxProp.SIZE, t) * DataFxDraw.fit;
        float heading = layer.prop(FxProp.ROTATION, t);
        int copies = s.count();
        for (int i = 0; i < copies && count < MAX; i++) {
            float g = s.growth(t, layer.span(), i) * size;
            if (g <= 1e-3f) {
                continue;
            }
            float around = 0;
            double ox = 0;
            double oz = 0;
            if (copies > 1 && s.array.equals("circle")) {
                around = 360f * i / copies;
                double a = Math.toRadians(around + heading);
                ox = Math.cos(a) * s.spacing();
                oz = Math.sin(a) * s.spacing();
            } else if (copies > 1) {
                oz = s.spacing() * i;
            }
            double x = px - hz * ox + hx * oz;
            double z = pz + hx * ox + hz * oz;
            if (draw.cameraDistanceSqr(x, py, z) > FAR) {
                continue;
            }
            int o = count * 12;
            PLACE[o] = (float) (x - draw.cameraX());
            PLACE[o + 1] = (float) (py - draw.cameraY());
            PLACE[o + 2] = (float) (z - draw.cameraZ());
            FxShapes.axes(hx, hz, heading + around + s.spinY() * t, s.tiltX() + s.spinX() * t,
                    s.tiltZ() + s.spinZ() * t, g / 16f, PLACE, o + 3);
            MODEL[count] = model;
            COLOR[count] = argb;
            count++;
        }
    }

    static int count() {
        return count;
    }

    /** Copies dessinées par le dernier passage (auto-tests). */
    public static int drawn() {
        return drawn;
    }

    /** Dessine les copies notées puis les oublie ; {@code view} : monde (relatif à la caméra) vers l'œil. */
    static void flush(Matrix4f view, Matrix4f projection) {
        if (count == 0) {
            return;
        }
        drawn = count;
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        // Projection gardée à part : l'unique copie de RenderSystem sert déjà à la passe 3D de l'Atelier.
        SAVED.set(RenderSystem.getProjectionMatrix());
        VertexSorting sorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.getModelViewStack().pushMatrix().identity();
        RenderSystem.applyModelViewMatrix();
        try {
            for (int i = 0; i < count; i++) {
                Baked b = MODEL[i];
                MODEL[i] = null;
                int o = i * 12;
                // Repère de la copie : axes en colonnes, puis le centre du modèle ramené au point du calque.
                M.set(PLACE[o + 3], PLACE[o + 4], PLACE[o + 5], 0, PLACE[o + 6], PLACE[o + 7], PLACE[o + 8], 0,
                        PLACE[o + 9], PLACE[o + 10], PLACE[o + 11], 0, PLACE[o], PLACE[o + 1], PLACE[o + 2], 1);
                M.translate(-b.cx, -b.cy, -b.cz);
                PoseStack.Pose pose = POSE.last();
                pose.pose().set(view).mul(M);
                N.set(pose.pose()).invert().transpose();
                pose.normal().set(N);
                RenderType type = RenderType.entityTranslucent(b.texture);
                VertexConsumer out = buffers.getBuffer(type);
                quads(b.mesh.quads, pose, out, COLOR[i]);
                buffers.endBatch(type);
            }
        } finally {
            count = 0;
            RenderSystem.getModelViewStack().popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(SAVED, sorting);
        }
    }

    private static void quads(List<AtelierMesh.Quad> quads, PoseStack.Pose pose, VertexConsumer out, int argb) {
        for (int q = 0; q < quads.size(); q++) {
            AtelierMesh.Quad quad = quads.get(q);
            float[] p = quad.p();
            float[] uv = quad.uv();
            for (int i = 0; i < 4; i++) {
                out.addVertex(pose, p[i * 3], p[i * 3 + 1], p[i * 3 + 2]).setColor(argb).setUv(uv[i * 2],
                        uv[i * 2 + 1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                        .setNormal(pose, quad.nx(), quad.ny(), quad.nz());
            }
        }
    }

    static void clear() {
        for (int i = 0; i < count; i++) {
            MODEL[i] = null;
        }
        count = 0;
    }
}
