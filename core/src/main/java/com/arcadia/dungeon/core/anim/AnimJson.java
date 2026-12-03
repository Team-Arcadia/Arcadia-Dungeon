package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lecture, écriture et bornes d'un clip ({@code schema_version} {@value #SCHEMA_VERSION}). Clé =
 * {@code [tick, valeur, interpolation?, type de poignée?, gt, gv, dt, dv]}, valeurs par défaut omises (Bézier, auto
 * bornée). La lecture nettoie (tri, doublons, poids bornés), refuse les valeurs non finies et tout ce qui dépasse
 * les plafonds ; les champs inconnus de la racine sont gardés à la réécriture.
 */
public final class AnimJson {

    public static final int SCHEMA_VERSION = 1;
    /** Durée d'un clip au plus, en ticks (une minute). */
    public static final int MAX_LENGTH = 1200;
    public static final int MAX_BONES = ModelLimits.MAX_BONES;
    public static final int MAX_KEYS = 8192;
    public static final int MAX_LAYERS = 8;
    public static final int MAX_EVENTS = 64;
    public static final int MAX_MARKERS = 32;
    /** Octets du JSON d'un clip au plus. */
    public static final int MAX_JSON_BYTES = 256 * 1024;
    /** Clips publiés par modèle au plus. */
    public static final int MAX_STATES = 24;
    public static final int MAX_STATE_NAME = 32;
    public static final double MAX_ANGLE = 36_000;
    public static final double MAX_SCALE = 64;
    private static final Set<String> KNOWN = Set.of("schema_version", "model", "length", "end", "loop_from", "mode",
            "fade_in", "fade_out", "markers", "rig", "layers", "events");

    private AnimJson() {}

    /** Nom d'état valide (nom de fichier sûr) : {@code [a-z0-9_]}, 1 à {@value #MAX_STATE_NAME} caractères. */
    public static boolean validState(String state) {
        return state != null && state.length() <= MAX_STATE_NAME && ModelLimits.validName(state)
                && !ModelLimits.reservedName(state);
    }

    public static AnimClip parse(byte[] utf8) {
        if (utf8 == null || utf8.length > MAX_JSON_BYTES) {
            throw new DataException(Problem.of("clip_too_large", MAX_JSON_BYTES));
        }
        return parse(new String(utf8, StandardCharsets.UTF_8));
    }

    /** Lit et valide ; {@link DataException} si le texte est illisible ou hors bornes. */
    public static AnimClip parse(String text) {
        AnimClip clip = read(text);
        List<String> problems = problems(clip);
        if (!problems.isEmpty()) {
            // Tous les refus codés ; le message porte le premier.
            throw new DataException(problems);
        }
        return clip;
    }

