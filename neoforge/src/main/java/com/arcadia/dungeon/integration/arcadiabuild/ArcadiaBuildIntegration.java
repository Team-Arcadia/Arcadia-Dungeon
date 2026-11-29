package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.editor.EditorService;
import fr.arcadia.build.api.ToolActions;
import fr.arcadia.build.api.event.BatchEditEvent;
import net.neoforged.neoforge.common.NeoForge;
import fr.arcadia.build.api.ToolRegistry;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

/**
 * Éditeur de salles dans ArcadiaBuild, des deux côtés : les outils (barre d'outils, nœud
 * {@code arcadiabuild.tool.arcadia_dungeon.<outil>}) et leurs actions serveur. Chaque action passe
 * par {@link EditorService#onToolUse}, qui revalide tout (opérateur, session, valeurs, fréquence).
 * Chargée par réflexion depuis {@link ArcadiaDungeon} seulement si ArcadiaBuild est présent.
 */
public final class ArcadiaBuildIntegration {

    public static final ResourceLocation MARKER = ArcadiaDungeon.id("editor_marker");
    public static final ResourceLocation LINK = ArcadiaDungeon.id("editor_link");
    public static final ResourceLocation REMOVE = ArcadiaDungeon.id("editor_remove");
    public static final ResourceLocation MOVE = ArcadiaDungeon.id("editor_move");
    /** Action sans outil : ouvrir, enregistrer, fermer, modifier un marqueur depuis les fenêtres. */
    public static final ResourceLocation SESSION = ArcadiaDungeon.id("editor_session");

    private ArcadiaBuildIntegration() {}

    public static void register(EditorService editor) {
        ToolRegistry.register(new EditorTools.MarkerTool());
        ToolRegistry.register(new EditorTools.LinkTool());
        ToolRegistry.register(new EditorTools.RemoveTool());
        ToolRegistry.register(new EditorTools.MoveTool());
        ToolActions.register(MARKER, (player, use) -> editor.onToolUse(player, EditorService.OP_MARKER, use.pos(), use.params()));
        ToolActions.register(LINK, (player, use) -> editor.onToolUse(player, EditorService.OP_LINK, use.pos(), use.params()));
        ToolActions.register(REMOVE, (player, use) -> editor.onToolUse(player, EditorService.OP_REMOVE, use.pos(), use.params()));
        ToolActions.register(MOVE, (player, use) -> editor.onToolUse(player, EditorService.OP_MOVE, use.pos(), use.params()));
        ToolActions.register(SESSION, (player, use) -> {
            String op = use.params().contains("op", Tag.TAG_STRING) ? use.params().getString("op") : "";
            editor.onToolUse(player, op, use.pos(), use.params());
        });
        // Éditions des outils d'ArcadiaBuild (et leurs annulations) dans l'atelier : modifications non enregistrées.
        NeoForge.EVENT_BUS.addListener((BatchEditEvent.Post event) -> editor.onBlocksChanged(event.level(), event.bounds()));
        ArcadiaDungeon.LOGGER.info("Éditeur de salles branché sur ArcadiaBuild");
    }
}
