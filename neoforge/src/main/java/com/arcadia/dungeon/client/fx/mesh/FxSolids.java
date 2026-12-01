package com.arcadia.dungeon.client.fx.mesh;

import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;

import java.util.LinkedHashMap;

/**
 * Géométrie pleine des sorts d'essai (chaînes, pistons, engrenages, mâchoires, boulons) : modèles de blocs vanilla
 * et pavés texturés d'une texture de bloc vanilla, dessinés après les entités dans des tampons à part (rien
 * d'alloué par image). Repère courant : {@link #push}, rotations, {@link #pop}.
 */
public final class FxSolids {

    public static final ResourceLocation IRON = ResourceLocation.withDefaultNamespace("block/iron_block");
    public static final ResourceLocation COPPER = ResourceLocation.withDefaultNamespace("block/cut_copper");
    public static final ResourceLocation BRASS = ResourceLocation.withDefaultNamespace("block/gold_block");
    public static final ResourceLocation DARK = ResourceLocation.withDefaultNamespace("block/anvil");

    /** Lumière nulle (creux sombres). */
    public static final int DARK_LIGHT = 0;
    private static final int SPELL_LIGHT = 11;
    private static final float DEG = (float) (Math.PI / 180);
    private static final Quaternionf Q = new Quaternionf();
    private static final BlockPos.MutableBlockPos POS = new BlockPos.MutableBlockPos();

    private final MultiBufferSource.BufferSource buffers;
    /** Tampons où dessiner : les nôtres, ou ceux d'un rendu d'objet ({@link #into}). */
    private MultiBufferSource out;
    /** Texture imposée ({@link #paint}) : case d'une texture de l'atlas des blocs, en fractions du sprite. */
    private TextureAtlasSprite painted;
    private float paintU0;
    private float paintV0;
    private float paintU1;
    private float paintV1;
    private PoseStack pose;
    private ClientLevel level;
    private double camX;
    private double camY;
    private double camZ;
    private int light;

    public FxSolids() {
        LinkedHashMap<RenderType, ByteBufferBuilder> fixed = new LinkedHashMap<>();
        fixed.put(Sheets.solidBlockSheet(), new ByteBufferBuilder(1 << 16));
        fixed.put(Sheets.cutoutBlockSheet(), new ByteBufferBuilder(1 << 17));
        buffers = MultiBufferSource.immediateWithBuffers(fixed, new ByteBufferBuilder(1 << 14));
        out = buffers;
    }

    public void begin(PoseStack pose, ClientLevel level, double camX, double camY, double camZ) {
        this.out = buffers;
        this.pose = pose;
        this.level = level;
        this.camX = camX;
        this.camY = camY;
        this.camZ = camZ;
    }

    public void end() {
        buffers.endBatch();
        pose = null;
        level = null;
    }

    /**
     * Dessin dans les tampons d'un autre rendu (objet en main, interface) et dans son repère : coordonnées locales,
     * rien n'est vidé ici. À refermer par {@link #release}.
     */
    public void into(PoseStack pose, MultiBufferSource target, int packedLight) {
        this.pose = pose;
        this.out = target;
        this.level = null;
        this.camX = 0;
        this.camY = 0;
        this.camZ = 0;
        this.light = packedLight;
    }

    public void release() {
        pose = null;
        out = buffers;
        painted = null;
    }

    /**
     * Dessins suivants dans la portion {@code (u0, v0)-(u1, v1)} (fractions) du sprite donné, quelle que soit la
     * texture demandée ; {@code null} : retour aux textures demandées.
     */
    public void paint(TextureAtlasSprite sprite, float u0, float v0, float u1, float v1) {
        painted = sprite;
        paintU0 = u0;
        paintV0 = v0;
        paintU1 = u1;
        paintV1 = v1;
    }

    public ClientLevel level() {
        return level;
    }

    /**
     * Lumière du monde au point donné, gardée pour les dessins suivants ; au moins {@value #SPELL_LIGHT} en lumière
     * de bloc (le métal est éclairé par la lueur du sort, lisible même dans un donjon sombre).
     */
    public void lightAt(double x, double y, double z) {
        POS.set(x, y + 0.5, z);
        int world = LevelRenderer.getLightColor(level, POS);
        light = LightTexture.pack(Math.max(LightTexture.block(world), SPELL_LIGHT), LightTexture.sky(world));
    }

    /** Pleine lumière (métal chauffé, pièces qui brillent). */
    public int glow() {
        return LightTexture.FULL_BRIGHT;
    }

