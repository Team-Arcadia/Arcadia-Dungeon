package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.client.editor.EditorClientState;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.kit.marker.ParamSpec;
import com.arcadia.dungeon.core.spawn.WavePlan;
import com.arcadia.dungeon.editor.EditorService;
import com.arcadia.dungeon.marker.SpawnArea;
import com.arcadia.dungeon.marker.SpawnCatalog;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import fr.arcadia.build.api.ImGuiOptions;
import fr.arcadia.build.api.PreviewShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Apparition des ennemis dans la fenêtre « Marqueur » : lignes d'entrées (ennemi autorisé par le serveur, nombre,
 * niveau), paramètres montrés selon le mode, bouton Tester ; et aperçu dans le monde (zone et places au sol où les mobs
 * peuvent apparaître). Voir docs/EDITEUR.md, « Apparition des ennemis ».
 */
public final class SpawnEditor {

    /** Places au sol montrées par vague, et en tout. */
    static final int CELLS_PER_WAVE = 64;
    static final int CELLS_TOTAL = 256;
    static final int ZONE = 0xFFC77DFF;
    static final int CELL = 0x90C77DFF;

    /** Une entrée en cours d'édition. */
    static final class Row {
        String entity;
        int count;
        int level;

        Row(String entity, int count, int level) {
            this.entity = entity;
            this.count = count;
            this.level = level;
        }
    }

    private static List<String> names = List.of();
    private static String namesLanguage = "";

    private SpawnEditor() {}

    // ---------------------------------------------------------------- brouillon

    /** Paramètres d'une vague montrés et envoyés selon le mode et la présence d'entrées. */
    static boolean relevant(MarkerDraft draft, ParamSpec spec) {
        String mode = draft.choice("mode");
        return switch (spec.name()) {
            case "group", "count" -> draft.rows(draft.type().param("entries")).isEmpty();
            case "waves", "wave_delay_seconds", "next_at_percent" -> mode.equals("waves");
            case "interval_seconds", "max_alive", "duration_seconds", "total" -> mode.equals("continuous");
            default -> true;
        };
    }

    static JsonArray json(List<Row> rows) {
        JsonArray array = new JsonArray();
        for (Row row : rows) {
            JsonObject o = new JsonObject();
            o.addProperty("entity", row.entity);
            o.addProperty("count", row.count);
            if (row.level != 1) {
                o.addProperty("level", row.level);
            }
            array.add(o);
        }
        return array;
    }

    static List<Row> rows(List<ParamSpec.SpawnEntry> entries) {
        List<Row> rows = new ArrayList<>();
        for (ParamSpec.SpawnEntry entry : entries) {
            rows.add(new Row(entry.entity(), entry.count(), entry.level()));
        }
        return rows;
    }

    // ---------------------------------------------------------------- fenêtre

