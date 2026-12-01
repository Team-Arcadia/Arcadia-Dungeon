package com.arcadia.dungeon.integration.arcadiabuild;

import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.arcadia.dungeon.core.kit.marker.MarkerValidator;
import com.arcadia.dungeon.core.kit.marker.MarkerWriter;
import com.arcadia.dungeon.core.kit.marker.ParamSpec;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Marqueur en préparation dans la fenêtre « Marqueur » (client) : type, identifiant, orientation et
 * paramètres, tirés du schéma de {@code core} ({@link MarkerType}, {@link ParamSpec}). Ne sont envoyés que
 * les paramètres différents de leur défaut, comme on les écrirait à la main. La validation en direct
 * passe par le même lecteur et le même validateur que les kits ; le serveur revalide tout.
 */
final class MarkerDraft {

    static final List<MarkerType> TYPES = List.of(MarkerType.values());
    static final List<String> TYPE_IDS = TYPES.stream().map(MarkerType::id).toList();
    /** 0 : automatique (face cliquée) ou aucune. */
    static final List<String> FACINGS = List.of("auto", "north", "east", "south", "west", "up", "down");

    static final MarkerDraft INSTANCE = new MarkerDraft();

    int type;
    String id = "";
    int facing;
    boolean useSelection = true;
    boolean adjacent = true;
    private final Map<String, Object> values = new HashMap<>();

    private MarkerDraft() {}

    MarkerType type() {
        return TYPES.get(Math.max(0, Math.min(type, TYPES.size() - 1)));
    }

    void setType(int index) {
        if (index != type) {
            type = index;
            values.clear();
        }
    }

    /** Valeur affichée : Integer, Float, Boolean, String, ou l'indice d'un choix (Integer). */
    Object value(ParamSpec spec) {
        return values.getOrDefault(spec.name(), uiDefault(spec));
    }

    void set(ParamSpec spec, Object value) {
        values.put(spec.name(), value);
    }

    static Object uiDefault(ParamSpec spec) {
        Object fallback = spec.fallback();
        return switch (spec.kind()) {
            case INTEGER -> fallback == null ? 0 : (Integer) fallback;
            case NUMBER -> fallback == null ? 0f : ((Double) fallback).floatValue();
            case SECONDS -> fallback == null ? 0f : (Integer) fallback / 20f;
            case BOOLEAN -> fallback != null && (Boolean) fallback;
            case ID, ITEMS -> "";
            case CHOICE -> Math.max(0, spec.choices().indexOf((String) fallback));
            case SPAWNS -> List.of();
        };
    }

    /** Lignes d'entrées d'apparition, modifiables sur place par la fenêtre. */
    @SuppressWarnings("unchecked")
    List<SpawnEditor.Row> rows(ParamSpec spec) {
        return (List<SpawnEditor.Row>) values.computeIfAbsent(spec.name(), name -> new ArrayList<SpawnEditor.Row>());
    }

    /** Choix affiché d'un paramètre {@code choice}, par son identifiant. */
    String choice(String name) {
        ParamSpec spec = type().param(name);
        if (spec == null || spec.kind() != ParamSpec.Kind.CHOICE) {
            return "";
        }
        return spec.choices().get(Math.max(0, Math.min(spec.choices().size() - 1, (Integer) value(spec))));
    }

    /**
     * Vrai si le paramètre sert avec les autres valeurs du brouillon (vague : selon le mode et les entrées) ; un
     * paramètre qui ne sert pas n'est ni montré ni envoyé.
     */
    boolean relevant(ParamSpec spec) {
        return type() != MarkerType.WAVE_TRIGGER || SpawnEditor.relevant(this, spec);
    }

    /** Paramètres à écrire : ceux qui servent et diffèrent de leur défaut. */
    JsonObject params() {
        JsonObject o = new JsonObject();
        for (ParamSpec spec : type().params()) {
            Object v = value(spec);
            if (v.equals(uiDefault(spec)) || !relevant(spec)) {
                continue;
            }
            switch (spec.kind()) {
                case INTEGER -> o.addProperty(spec.name(), (Integer) v);
                case NUMBER, SECONDS -> o.addProperty(spec.name(), Math.round((Float) v * 1000) / 1000.0);
                case BOOLEAN -> o.addProperty(spec.name(), (Boolean) v);
                case ID -> o.addProperty(spec.name(), ((String) v).trim());
                case CHOICE -> o.addProperty(spec.name(), spec.choices().get((Integer) v));
                case ITEMS -> o.add(spec.name(), items((String) v));
                case SPAWNS -> o.add(spec.name(), SpawnEditor.json(rows(spec)));
            }
        }
        return o;
    }

    /** {@code minecraft:bread*3, minecraft:emerald} → liste d'objets ; un compte illisible est laissé au lecteur. */
    static JsonArray items(String text) {
        JsonArray array = new JsonArray();
        for (String part : text.split(",")) {
            String entry = part.trim();
            if (entry.isEmpty()) {
                continue;
            }
            JsonObject item = new JsonObject();
            int star = entry.lastIndexOf('*');
            item.addProperty("item", star < 0 ? entry : entry.substring(0, star).trim());
            if (star >= 0) {
                try {
                    item.addProperty("count", Integer.parseInt(entry.substring(star + 1).trim()));
                } catch (NumberFormatException e) {
                    item.addProperty("count", entry.substring(star + 1).trim());
                }
            }
            array.add(item);
        }
        return array;
    }

