package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.arcadia.dungeon.core.anim.BedrockSampler.Raw;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Lecture du format d'animation Bedrock pour {@link BedrockAnim} (voir sa documentation). */
final class BedrockAnimReader {

    private BedrockAnimReader() {}
    /** Clips du fichier, par nom d'état : le dernier segment du nom d'animation, ramené à {@code [a-z0-9_]}. */
    static Map<String, AnimClip> read(String text) {
        Map<String, AnimClip> out = new LinkedHashMap<>();
        try {
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            if (!root.has("animations") || !root.get("animations").isJsonObject()) {
                throw new DataException(Problem.of("bedrock_no_animations"));
            }
            JsonObject animations = root.getAsJsonObject("animations");
            if (animations.size() > 4 * AnimJson.MAX_STATES) {
                throw new DataException(Problem.of("bedrock_too_many_anims"));
            }
            for (Map.Entry<String, JsonElement> e : animations.entrySet()) {
                String full = e.getKey();
                String name = ModelLimits.cleanName(full.substring(full.lastIndexOf('.') + 1), "animation");
                name = name.length() > AnimJson.MAX_STATE_NAME ? name.substring(0, AnimJson.MAX_STATE_NAME) : name;
                // Deux noms qui se nettoient pareil (« Walk », « walk ») : le second prend un suffixe, rien n'est perdu.
                out.put(freeName(name, out.keySet()), clip(e.getValue().getAsJsonObject()));
            }
        } catch (DataException e) {
            throw e;
        } catch (RuntimeException | StackOverflowError e) {
            throw new DataException(Problem.of("bedrock_unreadable"));
        }
        return out;
    }

    /**
     * Nom libre pour une animation lue : {@code name}, ou {@code name_2}, {@code name_3}… s'il est déjà pris (le nom
     * est raccourci au besoin pour tenir dans {@link AnimJson#MAX_STATE_NAME}).
     */
    static String freeName(String name, java.util.Set<String> taken) {
        String out = name;
        for (int n = 2; taken.contains(out); n++) {
            String suffix = "_" + n;
            out = name.substring(0, Math.min(name.length(), AnimJson.MAX_STATE_NAME - suffix.length())) + suffix;
        }
        return out;
    }

    private static AnimClip clip(JsonObject a) {
        AnimClip kept = BedrockExtra.embedded(a);
        if (kept != null && BedrockExtra.intact(a)) {
            // Fichier tel qu'exporté : le clip d'origine, couches et poignées comprises.
            return kept;
        }
        AnimClip clip = new AnimClip();
        clip.end = AnimClip.ONCE;
        if (a.has("loop")) {
            JsonElement loop = a.get("loop");
            if (loop.getAsJsonPrimitive().isBoolean()) {
                clip.end = loop.getAsBoolean() ? AnimClip.LOOP : AnimClip.ONCE;
            } else if ("hold_on_last_frame".equals(loop.getAsString())) {
                clip.end = AnimClip.HOLD;
            } else if ("true".equals(loop.getAsString())) {
                clip.end = AnimClip.LOOP;
            }
        }
        clip.replace = a.has("override_previous_animation") && a.get("override_previous_animation").getAsBoolean();
        int last = 0;
        double seconds = a.has("animation_length") ? number(a.get("animation_length")) : 0;
        int given = (int) Math.max(0, Math.min(AnimJson.MAX_LENGTH, Math.round(seconds * 20)));
        if (a.has("bones")) {
            // Plafonds tenus pendant la lecture (et pas seulement à la validation du clip, qui vient après) : un
            // fichier de quelques Mio peut sinon demander des dizaines de millions de clés avant d'être refusé.
            if (a.getAsJsonObject("bones").size() > AnimJson.MAX_BONES) {
                throw new DataException(Problem.of("bedrock_too_many_bones", AnimJson.MAX_BONES));
            }
            int[] keysLeft = {AnimJson.MAX_KEYS};
            for (Map.Entry<String, JsonElement> b : a.getAsJsonObject("bones").entrySet()) {
                String bone = ModelLimits.cleanName(b.getKey(), "bone");
                JsonObject channels = b.getValue().getAsJsonObject();
                for (int group = 0; group < 3; group++) {
                    if (channels.has(BedrockAnim.CHANNELS[group])) {
                        last = Math.max(last, channel(clip, bone, group, channels.get(BedrockAnim.CHANNELS[group]), given,
                                keysLeft));
                    }
                }
            }
        }
        last = Math.max(last, events(clip, a, "sound_effects", AnimEvents.SOUND));
        last = Math.max(last, events(clip, a, "particle_effects", AnimEvents.FX));
        // Sans longueur écrite, le format prend le temps de la dernière clé ou du dernier événement.
        clip.length = Math.max(1, Math.min(AnimJson.MAX_LENGTH, Math.max(last, given)));
        clip.base().prune();
        if (kept != null) {
            // Partie Bedrock retouchée ailleurs : ses clés comptent, la section redonne ce que Bedrock ne dit pas.
            BedrockExtra.merge(clip, kept);
        }
        return clip;
    }

