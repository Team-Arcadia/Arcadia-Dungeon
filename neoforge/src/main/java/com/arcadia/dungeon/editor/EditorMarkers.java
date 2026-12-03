package com.arcadia.dungeon.editor;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.kit.marker.ParamSpec;
import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.marker.SpawnCatalog;
import com.arcadia.dungeon.marker.SpawnPreviews;
import com.arcadia.dungeon.marker.TrapPreviews;
import com.arcadia.dungeon.world.InstanceMarkers;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/**
 * Opérations sur les marqueurs de la session d'édition (pose, retrait, lien, déplacement), extraites
 * d'{@link EditorService} qui garde les points d'entrée et les valide (opérateur, session, fréquence).
 */
final class EditorMarkers {

    private EditorMarkers() {
    }

    /**
     * Pose ou remplace (même {@code id}) un marqueur. {@code params} : {@code id}, {@code type},
     * {@code facing} (facultatif), {@code params} (objet JSON en texte, facultatif) ; {@code keep_pos}
     * garde la place du marqueur existant. Les liens du marqueur remplacé sont gardés.
     *
     * @param worldMin bloc visé (coin minimal)
     * @param worldMax coin opposé d'une zone, {@code null} pour un point
     */
    static EditorService.Result place(EditorSession session, CompoundTag params, BlockPos worldMin, BlockPos worldMax,
                       boolean keepPos) {
        String id = text(params, "id", 32);
        MarkerType type = type(text(params, "type", 32));
        String facing = text(params, "facing", 8);
        String paramText = params.contains("params", Tag.TAG_STRING) ? params.getString("params") : "";
        if (id.isEmpty() || type == null || paramText.length() > EditorService.MAX_PARAMS_TEXT) {
            return new EditorService.Result(EditorAnswer.BAD_REQUEST, id.isEmpty() ? "id" : type == null ? "type" : "params");
        }
        List<Marker> markers = session.editableMarkers();
        int index = indexOf(markers, id);
        Marker existing = index < 0 ? null : markers.get(index);
        BlockPoint min;
        BlockPoint max;
        if (keepPos) {
            if (existing == null) {
                return new EditorService.Result(EditorAnswer.UNKNOWN_MARKER, id);
            }
            min = existing.min();
            max = type.allowsBox() ? existing.max() : existing.min();
        } else {
            if (worldMin == null) {
                return new EditorService.Result(EditorAnswer.BAD_REQUEST, "pos");
            }
            BlockPoint a = session.local(worldMin);
            BlockPoint b = worldMax == null || !type.allowsBox() ? a : session.local(worldMax);
            min = new BlockPoint(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()));
            max = new BlockPoint(Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z()));
            if (!session.inside(min) || !session.inside(max)) {
                return EditorService.Result.of(EditorAnswer.OUTSIDE);
            }
        }
        if (existing == null && markers.size() >= EditorService.MAX_MARKERS) {
            return EditorService.Result.of(EditorAnswer.TOO_MANY_MARKERS);
        }
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("type", type.id());
        if (min.equals(max)) {
            json.add("pos", point(min));
        } else {
            JsonObject box = new JsonObject();
            box.add("min", point(min));
            box.add("max", point(max));
            json.add("box", box);
        }
        if (!facing.isEmpty()) {
            json.addProperty("facing", facing);
        }
        if (!paramText.isBlank()) {
            try {
                JsonElement values = JsonParser.parseString(paramText);
                json.add("params", values);
            } catch (JsonParseException e) {
                return new EditorService.Result(EditorAnswer.INVALID_MARKER, Problem.of("editor_params_unreadable", e.getMessage()));
            }
        }
        if (existing != null && !existing.links().isEmpty()) {
            JsonArray links = new JsonArray();
            existing.links().forEach(links::add);
            json.add("links", links);
        }
        JsonArray array = new JsonArray();
        array.add(json);
        Marker marker;
        try {
            marker = MarkerParser.parse(array, session.piece().id()).getFirst();
        } catch (KitException e) {
            return new EditorService.Result(EditorAnswer.INVALID_MARKER, e.getMessage());
        }
        String refused = refusedEnemy(marker);
        if (refused != null) {
            return new EditorService.Result(EditorAnswer.INVALID_MARKER, Problem.of("editor_enemy_refused", refused));
        }
        if (index < 0) {
            markers.add(marker);
        } else {
            markers.set(index, marker);
        }
        session.edited();
        return EditorService.Result.of(EditorAnswer.UPDATED);
    }

    /** Retire le marqueur {@code id}, ou à défaut le plus petit qui contient {@code worldPos} ; les liens vers lui partent avec. */
    static EditorService.Result remove(EditorSession session, String id, BlockPos worldPos) {
        List<Marker> markers = session.editableMarkers();
        int index = id == null || id.isEmpty() ? at(session, worldPos) : indexOf(markers, id);
        if (index < 0) {
            return new EditorService.Result(EditorAnswer.UNKNOWN_MARKER, id == null ? "" : id);
        }
        Marker removed = markers.remove(index);
        for (int i = 0; i < markers.size(); i++) {
            Marker m = markers.get(i);
            if (m.links().contains(removed.id())) {
                List<String> links = new ArrayList<>(m.links());
                links.remove(removed.id());
                markers.set(i, withLinks(m, links));
            }
        }
        session.edited();
        return EditorService.Result.of(EditorAnswer.UPDATED);
    }

    /**
     * Lie {@code from} à {@code to}, ou retire ce lien s'il existe. Si seul le sens inverse est permis
     * (porte puis levier), le lien est posé dans ce sens.
     */
    static EditorService.Result link(EditorSession session, String from, String to) {
        List<Marker> markers = session.editableMarkers();
        int a = indexOf(markers, from);
        int b = indexOf(markers, to);
        if (a < 0 || b < 0) {
            return new EditorService.Result(EditorAnswer.UNKNOWN_MARKER, a < 0 ? from : to);
        }
        if (a == b) {
            return new EditorService.Result(EditorAnswer.LINK_REFUSED, Problem.of("editor_link_self"));
        }
        Marker source = markers.get(a);
        Marker target = markers.get(b);
        if (source.links().contains(target.id())) {
            List<String> links = new ArrayList<>(source.links());
            links.remove(target.id());
            markers.set(a, withLinks(source, links));
            session.edited();
            return EditorService.Result.of(EditorAnswer.UPDATED);
        }
        if (!source.type().canLink(target.type())) {
            if (target.type().canLink(source.type()) && !target.links().contains(source.id())) {
                int swap = a;
                a = b;
                b = swap;
                source = markers.get(a);
                target = markers.get(b);
            } else {
                return new EditorService.Result(EditorAnswer.LINK_REFUSED, Problem.of("editor_link_types", source.type().id(),
                        target.type().id()));
            }
        }
        List<String> links = new ArrayList<>(source.links());
        links.add(target.id());
        markers.set(a, withLinks(source, links));
        session.edited();
        return EditorService.Result.of(EditorAnswer.UPDATED);
    }

    /** Déplace le marqueur pour que son coin minimal soit en {@code worldPos} ; sa taille ne change pas. */
    static EditorService.Result move(EditorSession session, String id, BlockPos worldPos) {
        List<Marker> markers = session.editableMarkers();
        int index = indexOf(markers, id);
        if (index < 0 || worldPos == null) {
            return new EditorService.Result(EditorAnswer.UNKNOWN_MARKER, id);
        }
        Marker m = markers.get(index);
        BlockPoint min = session.local(worldPos);
        BlockPoint offset = new BlockPoint(min.x() - m.min().x(), min.y() - m.min().y(), min.z() - m.min().z());
        Marker moved = m.translate(offset);
        if (!session.inside(moved.min()) || !session.inside(moved.max())) {
            return EditorService.Result.of(EditorAnswer.OUTSIDE);
        }
        markers.set(index, moved);
        session.edited();
        return EditorService.Result.of(EditorAnswer.UPDATED);
    }

    /** Essai d'un piège {@code trap} de la pièce, sur place : le piège se montre et frappe dans le vide (aperçu). */
    static EditorService.Result trapTest(EditorSession session, ServerPlayer player, String id) {
        BlockPos o = session.origin();
        BlockPoint offset = new BlockPoint(o.getX(), o.getY(), o.getZ());
        List<InstanceMarkers.Placed> placed = new ArrayList<>();
        for (Marker marker : session.markers()) {
            placed.add(InstanceMarkers.Placed.of(0, marker.translate(offset)));
        }
        return TrapPreviews.start(player, session.level(), placed, id)
                ? new EditorService.Result(EditorAnswer.TRAP_TESTED, id)
                : new EditorService.Result(EditorAnswer.UNKNOWN_MARKER, id);
    }

    /** Essai d'une vague {@code wave_trigger} de la pièce, sur place : mobs sans dégâts, retirés à la fin. */
    static EditorService.Result spawnTest(EditorSession session, ServerPlayer player, String id) {
        if (session.level().getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) {
            return new EditorService.Result(EditorAnswer.PEACEFUL, id);
        }
        BlockPos o = session.origin();
        BlockPoint offset = new BlockPoint(o.getX(), o.getY(), o.getZ());
        List<InstanceMarkers.Placed> placed = new ArrayList<>();
        for (Marker marker : session.markers()) {
            placed.add(InstanceMarkers.Placed.of(0, marker.translate(offset)));
        }
        return SpawnPreviews.start(player, session.level(), placed, id)
                ? new EditorService.Result(EditorAnswer.SPAWN_TESTED, id)
                : new EditorService.Result(EditorAnswer.UNKNOWN_MARKER, id);
    }

    /** Premier type d'ennemi d'une vague que le serveur n'accepte pas ({@link SpawnCatalog}), {@code null} sinon. */
    static String refusedEnemy(Marker marker) {
        if (marker.type() != MarkerType.WAVE_TRIGGER) {
            return null;
        }
        String group = marker.params().text("group");
        if (group != null && !SpawnCatalog.allowed(group)) {
            return group;
        }
        for (ParamSpec.SpawnEntry entry : marker.params().spawns("entries")) {
            if (!SpawnCatalog.allowed(entry.entity())) {
                return entry.entity();
            }
        }
        return null;
    }

    static int at(EditorSession session, BlockPos worldPos) {
        if (worldPos == null) {
            return -1;
        }
        BlockPoint local = session.local(worldPos);
        List<Marker> markers = session.editableMarkers();
        int best = -1;
        for (int i = 0; i < markers.size(); i++) {
            Marker m = markers.get(i);
            if (m.contains(local.x(), local.y(), local.z()) && (best < 0 || m.volume() < markers.get(best).volume())) {
                best = i;
            }
        }
        return best;
    }

    static int indexOf(List<Marker> markers, String id) {
        for (int i = 0; i < markers.size(); i++) {
            if (markers.get(i).id().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    static Marker withLinks(Marker m, List<String> links) {
        return new Marker(m.id(), m.type(), m.min(), m.max(), m.facing(), m.params(), links);
    }

    static MarkerType type(String id) {
        for (MarkerType type : MarkerType.values()) {
            if (type.id().equals(id)) {
                return type;
            }
        }
        return null;
    }

    static String text(CompoundTag tag, String key, int max) {
        if (!tag.contains(key, Tag.TAG_STRING)) {
            return "";
        }
        String value = tag.getString(key);
        return value.length() > max ? "" : value;
    }

    static BlockPos blockPos(int[] c) {
        return c.length == 3 ? new BlockPos(c[0], c[1], c[2]) : null;
    }

    static JsonArray point(BlockPoint p) {
        JsonArray array = new JsonArray();
        array.add(p.x());
        array.add(p.y());
        array.add(p.z());
        return array;
    }
}
