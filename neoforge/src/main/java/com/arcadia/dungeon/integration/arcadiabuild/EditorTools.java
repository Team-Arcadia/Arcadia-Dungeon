package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.core.kit.marker.Marker;
import fr.arcadia.build.api.ImGuiOptions;
import fr.arcadia.build.api.PreviewShape;
import fr.arcadia.build.api.Tool;
import fr.arcadia.build.api.ToolAction;
import fr.arcadia.build.api.ToolContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

/**
 * Les quatre outils de l'éditeur de salles. Ils ne font que viser et envoyer : le serveur applique,
 * valide et renvoie l'état ({@code net.EditorState}). Hors session, ils ne font rien.
 */
final class EditorTools {

    private static final int SELECTED_ARGB = 0xFFFFFFFF;

    private EditorTools() {}

    private static ResourceLocation icon(String name) {
        return ArcadiaDungeon.id("tool/" + name);
    }

    private static BlockPos adjacent(BlockHitResult hit) {
        return hit.getBlockPos().relative(hit.getDirection());
    }

    private static List<PreviewShape> highlight(String id) {
        Marker m = id == null ? null : EditorClientState.marker(id);
        if (m == null) {
            return List.of();
        }
        BlockPos min = EditorClient.world(m.min());
        BlockPos max = EditorClient.world(m.max());
        return List.of(PreviewShape.box(AABB.encapsulatingFullBlocks(min, max).inflate(0.08), SELECTED_ARGB));
    }

    /** « Marqueur » : un clic pose le type choisi dans la fenêtre Marqueur, sur le bloc ou sur la sélection. */
    static final class MarkerTool implements Tool {
        @Override public ResourceLocation id() { return ArcadiaBuildIntegration.MARKER; }
        @Override public String nameKey() { return "arcadia_dungeon.editor.tool.marker"; }
        @Override public ResourceLocation icon() { return EditorTools.icon("dungeon_marker"); }

        @Override
        public boolean onUse(ToolContext ctx) {
            if (ctx.action() != ToolAction.PRIMARY || !EditorClientState.active()) {
                return false;
            }
            MarkerDraft draft = MarkerDraft.INSTANCE;
            BlockHitResult hit = ctx.hit();
            boolean box = draft.useSelection && draft.type().allowsBox() && !ctx.selection().isEmpty();
            BlockPos min;
            BlockPos max = null;
            Direction face = hit == null ? null : hit.getDirection();
            if (box) {
                BoundingBox b = ctx.selection().bounds();
                min = new BlockPos(b.minX(), b.minY(), b.minZ());
                max = new BlockPos(b.maxX(), b.maxY(), b.maxZ());
            } else if (hit != null) {
                min = draft.adjacent ? adjacent(hit) : hit.getBlockPos();
            } else {
                return false;
            }
            String id = draft.idFor(EditorClient.markers());
            CompoundTag tag = draft.tag(id, draft.facingFor(face));
            if (max != null) {
                tag.putIntArray("max", new int[] {max.getX(), max.getY(), max.getZ()});
            }
            if (EditorClient.send(ArcadiaBuildIntegration.MARKER, min, tag)) {
                EditorClient.selected = id;
                // L'identifiant saisi sert une fois : le clic suivant en tire un nouveau.
                draft.id = "";
            }
            return true;
        }

        @Override
        public void renderOptions(ImGuiOptions ui) {
            MarkerDraft draft = MarkerDraft.INSTANCE;
            draft.setType(ui.comboRaw("arcadia_dungeon.editor.opt.type", draft.type, MarkerDraft.TYPE_IDS));
            draft.useSelection = ui.checkbox("arcadia_dungeon.editor.opt.use_selection", draft.useSelection);
            draft.adjacent = ui.checkbox("arcadia_dungeon.editor.opt.adjacent", draft.adjacent);
            ui.label("arcadia_dungeon.editor.hint.marker");
        }

        @Override
        public List<PreviewShape> previewShapes() {
            return highlight(EditorClient.selected);
        }

        @Override
        public boolean hasPending() {
            return false;
        }
    }

    /** « Lien » : clic sur un marqueur A, puis sur B ; un lien qui existe déjà est retiré. */
    static final class LinkTool implements Tool {
        private String first;

        @Override public ResourceLocation id() { return ArcadiaBuildIntegration.LINK; }
        @Override public String nameKey() { return "arcadia_dungeon.editor.tool.link"; }
        @Override public ResourceLocation icon() { return EditorTools.icon("dungeon_link"); }