    private static AnimClip read(String text) {
        JsonObject root;
        try {
            JsonElement element = JsonParser.parseString(text);
            if (!element.isJsonObject()) {
                throw new DataException(Problem.of("clip_object_expected"));
            }
            root = element.getAsJsonObject();
        } catch (DataException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            throw new DataException(Problem.of("clip_json_unreadable"));
        }
        try {
            int version = root.has("schema_version") ? root.get("schema_version").getAsInt() : -1;
            if (version != SCHEMA_VERSION) {
                throw new DataException(Problem.of("clip_schema_unsupported", version));
            }
            AnimClip clip = new AnimClip();
            clip.layers.clear();
            clip.model = str(root, "model", "");
            clip.length = integer(root, "length", 20);
            clip.end = index(AnimClip.ENDS, str(root, "end", "once"), "end");
            clip.loopFrom = integer(root, "loop_from", 0);
            clip.replace = switch (str(root, "mode", "overlay")) {
                case "overlay" -> false;
                case "replace" -> true;
                default -> throw new DataException(Problem.of("clip_mode_unknown"));
            };
            clip.fadeIn = integer(root, "fade_in", 0);
            clip.fadeOut = integer(root, "fade_out", 0);
            if (root.has("markers")) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("markers").entrySet()) {
                    clip.markers.put(e.getKey(), e.getValue().getAsInt());
                }
            }
            if (root.has("rig")) {
                for (Map.Entry<String, JsonElement> e : root.getAsJsonObject("rig").entrySet()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    if (o.has("shortest") && o.get("shortest").getAsBoolean()) {
                        clip.shortest.add(e.getKey());
                    }
                }
            }
            JsonArray layers = root.has("layers") ? root.getAsJsonArray("layers") : new JsonArray();
            if (layers.size() > MAX_LAYERS) {
                throw new DataException(Problem.of("clip_too_many_layers"));
            }
            int keys = 0;
            for (JsonElement le : layers) {
                JsonObject lo = le.getAsJsonObject();
                AnimClip.Layer layer = new AnimClip.Layer();
                layer.name = str(lo, "name", "base");
                layer.additive = switch (str(lo, "mode", "override")) {
                    case "override" -> false;
                    case "add" -> true;
                    default -> throw new DataException(Problem.of("clip_layer_mode_unknown"));
                };
                layer.weight = Math.max(0, Math.min(1, finite(lo.has("weight") ? lo.get("weight").getAsDouble() : 1)));
                layer.mute = lo.has("mute") && lo.get("mute").getAsBoolean();
                layer.solo = lo.has("solo") && lo.get("solo").getAsBoolean();
                if (lo.has("mask")) {
                    for (JsonElement m : lo.getAsJsonArray("mask")) {
                        layer.mask.add(m.getAsString());
                    }
                }
                JsonObject bones = lo.has("bones") ? lo.getAsJsonObject("bones") : new JsonObject();
                if (bones.size() > MAX_BONES) {
                    throw new DataException(Problem.of("clip_too_many_bones"));
                }
                for (Map.Entry<String, JsonElement> be : bones.entrySet()) {
                    for (Map.Entry<String, JsonElement> ce : be.getValue().getAsJsonObject().entrySet()) {
                        int channel = index(AnimClip.CHANNELS, ce.getKey(), "canal");
                        JsonArray list = ce.getValue().getAsJsonArray();
                        keys += list.size();
                        if (keys > MAX_KEYS) {
                            throw new DataException(Problem.of("clip_too_many_keys", MAX_KEYS));
                        }
                        AnimCurve curve = layer.curve(be.getKey(), channel, true);
                        for (JsonElement ke : list) {
                            JsonArray k = ke.getAsJsonArray();
                            // set() trie et remplace un doublon : la dernière clé d'un tick gagne.
                            AnimCurve.Key key = curve.set(k.get(0).getAsInt(), finite(k.get(1).getAsDouble()));
                            key.interp = k.size() > 2 ? index(AnimCurve.INTERP, k.get(2).getAsString(), "clip_interp_unknown")
                                    : AnimCurve.BEZIER;
                            key.handle = k.size() > 3 ? index(AnimCurve.HANDLES, k.get(3).getAsString(), "clip_handle_unknown")
                                    : AnimCurve.AUTO_CLAMPED;
                            if (k.size() > 7) {
                                key.lt = finite(k.get(4).getAsDouble());
                                key.lv = finite(k.get(5).getAsDouble());
                                key.rt = finite(k.get(6).getAsDouble());
                                key.rv = finite(k.get(7).getAsDouble());
                            }
                        }
                        curve.recalc();
                    }
                }
                layer.prune();
                clip.layers.add(layer);
            }
            if (clip.layers.isEmpty()) {
                clip.layers.add(new AnimClip.Layer());
            }
            if (root.has("events")) {
                for (JsonElement ee : root.getAsJsonArray("events")) {
                    JsonObject eo = ee.getAsJsonObject();
                    clip.events.add(new AnimClip.Event(integer(eo, "at", 0), str(eo, "type", "marker"),
                            str(eo, "id", ""), str(eo, "bone", "")));
                    if (clip.events.size() > MAX_EVENTS) {
                        throw new DataException(Problem.of("clip_too_many_events"));
                    }
                }
                clip.events.sort((a, b) -> Integer.compare(a.at(), b.at()));
            }
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                // Champs inconnus : seules les valeurs simples sont gardées (rien de profond n'est republié).
                if (!KNOWN.contains(e.getKey()) && clip.extra.size() < 16 && e.getValue().toString().length() <= 256) {
                    clip.extra.add(e.getKey(), e.getValue());
                }
            }
            return clip;
        } catch (DataException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new DataException(Problem.of("clip_field_bad"));
        }
    }

    private static double finite(double v) {
        if (!Double.isFinite(v)) {
            throw new DataException(Problem.of("clip_not_finite"));
        }
        return v;
    }

    private static String str(JsonObject o, String key, String fallback) {
        return o.has(key) ? o.get(key).getAsString() : fallback;
    }

    private static int integer(JsonObject o, String key, int fallback) {
        return o.has(key) ? o.get(key).getAsInt() : fallback;
    }

    private static int index(String[] names, String name, String what) {
        for (int i = 0; i < names.length; i++) {
            if (names[i].equals(name)) {
                return i;
            }
        }
        throw new DataException(Problem.of(what, name));
    }

    /** Problèmes d'un clip (vide : il est dans les bornes). */
    public static List<String> problems(AnimClip clip) {
        List<String> out = new ArrayList<>();
        if (clip.length < 1 || clip.length > MAX_LENGTH) {
            out.add(Problem.of("clip_length_range", MAX_LENGTH));
        }
        if (clip.loopFrom < 0 || clip.loopFrom >= Math.max(1, clip.length)) {
            out.add(Problem.of("clip_loop_outside"));
        }
        if (clip.fadeIn < 0 || clip.fadeIn > 200 || clip.fadeOut < 0 || clip.fadeOut > 200) {
            out.add(Problem.of("clip_fade_range"));
        }
        if (!clip.model.isEmpty() && !ModelLimits.validName(clip.model)) {
            out.add(Problem.of("clip_model_name"));
        }
        if (clip.layers.isEmpty() || clip.layers.size() > MAX_LAYERS) {
            out.add(Problem.of("clip_layer_count"));
        }
        if (clip.bones().size() > MAX_BONES) {
            out.add(Problem.of("clip_bone_count"));
        }
        if (clip.keyCount() > MAX_KEYS) {
            out.add(Problem.of("clip_key_count", MAX_KEYS));
        }
        if (clip.markers.size() > MAX_MARKERS || clip.events.size() > MAX_EVENTS) {
            out.add(Problem.of("clip_marker_count"));
        }
        clip.markers.forEach((name, at) -> {
            if (!ModelLimits.validName(name) || at < 0 || at > clip.length) {
                out.add(Problem.of("clip_marker_invalid", name));
            }
        });
        for (String bone : clip.shortest) {
            if (!ModelLimits.validName(bone)) {
                out.add(Problem.of("clip_bone_invalid"));
            }
        }
        for (AnimClip.Layer l : clip.layers) {
            if (l.name.length() > MAX_STATE_NAME || !(l.weight >= 0 && l.weight <= 1) || l.mask.size() > MAX_BONES) {
                out.add(Problem.of("clip_layer_invalid"));
            }
            for (String bone : l.mask) {
                if (!ModelLimits.validName(bone)) {
                    out.add(Problem.of("clip_mask_invalid"));
                }
            }
            for (Map.Entry<String, AnimCurve[]> e : l.bones.entrySet()) {
                if (!ModelLimits.validName(e.getKey())) {
                    out.add(Problem.of("clip_bone_named_invalid", e.getKey()));
                    continue;
                }
                for (int ch = 0; ch < AnimClip.CHANNEL_COUNT; ch++) {
                    AnimCurve c = e.getValue()[ch];
                    if (c == null) {
                        continue;
                    }
                    double max = ch < 3 ? MAX_ANGLE : ch < 6 ? ModelLimits.MAX_COORD : MAX_SCALE;
                    double min = ch < 6 ? -max : 0;
                    for (AnimCurve.Key k : c.keys()) {
                        boolean ok = k.tick >= 0 && k.tick <= clip.length && k.value >= min && k.value <= max
                                && Double.isFinite(k.lt) && Double.isFinite(k.lv) && Double.isFinite(k.rt)
                                && Double.isFinite(k.rv) && Math.abs(k.lv) <= 4 * MAX_ANGLE
                                && Math.abs(k.rv) <= 4 * MAX_ANGLE && Math.abs(k.lt) <= MAX_LENGTH
                                && Math.abs(k.rt) <= MAX_LENGTH;
                        if (!ok) {
                            out.add(Problem.of("clip_key_range", e.getKey(), AnimClip.CHANNELS[ch], k.tick));
                            break;
                        }
                    }
                }
            }
        }
        for (AnimClip.Event ev : clip.events) {
            String refused = AnimEvents.problem(ev.type(), ev.id());
            if (ev.at() < 0 || ev.at() > clip.length || !ev.bone().isEmpty() && !ModelLimits.validName(ev.bone())) {
                out.add(Problem.of("clip_event_invalid", ev.at()));
            } else if (refused != null) {
                // Contexte « tick N » devant le refus codé de l'événement.
                out.add("tick " + ev.at() + " : " + refused);
            }
        }
        // Un éclair ou une secousse rejoué par une boucle courte : stroboscope, secousse permanente.
        int period = clip.length - Math.max(0, clip.loopFrom);
        if (clip.end == AnimClip.LOOP && period < AnimEvents.MIN_LOOP_FOR_FLASH) {
            for (AnimClip.Event ev : clip.events) {
                if (AnimEvents.harsh(ev.type(), ev.id()) && ev.at() >= clip.loopFrom) {
                    out.add(Problem.of("clip_flash_loop", ev.type(), ev.id(), ev.at(), AnimEvents.MIN_LOOP_FOR_FLASH,
                            period));
                    break;
                }
            }
        }
        return out.size() > 12 ? out.subList(0, 12) : out;
    }

    /** Texte stable, relu à l'identique. */
    public static String write(AnimClip clip) {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", SCHEMA_VERSION);
        root.addProperty("model", clip.model);
        root.addProperty("length", clip.length);
        root.addProperty("end", AnimClip.ENDS[clip.end]);
        root.addProperty("loop_from", clip.loopFrom);
        root.addProperty("mode", clip.replace ? "replace" : "overlay");
        root.addProperty("fade_in", clip.fadeIn);
        root.addProperty("fade_out", clip.fadeOut);
        JsonObject markers = new JsonObject();
        clip.markers.forEach(markers::addProperty);
        root.add("markers", markers);
        JsonObject rig = new JsonObject();
        for (String bone : clip.shortest) {
            JsonObject o = new JsonObject();
            o.addProperty("shortest", true);
            rig.add(bone, o);
        }
        root.add("rig", rig);
        JsonArray layers = new JsonArray();
        for (AnimClip.Layer l : clip.layers) {
            JsonObject lo = new JsonObject();
            lo.addProperty("name", l.name);
            lo.addProperty("mode", l.additive ? "add" : "override");
            lo.addProperty("weight", l.weight);
            if (l.mute) {
                lo.addProperty("mute", true);
            }
            if (l.solo) {
                lo.addProperty("solo", true);
            }
            if (!l.mask.isEmpty()) {
                JsonArray mask = new JsonArray();
                l.mask.forEach(mask::add);
                lo.add("mask", mask);
            }
            JsonObject bones = new JsonObject();
            l.bones.forEach((bone, curves) -> {
                JsonObject bo = new JsonObject();
                for (int ch = 0; ch < AnimClip.CHANNEL_COUNT; ch++) {
                    if (curves[ch] == null || curves[ch].isEmpty()) {
                        continue;
                    }
                    JsonArray list = new JsonArray();
                    for (AnimCurve.Key k : curves[ch].keys()) {
                        JsonArray ka = new JsonArray();
                        ka.add(k.tick);
                        ka.add(number(k.value));
                        boolean manual = k.handle == AnimCurve.FREE || k.handle == AnimCurve.ALIGNED;
                        if (k.interp != AnimCurve.BEZIER || k.handle != AnimCurve.AUTO_CLAMPED) {
                            ka.add(AnimCurve.INTERP[k.interp]);
                        }
                        if (k.handle != AnimCurve.AUTO_CLAMPED) {
                            ka.add(AnimCurve.HANDLES[k.handle]);
                        }
                        if (manual) {
                            ka.add(number(k.lt));
                            ka.add(number(k.lv));
                            ka.add(number(k.rt));
                            ka.add(number(k.rv));
                        }
                        list.add(ka);
                    }
                    bo.add(AnimClip.CHANNELS[ch], list);
                }
                if (bo.size() > 0) {
                    bones.add(bone, bo);
                }
            });
            lo.add("bones", bones);
            layers.add(lo);
        }
        root.add("layers", layers);
        JsonArray events = new JsonArray();
        for (AnimClip.Event e : clip.events) {
            JsonObject eo = new JsonObject();
            eo.addProperty("at", e.at());
            eo.addProperty("type", e.type());
            eo.addProperty("id", e.id());
            if (!e.bone().isEmpty()) {
                eo.addProperty("bone", e.bone());
            }
            events.add(eo);
        }
        root.add("events", events);
        for (Map.Entry<String, JsonElement> e : clip.extra.entrySet()) {
            root.add(e.getKey(), e.getValue());
        }
        return root.toString();
    }

    /** Quatre décimales : assez pour un angle ou un pixel, et un fichier qui reste court. */
    private static JsonPrimitive number(double v) {
        double r = Math.rint(v * 10_000.0) / 10_000.0;
        return r == Math.rint(r) ? new JsonPrimitive((long) r) : new JsonPrimitive(r);
    }
}
