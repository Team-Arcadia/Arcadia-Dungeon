package com.arcadia.dungeon.client;

import com.arcadia.dungeon.item.ModItems;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

/** Propriétés de modèle des objets du mod : le rempart change de pose quand il bloque. */
final class ItemModels {

    private ItemModels() {}

    static void register(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() ->
                ItemProperties.register(ModItems.GUARDIAN_BULWARK.get(), ResourceLocation.withDefaultNamespace("blocking"),
                        (stack, level, entity, seed) ->
                                entity != null && entity.isUsingItem() && entity.getUseItem() == stack ? 1.0F : 0.0F)));
    }
}
