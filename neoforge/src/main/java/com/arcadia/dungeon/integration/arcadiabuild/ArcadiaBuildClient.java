package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.net.EditorState;
import fr.arcadia.build.api.EditorModes;
import fr.arcadia.build.api.OverlayRegistry;
import fr.arcadia.build.api.WindowRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Objects;

/**
 * Côté client de l'éditeur de salles : surimpressions, fenêtres « Marqueur » et « Pièces du kit », et
 * mode d'édition « Éditeur de donjon » ({@link DungeonEditorMode}), où l'on entre par le menu Éditeur &gt; Mode ou à
 * l'ouverture d'une session, et dont on sort à sa fermeture.
 * Chargée par réflexion depuis le point d'entrée client seulement si ArcadiaBuild est présent.
 */
public final class ArcadiaBuildClient {

    public static final ResourceLocation MODE = DungeonEditorMode.ID;
    public static final ResourceLocation OVERLAY = ArcadiaDungeon.id("dungeon_editor");
    /** Ticks sans changement de monde avant d'entrer dans le mode (la téléportation vers l'atelier en sort). */
    private static final int STABLE_TICKS = 10;

    private static String enteredKey;
    private static Object lastLevel;
    private static int stableTicks;

    private ArcadiaBuildClient() {}

    public static void register() {
        OverlayRegistry.register(OVERLAY, EditorOverlay::shapes);
        WindowRegistry.register(new MarkerWindow());
        WindowRegistry.register(new PiecesWindow());
        WindowRegistry.register(new CreatorWindow());
        WindowRegistry.register(new AtelierWindow());
        EditorModes.register(DungeonEditorMode.INSTANCE);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick());
    }

    /**
     * Entre dans le mode quand une session s'ouvre (une fois le joueur arrivé) ou quand un changement de monde l'a fait
     * sortir pendant la session ; en sort quand la session se ferme.
     */
    private static void tick() {
        Object level = Minecraft.getInstance().level;
        if (level != lastLevel) {
            lastLevel = level;
            stableTicks = 0;
        } else if (stableTicks < STABLE_TICKS) {
            stableTicks++;
        }
        boolean stable = stableTicks >= STABLE_TICKS && level != null;
        DungeonEditorMode.tick(level, stable);
        EditorState state = EditorClientState.state();
        String key = state != null && state.active() ? state.kit() + "/" + state.piece() : null;
        if (key == null) {
            if (enteredKey != null) {
                enteredKey = null;
                EditorClient.selected = null;
                if (DungeonEditorMode.active()) {
                    EditorModes.exit();
                }
            }
            return;
        }
        if (!stable) {
            return;
        }
        if (!Objects.equals(key, enteredKey)) {
            enteredKey = key;
            EditorClient.selected = null;
            EditorModes.enter(MODE);
        } else if (EditorModes.active().isEmpty()) {
            // sorti du mode par un changement de monde (téléportation) pendant la session
            EditorModes.enter(MODE);
        }
    }
}
