package com.arcadia.dungeon.run;

import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Branche les parties sur les événements du jeu : mort, connexion, démarrage et arrêt, et la
 * protection des joueurs en donjon (ni casse, ni pose, ni jet d'objets, ni téléportation ou
 * changement de dimension hors du mod).
 */
public final class RunEvents {

    private RunEvents() {}

    public static void register(IEventBus bus, RunManager manager) {
        // Au plus tôt : aucun autre mod ne doit traiter une mort qui n'aura pas lieu.
        bus.addListener(EventPriority.HIGHEST, LivingDeathEvent.class, Probe.timed(Probe.Site.RUN_EVENT, event -> {
            if (event.getEntity() instanceof ServerPlayer player && manager.onDeath(player)) {
                event.setCanceled(true);
            }
        }));
        // Filet face aux mods de tombe ou de réanimation passés avant nous sur la mort : un joueur en partie ne lâche
        // ni objet (kit de classe, pièces de donjon) ni expérience hors de l'instance.
        bus.addListener(EventPriority.HIGHEST, (LivingDropsEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player && manager.isInside(player)) {
                event.getDrops().clear();
                event.setCanceled(true);
            }
        });
        bus.addListener(EventPriority.HIGHEST, (LivingExperienceDropEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player && manager.isInside(player)) {
                event.setCanceled(true);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                manager.onLogin(player);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                manager.onLogout(player);
            }
        });
        bus.addListener((ServerStartedEvent event) -> manager.onServerStarted(event.getServer()));
        bus.addListener((ServerStoppedEvent event) -> manager.onServerStopped());

        bus.addListener(BlockEvent.BreakEvent.class, Probe.timed(Probe.Site.RUN_EVENT, event -> {
            if (event.getPlayer() instanceof ServerPlayer player && manager.isInside(player)) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(BlockEvent.EntityPlaceEvent.class, Probe.timed(Probe.Site.RUN_EVENT, event -> {
            if (event.getEntity() instanceof ServerPlayer player && manager.isInside(player)) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(ItemTossEvent.class, Probe.timed(Probe.Site.RUN_EVENT, event -> {
            if (event.getPlayer() instanceof ServerPlayer player && manager.isInside(player)) {
                // L'objet a déjà quitté l'inventaire : il y revient.
                ItemStack stack = event.getEntity().getItem().copy();
                if (player.getInventory().add(stack) && stack.isEmpty()) {
                    event.setCanceled(true);
                    player.inventoryMenu.broadcastChanges();
                } else {
                    event.getEntity().setItem(stack);
                }
            }
        }));
        bus.addListener(CommandEvent.class, Probe.timed(Probe.Site.RUN_EVENT, event -> {
            ServerPlayer player = event.getParseResults().getContext().getSource().getPlayer();
            if (player == null || !manager.isInside(player)) {
                return;
            }
            String command = event.getParseResults().getReader().getString();
            RunInstance run = manager.runOf(player.getUUID()).orElse(null);
            if (run != null && com.arcadia.dungeon.server.CommandPolicy.refused(run.definition(), command,
                    event.getParseResults().getContext().getSource())) {
                event.setCanceled(true);
                player.sendSystemMessage(RunManager.message("command_blocked"));
            }
        }));
        bus.addListener(EntityTravelToDimensionEvent.class, Probe.timed(Probe.Site.RUN_EVENT, event -> {
            if (event.getEntity() instanceof ServerPlayer player && manager.isInside(player)
                    && !manager.isTravelling()) {
                event.setCanceled(true);
            }
        }));
        ArcadiaDungeon.LOGGER.debug("Événements des parties branchés");
    }
}
