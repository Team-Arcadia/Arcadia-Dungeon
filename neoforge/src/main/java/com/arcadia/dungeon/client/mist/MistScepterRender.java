package com.arcadia.dungeon.client.mist;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.fx.FxAtlas;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.item.ScepterStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.ItemTransform;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Le sceptre pendant le geste. En 3e personne, une couche du rendu du joueur le dessine tenu à la main mais orienté
 * par le geste (droit vers le ciel, qui pivote, qui glisse jusqu'au sol quand on le plante) ; l'objet vanilla est
 * alors masqué par la propriété {@code arcadia_dungeon:gesture} (modèle vide). En 1re personne, dessiné par
 * {@link MistGesturePose}. Couronnes ôtées du modèle (modèle {@code mist_scepter_bare}) une fois détachées ; lueur
 * additive du cristal ; position du cristal, des couronnes et du pied gardée pour les effets du monde.
 */
public final class MistScepterRender {

    private static final ModelResourceLocation[] FULL = {
            standalone("item/mist_scepter"), standalone("item/mist_scepter_spin_1"),
            standalone("item/mist_scepter_spin_2"), standalone("item/mist_scepter_spin_3"),
    };
    private static final ModelResourceLocation BARE = standalone("item/mist_scepter_bare");
    private static final RenderType GLOW = RenderType.entityTranslucentEmissive(FxAtlas.TEXTURE);
    /** Points du modèle (repère de l'objet, après le recentrage) : cristal, couronne, engrenage, pied. */
    private static final float CRYSTAL = 19 / 16f;
    private static final float RING = 18.5f / 16f;
    private static final float GEAR = 21.6f / 16f;
    private static final float FOOT = -8 / 16f;

    private static final Quaternionf HAND = new Quaternionf();
    private static final Quaternionf FIX = new Quaternionf();
    private static final Quaternionf SPIN = new Quaternionf();
    private static final Quaternionf IDENTITY = new Quaternionf();
    private static final Vector3f UP = new Vector3f();
    private static final Vector3f V = new Vector3f();
    private static final Vector3f LEFT = new Vector3f();
    private static final Vector3f TOP = new Vector3f();
    private static final Matrix3f NORMAL = new Matrix3f();
    private static final Vector3f SCALE = new Vector3f();
    private static final Quaternionf ORIENT = new Quaternionf();
    private static final Vector3f AXIS = new Vector3f();
    private static float lift;
    /** La clé en 3e personne : l'arc tourné face à la marche (le voile vu de face par le lanceur). */
    private static final float KEY_FACE = Mth.HALF_PI;

    /** Par case de geste : cristal, couronne, engrenage, pied (x, y, z, monde). */
    static final double[] POINTS = new double[MistGesture.SLOTS * 12];
    private static final long[] STAMP = new long[MistGesture.SLOTS];
    private static long frame = 10;
    static final int TIP = 0;
    static final int CROWN = 3;
    static final int COG = 6;
    static final int BASE = 9;

    private static int rendering = -1;
    private static float renderingPartial;
    private static boolean inLevel;

    private MistScepterRender() {}

    private static ModelResourceLocation standalone(String path) {
        return ModelResourceLocation.standalone(ArcadiaDungeon.id(path));
    }

    static void register(IEventBus modBus) {
        modBus.addListener((ModelEvent.RegisterAdditional event) -> {
            for (ModelResourceLocation model : FULL) {
                event.register(model);
            }
            event.register(BARE);
        });
        modBus.addListener((EntityRenderersEvent.AddLayers event) -> {
            for (var skin : event.getSkins()) {
                if (event.getSkin(skin) instanceof PlayerRenderer renderer) {
                    renderer.addLayer(new Layer(renderer));
                }
            }
        });
        NeoForge.EVENT_BUS.addListener((RenderPlayerEvent.Pre event) -> {
            rendering = event.getEntity().getId();
            renderingPartial = event.getPartialTick();
        });
        NeoForge.EVENT_BUS.addListener((RenderPlayerEvent.Post event) -> rendering = -1);
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
                inLevel = true;
                frame++;
            } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
                inLevel = false;
            }
        });
    }

    /** Joueur en cours de rendu (3e personne), -1 hors du rendu d'un joueur. */
    static int renderingId() {
        return rendering;
    }

    static float renderingPartial() {
        return renderingPartial;
    }

    /** Propriété {@code arcadia_dungeon:gesture} : 1 quand le joueur dessiné tient le sceptre dessiné par le geste. */
    public static float gestureProperty(ItemStack stack, LivingEntity entity) {
        if (entity == null || entity.getId() != rendering || entity.getMainHandItem() != stack) {
            return 0;
        }
        int slot = MistGesture.slotOf(entity.getId());
        return slot >= 0 && MistGesture.weight(slot, renderingPartial) > 0 ? 1 : 0;
    }

    private static BakedModel model(Player player, int slot, float partial) {
        BakedModel styled = ScepterItemRenderer.whole(MistGesture.style(slot));
        if (styled != null) {
            return styled;
        }
        var manager = Minecraft.getInstance().getModelManager();
        if (MistGesture.detach(slot, partial) > 0.02f) {
            return manager.getModel(BARE);
        }
        boolean charging = MistGesture.phase(slot) == MistGesture.CHARGE;
        return manager.getModel(FULL[(charging ? player.tickCount : player.tickCount / 4) & 3]);
    }

    // ---------------------------------------------------------------- 3e personne

    private static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {

        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                           float limbSwing, float limbSwingAmount, float partial, float ageInTicks, float netHeadYaw,
                           float headPitch) {
            ItemStack stack = player.getMainHandItem();
            int slot = MistGesture.slotOf(player.getId());
            if (slot < 0 || !stack.is(ModItems.MIST_SCEPTER.get())) {
                return;
            }
            float w = MistGesture.weight(slot, partial);
            if (w <= 0) {
                return;
            }
            boolean right = player.getMainArm() == HumanoidArm.RIGHT;
            ModelPart arm = right ? getParentModel().rightArm : getParentModel().leftArm;
            BakedModel model = model(player, slot, partial);
            ItemDisplayContext context = right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                    : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
            pose.pushPose();
            getParentModel().translateToHand(right ? HumanoidArm.RIGHT : HumanoidArm.LEFT, pose);
            pose.mulPose(FIX.rotationX(-Mth.HALF_PI));
            pose.mulPose(FIX.rotationY(Mth.PI));
            pose.translate((right ? 1 : -1) / 16f, 0.125f, -0.625f);
            orient(slot, partial, arm, model.getTransforms().getTransform(context), !right, w);
            float slide = 0;
            if (MistGesture.phase(slot) == MistGesture.RELEASE && inLevel
                    && MistGesture.style(slot) != ScepterStyle.KEY) {
                // Planté : le sceptre glisse dans la main jusqu'à ce que son pied touche le sol.
                double ground = Mth.lerp(partial, player.yo, player.getY());
                double foot = footY(pose, model, context, !right) + camera().getPosition().y;
                float e = 1 - cube(1 - Mth.clamp(MistGesture.age(slot, partial) / MistGesture.IMPACT, 0, 1));
                slide = (float) -((foot - ground + 0.06) / 0.9375) * e;
            }
            applyOrient(pose, slide);
            if (inLevel) {
                remember(slot, pose, model, context, !right, false);
            }
            Minecraft.getInstance().getItemRenderer().render(stack, context, !right, pose, buffers, light,
                    OverlayTexture.NO_OVERLAY, model);
            if (inLevel && MistGesture.style(slot) == ScepterStyle.CLASSIC) {
                Camera camera = camera();
                glow(slot, partial, pose, model, context, !right, buffers, camera.getLeftVector(),
                        camera.getUpVector(), 1);
            }
            pose.popPose();
        }
    }

    /**
     * Orientation du geste dans le repère de la main : le sceptre se dresse (axe vers le ciel, penché en avant au
     * début), pivote sur lui-même et monte ; mélangée à l'orientation vanilla par {@code w}. Résultat dans
     * {@link #ORIENT}, {@link #AXIS} (axe voulu, repère de la main) et {@link #lift}.
     */
    private static void orient(int slot, float partial, ModelPart arm, ItemTransform display, boolean left, float w) {
        int phase = MistGesture.phase(slot);
        boolean release = phase == MistGesture.RELEASE;
        float p = release ? 1 : MistGesture.charge(slot, partial);
        float held = release ? 0 : MistGesture.held(slot, partial);
        float a = MistGesture.smooth(p / 0.4f);
        float b = MistGesture.smooth((p - 0.3f) / 0.7f);
        float tilt = release ? 0.06f : 0.45f * a * (1 - b) + 0.05f;
        float spin = Mth.PI * MistGesture.smooth(p) + held * 0.035f;
        float hover = held > 0 ? 0.05f * Mth.sin(held * 0.1f) * Math.min(1, held / 4) : 0;
        lift = (release ? 0 : 0.14f * b + hover) * w;
        if (MistGesture.style(slot) == ScepterStyle.KEY) {
            // La clé : tendue droit devant, tête en avant, poussée dans la serrure à la relâche (le quart de tour
            // est fait par le rendu de l'objet).
            float k = MistGesture.smooth(p / 0.55f);
            float age = release ? MistGesture.age(slot, partial) : 0;
            tilt = 0.05f + 1.0f * k;
            spin = KEY_FACE * k;
            lift = (0.12f * k + (release ? 0.16f * MistGesture.smooth(age / 2.5f) : 0) + hover * 0.5f) * w;
        }
        // Axe voulu dans le repère du modèle (y vers le bas, face vers -z), ramené dans le repère de la main.
        AXIS.set(0, -Mth.cos(tilt), -Mth.sin(tilt));
        HAND.rotationZYX(arm.zRot, arm.yRot, arm.xRot).rotateX(-Mth.HALF_PI).rotateY(Mth.PI);
        HAND.conjugate().transform(AXIS);
        Vector3f rot = display.rotation;
        float sign = left ? -1 : 1;
        FIX.rotationXYZ(rot.x() * Mth.DEG_TO_RAD, sign * rot.y() * Mth.DEG_TO_RAD, sign * rot.z() * Mth.DEG_TO_RAD);
        UP.set(0, 1, 0);
        FIX.transform(UP);
        FIX.rotationTo(UP, AXIS);
        SPIN.rotationAxis(spin, AXIS.x, AXIS.y, AXIS.z).mul(FIX);
        IDENTITY.identity().slerp(SPIN, w, ORIENT);
    }

    /** Applique l'orientation du geste ; {@code slide} : glissement le long de l'axe (unités du modèle). */
    private static void applyOrient(PoseStack pose, float slide) {
        float d = lift + slide;
        pose.translate(AXIS.x * d, AXIS.y * d, AXIS.z * d);
        pose.mulPose(ORIENT);
    }

    private static float cube(float x) {
        return x * x * x;
    }

    private static Camera camera() {
        return Minecraft.getInstance().gameRenderer.getMainCamera();
    }

    /** Hauteur (relative à la caméra) du pied du sceptre sans glissement. */
    private static double footY(PoseStack pose, BakedModel model, ItemDisplayContext context, boolean left) {
        pose.pushPose();
        applyOrient(pose, 0);
        model.applyTransform(context, pose, left);
        pose.translate(-0.5f, -0.5f, -0.5f);
        V.set(0.5f, FOOT, 0.5f);
        pose.last().pose().transformPosition(V);
        pose.popPose();
        return V.y;
    }

    /** Garde les points du sceptre (monde) pour les effets ; {@code view} : repère de la vue (1re personne). */
    private static void remember(int slot, PoseStack pose, BakedModel model, ItemDisplayContext context, boolean left,
                                 boolean view) {
        Camera camera = camera();
        pose.pushPose();
        model.applyTransform(context, pose, left);
        pose.translate(-0.5f, -0.5f, -0.5f);
        Matrix4f m = pose.last().pose();
        int o = slot * 12;
        store(m, camera, view, o + TIP, CRYSTAL);
        store(m, camera, view, o + CROWN, RING);
        store(m, camera, view, o + COG, GEAR);
        store(m, camera, view, o + BASE, FOOT);
        pose.popPose();
        STAMP[slot] = frame;
    }

    private static void store(Matrix4f m, Camera camera, boolean view, int at, float y) {
        V.set(0.5f, y, 0.5f);
        m.transformPosition(V);
        if (view) {
            camera.rotation().transform(V);
        }
        POINTS[at] = camera.getPosition().x + V.x;
        POINTS[at + 1] = camera.getPosition().y + V.y;
        POINTS[at + 2] = camera.getPosition().z + V.z;
    }

    /** Points du sceptre de la case connus (dessinés à cette image ou à la précédente). */
    static boolean known(int slot) {
        return frame - STAMP[slot] <= 1;
    }

    // ---------------------------------------------------------------- 1re personne

    static void firstPerson(Player player, ItemStack stack, int slot, float partial, boolean right, PoseStack pose,
                            MultiBufferSource buffers, int light) {
        BakedModel model = model(player, slot, partial);
        ItemDisplayContext context = right ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                : ItemDisplayContext.FIRST_PERSON_LEFT_HAND;
        remember(slot, pose, model, context, !right, true);
        Minecraft.getInstance().getItemRenderer().render(stack, context, !right, pose, buffers, light,
                OverlayTexture.NO_OVERLAY, model);
        if (MistGesture.style(slot) == ScepterStyle.CLASSIC) {
            LEFT.set(1, 0, 0);
            TOP.set(0, 1, 0);
            glow(slot, partial, pose, model, context, !right, buffers, LEFT, TOP, 1.1f);
        }
    }

    // ---------------------------------------------------------------- lueur du cristal

    /** Halo additif face à la caméra autour du cristal ; {@code left}/{@code up} : axes de l'écran dans le repère. */
    private static void glow(int slot, float partial, PoseStack pose, BakedModel model, ItemDisplayContext context,
                             boolean leftHand, MultiBufferSource buffers, Vector3f left, Vector3f up, float scale) {
        int phase = MistGesture.phase(slot);
        float p = phase == MistGesture.RELEASE ? 1 : MistGesture.charge(slot, partial);
        float held = MistGesture.held(slot, partial);
        float flash = held > 0 && held < 8 ? 1 - held / 8 : 0;
        if (phase == MistGesture.RELEASE) {
            float age = MistGesture.age(slot, partial);
            flash = age < 10 ? 1 - age / 10 : 0;
        } else if (phase == MistGesture.CANCEL) {
            p *= 1 - MistGesture.smooth(MistGesture.age(slot, partial) / 6f);
        }
        if (FxConfig.reducedFlashes()) {
            flash *= 0.3f;
        }
        float pulse = 0.85f + 0.15f * Mth.sin((Minecraft.getInstance().level.getGameTime() + partial) * 0.4f);
        float strength = Mth.clamp(p * (0.35f + 0.5f * p) * pulse + flash, 0, 1.6f);
        if (strength <= 0.01f) {
            return;
        }
        pose.pushPose();
        model.applyTransform(context, pose, leftHand);
        pose.translate(-0.5f, -0.5f, -0.5f);
        pose.translate(0.5f, CRYSTAL, 0.5f);
        PoseStack.Pose last = pose.last();
        // Axes de l'écran ramenés dans le repère courant (matrice des normales : rotation pure).
        NORMAL.set(last.normal()).transpose();
        V.set(left);
        NORMAL.transform(V);
        float lx = V.x;
        float ly = V.y;
        float lz = V.z;
        V.set(up);
        NORMAL.transform(V);
        VertexConsumer vc = buffers.getBuffer(GLOW);
        float size = (0.25f + 0.55f * p + 0.9f * flash) * scale / Math.max(0.2f, last.pose().getScale(SCALE).x);
        quad(vc, last, lx, ly, lz, V.x, V.y, V.z, size * 1.6f, 0f, 0f, 0.25f, 0.25f, strength * 0.45f, 0xDCE8FF);
        quad(vc, last, lx, ly, lz, V.x, V.y, V.z, size, 0f, 0f, 0.25f, 0.25f, strength * 0.9f, 0xEEF4FF);
        quad(vc, last, lx, ly, lz, V.x, V.y, V.z, size * 0.45f, 0.5f, 0f, 0.75f, 0.25f, strength, 0xFFFFFF);
        if (flash > 0) {
            quad(vc, last, lx, ly, lz, V.x, V.y, V.z, size * 2.2f * flash, 0.75f, 0.25f, 1f, 0.5f, flash * 0.9f,
                    0xF2F4FF);
        }
        pose.popPose();
    }


    private static void quad(VertexConsumer vc, PoseStack.Pose pose, float lx, float ly, float lz, float ux, float uy,
                             float uz, float size, float u0, float v0, float u1, float v1, float strength, int rgb) {
        float h = size / 2;
        int color = Math.round(255 * Mth.clamp(strength, 0, 1)) << 24 | (rgb & 0xFFFFFF);
        vertex(vc, pose, (-lx - ux) * h, (-ly - uy) * h, (-lz - uz) * h, u0, v1, color);
        vertex(vc, pose, (lx - ux) * h, (ly - uy) * h, (lz - uz) * h, u1, v1, color);
        vertex(vc, pose, (lx + ux) * h, (ly + uy) * h, (lz + uz) * h, u1, v0, color);
        vertex(vc, pose, (-lx + ux) * h, (-ly + uy) * h, (-lz + uz) * h, u0, v0, color);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float u, float v,
                               int color) {
        vc.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT).setNormal(pose, 0, 1, 0);
    }
}
