package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.ArcadiaDungeon;
import fr.arcadia.build.api.EditorWindow;
import fr.arcadia.build.api.ImGuiOptions;
import net.minecraft.resources.ResourceLocation;

/**
 * Onglet « Atelier de modèles » de l'éditeur (menu Fenêtre &gt; Outils), à côté de « Créateur » et « Pièces du kit » :
 * le même panneau que les options de l'outil ({@link AtelierPanel}).
 */
final class AtelierWindow implements EditorWindow {

    static final ResourceLocation ID = ArcadiaDungeon.id("model_atelier_window");

    @Override public ResourceLocation id() { return ID; }
    @Override public String titleKey() { return "arcadia_dungeon.atelier.build.tool"; }
    @Override public int width() { return 300; }
    @Override public String menuGroup() { return "tools"; }

    @Override
    public void render(ImGuiOptions ui) {
        AtelierPanel.render(ui);
    }
}
