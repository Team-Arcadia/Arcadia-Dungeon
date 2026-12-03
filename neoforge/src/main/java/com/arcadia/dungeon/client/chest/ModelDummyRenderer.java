package com.arcadia.dungeon.client.chest;

import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.entity.ModelDummyEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;

/**
 * Rendu du mannequin de l'Atelier sans entité propre : un coffre de donjon de l'allure que nomme son modèle
 * ({@code chest_<allure>}), dessiné comme le bloc par {@link DungeonChestRenderer}, avec l'état de clip forcé de
 * l'entité ; l'état {@code open} sans clip joue l'ouverture codée. Modèle inconnu : rien. Client seulement.
 */
final class ModelDummyRenderer extends EntityRenderer<ModelDummyEntity> {

    private static final String CHEST = "chest_";
    private static final String OPEN = "open";
    /** Instant (âge du mannequin) où chaque mannequin a reçu l'état « open ». */
    private final java.util.Map<ModelDummyEntity, Float> opened = new java.util.WeakHashMap<>();

    ModelDummyRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(ModelDummyEntity dummy, float yaw, float partial, PoseStack pose, MultiBufferSource buffers,
                       int light) {
        String id = dummy.modelId();
        ChestStyle style = id.startsWith(CHEST) ? ChestStyle.byId(id.substring(CHEST.length())) : null;
        if (style == null) {
            return;
        }
        int lit = LightTexture.pack(Math.max(LightTexture.block(light), 10), LightTexture.sky(light));
        float time = dummy.tickCount + partial;
        // État « open » sans clip publié : l'ouverture codée du coffre joue depuis l'instant où l'état est arrivé.
        float age = -1;
        if (OPEN.equals(dummy.clipState())) {
            age = time - opened.computeIfAbsent(dummy, key -> time);
        } else {
            opened.remove(dummy);
        }
        DungeonChestRenderer.dummy(style, time, age, 180F - dummy.getYRot(), dummy.clipState(), dummy,
                dummy.level(), dummy.getX(), dummy.getY(), dummy.getZ(), pose, buffers, lit);
    }

    @Override
    public ResourceLocation getTextureLocation(ModelDummyEntity dummy) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
