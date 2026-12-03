package com.arcadia.dungeon.client.entity.npc;

import com.arcadia.dungeon.client.model.ModelLibrary;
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

    private ResourceLocation texture;
    private final String id;
    private final NpcRole role;
    /** Compteur du modèle vu à la dernière cuisson. */
    private int seen;

    private NpcRenderer(EntityRendererProvider.Context context, String id, String[] names, boolean[] glow,
                        Function<ModelPart, ModelPart[]> parts, NpcRole role, float shadow) {
        super(context, model(id, ModelLibrary.bake(id), role), shadow);
        this.id = id;
        this.role = role;
        this.seen = ModelLibrary.generation(id);
        this.texture = ModelLibrary.texture(id);
        addLayer(new GlowLayer(this));
    }

    /** Modèle publié, retiré ou en aperçu depuis la dernière image : ce rendu seul recuit le sien. */
    private void refresh() {
        int now = ModelLibrary.generation(id);
        if (now != seen) {
            seen = now;
            own = model(id, ModelLibrary.bake(id), role);
            ownTexture = ModelLibrary.texture(id);
            model = own;
            texture = ownTexture;
        }
    }

    private static NpcModel model(String id, ModelLibrary.Baked baked, NpcRole role) {
        return new NpcModel(id, baked.root(), baked.names(), baked.glow(), baked.parts(), role);
    }

    /** Modèle et texture d'origine du rôle. */
    private NpcModel own;
    private ResourceLocation ownTexture;
    /** Modèles portés gardés cuits par rôle au plus : au-delà, le moins récemment dessiné est recuit à la demande. */
    private static final int WORN_KEPT = 8;

    /** Modèle de l'Atelier porté, cuit une fois ({@code model} nul : impossible à cuire, le rendu garde l'origine). */
    private record Worn(NpcModel model, ResourceLocation texture, int seen) {}

    /**
     * Modèles de l'Atelier portés (allure réglée par le staff, mannequins), cuits à la demande et gardés par
     * identifiant : deux personnages du même rôle habillés de deux modèles ne se recuisent pas l'un l'autre à chaque
     * image. Borné à {@value #WORN_KEPT} modèles, le moins récemment dessiné sort.
     */
    private final java.util.LinkedHashMap<String, Worn> worn = new java.util.LinkedHashMap<>(8, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<String, Worn> eldest) {
            return size() > WORN_KEPT;
        }
    };

    /** Modèle porté par ce personnage : le sien, ou celui de son allure ; absent ou impossible à cuire : l'origine. */
    private void wear(SanctuaryNpc npc) {
        String wear = npc.modelId();
        if (own == null) {
            own = model;
            ownTexture = texture;
        }
        if (wear.isEmpty() || wear.equals(id)) {
            model = own;
            texture = ownTexture;
            return;
        }
        int now = ModelLibrary.generation(wear) * 31 + seen;
        Worn kept = worn.get(wear);
        if (kept == null || kept.seen() != now) {
            ModelLibrary.Baked baked = ModelLibrary.bakeAs(id, wear);
            kept = new Worn(baked == null ? null : model(wear, baked, role), baked == null ? null : baked.texture(),
                    now);
            worn.put(wear, kept);
        }
        model = kept.model() != null ? kept.model() : own;
        texture = kept.model() != null ? kept.texture() : ownTexture;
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
        refresh();
        wear(npc);
        model.glowPass(false);
        super.render(npc, yaw, partial, pose, buffers, light);
    }

    /** Os lumineux en pleine lumière, à l'éclat calculé par la pose. */
    private static final class GlowLayer extends RenderLayer<SanctuaryNpc, NpcModel> {
        private final NpcRenderer owner;

        GlowLayer(NpcRenderer parent) {
            super(parent);
            this.owner = parent;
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
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.eyes(owner.texture)), LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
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
