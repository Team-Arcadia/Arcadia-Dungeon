package com.arcadia.dungeon.core.anim;

import com.arcadia.dungeon.core.model.Problem;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.model.GameSpace;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.arcadia.dungeon.core.model.ModelDefinition.Bone;
import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/**
 * Rig d'un modèle : ses chaînes de cinématique inverse et sa convention de symétrie. Une chaîne = un os (simple
 * visée : bras rigide, tête) ou deux os (membre à articulation : solveur analytique avec pôle), le bout de chaîne
 * {@code tip} dans le repère du dernier os, un pôle (direction, repère de la racine) et des limites d'articulation
 * facultatives (écarts au repos, degrés). Lu par l'Atelier seulement : le résultat est cuit en clés ordinaires.
 */
public final class IkRig {

    public static final int MAX_CHAINS = 32;

    /** {@code min}/{@code max} : par os de la chaîne, trois bornes en degrés, ou {@code null} (pas de limite). */
    public record Chain(String name, List<String> bones, double[] tip, double[] pole, double[][] min, double[][] max) {}

    public final List<Chain> chains = new ArrayList<>();
    public String suffixA = "_r";
    public String suffixB = "_l";

    public Chain chain(String name) {
        for (Chain c : chains) {
            if (c.name().equals(name)) {
                return c;
            }
        }
        return null;
    }

    /** Chaîne dont cet os est le dernier (celui qu'on tire), ou {@code null}. */
    public Chain chainOf(String bone) {
        for (Chain c : chains) {
            if (c.bones().contains(bone)) {
                return c;
            }
        }
        return null;
    }

    /** Nom de l'os de l'autre côté ({@code arm_r} ↔ {@code arm_l}, suffixe en fin de nom ou avant un {@code _}). */
    public String twin(String bone) {
        String t = swap(bone, suffixA, suffixB);
        return t != null ? t : swap(bone, suffixB, suffixA);
    }

    private static String swap(String bone, String from, String to) {
        if (bone.endsWith(from)) {
            return bone.substring(0, bone.length() - from.length()) + to;
        }
        int at = bone.indexOf(from + "_");
        return at < 0 ? null : bone.substring(0, at) + to + bone.substring(at + from.length());
    }

    public static IkRig parse(String text) {
        try {
            JsonObject root = JsonParser.parseString(text).getAsJsonObject();
            IkRig rig = new IkRig();
            if (root.has("mirror")) {
                JsonArray s = root.getAsJsonObject("mirror").getAsJsonArray("suffixes");
                rig.suffixA = s.get(0).getAsString();
                rig.suffixB = s.get(1).getAsString();
            }
            if (root.has("ik")) {
                for (JsonElement e : root.getAsJsonArray("ik")) {
                    JsonObject o = e.getAsJsonObject();
                    List<String> bones = new ArrayList<>();
                    for (JsonElement b : o.getAsJsonArray("bones")) {
                        bones.add(b.getAsString());
                    }
                    String name = o.get("name").getAsString();
                    if (bones.isEmpty() || bones.size() > 2 || !ModelLimits.validName(name)
                            || rig.chains.size() >= MAX_CHAINS) {
                        throw new DataException(Problem.of("rig_chain_invalid", name));
                    }
                    rig.chains.add(new Chain(name, List.copyOf(bones), vec(o, "tip", 0, 8, 0), vec(o, "pole", 0, 0, 1),
                            limits(o, "min", bones.size()), limits(o, "max", bones.size())));
                }
            }
            return rig;
        } catch (DataException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new DataException(Problem.of("rig_json_unreadable"));
        }
    }

