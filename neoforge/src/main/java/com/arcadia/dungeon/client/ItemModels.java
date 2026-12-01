package com.arcadia.dungeon.client;

import com.arcadia.dungeon.ArcadiaDungeon;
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
            // Couronnes d'engrenages du sceptre : une image tous les 4 ticks, chaque tick pendant la charge.
            ItemProperties.register(ModItems.MIST_SCEPTER.get(), ArcadiaDungeon.id("spin"),
                    (stack, level, entity, seed) -> {
                        if (entity == null) {
                            return 0.0F;
                        }
                        boolean charging = entity.isUsingItem() && entity.getUseItem() == stack;
                        int frame = charging ? entity.tickCount : entity.tickCount / 4;
                        return (frame & 3) / 4.0F;
                    });
            // Allure du sceptre (0 ancien, 0,5 lanterne, 1 clé) : les deux nouvelles sont dessinées par le code.
            ItemProperties.register(ModItems.MIST_SCEPTER.get(), ArcadiaDungeon.id("style"),
                    (stack, level, entity, seed) -> com.arcadia.dungeon.item.ScepterStyle.of(stack).ordinal() / 2.0F);
            // Geste du sceptre en 3e personne : objet vanilla masqué, le sceptre est dessiné par le geste.
            ItemProperties.register(ModItems.MIST_SCEPTER.get(), ArcadiaDungeon.id("gesture"),
                    (stack, level, entity, seed) ->
                            com.arcadia.dungeon.client.mist.MistScepterRender.gestureProperty(stack, entity));
        }));
    }
}
