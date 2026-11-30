package com.arcadia.dungeon.client.entity.npc;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.entity.ModEntities;
import com.arcadia.dungeon.sanctuary.SanctuaryNpc;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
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

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Rendu des personnages du lieu central : modèle généré éclairé par le monde, passe émissive des os lumineux (astrolabe,
 * sceaux, lanterne), nom au-dessus de la tête à courte distance. Client seulement.
 */
public final class NpcRenderer extends MobRenderer<SanctuaryNpc, NpcModel> {

    /** Le nom ne s'affiche qu'à cette distance au plus, en blocs. */
    private static final double NAME_RANGE = 12;

    private final ResourceLocation texture;

    private NpcRenderer(EntityRendererProvider.Context context, String id, String[] names, boolean[] glow,
                        Function<ModelPart, ModelPart[]> parts, NpcRole role, float shadow) {
        super(context, model(context.bakeLayer(layer(id)), names, glow, parts, role), shadow);
        this.texture = ArcadiaDungeon.id("textures/entity/" + id + ".png");
        addLayer(new GlowLayer(this, RenderType.eyes(this.texture)));
    }

    private static NpcModel model(ModelPart root, String[] names, boolean[] glow, Function<ModelPart, ModelPart[]> parts,
                                  NpcRole role) {
        return new NpcModel(root, names, glow, parts.apply(root), role);
    }

    @Override
    public ResourceLocation getTextureLocation(SanctuaryNpc npc) {
        return texture;
    }

    @Override
    protected boolean shouldShowName(SanctuaryNpc npc) {
        Minecraft minecraft = Minecraft.getInstance();
        return Minecraft.renderNames() && minecraft.player != null
                && minecraft.player.distanceToSqr(npc) <= NAME_RANGE * NAME_RANGE;
    }

    @Override
    public void render(SanctuaryNpc npc, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        model.glowPass(false);
        super.render(npc, yaw, partial, pose, buffers, light);
    }

    /** Os lumineux en pleine lumière, à l'éclat calculé par la pose. */
    private static final class GlowLayer extends RenderLayer<SanctuaryNpc, NpcModel> {
        private final RenderType type;

        GlowLayer(RenderLayerParent<SanctuaryNpc, NpcModel> parent, RenderType type) {
            super(parent);
            this.type = type;
        }

        @Override
        public void render(PoseStack pose, MultiBufferSource buffers, int light, SanctuaryNpc npc, float swing,
                           float amount, float partial, float age, float headYaw, float headPitch) {
            NpcModel model = getParentModel();
            int g = Math.round(Math.min(1F, model.glowLevel) * 255);
            if (g <= 0) {
                return;
            }
            model.glowPass(true);
            model.renderToBuffer(pose, buffers.getBuffer(type), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    0xFF000000 | g << 16 | g << 8 | g);
            model.glowPass(false);
        }
    }

    // ---------------------------------------------------------------- enregistrement

    private static ModelLayerLocation layer(String id) {
        return new ModelLayerLocation(ArcadiaDungeon.id(id), "main");
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterLayerDefinitions event) -> {
            layerOf(event, "dungeon_master", DungeonMasterGeometry::createBodyLayer);
            layerOf(event, "class_master", ClassMasterGeometry::createBodyLayer);
            layerOf(event, "merchant", MerchantGeometry::createBodyLayer);
        });
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerEntityRenderer(ModEntities.DUNGEON_MASTER.get(), context -> new NpcRenderer(context,
                    "dungeon_master", DungeonMasterGeometry.NAMES, DungeonMasterGeometry.GLOW,
                    DungeonMasterGeometry::parts, NpcRole.DUNGEON_MASTER, 0.5F));
            event.registerEntityRenderer(ModEntities.CLASS_MASTER.get(), context -> new NpcRenderer(context,
                    "class_master", ClassMasterGeometry.NAMES, ClassMasterGeometry.GLOW, ClassMasterGeometry::parts,
                    NpcRole.CLASS_MASTER, 0.5F));
            event.registerEntityRenderer(ModEntities.MERCHANT.get(), context -> new NpcRenderer(context, "merchant",
                    MerchantGeometry.NAMES, MerchantGeometry.GLOW, MerchantGeometry::parts, NpcRole.MERCHANT, 0.6F));
        });
    }

    private static void layerOf(EntityRenderersEvent.RegisterLayerDefinitions event, String id,
                                Supplier<LayerDefinition> layer) {
        event.registerLayerDefinition(layer(id), layer);
    }
}
