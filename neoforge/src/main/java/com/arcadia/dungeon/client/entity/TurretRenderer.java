package com.arcadia.dungeon.client.entity;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.entity.TurretEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Quaternionf;

/**
 * Rendu de la tourelle : passe opaque (cuivre, acier, encre) éclairée par le monde, puis passe émissive
 * additive des os lumineux (bobines, cristal, bouche, éclat de tir) en pleine lumière. Client seulement.
 */
public final class TurretRenderer extends EntityRenderer<TurretEntity> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ArcadiaDungeon.id("turret"), "main");
    private static final ResourceLocation TEXTURE = ArcadiaDungeon.id("textures/entity/turret.png");
    private static final RenderType BODY = RenderType.entityCutoutNoCull(TEXTURE);
    private static final RenderType GLOW = RenderType.eyes(TEXTURE);

    private final TurretModel model;
    private final Quaternionf facing = new Quaternionf();

    private TurretRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.model = new TurretModel(context.bakeLayer(LAYER));
        this.shadowRadius = 0.45F;
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) ->
                event.registerLayerDefinition(LAYER, TurretGeometry::createBodyLayer));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerEntityRenderer(ModEntities.TURRET.get(), TurretRenderer::new));
    }

    @Override
    public void render(TurretEntity turret, float entityYaw, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light) {
        float body = turret.getYRot();
        this.model.pose(turret, partial, body);
        pose.pushPose();
        pose.mulPose(this.facing.rotationY((180F - body) * Mth.DEG_TO_RAD));
        pose.scale(-1F, -1F, 1F);
        pose.translate(0F, -1.501F, 0F);
        this.model.render(pose, buffers.getBuffer(BODY), light, false, 0xFFFFFFFF);
        int g = Math.round(this.model.glow * 255);
        if (g > 0) {
            this.model.render(pose, buffers.getBuffer(GLOW), LightTexture.FULL_BRIGHT, true,
                    0xFF000000 | g << 16 | g << 8 | g);
        }
        pose.popPose();
        super.render(turret, entityYaw, partial, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(TurretEntity turret) {
        return TEXTURE;
    }
}