    /** Orientation à envoyer, vide si aucune ; {@code hitFace} : face du bloc cliqué, pour « auto ». */
    String facingFor(Direction hitFace) {
        MarkerType t = type();
        if (t.facing() == MarkerType.FacingRule.NONE) {
            return "";
        }
        if (facing > 0) {
            return FACINGS.get(facing);
        }
        if (hitFace == null) {
            return t.facing() == MarkerType.FacingRule.REQUIRED ? "north" : "";
        }
        if (t.facing() == MarkerType.FacingRule.HORIZONTAL && hitFace.getAxis().isVertical()) {
            return "";
        }
        return hitFace.getName();
    }

    /** Identifiant saisi, ou {@code <type>_<n>} libre parmi les marqueurs de la pièce. */
    String idFor(List<Marker> existing) {
        String typed = id.trim().toLowerCase(Locale.ROOT);
        if (!typed.isEmpty()) {
            return typed;
        }
        for (int n = 1; ; n++) {
            String candidate = type().id() + "_" + n;
            if (existing.stream().noneMatch(m -> m.id().equals(candidate))) {
                return candidate;
            }
        }
    }

    /** Reprend un marqueur existant pour le modifier. */
    void load(Marker marker) {
        type = TYPES.indexOf(marker.type());
        id = marker.id();
        facing = marker.facing() == null ? 0 : FACINGS.indexOf(marker.facing().id());
        values.clear();
        for (ParamSpec spec : marker.type().params()) {
            if (!marker.params().isExplicit(spec.name())) {
                continue;
            }
            Object raw = marker.params().values().get(spec.name());
            JsonElement written = MarkerWriter.value(spec, raw);
            switch (spec.kind()) {
                case INTEGER -> values.put(spec.name(), written.getAsInt());
                case NUMBER, SECONDS -> values.put(spec.name(), written.getAsFloat());
                case BOOLEAN -> values.put(spec.name(), written.getAsBoolean());
                case ID -> values.put(spec.name(), written.getAsString());
                case CHOICE -> values.put(spec.name(), Math.max(0, spec.choices().indexOf(written.getAsString())));
                case ITEMS -> {
                    List<String> parts = new ArrayList<>();
                    for (JsonElement e : written.getAsJsonArray()) {
                        JsonObject o = e.getAsJsonObject();
                        parts.add(o.get("item").getAsString() + "*" + o.get("count").getAsInt());
                    }
                    values.put(spec.name(), String.join(", ", parts));
                }
                case SPAWNS -> values.put(spec.name(), SpawnEditor.rows(marker.params().spawns(spec.name())));
            }
        }
    }

    /** Ce qu'envoient l'outil et la fenêtre (le serveur relit tout). */
    CompoundTag tag(String markerId, String facingId) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", markerId);
        tag.putString("type", type().id());
        if (!facingId.isEmpty()) {
            tag.putString("facing", facingId);
        }
        JsonObject params = params();
        if (!params.isEmpty()) {
            tag.putString("params", params.toString());
        }
        return tag;
    }

    /**
     * Raisons pour lesquelles ce marqueur serait refusé, ou laisserait la pièce invalide, s'il était
     * posé de {@code min} à {@code max} parmi {@code others} (le marqueur de même id est remplacé).
     */
    List<String> check(String piece, String markerId, String facingId, BlockPoint min, BlockPoint max,
                       List<Marker> others, int width, int height, int depth) {
        JsonObject json = new JsonObject();
        json.addProperty("id", markerId);
        json.addProperty("type", type().id());
        if (min.equals(max) || !type().allowsBox()) {
            json.add("pos", point(min));
        } else {
            JsonObject box = new JsonObject();
            box.add("min", point(min));
            box.add("max", point(max));
            json.add("box", box);
        }
        if (!facingId.isEmpty()) {
            json.addProperty("facing", facingId);
        }
        JsonObject params = params();
        if (!params.isEmpty()) {
            json.add("params", params);
        }
        Marker previous = others.stream().filter(m -> m.id().equals(markerId)).findFirst().orElse(null);
        if (previous != null && !previous.links().isEmpty()) {
            JsonArray links = new JsonArray();
            previous.links().forEach(links::add);
            json.add("links", links);
        }
        JsonArray array = new JsonArray();
        array.add(json);
        Marker marker;
        try {
            marker = MarkerParser.parse(array, piece).getFirst();
        } catch (KitException e) {
            return List.of(e.getMessage());
        }
        List<Marker> set = new ArrayList<>(others.stream().filter(m -> !m.id().equals(markerId)).toList());
        set.add(marker);
        String mine = "marqueur " + markerId + " ";
        return MarkerValidator.problems(piece, set, width, height, depth).stream()
                .filter(p -> p.contains(mine) || p.contains("« " + markerId + " »")).toList();
    }

    private static JsonArray point(BlockPoint p) {
        JsonArray a = new JsonArray();
        a.add(p.x());
        a.add(p.y());
        a.add(p.z());
        return a;
    }
}