    /** Lignes d'entrées : ennemi, nombre, niveau, retirer ; puis ajouter et la taille d'une vague. */
    static void render(ImGuiOptions ui, MarkerDraft draft, ParamSpec spec) {
        List<Row> rows = draft.rows(spec);
        List<String> ids = SpawnCatalog.ids();
        List<String> labels = labels(ids);
        ui.label("arcadia_dungeon.editor.spawn.title");
        if (rows.isEmpty()) {
            ui.label("arcadia_dungeon.editor.spawn.empty");
        }
        int removed = -1;
        int size = 0;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            String key = "arcadia_dungeon.editor.spawn." + (i + 1) + ".";
            int index = Math.max(0, ids.indexOf(row.entity));
            int chosen = ui.comboRaw(key + "entity", index, labels);
            if (chosen >= 0 && chosen < ids.size()) {
                row.entity = ids.get(chosen);
            }
            row.count = ui.inputInt(key + "count", row.count, 1, ParamSpec.MAX_SPAWN_COUNT);
            row.level = ui.inputInt(key + "level", row.level, 1, ParamSpec.MAX_LEVEL);
            if (ui.smallButton(key + "remove")) {
                removed = i;
            }
            size += row.count;
        }
        if (removed >= 0) {
            rows.remove(removed);
        }
        if (rows.size() < ParamSpec.MAX_SPAWN_ENTRIES && !ids.isEmpty() && ui.button("arcadia_dungeon.editor.spawn.add")) {
            rows.add(new Row(ids.getFirst(), 1, 1));
        }
        if (!rows.isEmpty()) {
            ui.text(I18n.get("arcadia_dungeon.editor.spawn.size", size, WavePlan.MAX_PER_WAVE));
        }
    }

    /** Noms des ennemis : nom traduit puis identifiant, gardés tant que la langue ne change pas. */
    private static List<String> labels(List<String> ids) {
        String language = Minecraft.getInstance().getLanguageManager().getSelected();
        if (names.size() != ids.size() || !namesLanguage.equals(language)) {
            List<String> built = new ArrayList<>(ids.size());
            for (String id : ids) {
                String key = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(id)).getDescriptionId();
                built.add(I18n.get(key) + " (" + id + ")");
            }
            names = List.copyOf(built);
            namesLanguage = language;
        }
        return names;
    }

    /** Bouton Tester d'une vague choisie : elle joue sur place, sans dégâts (le serveur juge et nettoie). */
    static void testButton(ImGuiOptions ui, Marker target) {
        if (target.type() == MarkerType.WAVE_TRIGGER && ui.button("arcadia_dungeon.editor.action.spawn_test")) {
            test(target.id());
        }
    }

    /** Demande l'essai de la vague {@code id} de la pièce ouverte. */
    public static boolean test(String id) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", id);
        return EditorClient.session(Minecraft.getInstance().player, EditorService.OP_SPAWN_TEST, tag);
    }

    /** Choisit un marqueur de la pièce et le reprend dans la fenêtre (auto-test). */
    public static boolean select(String id) {
        Marker marker = EditorClientState.marker(id);
        if (marker == null) {
            return false;
        }
        EditorClient.selected = id;
        MarkerDraft.INSTANCE.load(marker);
        return true;
    }

    // ---------------------------------------------------------------- aperçu dans le monde

    /**
     * Zone d'une vague (cercle de son rayon, ou sa boîte déjà tracée) et places au sol où ses mobs peuvent apparaître,
     * lues dans le monde du client. Appelé quand l'état change seulement.
     */
    static void shapes(Marker m, List<PreviewShape> out, int[] budget) {
        if (m.type() != MarkerType.WAVE_TRIGGER) {
            return;
        }
        Level level = Minecraft.getInstance().level;
        BlockPos a = EditorClient.world(m.min());
        BlockPos b = EditorClient.world(m.max());
        double radius = m.params().number("radius");
        boolean linked = false;
        for (String link : m.links()) {
            Marker target = EditorClientState.marker(link);
            linked |= target != null && target.type() == MarkerType.MOB_SPAWN;
        }
        if (linked) {
            return; // les points liés font foi : leurs cadres et les liens sont déjà tracés
        }
        if (radius > 0 && !m.isBox()) {
            List<BlockPos> ring = new ArrayList<>(33);
            for (int i = 0; i <= 32; i++) {
                double angle = Math.PI * 2 * i / 32;
                ring.add(BlockPos.containing(a.getX() + 0.5 + Math.cos(angle) * radius, a.getY(),
                        a.getZ() + 0.5 + Math.sin(angle) * radius));
            }
            out.add(PreviewShape.line(ring, ZONE));
            out.add(PreviewShape.label(new Vec3(a.getX() + 0.5, a.getY() + 1.6, a.getZ() + 0.5),
                    "r " + String.format(Locale.ROOT, "%.1f", radius), ZONE));
        }
        if (level == null || budget[0] <= 0) {
            return;
        }
        List<BlockPos> cells = radius > 0 && !m.isBox()
                ? SpawnArea.cells(level, a.getX(), a.getY(), a.getZ(), a.getX(), a.getY(), a.getZ(), radius,
                        Math.min(CELLS_PER_WAVE, budget[0]))
                : m.isBox() ? SpawnArea.cells(level, a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ(), 0,
                        Math.min(CELLS_PER_WAVE, budget[0])) : List.of();
        budget[0] -= cells.size();
        if (!cells.isEmpty()) {
            out.add(PreviewShape.blocks(cells, CELL));
        }
    }
}
