package com.arcadia.dungeon.client.fragment;

import com.arcadia.dungeon.block.FragmentSteleBlockEntity;
import com.arcadia.dungeon.client.fx.FxEngine;
import com.arcadia.dungeon.fragment.FragmentSetup;
import com.arcadia.dungeon.net.FragmentState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.List;

/**
 * Codex des fragments de récit reçu du serveur : ouvre l'écran de lecture après une lecture de stèle, sert le codex du
 * hub et la lueur des stèles pas encore lues ({@link FragmentGlow}).
 */
public final class FragmentClient {

    private static final FragmentState EMPTY = new FragmentState(List.of(), List.of(), "", 0);
    private static volatile FragmentState state = EMPTY;

    private FragmentClient() {}

    public static void register() {
        FragmentSetup.useClientSink(message -> Minecraft.getInstance().execute(() -> receive(message)));
        FxEngine.ambient(new FragmentGlow());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            state = EMPTY;
            FragmentSteleBlockEntity.CLIENT.clear();
        });
    }

    /** Message reçu (aussi appelé par l'auto-test). */
    public static void receive(FragmentState message) {
        state = message;
        if (!message.open().isEmpty()) {
            FragmentState.Entry entry = message.entry(message.open());
            if (entry != null) {
                Minecraft.getInstance().setScreen(new FragmentScreen(entry, message.xp(), null));
            }
        }
    }

    public static FragmentState state() {
        return state;
    }

    /** Vrai si le joueur a lu ce fragment. */
    public static boolean discovered(String id) {
        return state.entry(id) != null;
    }

    /** Nom affiché d'un donjon : sa clé de nom si elle existe, sinon celle du codex, sinon son id. */
    public static Component dungeonName(String dungeon) {
        ResourceLocation id = ResourceLocation.tryParse(dungeon);
        if (id == null) {
            return Component.literal(dungeon);
        }
        String own = id.getNamespace() + ".dungeon." + id.getPath() + ".name";
        if (I18n.exists(own)) {
            return Component.translatable(own);
        }
        return Component.translatableWithFallback("arcadia_dungeon.codex.dungeon." + id.getPath(), id.getPath());
    }
}
