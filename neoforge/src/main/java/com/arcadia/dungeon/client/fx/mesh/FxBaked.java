package com.arcadia.dungeon.client.fx.mesh;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.function.Consumer;

/**
 * Maillage plein mis en cache sur la carte graphique (tampon de sommets statique) : construit une fois avec des pavés,
 * engrenages, couronnes et tubes texturés de blocs vanilla, puis dessiné à chaque image par une seule matrice (rien
 * de recalculé ni d'alloué). Ombrage des faces cuit dans la couleur, lumière fixe ; une teinte globale passe par la
 * couleur du shader ({@link #tint}). Reconstruit si l'atlas des blocs a changé (rechargement des ressources).
 */
public final class FxBaked {

    private static final float DEG = (float) (Math.PI / 180);
    private static final Matrix4f MAT = new Matrix4f();
    private static final ResourceLocation PROBE = ResourceLocation.withDefaultNamespace("block/gold_block");
    private static TextureAtlasSprite probe;
    private static ShaderInstance shader;
    private static int generation;

    private final Consumer<Builder> body;
    private VertexBuffer buffer;
    private int builtFor = -1;

    public FxBaked(Consumer<Builder> body) {
        this.body = body;
    }

    // ---------------------------------------------------------------- dessin

    /** Début d'une passe : état de rendu des blocs découpés ; vrai si l'on peut dessiner. */
    public static boolean begin() {
        TextureAtlasSprite now = atlasSprite(PROBE);
        if (now != probe) {
            probe = now;
            generation++;
        }
        shader = GameRenderer.getRendertypeCutoutShader();
        if (shader == null || shader.MODEL_VIEW_MATRIX == null) {
            shader = null;
            return false;
        }
        RenderType.cutout().setupRenderState();
        // Uniformes communs (textures, projection, brouillard) une fois par passe ; par maillage, la matrice seule.
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, RenderSystem.getModelViewMatrix(),
                RenderSystem.getProjectionMatrix(), Minecraft.getInstance().getWindow());
        tint(1, 1, 1);
        return true;
    }

    public static void end() {
        if (shader != null) {
            shader.clear();
        }
        VertexBuffer.unbind();
        RenderType.cutout().clearRenderState();
        shader = null;
    }

    /** Teinte multipliée à la couleur des maillages suivants (pulsation) ; 1, 1, 1 pour revenir au neutre. */
    public static void tint(float r, float g, float b) {
        if (shader != null && shader.COLOR_MODULATOR != null) {
            shader.COLOR_MODULATOR.set(r, g, b, 1);
        }
    }

    /** Dessine le maillage dans le repère courant de {@code pose} (caméra déjà retirée). */
    public void draw(PoseStack pose) {
        if (shader == null) {
            return;
        }
        if (buffer == null || builtFor != generation) {
            rebuild();
        }
        MAT.set(RenderSystem.getModelViewMatrix()).mul(pose.last().pose());
        shader.MODEL_VIEW_MATRIX.set(MAT);
        shader.apply();
        buffer.bind();
        buffer.draw();
    }

    private void rebuild() {
        if (buffer != null) {
            buffer.close();
        }
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.BLOCK);
        body.accept(new Builder(bb));
        MeshData mesh = bb.build();
        buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        if (mesh != null) {
            buffer.upload(mesh);
        }
        VertexBuffer.unbind();
        builtFor = generation;
    }

    private static TextureAtlasSprite atlasSprite(ResourceLocation texture) {
        return Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(texture);
    }

    // ---------------------------------------------------------------- construction

    /** Écrit les formes dans le tampon, dans un repère local (push, rotations, pop). */
    public static final class Builder {

        private final BufferBuilder bb;
        private final PoseStack pose = new PoseStack();
        private final Quaternionf q = new Quaternionf();
        private int light = LightTexture.pack(13, 0);

        Builder(BufferBuilder bb) {
            this.bb = bb;
        }

        /** Lumière cuite des formes suivantes (lumière de bloc 0..15). */
        public Builder light(int block) {
            light = LightTexture.pack(block, 0);
            return this;
        }

        public Builder push(float x, float y, float z) {
            pose.pushPose();
            pose.translate(x, y, z);
            return this;
        }

        public Builder pop() {
            pose.popPose();
            return this;
        }

        public Builder yaw(float degrees) {
            pose.mulPose(q.rotationY(degrees * DEG));
            return this;
        }

        public Builder pitch(float degrees) {
            pose.mulPose(q.rotationX(degrees * DEG));
            return this;
        }

        public Builder roll(float degrees) {
            pose.mulPose(q.rotationZ(degrees * DEG));
            return this;
        }

        /** Engrenage dans le plan XY : moyeu, jante, {@code teeth} dents, quatre rayons, axe saillant. */
        public void gear(float radius, float depth, int teeth, ResourceLocation tex, int argb) {
            float step = 360f / teeth;
            float seg = (float) (2 * Math.PI * radius / teeth) * 1.08f;
            float rim = radius * 0.14f;
            for (int k = 0; k < teeth; k++) {
                push(0, 0, 0).roll(k * step);
                box(0, radius - rim / 2, 0, seg, rim, depth, tex, argb);
                box(0, radius + rim * 0.5f, 0, seg * 0.46f, rim, depth * 0.9f, tex, argb);
                pop();
            }
            for (int k = 0; k < 6; k++) {
                push(0, 0, 0).roll(k * 60f + 30f);
                box(0, radius * 0.5f, 0, rim * 0.55f, radius * 0.78f, depth * 0.6f, tex, argb);
                pop();
            }
            float hub = radius * 0.3f;
            box(0, 0, 0, hub, hub, depth * 1.4f, tex, argb);
            box(0, 0, 0, hub * 0.4f, hub * 0.4f, depth * 2.6f, FxSolids.DARK, 0xFFB0B0B8);
        }

        /** Couronne dentée (anneau) dans le plan XY, dents vers l'extérieur ; {@code marks} graduations vers l'intérieur. */
        public void rim(float radius, float width, float depth, int teeth, int marks, ResourceLocation tex, int argb) {
            float step = 360f / teeth;
            float seg = (float) (2 * Math.PI * radius / teeth) * 1.06f;
            for (int k = 0; k < teeth; k++) {
                push(0, 0, 0).roll(k * step);
                box(0, radius, 0, seg, width, depth, tex, argb);
                if (k % 2 == 0) {
                    box(0, radius + width * 0.85f, 0, seg * 0.45f, width * 0.7f, depth * 0.8f, tex, argb);
                }
                pop();
            }
            for (int k = 0; k < marks; k++) {
                push(0, 0, 0).roll(k * 360f / marks);
                box(0, radius - width * 0.9f, 0, width * 0.3f, width * 0.9f, depth * 0.6f, tex, argb);
                pop();
            }
        }

        /** Tube vertical (axe Y, de 0 à {@code height}) à {@code sides} pans. */
        public void tube(float radius, float height, int sides, ResourceLocation tex, int argb) {
            float width = (float) (2 * radius * Math.tan(Math.PI / sides)) * 1.02f;
            for (int k = 0; k < sides; k++) {
                push(0, 0, 0).yaw(k * 360f / sides);
                box(0, height / 2, radius, width, height, 0.01f, tex, argb);
                pop();
            }
        }

        /** Pavé centré en {@code (cx, cy, cz)}, texture d'un bloc vanilla, ombrage des faces cuit dans la couleur. */
        public void box(float cx, float cy, float cz, float sx, float sy, float sz, ResourceLocation tex, int argb) {
            TextureAtlasSprite s = atlasSprite(tex);
            PoseStack.Pose p = pose.last();
            float x0 = cx - sx / 2;
            float x1 = cx + sx / 2;
            float y0 = cy - sy / 2;
            float y1 = cy + sy / 2;
            float z0 = cz - sz / 2;
            float z1 = cz + sz / 2;
            float u0 = s.getU0();
            float u1 = s.getU1();
            float v0 = s.getV0();
            float v1 = s.getV1();
            face(p, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, u0, v0, u1, v1, argb, 1f);
            face(p, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, u0, v0, u1, v1, argb, 0.5f);
            face(p, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1, u0, v0, u1, v1, argb, 0.8f);
            face(p, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1, u0, v0, u1, v1, argb, 0.8f);
            face(p, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0, u0, v0, u1, v1, argb, 0.65f);
            face(p, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0, u0, v0, u1, v1, argb, 0.65f);
        }

        private void face(PoseStack.Pose p, float ax, float ay, float az, float bx, float by, float bz, float cx,
                          float cy, float cz, float dx, float dy, float dz, float nx, float ny, float nz, float u0,
                          float v0, float u1, float v1, int argb, float shade) {
            int r = Math.round((argb >> 16 & 255) * shade);
            int g = Math.round((argb >> 8 & 255) * shade);
            int b = Math.round((argb & 255) * shade);
            int a = argb >>> 24;
            vertex(p, ax, ay, az, u0, v0, nx, ny, nz, r, g, b, a);
            vertex(p, bx, by, bz, u0, v1, nx, ny, nz, r, g, b, a);
            vertex(p, cx, cy, cz, u1, v1, nx, ny, nz, r, g, b, a);
            vertex(p, dx, dy, dz, u1, v0, nx, ny, nz, r, g, b, a);
        }

        private void vertex(PoseStack.Pose p, float x, float y, float z, float u, float v, float nx, float ny,
                            float nz, int r, int g, int b, int a) {
            bb.addVertex(p, x, y, z).setColor(r, g, b, a).setUv(u, v).setLight(light).setNormal(p, nx, ny, nz);
        }
    }
}
