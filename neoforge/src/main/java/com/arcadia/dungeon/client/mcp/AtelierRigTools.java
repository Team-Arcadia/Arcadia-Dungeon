package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierAnim;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.anim.IkRig;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.core.model.ModelDefinition;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static com.arcadia.dungeon.client.mcp.McpKit.NAME;
import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;

/**
 * Outils de l'onglet Animer qui n'avaient pas d'équivalent : cinématique inverse (chaînes déclarées, cible posée en
 * clés), cuisson en clés (animation codée de l'état, ou chaîne d'IK tenue sur une plage de ticks) et bibliothèque de
 * poses. Les fichiers (rig, poses) passent par la file de fichiers de l'Atelier : aucun chemin n'est donné par
 * l'assistant, les noms suivent {@code [a-z0-9_]}.
 */
final class AtelierRigTools {

    /** Attente d'un travail de l'Atelier fait hors du fil de rendu (cuisson, lecture d'une pose). */
    private static final long JOB_MS = 8000;

    private AtelierRigTools() {}

    static List<McpTool> all() {
        McpSchema limits = McpSchema.array("Per bone of the chain, three joint limits in degrees (offsets from"
                + " rest, rx ry rz).", McpSchema.vec3("", -360, 360), 1, 2);
        return List.of(
                tool("atelier_ik", "Inverse kinematics of the open model. 'list' gives the rig: its chains (one"
                        + " bone: aim; two bones: limb with a pole), whether it is declared or guessed from bone"
                        + " names (arm_*, leg_*, hind_*, head), and the current tip of each chain at the playhead"
                        + " (Atelier space: model pixels, y up). 'declare' adds or replaces a chain (the rig becomes"
                        + " declared and is saved locally for this model); 'remove' deletes one. 'target' pulls the"
                        + " tip of a chain toward a point at 'tick' and bakes the result into rotation keys of the"
                        + " chain's bones (one undo step). Example: {op:'target', chain:'leg_r', target:[-2, 1,"
                        + " -3], tick:10}.", McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", "list", "declare", "remove", "target"))
                        .opt("chain", McpSchema.pattern("Chain name.", 48, NAME))
                        .opt("bones", McpSchema.array("declare: one bone, or two where the second is a child of"
                                + " the first.", McpSchema.pattern("Bone name.", 48, NAME), 1, 2))
                        .opt("tip", McpSchema.vec3("declare: end of the chain in the last bone's frame (game"
                                + " space, pixels; default: end of its cubes).", -512, 512))
                        .opt("pole", McpSchema.vec3("declare: bend direction of a two-bone chain (default 0 0 1).",
                                -1, 1))
                        .opt("min", limits).opt("max", limits)
                        .opt("target", McpSchema.vec3("target: point to reach, Atelier space (pixels, y up).",
                                -4096, 4096))
                        .opt("tick", McpSchema.integer("target: playhead tick (default: where it is).", 0,
                                AnimJson.MAX_LENGTH)), false, AtelierRigTools::ik),
                new McpTool("atelier_bake", "Bakes animation into keys of the clip being edited. source 'code':"
                        + " samples the coded animation of the edited state (enemy models; states idle, walk,"
                        + " attackN, hurt, death) tick by tick and reduces it to keys, replacing the clip (one"
                        + " undo step; the 'strike' marker follows the server wind-up). source 'ik': holds the tip"
                        + " of a chain on a fixed point from tick 'from' to 'to' every 'step' ticks (a planted"
                        + " foot), writing rotation keys at each step; target defaults to the tip at 'from'."
                        + " Example: {source:'ik', chain:'leg_l', from:0, to:20, step:2}.", McpSchema.object()
                        .req("source", McpSchema.choice("What to bake.", "code", "ik"))
                        .opt("chain", McpSchema.pattern("ik: chain name (atelier_ik list).", 48, NAME))
                        .opt("from", McpSchema.integer("ik: first tick (default 0).", 0, AnimJson.MAX_LENGTH))
                        .opt("to", McpSchema.integer("ik: last tick (default: clip length).", 0,
                                AnimJson.MAX_LENGTH))
                        .opt("step", McpSchema.integer("ik: ticks between two keys (default 1).", 1, 40))
                        .opt("target", McpSchema.vec3("ik: point held, Atelier space (default: the tip at"
                                + " 'from').", -4096, 4096)).build(), false, AtelierRigTools::bake),
                new McpTool("atelier_pose_library", "Pose library of the open model, kept locally by the game"
                        + " client (at most 200 poses per model, names [a-z0-9_], Windows device names such as nul or con refused). 'list' names the poses; 'save'"
                        + " stores the pose shown at the playhead (or at 'tick') under 'name', replacing a pose of"
                        + " that name; 'apply' writes a stored pose as keys at the playhead (or 'tick'), on the"
                        + " bones it holds (one undo step); 'delete' removes it (not undoable). Example: {op:"
                        + "'save', name:'guard_up', tick:12}.", McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", "list", "save", "apply", "delete"))
                        .opt("name", McpSchema.pattern("Pose name.", 48, NAME))
                        .opt("tick", McpSchema.integer("save/apply: playhead tick (default: where it is).", 0,
                                AnimJson.MAX_LENGTH)).build(), false, AtelierRigTools::library));
    }

