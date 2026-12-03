package com.arcadia.dungeon.server;

import com.arcadia.dungeon.admin.AdminService;
import com.arcadia.dungeon.editor.EditorService;
import com.arcadia.dungeon.gear.LootService;
import com.arcadia.dungeon.quest.QuestService;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.server.permission.events.PermissionGatherEvent;

/**
 * Branchement serveur public : pièces jointes des marques, nœuds de permission, protection des dimensions, reprise
 * des anciennes marques, préchargements hors du chemin des événements fréquents.
 */
public final class ServerSetup {

    private ServerSetup() {}

    public static void install(IEventBus modBus, IEventBus bus, AdminService admin, EditorService editor,
                               QuestService quests, LootService loot) {
        EntityMarks.register(modBus);
        bus.addListener(ModPermissions::gather);
        admin.mayAdmin(ModPermissions.player(ModPermissions.ADMIN));
        editor.mayEdit(ModPermissions.player(ModPermissions.EDITOR));
        com.arcadia.dungeon.mist.MistTravel.INSTANCE.useOperators(ModPermissions.player(ModPermissions.MIST));
        DimensionGuard.register(bus);
        CommandTreeSync.install(bus);
        // Avant tous les autres écouteurs d'arrivée : les anciennes marques d'un mob relu du disque deviennent des
        // pièces jointes. Premier test : un booléen ; puis la dimension, par référence.
        bus.addListener(EventPriority.HIGHEST, (EntityJoinLevelEvent event) -> {
            if (event.loadedFromDisk() && !event.getLevel().isClientSide()
                    && DimensionGuard.isOurDimension(event.getLevel().dimension())) {
                EntityMarks.migrateLegacy(event.getEntity());
            }
        });
        bus.addListener((ServerStartedEvent event) -> {
            com.arcadia.dungeon.creator.CreatorService creator = com.arcadia.dungeon.creator.CreatorSetup.service();
            if (creator != null) {
                creator.mayCreate(ModPermissions.player(ModPermissions.CREATOR));
            }
            quests.warm(event.getServer());
            loot.warm(event.getServer(), null);
        });
    }
}