    public int light() {
        return light;
    }

    // ---------------------------------------------------------------- repère

    /** Nouveau repère au point du monde donné. */
    public void push(double x, double y, double z) {
        pose.pushPose();
        pose.translate(x - camX, y - camY, z - camZ);
    }

    /** Nouveau repère relatif au repère courant. */
    public void pushLocal(float x, float y, float z) {
        pose.pushPose();
        pose.translate(x, y, z);
    }

    public void pop() {
        pose.popPose();
    }

    public void yaw(float degrees) {
        pose.mulPose(Q.rotationY(degrees * DEG));
    }

    public void pitch(float degrees) {
        pose.mulPose(Q.rotationX(degrees * DEG));
    }

    public void roll(float degrees) {
        pose.mulPose(Q.rotationZ(degrees * DEG));
    }

    public void scale(float x, float y, float z) {
        pose.scale(x, y, z);
    }

    /** Tourne le repère pour que son axe +Y suive la direction donnée. */
    public void alignY(float dx, float dy, float dz) {
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len > 1e-5f) {
            pose.mulPose(Q.rotationTo(0, 1, 0, dx / len, dy / len, dz / len));
        }
    }

    // ---------------------------------------------------------------- dessins

    /** Modèle d'un bloc vanilla, base centrée sur l'origine du repère (bloc de -0,5 à 0,5 en X et Z, 0 à 1 en Y). */
    public void block(BlockState state, int packedLight) {
        pose.pushPose();
        pose.translate(-0.5f, 0, -0.5f);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers, packedLight,
                OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    /**
     * Maillon de chaîne vanilla tendu du point {@code a} au point {@code b} (monde), épaisseur relative
     * {@code thick}, tourné de {@code roll} degrés autour de son axe.
     */
    public void chainLink(BlockState chain, double ax, double ay, double az, double bx, double by, double bz,
                          float thick, float roll, int packedLight) {
        float dx = (float) (bx - ax);
        float dy = (float) (by - ay);
        float dz = (float) (bz - az);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-3f) {
            return;
        }
        push(ax, ay, az);
        alignY(dx, dy, dz);
        yaw(roll);
        scale(thick, len, thick);
        block(chain, packedLight);
        pop();
    }

    /**
     * Maillon de chaîne en maillage (boucle de quatre barres d'une texture de bloc) tendu de {@code a} à {@code b}
     * (monde), largeur {@code width}, tourné de {@code roll} degrés autour de son axe (alterner 0 et 90).
     */
    public void link(double ax, double ay, double az, double bx, double by, double bz, float width, float roll,
                     ResourceLocation texture, int argb, int packedLight) {
        float dx = (float) (bx - ax);
        float dy = (float) (by - ay);
        float dz = (float) (bz - az);
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-3f) {
            return;
        }
        push(ax, ay, az);
        alignY(dx, dy, dz);
        yaw(roll);
        float bar = width * 0.24f;
        float half = width / 2 - bar / 2;
        float over = len * 1.18f;
        box(-half, len / 2, 0, bar, over, bar, texture, argb, packedLight);
        box(half, len / 2, 0, bar, over, bar, texture, argb, packedLight);
        box(0, len / 2 - over / 2 + bar / 2, 0, width, bar, bar, texture, argb, packedLight);
        box(0, len / 2 + over / 2 - bar / 2, 0, width, bar, bar, texture, argb, packedLight);
        pop();
    }

    /**
     * Engrenage en maillage dans le plan XY du repère courant : moyeu, jante en {@code teeth} segments et autant de
     * dents, rayon {@code radius}, épaisseur {@code depth}, tourné de {@code spin} degrés.
     */
    public void gear(float radius, float depth, int teeth, float spin, ResourceLocation texture, int argb,
                     int packedLight) {
        pose.pushPose();
        roll(spin);
        float step = 360f / teeth;
        float seg = (float) (2 * Math.PI * radius / teeth) * 1.08f;
        float rim = radius * 0.16f;
        for (int k = 0; k < teeth; k++) {
            pose.pushPose();
            roll(k * step);
            box(0, radius - rim / 2, 0, seg, rim, depth, texture, argb, packedLight);
            box(0, radius + rim * 0.55f, 0, seg * 0.45f, rim * 1.1f, depth * 0.9f, texture, argb, packedLight);
            if (k % (teeth / 4) == 0) {
                box(0, radius * 0.45f, 0, rim * 0.7f, radius * 0.8f, depth * 0.7f, texture, argb, packedLight);
            }
            pose.popPose();
        }
        box(0, 0, 0, radius * 0.4f, radius * 0.4f, depth * 1.3f, texture, argb, packedLight);
        pose.popPose();
    }

    /**
     * Couronne dentée sans moyeu ni rayons (anneau d'engrenage qui peut entourer quelque chose), dans le plan XY du
     * repère courant : jante en {@code teeth} segments et autant de dents tournées vers l'extérieur.
     */
    public void rim(float radius, float depth, int teeth, float spin, ResourceLocation texture, int argb,
                    int packedLight) {
        pose.pushPose();
        roll(spin);
        float step = 360f / teeth;
        float seg = (float) (2 * Math.PI * radius / teeth) * 1.08f;
        float rim = Mth.clamp(radius * 0.04f, 0.02f, 0.06f);
        for (int k = 0; k < teeth; k++) {
            pose.pushPose();
            roll(k * step);
            box(0, radius - rim / 2, 0, seg, rim, depth, texture, argb, packedLight);
            box(0, radius + rim * 0.6f, 0, seg * 0.42f, rim * 1.2f, depth * 0.85f, texture, argb, packedLight);
            pose.popPose();
        }
        pose.popPose();
    }

    /** Pavé centré en {@code (cx, cy, cz)} du repère, d'une texture de bloc vanilla teintée {@code argb}. */
    public void box(float cx, float cy, float cz, float sx, float sy, float sz, ResourceLocation texture, int argb,
                    int packedLight) {
        TextureAtlasSprite sprite = painted != null ? painted
                : Minecraft.getInstance().getModelManager().getAtlas(InventoryMenu.BLOCK_ATLAS).getSprite(texture);
        VertexConsumer vc = out.getBuffer(Sheets.cutoutBlockSheet());
        PoseStack.Pose p = pose.last();
        float x0 = cx - sx / 2;
        float x1 = cx + sx / 2;
        float y0 = cy - sy / 2;
        float y1 = cy + sy / 2;
        float z0 = cz - sz / 2;
        float z1 = cz + sz / 2;
        float u0 = painted != null ? sprite.getU(paintU0) : sprite.getU0();
        float u1 = painted != null ? sprite.getU(paintU1) : sprite.getU1();
        float v0 = painted != null ? sprite.getV(paintV0) : sprite.getV0();
        float v1 = painted != null ? sprite.getV(paintV1) : sprite.getV1();
        int a = argb >>> 24;
        int r = argb >> 16 & 255;
        int g = argb >> 8 & 255;
        int b = argb & 255;
        // dessus, dessous
        face(vc, p, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, 0, 1, 0, u0, v0, u1, v1, r, g, b, a, packedLight);
        face(vc, p, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1, 0, -1, 0, u0, v0, u1, v1, r, g, b, a, packedLight);
        // nord, sud
        face(vc, p, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0, 0, 0, -1, u0, v0, u1, v1, r, g, b, a, packedLight);
        face(vc, p, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1, 0, 0, 1, u0, v0, u1, v1, r, g, b, a, packedLight);
        // ouest, est
        face(vc, p, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1, -1, 0, 0, u0, v0, u1, v1, r, g, b, a, packedLight);
        face(vc, p, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0, 1, 0, 0, u0, v0, u1, v1, r, g, b, a, packedLight);
    }

    private static void face(VertexConsumer vc, PoseStack.Pose p, float ax, float ay, float az, float bx, float by,
                             float bz, float cx, float cy, float cz, float dx, float dy, float dz, float nx, float ny,
                             float nz, float u0, float v0, float u1, float v1, int r, int g, int b, int a, int light) {
        vertex(vc, p, ax, ay, az, u0, v0, nx, ny, nz, r, g, b, a, light);
        vertex(vc, p, bx, by, bz, u0, v1, nx, ny, nz, r, g, b, a, light);
        vertex(vc, p, cx, cy, cz, u1, v1, nx, ny, nz, r, g, b, a, light);
        vertex(vc, p, dx, dy, dz, u1, v0, nx, ny, nz, r, g, b, a, light);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, float x, float y, float z, float u, float v,
                               float nx, float ny, float nz, int r, int g, int b, int a, int light) {
        vc.addVertex(p, x, y, z).setColor(r, g, b, a).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(p, nx, ny, nz);
    }
}
