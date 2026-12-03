package com.arcadia.dungeon.core.kit.marker;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Lit la liste {@code markers} d'une pièce (schéma 2). Lecture stricte : champ, type ou paramètre
 * inconnu, valeur mal typée ou hors limites sont refusés avec la pièce et le marqueur en cause.
 */
public final class MarkerParser {

    private static final Pattern ID = Pattern.compile("[a-z0-9_]{1,32}");
    private static final Set<String> FIELDS = Set.of("id", "type", "pos", "box", "facing", "params", "links");

    private MarkerParser() {}

    public static List<Marker> parse(JsonElement element, String piece) {
        if (!element.isJsonArray()) {
            throw new KitException(piece + " : " + Problem.of("marker_list_expected"));
        }
        List<Marker> markers = new ArrayList<>();
        JsonArray array = element.getAsJsonArray();
        for (int i = 0; i < array.size(); i++) {
            markers.add(marker(array.get(i), piece + "#" + i));
        }
        return List.copyOf(markers);
    }

    private static Marker marker(JsonElement element, String where) {
        if (!element.isJsonObject()) {
            throw new KitException(where + " : " + Problem.of("marker_object_expected"));
        }
        JsonObject o = element.getAsJsonObject();
        String id = text(o, "id", where);
        if (!ID.matcher(id).matches()) {
            throw new KitException(where + " : " + Problem.of("marker_id_invalid", id));
        }
        where = where.replaceFirst("#\\d+$", "#" + id);
        for (String key : o.keySet()) {
            if (!FIELDS.contains(key)) {
                throw new KitException(where + " : " + Problem.of("marker_field_unknown", key));
            }
        }
        String typeName = text(o, "type", where);
        MarkerType type = MarkerType.parse(typeName);
        if (type == null) {
            throw new KitException(where + " : " + Problem.of("marker_type_unknown", typeName));
        }
        BlockPoint min;
        BlockPoint max;
        if (o.has("pos") == o.has("box")) {
            throw new KitException(where + " : " + Problem.of("marker_pos_or_box"));
        }
        if (o.has("pos")) {
            min = point(o.get("pos"), where + ", pos");
            max = min;
        } else {
            if (!type.allowsBox()) {
                throw new KitException(where + " : " + Problem.of("marker_point_only", type.id()));
            }
            if (!o.get("box").isJsonObject()) {
                throw new KitException(where + " : " + Problem.of("marker_box_format"));
            }
            JsonObject box = o.getAsJsonObject("box");
            for (String key : box.keySet()) {
                if (!key.equals("min") && !key.equals("max")) {
                    throw new KitException(where + " : " + Problem.of("marker_box_field_unknown", key));
                }
            }
            if (!box.has("min") || !box.has("max")) {
                throw new KitException(where + " : " + Problem.of("marker_box_min_max"));
            }
            min = point(box.get("min"), where + ", box.min");
            max = point(box.get("max"), where + ", box.max");
            if (min.x() > max.x() || min.y() > max.y() || min.z() > max.z()) {
                throw new KitException(where + " : " + Problem.of("marker_box_order"));
            }
        }
        return new Marker(id, type, min, max, facing(o, type, where), params(o, type, where), links(o, where));
    }

    private static Facing facing(JsonObject o, MarkerType type, String where) {
        if (!o.has("facing")) {
            if (type.facing() == MarkerType.FacingRule.REQUIRED) {
                throw new KitException(where + " : " + Problem.of("marker_facing_required", type.id()));
            }
            return null;
        }
        if (type.facing() == MarkerType.FacingRule.NONE) {
            throw new KitException(where + " : " + Problem.of("marker_facing_unused", type.id()));
        }
        String value = text(o, "facing", where);
        Facing facing = Facing.parse(value);
        if (facing == null) {
            throw new KitException(where + " : " + Problem.of("marker_facing_unknown", value));
        }
        if (type.facing() == MarkerType.FacingRule.HORIZONTAL && !facing.horizontal()) {
            throw new KitException(where + " : " + Problem.of("marker_facing_horizontal", type.id()));
        }
        return facing;
    }

    private static MarkerParams params(JsonObject o, MarkerType type, String where) {
        Map<String, Object> values = new HashMap<>();
        Set<String> explicit = new HashSet<>();
        if (o.has("params")) {
            if (!o.get("params").isJsonObject()) {
                throw new KitException(where + " : " + Problem.of("marker_params_object"));
            }
            for (Map.Entry<String, JsonElement> entry : o.getAsJsonObject("params").entrySet()) {
                ParamSpec spec = type.param(entry.getKey());
                if (spec == null) {
                    throw new KitException(where + " : " + Problem.of("marker_param_unknown", entry.getKey(),
                            type.id(), type.params().stream().map(ParamSpec::name).toList()));
                }
                try {
                    values.put(spec.name(), spec.read(entry.getValue()));
                } catch (IllegalArgumentException e) {
                    throw new KitException(where + ".params." + spec.name() + " : " + e.getMessage());
                }
                explicit.add(spec.name());
            }
        }
        for (ParamSpec spec : type.params()) {
            if (!values.containsKey(spec.name()) && spec.fallback() != null) {
                values.put(spec.name(), spec.fallback());
            }
        }
        return new MarkerParams(values, explicit);
    }

    private static List<String> links(JsonObject o, String where) {
        if (!o.has("links")) {
            return List.of();
        }
        if (!o.get("links").isJsonArray()) {
            throw new KitException(where + " : " + Problem.of("marker_links_list"));
        }
        List<String> links = new ArrayList<>();
        for (JsonElement link : o.getAsJsonArray("links")) {
            if (!(link instanceof JsonPrimitive p && p.isString())) {
                throw new KitException(where + " : " + Problem.of("marker_links_list"));
            }
            if (links.contains(p.getAsString())) {
                throw new KitException(where + " : " + Problem.of("marker_link_duplicate", p.getAsString()));
            }
            links.add(p.getAsString());
        }
        return links;
    }

    private static BlockPoint point(JsonElement element, String where) {
        if (!element.isJsonArray() || element.getAsJsonArray().size() != 3) {
            throw new KitException(where + " : " + Problem.of("marker_int_coords"));
        }
        int[] c = new int[3];
        for (int i = 0; i < 3; i++) {
            JsonElement value = element.getAsJsonArray().get(i);
            if (!(value instanceof JsonPrimitive p && p.isNumber()) || p.getAsDouble() != Math.rint(p.getAsDouble())) {
                throw new KitException(where + " : " + Problem.of("marker_int_coords"));
            }
            c[i] = p.getAsInt();
        }
        return new BlockPoint(c[0], c[1], c[2]);
    }

    private static String text(JsonObject o, String name, String where) {
        JsonElement element = o.get(name);
        if (element instanceof JsonPrimitive p && p.isString()) {
            return p.getAsString();
        }
        throw new KitException(where + " : " +
                Problem.of(element == null ? "marker_text_missing" : "marker_text_expected", name));
    }
}
