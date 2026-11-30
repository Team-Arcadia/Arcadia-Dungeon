package com.arcadia.dungeon.client;

import com.arcadia.dungeon.item.ModItems;
import com.arcadia.dungeon.core.fx.SkillTimelines;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/**
 * Propriétés de modèle des objets du mod : le rempart change de pose quand il bloque ; l'arc du Chasseur se tend
 * comme l'arc vanilla, pleinement tendu au seuil du tir chargé ({@link SkillTimelines#MISSILE_CHARGE}).
 */
final class ItemModels {

    private ItemModels() {}

    static void register(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            ItemProperties.register(ModItems.GUARDIAN_BULWARK.get(), ResourceLocation.withDefaultNamespace("blocking"),
                    (stack, level, entity, seed) ->
                            entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F : 0.0F);
            ItemProperties.register(ModItems.HUNTER_BOW.get(), ResourceLocation.withDefaultNamespace("pulling"),
                    (stack, level, entity, seed) ->
                            entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F : 0.0F);
            ItemProperties.register(ModItems.HUNTER_BOW.get(), ResourceLocation.withDefaultNamespace("pull"),
                    (stack, level, entity, seed) -> entity == null || entity.getUseItem() != stack ? 0.0F
                            : Math.min(1.0F, entity.getTicksUsingItem() / (float) SkillTimelines.MISSILE_CHARGE));
        }));
    }
}
