package com.arcadia.dungeon.core.kit.marker;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.List;

/**
 * Écrit des marqueurs au format du manifeste (schéma 2), relisible par {@link MarkerParser} :
 * seuls les paramètres écrits à la main ({@link MarkerParams#explicit}) sont repris, les durées
 * repassent en secondes. Sert à l'éditeur de salles et au transport vers le client.
 */
public final class MarkerWriter {

    private MarkerWriter() {}

    public static JsonArray write(List<Marker> markers) {
        JsonArray array = new JsonArray();
        markers.forEach(marker -> array.add(write(marker)));
        return array;
    }

    public static JsonObject write(Marker marker) {
        JsonObject o = new JsonObject();
        o.addProperty("id", marker.id());
        o.addProperty("type", marker.type().id());
        if (marker.isBox()) {
            JsonObject box = new JsonObject();
            box.add("min", point(marker.min()));
            box.add("max", point(marker.max()));
            o.add("box", box);
        } else {
            o.add("pos", point(marker.min()));
        }
        if (marker.facing() != null) {
            o.addProperty("facing", marker.facing().id());
        }
        JsonObject params = new JsonObject();
        for (ParamSpec spec : marker.type().params()) {
            if (marker.params().isExplicit(spec.name()) && marker.params().has(spec.name())) {
                params.add(spec.name(), value(spec, marker.params().values().get(spec.name())));
            }
        }
        if (!params.isEmpty()) {
            o.add("params", params);
        }
        if (!marker.links().isEmpty()) {
            JsonArray links = new JsonArray();
            marker.links().forEach(links::add);
            o.add("links", links);
        }
        return o;
    }

    /** Valeur d'un paramètre telle qu'elle s'écrit dans le manifeste (durées en secondes). */
    public static JsonElement value(ParamSpec spec, Object value) {
        return switch (spec.kind()) {
            case INTEGER -> new JsonPrimitive((Integer) value);
            case NUMBER -> number((Double) value);
            case SECONDS -> number((Integer) value / 20.0);
            case BOOLEAN -> new JsonPrimitive((Boolean) value);
            case ID, CHOICE -> new JsonPrimitive((String) value);
            case ITEMS -> {
                JsonArray items = new JsonArray();
                for (Object entry : (List<?>) value) {
                    ParamSpec.ItemSpec item = (ParamSpec.ItemSpec) entry;
                    JsonObject o = new JsonObject();
                    o.addProperty("item", item.item());
                    o.addProperty("count", item.count());
                    items.add(o);
                }
                yield items;
            }
            case SPAWNS -> {
                JsonArray entries = new JsonArray();
                for (Object entry : (List<?>) value) {
                    ParamSpec.SpawnEntry spawn = (ParamSpec.SpawnEntry) entry;
                    JsonObject o = new JsonObject();
                    o.addProperty("entity", spawn.entity());
                    o.addProperty("count", spawn.count());
                    if (spawn.level() != 1) {
                        o.addProperty("level", spawn.level());
                    }
                    entries.add(o);
                }
                yield entries;
            }
        };
    }

    private static JsonPrimitive number(double value) {
        return value == Math.rint(value) && Math.abs(value) < 1e15
                ? new JsonPrimitive((long) value) : new JsonPrimitive(value);
    }

    private static JsonArray point(BlockPoint point) {
        JsonArray array = new JsonArray();
        array.add(point.x());
        array.add(point.y());
        array.add(point.z());
        return array;
    }
}
