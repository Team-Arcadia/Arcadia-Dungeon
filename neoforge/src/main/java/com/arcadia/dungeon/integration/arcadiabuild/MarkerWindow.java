package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.kit.marker.ParamSpec;
import com.arcadia.dungeon.net.EditorState;
import fr.arcadia.build.api.EditorWindow;
import fr.arcadia.build.api.ImGuiOptions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLEnvironment;

import java.util.ArrayList;
import java.util.List;

/**
 * Fenêtre « Marqueur » : type, identifiant, orientation et paramètres typés du marqueur à poser,
 * validation en direct avec les raisons, liste des marqueurs de la pièce, problèmes renvoyés par le
 * serveur, enregistrement et fermeture de la session.
 */
final class MarkerWindow implements EditorWindow {

    static final ResourceLocation ID = ArcadiaDungeon.id("editor_marker_window");

    private boolean export;

    @Override public ResourceLocation id() { return ID; }
    @Override public String titleKey() { return "arcadia_dungeon.editor.window.marker"; }
    @Override public int width() { return 300; }
    @Override public Placement placement() { return Placement.RIGHT; }
    @Override public String menuGroup() { return "tools"; }
    @Override public boolean available() { return EditorClientState.active(); }

    @Override
    public void render(ImGuiOptions ui) {
        EditorState s = EditorClientState.state();
        if (s == null || !s.active()) {
            ui.label("arcadia_dungeon.editor.window.no_session");
            return;
        }
        ui.text(s.kit() + " / " + s.piece() + " (" + s.kind() + ", v" + s.version() + ")");
        if (!s.answer().isEmpty()) {
            ui.text(I18n.get(s.answer()) + (s.detail().isEmpty() ? "" : " : " + com.arcadia.dungeon.model.Problems.list(s.detail()).getString()));
        }
        draft(ui, s);
        markers(ui);
        piece(ui, s);
    }

    private void draft(ImGuiOptions ui, EditorState s) {
        MarkerDraft draft = MarkerDraft.INSTANCE;
        ui.section("arcadia_dungeon.editor.section.marker");
        draft.setType(ui.comboRaw("arcadia_dungeon.editor.opt.type", draft.type, MarkerDraft.TYPE_IDS));
        MarkerType type = draft.type();
        draft.id = ui.inputText("arcadia_dungeon.editor.opt.id", draft.id, 32);
        if (type.facing() != MarkerType.FacingRule.NONE) {
            draft.facing = ui.comboRaw("arcadia_dungeon.editor.opt.facing", draft.facing, MarkerDraft.FACINGS);
        }
        for (ParamSpec spec : type.params()) {
            if (!draft.relevant(spec)) {
                continue;
            }
            String key = "arcadia_dungeon.editor.param." + spec.name();
            Object value = draft.value(spec);
            switch (spec.kind()) {
                case INTEGER -> draft.set(spec, ui.inputInt(key, (Integer) value, (int) spec.min(), (int) spec.max()));
                case NUMBER, SECONDS -> draft.set(spec,
                        ui.inputFloat(key, (Float) value, (float) spec.min(), (float) spec.max()));
                case BOOLEAN -> draft.set(spec, ui.checkbox(key, (Boolean) value));
                // Table de butin d'un coffre : liste déroulante des tables connues du serveur.
                case ID, ITEMS -> draft.set(spec, spec.name().equals("loot") ? LootTableChoice.combo(ui, key,
                        (String) value) : ui.inputText(key, (String) value, 512));
                case CHOICE -> draft.set(spec, ui.comboRaw(key, (Integer) value, spec.choices()));
                case SPAWNS -> SpawnEditor.render(ui, draft, spec);
            }
        }
        // Validation en direct, à la place du marqueur s'il existe déjà, sinon au centre de la pièce.
        String id = draft.idFor(EditorClientState.markers());
        Marker existing = EditorClientState.marker(id);
        BlockPoint min = existing != null ? existing.min() : new BlockPoint(s.sizeX() / 2, 5, s.sizeZ() / 2);
        BlockPoint max = existing != null ? existing.max() : min;
        List<String> problems = draft.check(s.piece(), id, draft.facingFor(null), min, max,
                EditorClientState.markers(), s.sizeX(), s.sizeY(), s.sizeZ());
        if (problems.isEmpty()) {
            ui.label("arcadia_dungeon.editor.valid");
        } else {
            problems.forEach(problem -> ui.text(com.arcadia.dungeon.model.Problems.text(problem)));
        }
        String selected = EditorClient.selected;
        Marker target = selected == null ? null : EditorClientState.marker(selected);
        if (target != null) {
            ui.text(I18n.get("arcadia_dungeon.editor.selected") + " " + target.id());
            if (ui.button("arcadia_dungeon.editor.action.load")) {
                draft.load(target);
            }
            ui.sameLine();
            if (ui.button("arcadia_dungeon.editor.action.apply")) {
                CompoundTag tag = draft.tag(target.id(), draft.facingFor(null));
                tag.putBoolean("keep_pos", true);
                EditorClient.session(Minecraft.getInstance().player, "marker", tag);
            }
            ui.sameLine();
            if (ui.button("arcadia_dungeon.editor.action.remove")) {
                CompoundTag tag = new CompoundTag();
                tag.putString("id", target.id());
                EditorClient.session(Minecraft.getInstance().player, "remove", tag);
                EditorClient.selected = null;
            }
            if (target.type() == MarkerType.TRAP) {
                // Essai sur place : télégraphe et coup joués, personne n'est blessé (le serveur juge).
                if (ui.button("arcadia_dungeon.editor.action.trap_test")) {
                    trapTest(target.id());
                }
            }
            SpawnEditor.testButton(ui, target);
        }
        ui.endSection();
    }

