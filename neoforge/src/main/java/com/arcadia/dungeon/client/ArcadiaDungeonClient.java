package com.arcadia.dungeon.client;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.fx.FxClient;
import com.arcadia.dungeon.net.ClientSink;
import net.neoforged.fml.ModContainer;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

/** Point d'entrée client : jamais chargé sur un serveur dédié. */
@Mod(value = ArcadiaDungeon.MOD_ID, dist = Dist.CLIENT)
public final class ArcadiaDungeonClient {

    public ArcadiaDungeonClient(IEventBus modBus, ModContainer container) {
        ClientSink.set(ClientState.INSTANCE);
        FxClient.register(modBus, container);
        MusicDirector.register();
        ItemModels.register(modBus);
        com.arcadia.dungeon.client.entity.TurretRenderer.register(modBus);
        com.arcadia.dungeon.client.entity.enemy.EnemyRenderer.register(modBus);
        com.arcadia.dungeon.client.entity.FamiliarRenderer.register(modBus);
        com.arcadia.dungeon.client.entity.trap.TrapRenderer.register(modBus);
        com.arcadia.dungeon.client.trap.TrapClient.register(modBus);
        com.arcadia.dungeon.client.decor.DecorClient.register(modBus);
        com.arcadia.dungeon.client.fx.EnemyFx.register();
        com.arcadia.dungeon.client.fx.RubbleFx.register(modBus);
        com.arcadia.dungeon.client.fx.LootFx.register();
        com.arcadia.dungeon.client.chest.ChestClient.register(modBus);
        com.arcadia.dungeon.client.entity.npc.NpcRenderer.register(modBus);
        com.arcadia.dungeon.client.fx.SanctuaryFx.register();
        com.arcadia.dungeon.client.dialogue.DialogueClient.register();
        com.arcadia.dungeon.client.creator.CreatorClient.register();
        com.arcadia.dungeon.archive.ArchiveSetup.useClientSink(ClientState.INSTANCE::archiveState);
        com.arcadia.dungeon.client.fragment.FragmentClient.register();
        modBus.addListener(com.arcadia.dungeon.client.dialogue.DialogueOverlay::registerLayer);
        com.arcadia.dungeon.client.anim.PlayerPoses.register();
        com.arcadia.dungeon.client.fx.SkillFxHandlers.register(ClientState.INSTANCE::hud);
        com.arcadia.dungeon.client.fx.BossFxHandlers.register(modBus, ClientState.INSTANCE::hud);
        com.arcadia.dungeon.client.fxlab.LabClient.register(modBus);
        com.arcadia.dungeon.client.mist.MistClient.register(modBus);
        com.arcadia.dungeon.client.sanctuary.HallClient.register();
        com.arcadia.dungeon.client.mcp.McpClient.register(modBus);
        // Rechargement des ressources : les modèles par défaut gardés en mémoire sont relus, les rendus recuisent ;
        // les clips par défaut sont relus et toutes les liaisons recompilent.
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener)
                        manager -> {
                            com.arcadia.dungeon.client.model.ModelLibrary.resourcesReloaded();
                            com.arcadia.dungeon.client.anim.ClipLibrary.reload(manager);
                        }));
        modBus.addListener((RegisterKeyMappingsEvent event) -> {
            event.register(Keys.HUB);
            event.register(Keys.SKILL_1);
            event.register(Keys.SKILL_2);
            event.register(Keys.FAMILIAR);
        });
        modBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAbove(VanillaGuiLayers.HOTBAR, ArcadiaDungeon.id("run_hud"), new HudLayer()));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft minecraft = Minecraft.getInstance();
            ClientState.INSTANCE.tick();
            Keys.tick(minecraft);
            MusicDirector.tick(minecraft);
            com.arcadia.dungeon.client.model.ModelClient.tick();
        });
        if (net.neoforged.fml.ModList.get().isLoaded("arcadiabuild")) {
            // Éditeur de salles : classes absentes du jar quand le mod est compilé sans ArcadiaBuild.
            try {
                Class.forName("com.arcadia.dungeon.integration.arcadiabuild.ArcadiaBuildClient")
                        .getMethod("register").invoke(null);
            } catch (ReflectiveOperationException | LinkageError e) {
                ArcadiaDungeon.LOGGER.error("Éditeur de salles ArcadiaBuild indisponible côté client", e);
            }
        }
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            ClientState.INSTANCE.clear();
            MusicDirector.clear();
            com.arcadia.dungeon.client.model.ModelClient.clear();
            com.arcadia.dungeon.client.dialogue.DialogueClient.clear();
            com.arcadia.dungeon.client.editor.EditorClientState.clear();
        });
        // En partie, la vie est dans le HUD du mod : cœurs et faim vanilla masqués.
        NeoForge.EVENT_BUS.addListener((RenderGuiLayerEvent.Pre event) -> {
            if ((event.getName().equals(VanillaGuiLayers.PLAYER_HEALTH) || event.getName().equals(VanillaGuiLayers.FOOD_LEVEL))
                    && ClientState.INSTANCE.hud() != null) {
                event.setCanceled(true);
            }
        });
    }
}
