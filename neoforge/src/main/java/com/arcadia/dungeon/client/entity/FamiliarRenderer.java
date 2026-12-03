package com.arcadia.dungeon.client.entity;

import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.entity.FamiliarEntity;
import com.arcadia.dungeon.entity.ModEntities;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Rendu du familier du Chasseur : modèle généré, passe émissive corail (cœur, yeux, rainure du dos), chute maison à
 * la place de la bascule vanilla. Client seulement.
 */
public final class FamiliarRenderer extends MobRenderer<FamiliarEntity, FamiliarModel> {

    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ArcadiaDungeon.id("hunter_familiar"), "main");
    private static final String ID = "hunter_familiar";
    private ResourceLocation texture;
    /** Compteur du modèle vu à la dernière cuisson. */
    private int seen;
    /** Teinte de la passe émissive (corail). */
    private static final int TINT = 0xFF7A6B;

    private FamiliarRenderer(EntityRendererProvider.Context context) {
        super(context, new FamiliarModel(ModelLibrary.bake("hunter_familiar")), 0.45F);
        this.seen = ModelLibrary.generation(ID);
        this.texture = ModelLibrary.texture(ID);
        addLayer(new Glow(this));
    }

    /** Modèle publié, retiré ou en aperçu depuis la dernière image : ce rendu seul recuit le sien. */
    private void refresh() {
        int now = ModelLibrary.generation(ID);
        if (now != this.seen) {
            this.seen = now;
            this.model = new FamiliarModel(ModelLibrary.bake(ID));
            this.texture = ModelLibrary.texture(ID);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(FamiliarEntity pet) {
        return this.texture;
    }

    @Override
    protected float getFlipDegrees(FamiliarEntity pet) {
        return 0;
    }

    @Override
    public void render(FamiliarEntity pet, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light) {
        refresh();
        this.model.glowPass(false);
        super.render(pet, yaw, partial, pose, buffers, light);
    }

    private static final class Glow extends RenderLayer<FamiliarEntity, FamiliarModel> {
        private final FamiliarRenderer owner;

        Glow(FamiliarRenderer parent) {
            super(parent);
            this.owner = parent;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, FamiliarEntity pet, float swing,
                           float amount, float partial, float age, float headYaw, float headPitch) {
            FamiliarModel model = getParentModel();
            int g = Math.round(Math.max(0, Math.min(1, model.glowLevel)) * 255);
            if (g <= 0) {
                return;
            }
            int color = 0xFF000000 | ((TINT >> 16 & 0xFF) * g / 255) << 16 | ((TINT >> 8 & 0xFF) * g / 255) << 8
                    | (TINT & 0xFF) * g / 255;
            model.glowPass(true);
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(this.owner.texture)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, color);
            model.glowPass(false);
        }
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) ->
                event.registerLayerDefinition(LAYER, FamiliarGeometry::createBodyLayer));
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) ->
                event.registerEntityRenderer(ModEntities.FAMILIAR.get(), FamiliarRenderer::new));
    }
}
