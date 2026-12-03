package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.google.gson.GsonBuilder;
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

/**
 * Passerelle du format d'animation Bedrock ({@code .animation.json}, {@code format_version} 1.8.0), écrite d'après
 * la documentation publique du format ; aucun code tiers repris.
 *
 * <p>Ce qui est lu et écrit : {@code animations.<nom>} avec {@code loop} ({@code true}, ou
 * {@code "hold_on_last_frame"}), {@code animation_length} (secondes), {@code override_previous_animation},
 * {@code bones.<os>.rotation|position|scale} (un triplet constant, un nombre pour une échelle uniforme, ou des clés
 * {@code "<secondes>"} valant un triplet ou {@code {pre, post, lerp_mode}}), {@code sound_effects} et
 * {@code particle_effects} (liste blanche d'{@link AnimEvents}).
 *
 * <p>Repère : celui des fichiers Bedrock, qui est aussi celui des clés d'un {@code .bbmodel} d'avant la version 5
 * (rotations en degrés, x et y dans le sens des os du jeu ; position y vers le haut). Les signes sont donc ceux de
 * {@link BbAnim#sign} en format 4.
 *
 * <p>Correspondances : clé linéaire = triplet ; clé en palier = {@code pre}/{@code post} sur la clé suivante ; clé
 * courbe à poignées automatiques = {@code "lerp_mode": "catmullrom"}. Ce que Bedrock ne sait pas dire (courbe de
 * Bézier à poignées libres, alignées, vectorielles ou bornées, mélange de couches) est cuit en clés linéaires
 * rapprochées par {@link BezierBake}, sous une tolérance réglable. Les couches sont aplaties dans la partie Bedrock
 * (le format n'a qu'une piste par os). Les secousses, marqueurs, repères, poignées et couches d'origine voyagent
 * dans la section d'extension {@link BedrockExtra} et sont relus à l'import.
 *
 * <p>Expressions : le sous-ensemble de {@link Molang} est évalué ; une expression qui dépend du temps est cuite en
 * clés (un échantillon par tick, puis réduction) ; toute autre est refusée avec un message qui la nomme.
 */
public final class BedrockAnim {

    public static final String FORMAT_VERSION = "1.8.0";
    /** Taille de fichier acceptée à la lecture. */
    public static final int MAX_FILE_BYTES = 4 * 1024 * 1024;
    static final String[] CHANNELS = {"rotation", "position", "scale"};
    static final double EPSILON = 1.0e-9;

    private BedrockAnim() {}

    // ---------------------------------------------------------------- écriture

    /** Le fichier d'animations d'un modèle : une animation {@code animation.<modèle>.<état>} par clip. */
    public static String write(String model, Map<String, AnimClip> clips) {
        return write(model, clips, BezierBake.DEFAULT_TOLERANCE);
    }

    /**
     * Comme {@link #write(String, Map)}, avec la tolérance de cuisson des courbes (degrés ou pixels ; une échelle
     * est jugée {@link BezierBake#SCALE_DIVIDER} fois plus finement).
     */
    public static String write(String model, Map<String, AnimClip> clips, double tolerance) {
        return write(model, clips, tolerance, null);
    }

    /**
     * Comme {@link #write(String, Map, double)} ; {@code notes} (facultatif) reçoit une ligne par canal dont le
     * plafond de cuisson ({@link BezierBake#MAX_ADDED} clés) est atteint : sa courbe n'est alors qu'approchée.
     */
    public static String write(String model, Map<String, AnimClip> clips, double tolerance, List<String> notes) {
        JsonObject root = new JsonObject();
        root.addProperty("format_version", FORMAT_VERSION);
        JsonObject animations = new JsonObject();
        clips.forEach((state, clip) -> animations.add("animation." + model + "." + state,
                animation(state, clip, tolerance, notes)));
        root.add("animations", animations);
        return new GsonBuilder().setPrettyPrinting().create().toJson(root);
    }

