package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.ArcadiaDungeon;
import fr.arcadia.build.api.ImGuiOptions;
import fr.arcadia.build.api.Tool;
import fr.arcadia.build.api.ToolAction;
import fr.arcadia.build.api.ToolContext;
import net.minecraft.resources.ResourceLocation;

/**
 * Outil « Atelier de modèles » de la palette d'ArcadiaBuild (nœud {@code arcadiabuild.tool.arcadia_dungeon.model_atelier}) :
 * ses options listent les modèles, un clic dans le monde ouvre le modèle choisi. Comme les outils de l'éditeur de
 * salles, il ne fait que demander : le serveur juge la permission {@code arcadia_dungeon.models.edit} et répond.
 * Enregistré des deux côtés ; tout ce qui est client passe par {@link AtelierPanel}, chargé seulement à l'usage.
 */
final class AtelierTool implements Tool {

    @Override public ResourceLocation id() { return ArcadiaBuildIntegration.ATELIER; }
    @Override public String nameKey() { return "arcadia_dungeon.atelier.build.tool"; }
    @Override public ResourceLocation icon() { return ArcadiaDungeon.id("tool/model_atelier"); }

    @Override
    public boolean onUse(ToolContext ctx) {
        if (ctx.action() != ToolAction.PRIMARY) {
            return false;
        }
        AtelierPanel.openChosen();
        return true;
    }

    @Override
    public void renderOptions(ImGuiOptions ui) {
        AtelierPanel.render(ui);
        ui.separator();
        ui.label("arcadia_dungeon.atelier.build.click");
    }

    @Override
    public boolean hasPending() {
        return false;
    }
}