    /** Demande l'essai du piège {@code id} de la pièce ouverte. */
    static boolean trapTest(String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        return EditorClient.session(Minecraft.getInstance().player, "trap_test", tag);
    }

    private void markers(ImGuiOptions ui) {
        List<Marker> markers = EditorClientState.markers();
        ui.section("arcadia_dungeon.editor.section.markers", false);
        if (markers.isEmpty()) {
            ui.label("arcadia_dungeon.editor.no_markers");
        } else {
            // Première entrée : aucun marqueur choisi.
            List<String> names = new ArrayList<>();
            names.add("-");
            int index = 0;
            for (int i = 0; i < markers.size(); i++) {
                Marker m = markers.get(i);
                names.add(m.id() + " (" + m.type().id() + ")" + (m.links().isEmpty() ? "" : " -> " + String.join(", ", m.links())));
                if (m.id().equals(EditorClient.selected)) {
                    index = i + 1;
                }
            }
            int chosen = ui.comboRaw("arcadia_dungeon.editor.opt.selected", index, names);
            if (chosen != index && chosen >= 0 && chosen <= markers.size()) {
                EditorClient.selected = chosen == 0 ? null : markers.get(chosen - 1).id();
            }
        }
        ui.endSection();
    }

    private void piece(ImGuiOptions ui, EditorState s) {
        ui.section("arcadia_dungeon.editor.section.piece");
        if (s.problems().isEmpty()) {
            ui.label("arcadia_dungeon.editor.piece_valid");
        } else {
            ui.label("arcadia_dungeon.editor.piece_problems");
            s.problems().forEach(problem -> ui.text(com.arcadia.dungeon.model.Problems.text(problem)));
        }
        if (!FMLEnvironment.production) {
            export = ui.checkbox("arcadia_dungeon.editor.opt.export", export);
        }
        if (ui.button("arcadia_dungeon.editor.action.save")) {
            DungeonEditorMode.save(export && !FMLEnvironment.production);
        }
        ui.sameLine();
        if (ui.button("arcadia_dungeon.editor.action.close")) {
            DungeonEditorMode.requestClose();
        }
        ui.endSection();
    }
}
