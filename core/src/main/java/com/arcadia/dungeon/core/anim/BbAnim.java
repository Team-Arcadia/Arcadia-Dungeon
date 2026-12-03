package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Passerelle des animations d'un fichier {@code .bbmodel} (du JSON ; aucun code tiers repris). Lecture : tableau
 * {@code animations}, pistes par os (rotation, position, échelle), temps en secondes ramené en ticks, interpolations
 * palier / linéaire / lissée / Bézier, boucle. Écriture : les clips ajoutés au fichier produit par l'export du modèle.
 *
 * <p>Signes : le fichier est au format 4.x tant que {@code meta.format_version} est inférieur à 5 ; depuis 5.0 les
 * clés suivent le repère des os du modeleur (x et y inversés par rapport aux os du jeu, pour la rotation comme pour
 * la position), avant 5.0 la rotation est déjà dans le sens du jeu et seule la position y est inversée. Une seule
 * fonction de signes, {@link #sign}, sert dans les deux sens. Les valeurs calculées (expressions) sont refusées.
 */
public final class BbAnim {

    private static final String[] BB_CHANNELS = {"rotation", "position", "scale"};

    private BbAnim() {}

    /** Signe à appliquer à un canal du clip (0 à 8) pour passer du fichier au jeu, et inversement. */
    static int sign(int channel, boolean v5) {
        if (channel < 3) {
            return v5 && channel < 2 ? -1 : 1;
        }
        if (channel < 6) {
            return channel == 4 || v5 && channel == 3 ? -1 : 1;
        }
        return 1;
    }

    /** Clips du fichier, par nom d'animation ramené à {@code [a-z0-9_]}. */
    public static Map<String, AnimClip> read(String bbmodel) {
        Map<String, AnimClip> out = new LinkedHashMap<>();
        try {
            JsonObject root = JsonParser.parseString(bbmodel).getAsJsonObject();
            boolean v5 = v5(root);
            if (!root.has("animations")) {
                return out;
            }
            if (root.getAsJsonArray("animations").size() > 4 * AnimJson.MAX_STATES) {
                throw new DataException(Problem.of("bb_too_many_anims"));
            }
            for (JsonElement ae : root.getAsJsonArray("animations")) {
                JsonObject a = ae.getAsJsonObject();
                AnimClip clip = new AnimClip();
                String name = ModelLimits.cleanName(a.has("name") ? a.get("name").getAsString() : "", "animation");
                name = name.length() > AnimJson.MAX_STATE_NAME ? name.substring(0, AnimJson.MAX_STATE_NAME) : name;
                double seconds = a.has("length") ? a.get("length").getAsDouble() : 1;
                clip.length = (int) Math.max(1, Math.min(AnimJson.MAX_LENGTH, Math.round(seconds * 20)));
                String loop = a.has("loop") ? a.get("loop").getAsString() : "once";
                clip.end = loop.equals("loop") ? AnimClip.LOOP : loop.equals("hold") ? AnimClip.HOLD : AnimClip.ONCE;
                // Plafonds tenus pendant la lecture : os, puis total de clés du clip (les mêmes que ceux d'un clip).
                int keys = 0;
                if (a.has("animators")) {
                    if (a.getAsJsonObject("animators").size() > AnimJson.MAX_BONES) {
                        throw new DataException(Problem.of("bb_too_many_anim_bones", AnimJson.MAX_BONES));
                    }
                    for (Map.Entry<String, JsonElement> e : a.getAsJsonObject("animators").entrySet()) {
                        JsonObject animator = e.getValue().getAsJsonObject();
                        if (animator.has("type") && !animator.get("type").getAsString().equals("bone")
                                || !animator.has("keyframes")) {
                            continue;
                        }
                        String bone = ModelLimits.cleanName(animator.has("name") ? animator.get("name").getAsString()
                                : e.getKey(), "bone");
                        keys += 3 * animator.getAsJsonArray("keyframes").size();
                        if (keys > AnimJson.MAX_KEYS) {
                            throw new DataException(Problem.of("bb_too_many_keys", AnimJson.MAX_KEYS));
                        }
                        for (JsonElement ke : animator.getAsJsonArray("keyframes")) {
                            key(clip, bone, ke.getAsJsonObject(), v5);
                        }
                    }
                }
                clip.length = Math.min(AnimJson.MAX_LENGTH, clip.length);
                // Les poignées automatiques dépendent du type de la clé, posé après son insertion : recalcul final.
                for (AnimCurve[] curves : clip.base().bones.values()) {
                    for (AnimCurve c : curves) {
                        if (c != null) {
                            c.recalc();
                        }
                    }
                }
                // Deux noms qui se nettoient pareil : le second prend un suffixe, rien n'est perdu.
                out.put(BedrockAnim.freeName(name, out.keySet()), clip);
            }
        } catch (DataException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new DataException(Problem.of("bb_anims_unreadable"));
        }
        return out;
    }

    private static boolean v5(JsonObject root) {
        try {
            String v = root.getAsJsonObject("meta").get("format_version").getAsString();
            return Integer.parseInt(v.substring(0, v.indexOf('.') < 0 ? v.length() : v.indexOf('.'))) >= 5;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static void key(AnimClip clip, String bone, JsonObject k, boolean v5) {
        String channelName = k.get("channel").getAsString();
        int group = channelName.equals("rotation") ? 0 : channelName.equals("position") ? 1
                : channelName.equals("scale") ? 2 : -1;
        if (group < 0) {
            return;
        }
        double seconds = k.get("time").getAsDouble();
        if (!(seconds >= 0) || seconds * 20 > AnimJson.MAX_LENGTH) {
            throw new DataException(Problem.of("bb_key_time", AnimJson.MAX_LENGTH / 20));
        }
        int tick = (int) Math.round(seconds * 20);
        clip.length = Math.max(clip.length, tick);
        JsonObject point = k.getAsJsonArray("data_points").get(0).getAsJsonObject();
        String interp = k.has("interpolation") ? k.get("interpolation").getAsString() : "linear";
        boolean bezier = interp.equals("bezier");
        for (int axis = 0; axis < 3; axis++) {
            int ch = group * 3 + axis;
            String field = axis == 0 ? "x" : axis == 1 ? "y" : "z";
            if (!point.has(field)) {
                continue;
            }
            AnimCurve.Key key = clip.base().curve(bone, ch, true).set(tick, sign(ch, v5) * number(point.get(field)));
            key.interp = interp.equals("step") ? AnimCurve.STEP : interp.equals("linear") ? AnimCurve.LINEAR
                    : AnimCurve.BEZIER;
            if (!bezier && key.interp == AnimCurve.BEZIER) {
                // « catmullrom » (lissée) : tangentes calculées depuis les voisines.
                key.handle = AnimCurve.AUTO;
            }
            if (bezier && k.has("bezier_left_time")) {
                key.handle = AnimCurve.FREE;
                key.lt = k.getAsJsonArray("bezier_left_time").get(axis).getAsDouble() * 20;
                key.rt = k.getAsJsonArray("bezier_right_time").get(axis).getAsDouble() * 20;
                key.lv = sign(ch, v5) * k.getAsJsonArray("bezier_left_value").get(axis).getAsDouble();
                key.rv = sign(ch, v5) * k.getAsJsonArray("bezier_right_value").get(axis).getAsDouble();
            }
        }
    }

    /** Constante seulement : une expression calculée est refusée avec un message clair. */
    private static double number(JsonElement e) {
        try {
            double v = e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : Double.parseDouble(e.getAsString().trim());
            if (Double.isFinite(v)) {
                return v;
            }
        } catch (RuntimeException ignored) {
            // Texte non numérique : expression.
        }
        throw new DataException(Problem.of("bb_computed_value"));
    }

    /**
     * Ajoute des clips au texte d'un {@code .bbmodel} écrit par l'export du modèle {@code modelName} (mêmes
     * identifiants d'os). Les couches sont aplaties : chaque canal clé est écrit avec ses clés de la première couche
     * qui le porte, les autres canaux du même groupe (rotation, position, échelle) prennent leur valeur évaluée.
     */
    public static String attach(String bbmodel, String modelName, Map<String, AnimClip> clips) {
        JsonObject root = JsonParser.parseString(bbmodel).getAsJsonObject();
        boolean v5 = v5(root);
        JsonArray animations = new JsonArray();
        clips.forEach((name, clip) -> {
            JsonObject a = new JsonObject();
            a.addProperty("uuid", uuid(modelName, "animation", name));
            a.addProperty("name", name);
            a.addProperty("loop", AnimClip.ENDS[clip.end]);
            a.addProperty("override", clip.replace);
            a.addProperty("length", clip.length / 20.0);
            a.addProperty("snapping", 20);
            a.addProperty("selected", false);
            JsonObject animators = new JsonObject();
            for (String bone : clip.bones()) {
                JsonObject animator = new JsonObject();
                animator.addProperty("name", bone);
                animator.addProperty("type", "bone");
                JsonArray keyframes = new JsonArray();
                for (int group = 0; group < 3; group++) {
                    java.util.TreeMap<Integer, AnimCurve.Key> ticks = new java.util.TreeMap<>();
                    for (int axis = 0; axis < 3; axis++) {
                        for (AnimClip.Layer l : clip.layers) {
                            AnimCurve c = l.curve(bone, group * 3 + axis, false);
                            if (c != null) {
                                c.keys().forEach(k -> ticks.putIfAbsent(k.tick, k));
                                break;
                            }
                        }
                    }
                    for (Map.Entry<Integer, AnimCurve.Key> t : ticks.entrySet()) {
                        // Poignées par axe : celles de la clé de cet axe à ce tick, s'il en a une.
                        AnimCurve.Key[] own = new AnimCurve.Key[3];
                        for (int axis = 0; axis < 3; axis++) {
                            for (AnimClip.Layer l : clip.layers) {
                                AnimCurve c = l.curve(bone, group * 3 + axis, false);
                                if (c != null) {
                                    own[axis] = c.at(t.getKey());
                                    break;
                                }
                            }
                        }
                        JsonObject k = new JsonObject();
                        k.addProperty("channel", BB_CHANNELS[group]);
                        JsonObject point = new JsonObject();
                        for (int axis = 0; axis < 3; axis++) {
                            int ch = group * 3 + axis;
                            double v = clip.eval(bone, ch, t.getKey(), group == 2 ? 1 : 0) * sign(ch, v5);
                            point.addProperty(axis == 0 ? "x" : axis == 1 ? "y" : "z", Math.rint(v * 10_000) / 10_000);
                        }
                        JsonArray points = new JsonArray();
                        points.add(point);
                        k.add("data_points", points);
                        k.addProperty("uuid", uuid(modelName, "key", name, bone, BB_CHANNELS[group], t.getKey() + ""));
                        k.addProperty("time", t.getKey() / 20.0);
                        k.addProperty("color", -1);
                        int interp = t.getValue().interp;
                        // Une courbe part en « bezier » avec ses poignées (temps en secondes, valeurs en écart à la
                        // clé) : l'aller-retour garde la forme, que les poignées soient libres ou automatiques.
                        k.addProperty("interpolation", interp == AnimCurve.STEP ? "step"
                                : interp == AnimCurve.LINEAR ? "linear" : "bezier");
                        if (interp == AnimCurve.BEZIER) {
                            k.addProperty("bezier_linked", false);
                            JsonArray lt = new JsonArray(), lv = new JsonArray(), rt = new JsonArray(),
                                    rv = new JsonArray();
                            for (int axis = 0; axis < 3; axis++) {
                                AnimCurve.Key o = own[axis] != null && own[axis].interp == AnimCurve.BEZIER
                                        ? own[axis] : null;
                                int s = sign(group * 3 + axis, v5);
                                lt.add(o == null ? -0.1 : handle(o.lt / 20.0));
                                lv.add(o == null ? 0 : handle(o.lv * s));
                                rt.add(o == null ? 0.1 : handle(o.rt / 20.0));
                                rv.add(o == null ? 0 : handle(o.rv * s));
                            }
                            k.add("bezier_left_time", lt);
                            k.add("bezier_left_value", lv);
                            k.add("bezier_right_time", rt);
                            k.add("bezier_right_value", rv);
                        }
                        keyframes.add(k);
                    }
                }
                animator.add("keyframes", keyframes);
                animators.add(uuid(modelName, "bone", bone), animator);
            }
            a.add("animators", animators);
            animations.add(a);
        });
        root.add("animations", animations);
        return root.toString();
    }

    /** Six décimales : assez pour retrouver la courbe, sans bruit binaire dans le fichier. */
    private static double handle(double v) {
        double r = Math.rint(v * 1_000_000) / 1_000_000;
        return r == 0 ? 0 : r;
    }

    private static String uuid(String... parts) {
        return UUID.nameUUIDFromBytes(String.join("/", parts).getBytes(StandardCharsets.UTF_8)).toString();
    }
}
