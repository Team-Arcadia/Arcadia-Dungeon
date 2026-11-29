package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.net.EditorRequest;
import com.arcadia.dungeon.net.EditorState;
import fr.arcadia.build.api.EditorWindow;
import fr.arcadia.build.api.ImGuiOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;

/** Fenêtre « Pièces du kit » : liste les pièces des kits chargés (envoyée par le serveur aux opérateurs) et en ouvre une. */
final class PiecesWindow implements EditorWindow {

    static final ResourceLocation ID = ArcadiaDungeon.id("editor_pieces_window");
    /** Demandes de liste espacées (le serveur limite aussi). */
    private static final long REQUEST_MS = 2000;

    private int chosen;
    private long requestedAt;

    @Override public ResourceLocation id() { return ID; }
    @Override public String titleKey() { return "arcadia_dungeon.editor.window.pieces"; }
    @Override public int width() { return 340; }
    @Override public String menuGroup() { return "tools"; }

    @Override
    public void render(ImGuiOptions ui) {
        List<String> catalog = EditorClientState.catalog();
        if (catalog.isEmpty()) {
            request(false);
            ui.label("arcadia_dungeon.editor.window.pieces_empty");
        } else {
            List<String> names = new ArrayList<>();
            for (String entry : catalog) {
                String[] parts = entry.split("\\|");
                names.add(parts.length == 3 ? parts[0] + " / " + parts[1] + " (" + parts[2] + ")" : entry);
            }
            chosen = ui.comboRaw("arcadia_dungeon.editor.opt.piece", Math.min(chosen, names.size() - 1), names);
            EditorState s = EditorClientState.state();
            if (s != null && s.active()) {
                ui.text(s.kit() + " / " + s.piece());
            }
            if (ui.button("arcadia_dungeon.editor.action.open")) {
                String[] parts = catalog.get(chosen).split("\\|");
                if (parts.length == 3) {
                    DungeonEditorMode.choose(parts[0], parts[1]);
                }
            }
        }
        if (ui.smallButton("arcadia_dungeon.editor.action.refresh")) {
            request(true);
        }
    }

    private void request(boolean force) {
        long now = System.currentTimeMillis();
        if (force || now - requestedAt > REQUEST_MS) {
            requestedAt = now;
            if (Minecraft.getInstance().getConnection() != null) {
                PacketDistributor.sendToServer(new EditorRequest());
            }
        }
    }
}