    /** Une clé lue : valeurs d'arrivée et de départ (égales sans saut), courbe ou non. */
    private record Frame(double[] pre, double[] post, boolean curved) {}

    /** Retire des clés du budget du clip ; refus dès qu'il est dépassé. */
    static void spend(int[] keysLeft, int keys) {
        keysLeft[0] -= keys;
        if (keysLeft[0] < 0) {
            throw new DataException(Problem.of("bedrock_too_many_keys", AnimJson.MAX_KEYS));
        }
    }

    /**
     * Lit un canal d'un os ; rend le tick de sa dernière clé. {@code keysLeft} : clés que le clip peut encore
     * recevoir, décompté ici.
     */
    private static int channel(AnimClip clip, String bone, int group, JsonElement element, int given,
                               int[] keysLeft) {
        TreeMap<Integer, Raw> raws = new TreeMap<>();
        TreeMap<Integer, Frame> frames = new TreeMap<>();
        if (element.isJsonObject() && !frame(element.getAsJsonObject())) {
            JsonObject keys = element.getAsJsonObject();
            if (keys.size() > AnimJson.MAX_KEYS) {
                throw new DataException(Problem.of("bedrock_key_overflow"));
            }
            for (Map.Entry<String, JsonElement> k : keys.entrySet()) {
                double seconds;
                try {
                    seconds = Double.parseDouble(k.getKey().trim());
                } catch (NumberFormatException e) {
                    throw new DataException(Problem.of("bedrock_key_unreadable", clean(k.getKey())));
                }
                if (!(seconds >= 0) || seconds * 20 > AnimJson.MAX_LENGTH) {
                    throw new DataException(Problem.of("bedrock_key_time"));
                }
                raws.put((int) Math.round(seconds * 20), read(k.getValue()));
            }
        } else {
            raws.put(0, read(element));
        }
        boolean timed = false;
        for (Raw raw : raws.values()) {
            timed |= raw.timed();
        }
        if (timed) {
            return BedrockSampler.sampled(clip, bone, group, raws, given, keysLeft);
        }
        // Trois axes par clé, et au plus une clé de palier ajoutée un tick avant chacune.
        spend(keysLeft, 3 * raws.size());
        raws.forEach((tick, raw) -> frames.put(tick, new Frame(Raw.at(raw.pre(), 0), Raw.at(raw.post(), 0),
                raw.curved())));
        AnimCurve.Key[][] made = new AnimCurve.Key[frames.size()][3];
        Frame previous = null;
        int previousTick = -1;
        int i = 0;
        for (Map.Entry<Integer, Frame> f : frames.entrySet()) {
            int tick = f.getKey();
            Frame frame = f.getValue();
            boolean jump = !same(frame.pre(), frame.post());
            if (jump && previous != null && same(previous.post(), frame.pre())) {
                // La valeur d'avant tient jusqu'à cette clé : la clé précédente est un palier.
                for (int axis = 0; axis < 3; axis++) {
                    made[i - 1][axis].interp = AnimCurve.STEP;
                }
            } else if (jump && tick - 1 > previousTick) {
                // Saut depuis une autre valeur que la clé précédente : une clé en palier un tick plus tôt.
                spend(keysLeft, 3);
                for (int axis = 0; axis < 3; axis++) {
                    int ch = group * 3 + axis;
                    AnimCurve.Key k = clip.base().curve(bone, ch, true).set(tick - 1,
                            BbAnim.sign(ch, false) * frame.pre()[axis]);
                    k.interp = AnimCurve.STEP;
                    if (previous != null && made[i - 1][axis].interp != AnimCurve.STEP && frame.curved()) {
                        made[i - 1][axis].interp = AnimCurve.BEZIER;
                        made[i - 1][axis].handle = AnimCurve.AUTO;
                    }
                }
            }
            for (int axis = 0; axis < 3; axis++) {
                int ch = group * 3 + axis;
                AnimCurve.Key k = clip.base().curve(bone, ch, true).set(tick, BbAnim.sign(ch, false) * frame.post()[axis]);
                k.interp = frame.curved() ? AnimCurve.BEZIER : AnimCurve.LINEAR;
                k.handle = AnimCurve.AUTO;
                made[i][axis] = k;
                // Un segment est courbe dès que l'une de ses deux clés l'est.
                if (frame.curved() && i > 0 && made[i - 1][axis].interp == AnimCurve.LINEAR
                        && !(jump && tick - 1 > previousTick)) {
                    made[i - 1][axis].interp = AnimCurve.BEZIER;
                }
            }
            previous = frame;
            previousTick = tick;
            i++;
        }
        for (int axis = 0; axis < 3; axis++) {
            clip.base().curve(bone, group * 3 + axis, true).recalc();
        }
        return frames.isEmpty() ? 0 : frames.lastKey();
    }

