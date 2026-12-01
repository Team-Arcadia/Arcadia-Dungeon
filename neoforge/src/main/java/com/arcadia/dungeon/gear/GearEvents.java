package com.arcadia.dungeon.gear;

import com.arcadia.dungeon.perf.Probe;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Branchement du butin : ennemis vaincus, coffres de donjon ouverts ; rien gardé d'un serveur à l'autre en mémoire. */
public final class GearEvents {

    private GearEvents() {}

    public static void register(IEventBus bus, LootService loot, ChestLootService chests) {
        bus.addListener(EventPriority.LOWEST, LivingDeathEvent.class, Probe.timed(Probe.Site.GEAR_EVENT, event -> {
            if (!event.isCanceled() && !event.getEntity().level().isClientSide()) {
                loot.onKill(event.getEntity(), event.getSource());
            }
        }));
        // Coffre de donjon : butin par joueur gardé au coffre, écran de butin ; plus d'écran de coffre vanilla.
        bus.addListener(EventPriority.LOWEST, PlayerInteractEvent.RightClickBlock.class, Probe.timed(Probe.Site.GEAR_EVENT, event -> {
            if (!event.isCanceled() && !event.getLevel().isClientSide()
                    && event.getEntity() instanceof ServerPlayer player
                    && chests.onUse(player, event.getPos(), event.getHand())) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }));
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            loot.forget(event.getEntity().getUUID());
            chests.forget(event.getEntity().getUUID());
        });
        bus.addListener((ServerStoppedEvent event) -> {
            loot.clear();
            chests.clear();
        });
    }
}
