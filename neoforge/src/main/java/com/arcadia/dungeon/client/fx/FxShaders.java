package com.arcadia.dungeon.client.fx;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/**
 * Le shader core des effets ({@code assets/arcadia_dungeon/shaders/core/fx.*}) : atlas sans rejet alpha avec
 * cœur blanc, et motifs procéduraux animés (flammes, arcs électriques, boucliers à fresnel, cercles tracés,
 * ondes de choc, faisceaux). Rechargé avec les ressources. S'il ne compile pas : shader vanilla et
 * {@link FxDraw} remplace les motifs procéduraux par des cases de l'atlas.
 */
public final class FxShaders {

    private static ShaderInstance fx;
    private static boolean failed;

    private FxShaders() {}

    static void register(IEventBus modBus) {
        modBus.addListener(FxShaders::onRegister);
    }

    private static void onRegister(RegisterShadersEvent event) {
        // Nouveau chargement des ressources : la chaîne de post-effets est reconstruite elle aussi.
        FxPost.reload();
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), ArcadiaDungeon.id("fx"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), shader -> {
                fx = shader;
                failed = false;
            });
        } catch (Exception error) {
            fx = null;
            failed = true;
            ArcadiaDungeon.LOGGER.warn("Shader des effets indisponible, repli sur le shader vanilla", error);
        }
    }

    /** Vrai si les motifs procéduraux peuvent être dessinés. */
    static boolean available() {
        return fx != null && !failed;
    }

    /** Le shader à utiliser pour le lot d'effets, temps (secondes, borné) déjà réglé. */
    static ShaderInstance bind(float seconds) {
        if (!available()) {
            return GameRenderer.getPositionTexColorShader();
        }
        fx.safeGetUniform("FxTime").set(seconds);
        return fx;
    }
}
