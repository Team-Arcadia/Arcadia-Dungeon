package com.arcadia.dungeon.combat;

import com.arcadia.dungeon.perf.Probe;
import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.UUID;

/**
 * Règles du jeu appliquées aux mobs des parties : ils ne visent que leur partie, ne se convertissent
 * pas, ne passent pas de portail, et les restes d'anciennes parties sont retirés.
 */
public final class CombatEvents {

    private CombatEvents() {}

    public static void register(IEventBus bus, CombatTracker tracker) {
        bus.addListener(LivingChangeTargetEvent.class, Probe.timed(Probe.Site.COMBAT_EVENT, event -> {
            if (!tracker.allowsTarget(event.getEntity(), event.getNewAboutToBeSetTarget())) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(LivingConversionEvent.Pre.class, Probe.timed(Probe.Site.COMBAT_EVENT, event -> {
            if (MobSpawner.tokenOf(event.getEntity()) != null) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(EntityTravelToDimensionEvent.class, Probe.timed(Probe.Site.COMBAT_EVENT, event -> {
            if (MobSpawner.tokenOf(event.getEntity()) != null) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(LivingIncomingDamageEvent.class, Probe.timed(Probe.Site.COMBAT_EVENT, event -> {
            // Introduction mise en scène d'un boss : les joueurs de la partie ne prennent aucun dégât.
            if (event.getEntity() instanceof ServerPlayer player && tracker.shielded(player)
                    && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
                event.setCanceled(true);
            }
        }));
        bus.addListener(EntityJoinLevelEvent.class, Probe.timed(Probe.Site.COMBAT_EVENT, event -> onJoin(tracker, event)));
        bus.addListener(ServerTickEvent.Post.class, Probe.timed(Probe.Site.COMBAT_LEFTOVERS, event -> tracker.tickLeftovers()));
        bus.addListener(ServerTickEvent.Post.class, event -> BossBindings.tick());
        bus.addListener((ServerStoppedEvent event) -> tracker.clear());
        bus.addListener((ServerStoppedEvent event) -> BossBindings.clear());
        ArcadiaDungeon.LOGGER.debug("Événements du combat branchés");
    }

    /**
     * Un mob d'une partie qui n'existe plus. Chargé depuis le disque, son arrivée n'est jamais annulée
     * (le chunk serait corrompu) : il est retiré au tick suivant.
     */
    static void onJoin(CombatTracker tracker, EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        Entity entity = event.getEntity();
        UUID token = MobSpawner.tokenOf(entity);
        if (token == null || tracker.isActive(token)) {
            return;
        }
        if (event.loadedFromDisk()) {
            tracker.discardLater(entity);
        } else {
            event.setCanceled(true);
        }
    }
}
