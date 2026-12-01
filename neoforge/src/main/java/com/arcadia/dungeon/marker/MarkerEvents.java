package com.arcadia.dungeon.marker;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Interactions autorisées explicitement en donjon (mode aventure) : le clic sur un levier marqué
 * actionne toujours le levier, jamais l'objet tenu, même si un autre écouteur l'a refusé.
 */
public final class MarkerEvents {

    private MarkerEvents() {}

    public static void register(IEventBus bus, MarkerService service) {
        bus.addListener(EventPriority.LOWEST, true, PlayerInteractEvent.RightClickBlock.class, event -> {
            if (event.getLevel().isClientSide() || !(event.getEntity() instanceof ServerPlayer player)
                    || !service.allowsLever(player, event.getPos())) {
                return;
            }
            if (event.isCanceled()) {
                // Seul cas où le mod lève l'annulation d'un autre (levier marqué de la partie du joueur).
                com.arcadia.dungeon.ArcadiaDungeon.LOGGER.debug("Levier de donjon actionné malgré une annulation : {}",
                        event.getPos());
            }
            event.setCanceled(false);
            event.setUseBlock(TriState.TRUE);
            event.setUseItem(TriState.FALSE);
        });
    }
}
