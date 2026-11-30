package com.arcadia.dungeon.gear;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Branchement du butin : ennemis vaincus, coffres ouverts ; rien gardé d'un serveur à l'autre en mémoire. */
public final class GearEvents {

    private GearEvents() {}

    public static void register(IEventBus bus, LootService loot) {
        bus.addListener(EventPriority.LOWEST, (LivingDeathEvent event) -> {
            if (!event.isCanceled() && !event.getEntity().level().isClientSide()) {
                loot.onKill(event.getEntity(), event.getSource());
            }
        });
        // Le coffre s'ouvre comme d'habitude ; le butin d'équipement s'y ajoute à la première ouverture.
        bus.addListener(EventPriority.LOWEST, (PlayerInteractEvent.RightClickBlock event) -> {
            if (!event.isCanceled() && !event.getLevel().isClientSide()
                    && event.getEntity() instanceof ServerPlayer player) {
                loot.onChest(player, event.getPos());
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> loot.forget(event.getEntity().getUUID()));
        bus.addListener((ServerStoppedEvent event) -> loot.clear());
    }
}