    private static JsonObject animation(String state, AnimClip clip, double tolerance, List<String> notes) {
        JsonObject a = new JsonObject();
        if (clip.end == AnimClip.LOOP) {
            a.addProperty("loop", true);
        } else if (clip.end == AnimClip.HOLD) {
            a.addProperty("loop", "hold_on_last_frame");
        }
        a.addProperty("animation_length", clip.length / 20.0);
        if (clip.replace) {
            a.addProperty("override_previous_animation", true);
        }
        JsonObject bones = new JsonObject();
        for (String bone : clip.bones()) {
            JsonObject b = new JsonObject();
            for (int group = 0; group < 3; group++) {
                TreeMap<Integer, AnimCurve.Key> ticks = new TreeMap<>();
                for (int axis = 0; axis < 3; axis++) {
                    for (AnimClip.Layer l : clip.layers) {
                        AnimCurve c = l.curve(bone, group * 3 + axis, false);
                        if (c != null) {
                            c.keys().forEach(k -> ticks.putIfAbsent(k.tick, k));
                        }
                    }
                }
                if (ticks.isEmpty()) {
                    continue;
                }
                JsonObject channel = new JsonObject();
                int beforeTick = 0;
                int budget = BezierBake.MAX_ADDED;
                boolean starved = false;
                // Nature de chaque segment entre deux clés : palier, linéaire, courbe portée par Bedrock, ou à cuire.
                int[] kinds = BezierBake.kinds(clip, bone, group, ticks);
                int n = -1;
                for (Map.Entry<Integer, AnimCurve.Key> t : ticks.entrySet()) {
                    n++;
                    JsonArray post = triple(values(clip, bone, group, t.getKey()));
                    Integer next = ticks.higherKey(t.getKey());
                    boolean bakeAfter = next != null && kinds[n] == BezierBake.BAKE;
                    // Une clé « catmullrom » courbe ses deux segments voisins : seulement au bord d'un segment courbe.
                    boolean curved = t.getValue().interp == AnimCurve.BEZIER && (ticks.size() == 1
                            || next != null && kinds[n] == BezierBake.CURVE
                            || next == null && kinds[n - 1] == BezierBake.CURVE);
                    boolean stepped = n > 0 && kinds[n - 1] == BezierBake.STEP;
                    if (!curved && !stepped) {
                        channel.add(time(t.getKey()), post);
                    } else {
                        JsonObject key = new JsonObject();
                        if (stepped) {
                            key.add("pre", triple(values(clip, bone, group, beforeTick)));
                        }
                        key.add("post", post);
                        if (curved) {
                            key.addProperty("lerp_mode", "catmullrom");
                        }
                        channel.add(time(t.getKey()), key);
                    }
                    if (bakeAfter && next - t.getKey() > 1) {
                        starved |= budget <= 0;
                        double[][] span = new double[next - t.getKey() + 1][];
                        for (int i = 0; i < span.length; i++) {
                            span[i] = values(clip, bone, group, t.getKey() + i);
                        }
                        boolean[] keep = BezierBake.pick(span, BezierBake.tolerance(group, tolerance), budget);
                        for (int i = 1; i < span.length - 1; i++) {
                            if (keep[i]) {
                                channel.add(time(t.getKey() + i), triple(span[i]));
                                budget--;
                            }
                        }
                        // Plafond atteint pendant ce segment : la réduction s'est arrêtée avant la tolérance.
                        starved |= budget <= 0;
                    }
                    beforeTick = t.getKey();
                }
                b.add(CHANNELS[group], channel);
                if (starved && notes != null) {
                    notes.add(state + " : " + Problem.of("bedrock_bake_cap", bone, CHANNELS[group], BezierBake.MAX_ADDED));
                }
            }
            if (b.size() > 0) {
                bones.add(bone, b);
            }
        }
        a.add("bones", bones);
        JsonObject sounds = new JsonObject();
        JsonObject particles = new JsonObject();
        for (AnimClip.Event event : clip.events) {
            JsonObject e = new JsonObject();
            e.addProperty("effect", event.id());
            if (AnimEvents.SOUND.equals(event.type())) {
                timed(sounds, time(event.at()), e);
            } else if (AnimEvents.FX.equals(event.type())) {
                if (event.bone() != null && !event.bone().isEmpty()) {
                    e.addProperty("locator", event.bone());
                }
                timed(particles, time(event.at()), e);
            }
        }
        if (sounds.size() > 0) {
            a.add("sound_effects", sounds);
        }
        if (particles.size() > 0) {
            a.add("particle_effects", particles);
        }
        // Secousses, marqueurs, repères, poignées et couches : dans la section du mod, que Bedrock ignore.
        BedrockExtra.attach(a, clip);
        return a;
    }

    /**
     * Range un événement à son temps : l'objet seul, ou une liste dès que plusieurs événements du même type tombent
     * au même tick (forme du format, que {@link #events} relit).
     */
    private static void timed(JsonObject table, String time, JsonObject event) {
        JsonElement there = table.get(time);
        if (there == null) {
            table.add(time, event);
        } else if (there.isJsonArray()) {
            there.getAsJsonArray().add(event);
        } else {
            JsonArray list = new JsonArray();
            list.add(there);
            list.add(event);
            table.add(time, list);
        }
    }

    /**
     * Valeurs écrites d'un groupe de canaux à un tick : repère Bedrock, quatre décimales, ramenées aux bornes d'une
     * clé (une courbe à poignées libres peut dépasser entre deux clés, jusqu'à une échelle négative).
     */
    private static double[] values(AnimClip clip, String bone, int group, int tick) {
        double[] out = new double[3];
        for (int axis = 0; axis < 3; axis++) {
            int ch = group * 3 + axis;
            double max = group == 0 ? AnimJson.MAX_ANGLE : group == 1 ? ModelLimits.MAX_COORD : AnimJson.MAX_SCALE;
            double v = Math.max(group == 2 ? 0 : -max, Math.min(max, clip.eval(bone, ch, tick, group == 2 ? 1 : 0)));
            out[axis] = Math.rint(v * BbAnim.sign(ch, false) * 10_000) / 10_000;
        }
        return out;
    }

    private static JsonArray triple(double[] values) {
        JsonArray out = new JsonArray();
        for (double v : values) {
            out.add(v == 0 ? 0 : v);
        }
        return out;
    }

    /** Temps d'un tick en secondes, tel qu'un fichier Bedrock l'écrit : {@code "0.0"}, {@code "0.25"}. */
    static String time(int tick) {
        String text = java.math.BigDecimal.valueOf(tick).divide(java.math.BigDecimal.valueOf(20)).stripTrailingZeros()
                .toPlainString();
        return text.indexOf('.') < 0 ? text + ".0" : text;
    }

    // ---------------------------------------------------------------- lecture

    /** Clips du fichier, par nom d'état : le dernier segment du nom d'animation, ramené à {@code [a-z0-9_]}. */
    public static Map<String, AnimClip> read(String text) {
        return BedrockAnimReader.read(text);
    }

    static String freeName(String name, java.util.Set<String> taken) {
        return BedrockAnimReader.freeName(name, taken);
    }

    static void spend(int[] keysLeft, int keys) {
        BedrockAnimReader.spend(keysLeft, keys);
    }
}