package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Branche le moteur d'effets : options, shader des effets, rendu monde et post-effets, effets d'écran, nettoyage
 * (déconnexion et changement de niveau). Client seulement.
 */
public final class FxClient {

    private static boolean preloaded;

    private FxClient() {}

    public static void register(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, FxConfig.SPEC);
        FxShaders.register(modBus);
        modBus.addListener((ModConfigEvent.Loading event) -> FxConfig.onLoad(event));
        modBus.addListener((ModConfigEvent.Reloading event) -> FxConfig.onLoad(event));
        modBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAboveAll(ArcadiaDungeon.id("screen_fx"), ScreenFx::renderOverlay));
        NeoForge.EVENT_BUS.addListener(FxEngine::render);
        NeoForge.EVENT_BUS.addListener(ScreenFx::angles);
        NeoForge.EVENT_BUS.addListener(ScreenFx::fov);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level != null && !minecraft.isPaused()) {
                FxEngine.tick(minecraft.level.getGameTime());
                FxBindWatch.tick();
                ScreenFx.tick();
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> FxPublish.tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            clear();
            FxPublish.clear();
        });
    }

    /** Entrée en donjon : texture et post-effets préparés d'avance, une fois par session. */
    public static void preload() {
        if (!preloaded) {
            FxAtlas.preload();
            FxPost.prewarm();
            preloaded = true;
        }
    }

    /** Déconnexion ou changement de niveau : plus aucun effet, particule ni tremblement en cours. */
    public static void clear() {
        FxEngine.clear();
        ScreenFx.clear();
        SkillFxHandlers.clear();
        FxBinds.clear();
        preloaded = false;
    }
}