        @Override
        public boolean onUse(ToolContext ctx) {
            if (ctx.action() == ToolAction.CANCEL) {
                first = null;
                return true;
            }
            if (ctx.action() != ToolAction.PRIMARY || ctx.hit() == null || !EditorClientState.active()) {
                return false;
            }
            Marker m = EditorClient.markerAt(ctx.hit().getBlockPos(), adjacent(ctx.hit()));
            if (m == null) {
                return true;
            }
            if (first == null || first.equals(m.id())) {
                first = m.id();
                EditorClient.selected = m.id();
                return true;
            }
            CompoundTag tag = new CompoundTag();
            tag.putString("from", first);
            tag.putString("to", m.id());
            EditorClient.send(ArcadiaBuildIntegration.LINK, ctx.hit().getBlockPos(), tag);
            first = null;
            return true;
        }

        @Override public void onDeactivate(ToolContext ctx) { first = null; }
        @Override public void onLeaveWorld() { first = null; }
        @Override public List<PreviewShape> previewShapes() { return highlight(first); }
        @Override public boolean hasPending() { return first != null; }
        @Override public String escapeHintKey() { return first == null ? null : "arcadia_dungeon.editor.hint.cancel"; }

        @Override
        public void renderOptions(ImGuiOptions ui) {
            ui.label(first == null ? "arcadia_dungeon.editor.hint.link_first" : "arcadia_dungeon.editor.hint.link_second");
        }
    }

    /** « Supprimer marqueur » : un clic retire le marqueur visé et les liens vers lui. */
    static final class RemoveTool implements Tool {
        @Override public ResourceLocation id() { return ArcadiaBuildIntegration.REMOVE; }
        @Override public String nameKey() { return "arcadia_dungeon.editor.tool.remove"; }
        @Override public ResourceLocation icon() { return EditorTools.icon("dungeon_remove"); }

        @Override
        public boolean onUse(ToolContext ctx) {
            if (ctx.action() != ToolAction.PRIMARY || ctx.hit() == null || !EditorClientState.active()) {
                return false;
            }
            Marker m = EditorClient.markerAt(ctx.hit().getBlockPos(), adjacent(ctx.hit()));
            if (m != null) {
                CompoundTag tag = new CompoundTag();
                tag.putString("id", m.id());
                EditorClient.send(ArcadiaBuildIntegration.REMOVE, ctx.hit().getBlockPos(), tag);
                if (m.id().equals(EditorClient.selected)) {
                    EditorClient.selected = null;
                }
            }
            return true;
        }

        @Override
        public void renderOptions(ImGuiOptions ui) {
            ui.label("arcadia_dungeon.editor.hint.remove");
        }
    }

    /** « Déplacer » : clic sur un marqueur, puis sur sa nouvelle place (coin minimal) ; sa taille ne change pas. */
    static final class MoveTool implements Tool {
        private String moving;

        @Override public ResourceLocation id() { return ArcadiaBuildIntegration.MOVE; }
        @Override public String nameKey() { return "arcadia_dungeon.editor.tool.move"; }
        @Override public ResourceLocation icon() { return EditorTools.icon("dungeon_move"); }

        @Override
        public boolean onUse(ToolContext ctx) {
            if (ctx.action() == ToolAction.CANCEL) {
                moving = null;
                return true;
            }
            if (ctx.action() != ToolAction.PRIMARY || ctx.hit() == null || !EditorClientState.active()) {
                return false;
            }
            if (moving == null) {
                Marker m = EditorClient.markerAt(ctx.hit().getBlockPos(), adjacent(ctx.hit()));
                if (m != null) {
                    moving = m.id();
                    EditorClient.selected = m.id();
                }
                return true;
            }
            CompoundTag tag = new CompoundTag();
            tag.putString("id", moving);
            EditorClient.send(ArcadiaBuildIntegration.MOVE, adjacent(ctx.hit()), tag);
            moving = null;
            return true;
        }

        @Override public void onDeactivate(ToolContext ctx) { moving = null; }
        @Override public void onLeaveWorld() { moving = null; }
        @Override public List<PreviewShape> previewShapes() { return highlight(moving); }
        @Override public boolean hasPending() { return moving != null; }
        @Override public String escapeHintKey() { return moving == null ? null : "arcadia_dungeon.editor.hint.cancel"; }

        @Override
        public void renderOptions(ImGuiOptions ui) {
            ui.label(moving == null ? "arcadia_dungeon.editor.hint.move_first" : "arcadia_dungeon.editor.hint.move_second");
        }
    }
}
