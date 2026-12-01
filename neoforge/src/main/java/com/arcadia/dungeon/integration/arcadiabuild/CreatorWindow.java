package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.creator.CreatorClient;
import com.arcadia.dungeon.creator.CreatorAction;
import com.arcadia.dungeon.creator.CreatorPlan;
import fr.arcadia.build.api.EditorWindow;
import fr.arcadia.build.api.ImGuiOptions;
import net.minecraft.resources.ResourceLocation;

/**
 * Onglet « Créateur » de l'éditeur (menu Fenêtre &gt; Outils) : ouvre l'écran du Créateur (plan, réglages,
 * enregistrement), lance la partie test des derniers réglages et ramène à la position d'édition.
 */
final class CreatorWindow implements EditorWindow {

    static final ResourceLocation ID = ArcadiaDungeon.id("editor_creator_window");

    @Override public ResourceLocation id() { return ID; }
    @Override public String titleKey() { return "arcadia_dungeon.creator.window"; }
    @Override public int width() { return 260; }
    @Override public String menuGroup() { return "tools"; }

    @Override
    public void render(ImGuiOptions ui) {
        ui.label("arcadia_dungeon.creator.window_help");
        if (ui.button("arcadia_dungeon.creator.open")) {
            CreatorClient.openScreen();
        }
        CreatorPlan plan = CreatorClient.plan();
        if (plan != null) {
            ui.text(CreatorClient.kit + " / " + CreatorClient.mode.name().toLowerCase(java.util.Locale.ROOT)
                    + " / " + CreatorClient.seedText);
        }
        if (plan != null && plan.valid() && !plan.testing() && ui.button("arcadia_dungeon.creator.test")) {
            CreatorClient.send(CreatorAction.TEST);
        }
        if (plan != null && plan.testing() && ui.button("arcadia_dungeon.creator.back")) {
            CreatorClient.send(CreatorAction.BACK);
        }
    }
}