    /** Vrai si l'objet est une clé ({@code pre}, {@code post}, {@code lerp_mode}) et non une table de temps. */
    private static boolean frame(JsonObject o) {
        return o.has("post") || o.has("pre") || o.has("lerp_mode");
    }

    private static Raw read(JsonElement value) {
        if (value.isJsonObject()) {
            JsonObject o = value.getAsJsonObject();
            Molang.Expr[] post = o.has("post") ? triple(o.get("post")) : null;
            Molang.Expr[] pre = o.has("pre") ? triple(o.get("pre")) : null;
            if (post == null && pre == null) {
                throw new DataException(Problem.of("bedrock_key_empty"));
            }
            return new Raw(pre == null ? post : pre, post == null ? pre : post,
                    o.has("lerp_mode") && "catmullrom".equals(o.get("lerp_mode").getAsString()));
        }
        Molang.Expr[] v = triple(value);
        return new Raw(v, v, false);
    }

    private static Molang.Expr[] triple(JsonElement value) {
        if (value.isJsonArray()) {
            JsonArray array = value.getAsJsonArray();
            if (array.size() == 1) {
                Molang.Expr v = expression(array.get(0));
                return new Molang.Expr[] {v, v, v};
            }
            if (array.size() != 3) {
                throw new DataException(Problem.of("bedrock_three_values"));
            }
            return new Molang.Expr[] {expression(array.get(0)), expression(array.get(1)), expression(array.get(2))};
        }
        // Un seul nombre : la même valeur sur les trois axes (échelle uniforme).
        Molang.Expr v = expression(value);
        return new Molang.Expr[] {v, v, v};
    }

    private static boolean same(double[] a, double[] b) {
        return Math.abs(a[0] - b[0]) < BedrockAnim.EPSILON && Math.abs(a[1] - b[1]) < BedrockAnim.EPSILON && Math.abs(a[2] - b[2]) < BedrockAnim.EPSILON;
    }

    /** Événements d'une table {@code "<secondes>": {effect, locator}} (ou une liste de tels objets) ; hors liste blanche : ignorés. */
    private static int events(AnimClip clip, JsonObject a, String field, String type) {
        if (!a.has(field) || !a.get(field).isJsonObject()) {
            return 0;
        }
        int last = 0;
        for (Map.Entry<String, JsonElement> e : a.getAsJsonObject(field).entrySet()) {
            int tick;
            try {
                tick = (int) Math.round(Double.parseDouble(e.getKey().trim()) * 20);
            } catch (NumberFormatException ex) {
                continue;
            }
            if (tick < 0 || tick > AnimJson.MAX_LENGTH) {
                continue;
            }
            List<JsonElement> entries = new ArrayList<>();
            if (e.getValue().isJsonArray()) {
                e.getValue().getAsJsonArray().forEach(entries::add);
            } else {
                entries.add(e.getValue());
            }
            for (JsonElement entry : entries) {
                if (!entry.isJsonObject() || !entry.getAsJsonObject().has("effect")
                        || clip.events.size() >= AnimJson.MAX_EVENTS) {
                    continue;
                }
                JsonObject o = entry.getAsJsonObject();
                String id = o.get("effect").getAsString();
                if (AnimEvents.problem(type, id) != null) {
                    continue;
                }
                String bone = o.has("locator") ? ModelLimits.cleanName(o.get("locator").getAsString(), "") : "";
                clip.events.add(new AnimClip.Event(tick, type, id, bone));
                last = Math.max(last, tick);
            }
        }
        return last;
    }

    /** Une valeur du fichier : un nombre, ou un texte analysé par {@link Molang} (refus qui nomme l'expression). */
    private static Molang.Expr expression(JsonElement e) {
        if (e.getAsJsonPrimitive().isNumber()) {
            double v = e.getAsDouble();
            if (!Double.isFinite(v)) {
                throw new DataException(Problem.of("bedrock_not_finite"));
            }
            return Molang.constant(v);
        }
        return Molang.parse(e.getAsString());
    }

    /** Valeur qui ne peut pas dépendre du temps (la durée de l'animation). */
    private static double number(JsonElement e) {
        Molang.Expr expr = expression(e);
        if (expr.timed()) {
            throw new DataException(Problem.of("bedrock_time_dependent",
                    Molang.show(expr.source(), Molang.SHOWN)));
        }
        return expr.at(0);
    }

    private static String clean(String text) {
        String cut = text.length() > 24 ? text.substring(0, 24) : text;
        return cut.replaceAll("[^0-9A-Za-z._ -]", "?");
    }
}
