package com.arcadia.dungeon.client.fx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

/**
 * Quads texturés hors du lot de l'atlas : motifs peints et images des effets en données (chaque motif a sa propre
 * texture), particules des émetteurs libres ({@link FxEmitters}, atlas ou motif, mélange normal possible). Les quads
 * sont notés pendant le rendu des effets (tableaux fixes, {@value #MAX} par image au plus), puis dessinés juste après
 * le lot : d'abord ceux en mélange normal, puis les additifs, un appel par texture et par mélange. Seul un petit
 * tampon d'écriture est créé par texture et par image ; les octets sont réutilisés.
 */
final class FxMotifPass {

    static final int MAX = 1280;

    private static final ResourceLocation[] TEXTURE = new ResourceLocation[MAX];
    /** Quatre coins par quad, relatifs à la caméra : x, y, z, u, v. */
    private static final float[] CORNERS = new float[MAX * 20];
    private static final int[] COLOR = new int[MAX];
    private static final boolean[] ADDITIVE = new boolean[MAX];
    private static int count;
    private static VertexBuffer vbo;
    private static ByteBufferBuilder bytes;

    private FxMotifPass() {}

    /**
     * Note un quad de motif : centre {@code (x, y, z)} relatif à la caméra, demi-axes {@code a} et {@code b}.
     * Ignoré au-delà de {@value #MAX} quads ou si la couleur est transparente.
     */
    static void add(ResourceLocation texture, float x, float y, float z, float ax, float ay, float az, float bx,
                    float by, float bz, int argb) {
        add(texture, true, x, y, z, ax, ay, az, bx, by, bz, 0, 0, 1, 1, argb);
    }

    /**
     * Note un quad texturé : centre relatif à la caméra, demi-axes {@code a} (le long de u) et {@code b} (le long de
     * v), rectangle de texture {@code [u0, u1] × [v0, v1]}, mélange additif ou normal.
     */
    static void add(ResourceLocation texture, boolean additive, float x, float y, float z, float ax, float ay,
                    float az, float bx, float by, float bz, float u0, float v0, float u1, float v1, int argb) {
        if (texture == null || count >= MAX || (argb >>> 24) == 0) {
            return;
        }
        TEXTURE[count] = texture;
        COLOR[count] = argb;
        ADDITIVE[count] = additive;
        int o = count * 20;
        o = corner(o, x - ax - bx, y - ay - by, z - az - bz, u0, v0);
        o = corner(o, x - ax + bx, y - ay + by, z - az + bz, u0, v1);
        o = corner(o, x + ax + bx, y + ay + by, z + az + bz, u1, v1);
        corner(o, x + ax - bx, y + ay - by, z + az - bz, u1, v0);
        count++;
    }

    /**
     * Note un quad de quatre coins libres ({@code c} : x, y, z relatifs à la caméra puis u, v, pour a, b, c, d dans
     * l'ordre ; tableau de travail de l'appelant, recopié). Sert aux facettes des formes en volume.
     */
    static void corners(ResourceLocation texture, boolean additive, float[] c, int argb) {
        if (texture == null || count >= MAX || (argb >>> 24) == 0) {
            return;
        }
        TEXTURE[count] = texture;
        COLOR[count] = argb;
        ADDITIVE[count] = additive;
        System.arraycopy(c, 0, CORNERS, count * 20, 20);
        count++;
    }

    private static int corner(int o, float x, float y, float z, float u, float v) {
        CORNERS[o] = x;
        CORNERS[o + 1] = y;
        CORNERS[o + 2] = z;
        CORNERS[o + 3] = u;
        CORNERS[o + 4] = v;
        return o + 5;
    }

    static int count() {
        return count;
    }

    /** Dessine les quads notés puis les oublie ; règle et rend son propre état de rendu. */
    static void flush(Matrix4f view, Matrix4f projection) {
        if (count == 0) {
            return;
        }
        ShaderInstance shader = GameRenderer.getPositionTexColorShader();
        if (shader == null) {
            count = 0;
            return;
        }
        if (vbo == null) {
            vbo = new VertexBuffer(VertexBuffer.Usage.DYNAMIC);
            bytes = new ByteBufferBuilder(VertexFormat.Mode.QUADS.primitiveLength * 4 * 24);
        }
        RenderSystem.enableBlend();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        boolean biased = FxCompat.beginDepthBias();
        // Mélange normal d'abord (fumées, objets), additif ensuite (lumière par-dessus).
        for (int pass = 0; pass < 2; pass++) {
            boolean additive = pass == 1;
            if (additive) {
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            } else {
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA,
                        GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
            }
            // Un appel par texture : les quads d'un même motif (exemplaires, effets, particules) vont ensemble.
            for (int i = 0; i < count; i++) {
                ResourceLocation texture = TEXTURE[i];
                if (texture == null || ADDITIVE[i] != additive) {
                    continue;
                }
                BufferBuilder buffer = new BufferBuilder(bytes, VertexFormat.Mode.QUADS,
                        DefaultVertexFormat.POSITION_TEX_COLOR);
                for (int j = i; j < count; j++) {
                    if (TEXTURE[j] != texture || ADDITIVE[j] != additive) {
                        continue;
                    }
                    TEXTURE[j] = null;
                    int o = j * 20;
                    for (int c = 0; c < 4; c++, o += 5) {
                        buffer.addVertex(CORNERS[o], CORNERS[o + 1], CORNERS[o + 2])
                                .setUv(CORNERS[o + 3], CORNERS[o + 4]).setColor(COLOR[j]);
                    }
                }
                MeshData mesh = buffer.build();
                if (mesh == null) {
                    continue;
                }
                RenderSystem.setShaderTexture(0, texture);
                vbo.bind();
                vbo.upload(mesh);
                vbo.drawWithShader(view, projection, shader);
            }
        }
        count = 0;
        FxCompat.endDepthBias(biased);
        VertexBuffer.unbind();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    static void clear() {
        for (int i = 0; i < count; i++) {
            TEXTURE[i] = null;
        }
        count = 0;
    }
}
