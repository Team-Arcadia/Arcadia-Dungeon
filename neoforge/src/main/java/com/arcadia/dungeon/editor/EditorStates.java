package com.arcadia.dungeon.editor;

import com.arcadia.dungeon.core.kit.Exit;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.marker.MarkerWriter;
import com.arcadia.dungeon.kit.KitRegistry;
import com.arcadia.dungeon.net.EditorState;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** État de l'éditeur envoyé au client (session, réponse, catalogue des pièces). */
final class EditorStates {

    private EditorStates() {}

    /** @param session session ouverte du joueur, {@code null} sans session (ou pièce encore en préparation) */
    static EditorState of(KitRegistry kits, EditorSession session, EditorService.Result result, boolean withCatalog) {
        List<String> catalog = withCatalog ? catalog(kits) : List.of();
        if (session == null) {
            return EditorState.inactive(result.answer().key(), result.detail(), catalog);
        }
        PieceDefinition piece = session.piece();
        List<Integer> exits = new ArrayList<>();
        for (Exit exit : piece.exits()) {
            exits.add(exit.side().ordinal());
            exits.add(exit.cell().x());
            exits.add(exit.cell().y());
            exits.add(exit.cell().z());
        }
        return new EditorState(true, session.dirty(), session.kit().toString(), piece.id(),
                piece.kind().name().toLowerCase(Locale.ROOT), session.kitVersion(), session.origin(),
                piece.widthBlocks(), piece.heightBlocks(), piece.depthBlocks(), exits,
                MarkerWriter.write(session.markers()).toString(), EditorSave.problems(kits, session),
                result.answer().key(), result.detail(), catalog);
    }

    /** Pièces de tous les kits chargés : {@code kit|pièce|kind}. */
    static List<String> catalog(KitRegistry kits) {
        List<String> entries = new ArrayList<>();
        for (ResourceLocation id : kits.ids()) {
            kits.get(id).ifPresent(kit -> kit.pieces().forEach(piece -> entries.add(id + "|" + piece.id() + "|"
                    + piece.kind().name().toLowerCase(Locale.ROOT))));
        }
        return entries;
    }
}