    // ---------------------------------------------------------------- cinématique inverse

    private static AtelierAnim editing(AtelierScreen screen) {
        AtelierAnim anim = screen.anim();
        if (anim.clip() == null || anim.state().isEmpty()) {
            throw fail("No clip is being edited. Call atelier_clip with a state first.");
        }
        screen.tab(2);
        return anim;
    }

    private static String need(JsonObject args, String key, String op) {
        if (!args.has(key)) {
            throw fail("'" + key + "' is required for op '" + op + "'.");
        }
        return args.get(key).getAsString();
    }

    private static double[] vec(JsonObject args, String key, double[] fallback) {
        if (!args.has(key)) {
            return fallback;
        }
        JsonArray a = args.getAsJsonArray(key);
        return new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble()};
    }

    private static double[][] limits(JsonObject args, String key, int bones) {
        if (!args.has(key)) {
            return null;
        }
        JsonArray a = args.getAsJsonArray(key);
        if (a.size() != bones) {
            throw fail("'" + key + "' needs one [rx, ry, rz] per bone of the chain (" + bones + ").");
        }
        double[][] out = new double[bones][];
        for (int i = 0; i < bones; i++) {
            JsonArray v = a.get(i).getAsJsonArray();
            out[i] = new double[] {v.get(0).getAsDouble(), v.get(1).getAsDouble(), v.get(2).getAsDouble()};
        }
        return out;
    }

    private static IkRig.Chain chain(AtelierAnim anim, String name) {
        IkRig.Chain chain = anim.rig().chain(name);
        if (chain == null) {
            List<String> names = new ArrayList<>();
            anim.rig().chains.forEach(c -> names.add(c.name()));
            throw fail("Unknown chain '" + name + "'. Chains of this model: " + names + " (atelier_ik list).");
        }
        return chain;
    }

    private static McpResult ik(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierAnim anim = screen.anim();
        String op = args.get("op").getAsString();
        switch (op) {
            case "declare" -> declare(screen, anim, args);
            case "remove" -> {
                String name = need(args, "chain", op);
                chain(anim, name);
                anim.declareRig(copy(anim.rig(), name, null));
            }
            case "target" -> {
                AtelierAnim edit = editing(screen);
                IkRig.Chain chain = chain(edit, need(args, "chain", op));
                if (!args.has("target")) {
                    throw fail("'target' is required for op 'target'.");
                }
                double[] target = vec(args, "target", null);
                if (args.has("tick")) {
                    edit.playhead(Math.min(args.get("tick").getAsInt(), edit.clip().length));
                }
                edit.begin();
                boolean reached = edit.ik(chain, target[0], target[1], target[2]);
                JsonObject out = rig(screen, edit);
                out.addProperty("reached", reached);
                double[] tip = edit.tip(chain);
                if (tip != null) {
                    out.addProperty("distance", McpKit.round(Math.sqrt(Math.pow(tip[0] - target[0], 2)
                            + Math.pow(tip[1] - target[1], 2) + Math.pow(tip[2] - target[2], 2))));
                }
                out.addProperty("key_count", edit.clip().keyCount());
                return McpResult.json(out);
            }
            default -> {
                // list
            }
        }
        return McpResult.json(rig(screen, anim));
    }

    private static void declare(AtelierScreen screen, AtelierAnim anim, JsonObject args) {
        String name = need(args, "chain", "declare");
        if (!args.has("bones")) {
            throw fail("'bones' is required for op 'declare'.");
        }
        ModelDefinition model = screen.doc().model();
        List<String> bones = new ArrayList<>();
        for (JsonElement e : args.getAsJsonArray("bones")) {
            String bone = e.getAsString();
            if (model.bone(bone) == null) {
                throw fail("Unknown bone '" + bone + "'. Read atelier_tree for the bone names.");
            }
            bones.add(bone);
        }
        if (bones.size() == 2 && !model.bone(bones.get(1)).parent().equals(bones.get(0))) {
            throw fail("In a two-bone chain the second bone must be a child of the first ('"
                    + bones.get(1) + "' has parent '" + model.bone(bones.get(1)).parent() + "').");
        }
        IkRig current = anim.rig();
        if (current.chain(name) == null && current.chains.size() >= IkRig.MAX_CHAINS) {
            throw fail("A rig holds at most " + IkRig.MAX_CHAINS + " chains.");
        }
        IkRig.Chain guessed = IkRig.guess(model).chainOf(bones.get(bones.size() - 1));
        double[] tip = vec(args, "tip", guessed != null && guessed.bones().equals(bones) ? guessed.tip()
                : new double[] {0, 8, 0});
        double[] pole = vec(args, "pole", new double[] {0, 0, 1});
        if (pole[0] == 0 && pole[1] == 0 && pole[2] == 0) {
            throw fail("'pole' cannot be zero.");
        }
        anim.declareRig(copy(current, name, new IkRig.Chain(name, List.copyOf(bones), tip, pole,
                limits(args, "min", bones.size()), limits(args, "max", bones.size()))));
    }

    /** Copie du rig où la chaîne {@code name} est remplacée par {@code with} (retirée si {@code null}). */
    private static IkRig copy(IkRig from, String name, IkRig.Chain with) {
        IkRig out = new IkRig();
        out.suffixA = from.suffixA;
        out.suffixB = from.suffixB;
        boolean placed = false;
        for (IkRig.Chain c : from.chains) {
            if (!c.name().equals(name)) {
                out.chains.add(c);
            } else if (with != null) {
                out.chains.add(with);
                placed = true;
            }
        }
        if (with != null && !placed) {
            out.chains.add(with);
        }
        return out;
    }

    private static JsonObject rig(AtelierScreen screen, AtelierAnim anim) {
        IkRig rig = anim.rig();
        JsonObject out = new JsonObject();
        out.addProperty("model", screen.doc().id);
        out.addProperty("source", anim.rigDeclared() ? "declared" : "guessed");
        out.add("mirror_suffixes", McpKit.array(List.of(rig.suffixA, rig.suffixB)));
        boolean posed = anim.clip() != null;
        if (posed) {
            out.addProperty("tick", McpKit.round(anim.playhead()));
        }
        JsonArray chains = new JsonArray();
        for (IkRig.Chain c : rig.chains) {
            JsonObject o = new JsonObject();
            o.addProperty("name", c.name());
            o.add("bones", McpKit.array(c.bones()));
            o.add("tip", numbers(c.tip()));
            o.add("pole", numbers(c.pole()));
            if (c.min() != null) {
                o.add("min", rows(c.min()));
            }
            if (c.max() != null) {
                o.add("max", rows(c.max()));
            }
            double[] at = posed ? anim.tip(c) : null;
            if (at != null) {
                o.add("tip_position", numbers(at));
            }
            chains.add(o);
        }
        out.add("chains", chains);
        return out;
    }

    private static JsonArray numbers(double[] v) {
        JsonArray out = new JsonArray();
        for (double d : v) {
            out.add(McpKit.round(d));
        }
        return out;
    }

    private static JsonArray rows(double[][] v) {
        JsonArray out = new JsonArray();
        for (double[] d : v) {
            out.add(d == null ? numbers(new double[3]) : numbers(d));
        }
        return out;
    }

    // ---------------------------------------------------------------- cuisson

    private static McpResult bake(JsonObject args) {
        String source = args.get("source").getAsString();
        if (source.equals("ik")) {
            return client(() -> bakeIk(args));
        }
        int[] before = client(() -> {
            AtelierScreen screen = atelier();
            AtelierAnim anim = editing(screen);
            if (anim.busy()) {
                throw fail("The Atelier is busy with another job; call again in a moment.");
            }
            int keys = anim.clip().keyCount();
            if (!anim.bake()) {
                throw fail("State '" + anim.state() + "' of '" + screen.doc().id + "' has no coded animation to"
                        + " bake: only enemy models have one (states idle, walk, attackN, hurt, death).");
            }
            return new int[] {keys};
        });
        if (!McpKit.await(JOB_MS, () -> !atelier().anim().busy())) {
            throw fail("Baking did not finish within " + JOB_MS / 1000 + " s.");
        }
        return client(() -> {
            JsonObject out = AtelierAnimTools.clips(atelier());
            out.addProperty("keys_before", before[0]);
            out.addProperty("baked", true);
            return McpResult.json(out);
        });
    }

    private static McpResult bakeIk(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierAnim anim = editing(screen);
        IkRig.Chain chain = chain(anim, need(args, "chain", "ik"));
        int length = anim.clip().length;
        int from = Math.min(McpKit.integer(args, "from", 0), length);
        int to = Math.min(McpKit.integer(args, "to", length), length);
        int step = McpKit.integer(args, "step", 1);
        if (to < from) {
            throw fail("'to' (" + to + ") is before 'from' (" + from + ").");
        }
        anim.playhead(from);
        double[] target = vec(args, "target", anim.tip(chain));
        if (target == null) {
            throw fail("The tip of chain '" + chain.name() + "' cannot be computed.");
        }
        anim.begin();
        int reached = 0, written = 0;
        JsonArray missed = new JsonArray();
        for (int t = from; t <= to; t += step) {
            anim.playhead(t);
            if (anim.ik(chain, target[0], target[1], target[2])) {
                reached++;
            } else {
                missed.add(t);
            }
            written++;
        }
        JsonObject out = new JsonObject();
        out.addProperty("state", anim.state());
        out.addProperty("chain", chain.name());
        out.add("target", numbers(target));
        out.addProperty("ticks_written", written);
        out.addProperty("ticks_reached", reached);
        out.add("ticks_out_of_reach", missed);
        out.addProperty("key_count", anim.clip().keyCount());
        return McpResult.json(out);
    }

    // ---------------------------------------------------------------- bibliothèque de poses

    private static McpResult library(JsonObject args) {
        String op = args.get("op").getAsString();
        String name = op.equals("list") ? "" : need(args, "name", op);
        if (!op.equals("list") && !com.arcadia.dungeon.client.atelier.AtelierPoseLibrary.validPose(name)) {
            throw fail("Pose name '" + name + "' is not allowed: use [a-z0-9_], 1 to 48 characters, and not a name"
                    + " reserved by Windows (nul, con, prn, aux, com0-9, lpt0-9).");
        }
        AtomicReference<Object> answer = new AtomicReference<>();
        client(() -> {
            AtelierScreen screen = atelier();
            AtelierAnim anim = op.equals("save") || op.equals("apply") ? editing(screen) : screen.anim();
            if (args.has("tick") && anim.clip() != null) {
                anim.playhead(Math.min(args.get("tick").getAsInt(), anim.clip().length));
            }
            switch (op) {
                case "save" -> anim.library().savePose(name, answer::set);
                case "apply" -> anim.library().loadPose(name, answer::set);
                case "delete" -> anim.library().deletePose(name, answer::set);
                default -> anim.library().listPoses(list -> answer.set(list == null ? List.of() : list));
            }
            return null;
        });
        if (!McpKit.await(JOB_MS, () -> answer.get() != null)) {
            throw fail("The pose library did not answer within " + JOB_MS / 1000 + " s.");
        }
        Object got = answer.get();
        if (Boolean.FALSE.equals(got)) {
            throw fail(switch (op) {
                case "save" -> "Pose '" + name + "' not saved: the library is full (200 poses) or the file could"
                        + " not be written.";
                case "apply" -> "No readable pose '" + name + "' in the library (atelier_pose_library list).";
                default -> "No pose '" + name + "' in the library.";
            });
        }
        return client(() -> {
            JsonObject out = new JsonObject();
            out.addProperty("model", atelier().doc().id);
            out.addProperty("op", op);
            if (got instanceof List<?> list) {
                JsonArray names = new JsonArray();
                list.forEach(n -> names.add(String.valueOf(n)));
                out.add("poses", names);
            } else {
                out.addProperty("name", name);
                out.addProperty("ok", true);
                if (op.equals("apply")) {
                    out.addProperty("key_count", atelier().anim().clip().keyCount());
                }
            }
            return McpResult.json(out);
        });
    }
}