    private static double[] vec(JsonObject o, String key, double x, double y, double z) {
        if (!o.has(key)) {
            return new double[] {x, y, z};
        }
        JsonArray a = o.getAsJsonArray(key);
        double[] v = {a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
        if (!Double.isFinite(v[0] + v[1] + v[2])) {
            throw new DataException(Problem.of("rig_not_finite"));
        }
        return v;
    }

    private static double[][] limits(JsonObject o, String key, int bones) {
        if (!o.has(key)) {
            return null;
        }
        JsonArray a = o.getAsJsonArray(key);
        double[][] out = new double[bones][];
        for (int i = 0; i < bones && i < a.size(); i++) {
            JsonArray v = a.get(i).getAsJsonArray();
            out[i] = new double[] {v.get(0).getAsDouble(), v.get(1).getAsDouble(), v.get(2).getAsDouble()};
            if (!Double.isFinite(out[i][0] + out[i][1] + out[i][2])) {
                throw new DataException(Problem.of("rig_angle_not_finite"));
            }
        }
        return out;
    }

    public String write() {
        JsonObject root = new JsonObject();
        JsonArray ik = new JsonArray();
        for (Chain c : chains) {
            JsonObject o = new JsonObject();
            o.addProperty("name", c.name());
            JsonArray bones = new JsonArray();
            c.bones().forEach(bones::add);
            o.add("bones", bones);
            o.add("tip", array(c.tip()));
            o.add("pole", array(c.pole()));
            if (c.min() != null) {
                o.add("min", arrays(c.min()));
            }
            if (c.max() != null) {
                o.add("max", arrays(c.max()));
            }
            ik.add(o);
        }
        root.add("ik", ik);
        JsonObject mirror = new JsonObject();
        JsonArray suffixes = new JsonArray();
        suffixes.add(suffixA);
        suffixes.add(suffixB);
        mirror.add("suffixes", suffixes);
        mirror.addProperty("axis", "x");
        root.add("mirror", mirror);
        return root.toString();
    }

    private static JsonArray array(double[] v) {
        JsonArray a = new JsonArray();
        for (double d : v) {
            a.add(d);
        }
        return a;
    }

    private static JsonArray arrays(double[][] v) {
        JsonArray a = new JsonArray();
        for (double[] d : v) {
            a.add(d == null ? array(new double[] {0, 0, 0}) : array(d));
        }
        return a;
    }

    /**
     * Rig déduit des noms quand le modèle n'en déclare pas : chaque os {@code arm_*}, {@code leg_*}, {@code hind_*}
     * devient une chaîne (deux os s'il a un seul os enfant qui porte des cubes et se termine par {@code _low} ou
     * commence par {@code fore}/{@code shin}, sinon simple visée), la tête une visée vers l'avant. Le bout de chaîne
     * est le bout des cubes du dernier os, le long de son axe le plus long.
     */
    public static IkRig guess(ModelDefinition model) {
        IkRig rig = new IkRig();
        for (Bone b : model.bones()) {
            String n = b.name();
            boolean limb = n.startsWith("arm_") || n.startsWith("leg_") || n.startsWith("hind_");
            if (!limb && !n.equals("head") || n.endsWith("_low") || rig.chains.size() >= MAX_CHAINS) {
                continue;
            }
            if (n.equals("head")) {
                rig.chains.add(new Chain("head", List.of(n), new double[] {0, 0, -8}, new double[] {0, -1, 0}, null,
                        null));
                continue;
            }
            Bone low = null;
            for (Bone c : model.bones()) {
                if (c.parent().equals(n) && (c.name().endsWith("_low") || c.name().startsWith("fore")
                        || c.name().startsWith("shin"))) {
                    low = c;
                }
            }
            Bone last = low == null ? b : low;
            double[] pole = n.startsWith("arm_") ? new double[] {0, 0, 1} : new double[] {0, 0, -1};
            rig.chains.add(new Chain(n, low == null ? List.of(n) : List.of(n, low.name()), tip(last), pole, null, null));
        }
        return rig;
    }

    /** Bout des cubes d'un os dans son repère (jeu) : centre de leur boîte, poussé au bout de l'axe le plus long. */
    static double[] tip(Bone bone) {
        double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
        for (Cube c : bone.cubes()) {
            GameSpace.Box box = GameSpace.box(c, bone.pivot());
            double[] a = {box.x(), box.y(), box.z()}, s = {box.w(), box.h(), box.d()};
            for (int i = 0; i < 3; i++) {
                lo[i] = Math.min(lo[i], a[i]);
                hi[i] = Math.max(hi[i], a[i] + s[i]);
            }
        }
        if (bone.cubes().isEmpty()) {
            return new double[] {0, 8, 0};
        }
        double[] tip = new double[3];
        int axis = 0;
        for (int i = 0; i < 3; i++) {
            tip[i] = (lo[i] + hi[i]) / 2;
            if (Math.max(Math.abs(lo[i]), Math.abs(hi[i])) > Math.max(Math.abs(lo[axis]), Math.abs(hi[axis]))) {
                axis = i;
            }
        }
        tip[axis] = Math.abs(hi[axis]) > Math.abs(lo[axis]) ? hi[axis] : lo[axis];
        return tip;
    }
}
