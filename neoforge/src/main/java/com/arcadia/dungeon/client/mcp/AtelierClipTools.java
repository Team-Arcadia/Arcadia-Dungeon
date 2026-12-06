package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierAnim;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimCurve;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static com.arcadia.dungeon.client.mcp.McpKit.NAME;
import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.readable;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.integer;
import static com.arcadia.dungeon.client.mcp.McpKit.string;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;

/**
 * Suite des outils de l'onglet Animer : états libres, couches, événements de clip, interpolation et poignées des
 * clés, clés en lot (copier, coller, déplacer, supprimer, étirer) et poses. Chaque outil passe par ce que l'onglet
 * fait déjà ({@link AtelierAnim}) : mêmes plafonds, mêmes refus, une étape d'annulation par modification.
 */
final class AtelierClipTools {

    private static final String STATE = "[a-z0-9_]{1," + AnimJson.MAX_STATE_NAME + "}";
    private static final Map<String, String> STATE_REFUSALS = Map.of(
            "anim.state.bad", "invalid state name (lowercase letters, digits, underscore, at most 32 characters)",
            "anim.state.exists", "a state with that name already exists",
            "anim.state.full", "the model already has " + AnimJson.MAX_STATES + " states",
            "busy", "a publication is still being sent; call again in a moment",
            "anim.state.fixed", "this state belongs to the kind of content and cannot be renamed or deleted; only"
                    + " free states can");

    private AtelierClipTools() {}

    static List<McpTool> all() {
        McpSchema ticks = McpSchema.array("Ticks of the keys concerned.", McpSchema.integer("", 0,
                AnimJson.MAX_LENGTH), 1, 256);
        return List.of(
                tool("atelier_state", "Free animation states of the open model: 'create' adds a state with an empty"
                        + " looping clip of 40 ticks and selects it; 'rename' and 'delete' act on a free state"
                        + " (given by 'state', default the current one). 'rename' keeps the clip published under"
                        + " the old name on the server until the renamed state is published (atelier_publish"
                        + " target 'clip'); the old clip is then removed. 'delete' of a state that has a published"
                        + " clip needs confirm_published:true and removes that clip from the server for every"
                        + " player (destructive, no undo). The result says what was removed from the server or"
                        + " what waits for the publication ('server'). Built-in states of the kind (idle, walk, attack1...) are"
                        + " fixed. A free state plays in the preview, with model_spawn <id> <state> and with"
                        + " model_play. At most " + AnimJson.MAX_STATES + " states per model.", McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", "create", "rename", "delete"))
                        .opt("name", McpSchema.pattern("create: name of the new state; rename: new name."
                                + " Example: taunt.", AnimJson.MAX_STATE_NAME, STATE))
                        .opt("state", McpSchema.pattern("rename, delete: the free state to act on.",
                                AnimJson.MAX_STATE_NAME, STATE))
                        .opt("confirm_published", McpSchema.bool("delete: required (true) when the state has a"
                                + " published clip; that clip is removed from the server.")), false, AtelierClipTools::state).asDestructive(),
                tool("atelier_layer", "Animation layers of the clip being edited. Layer 0 is the base; layers above"
                        + " either replace it or add to it, scaled by a weight, optionally limited to a bone mask."
                        + " 'add' creates an additive layer on top and selects it; 'select' chooses the layer that"
                        + " atelier_key, atelier_keys and atelier_key_curve edit; 'set' changes the selected (or"
                        + " given) layer; 'remove' deletes it. At most " + AnimJson.MAX_LAYERS + " layers."
                        + " Example: {op:'add', weight:0.5, mask:['head']}.", McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", "add", "select", "set", "remove"))
                        .opt("index", McpSchema.integer("Layer index (0 = base); default: the edited layer.", 0,
                                AnimJson.MAX_LAYERS - 1))
                        .opt("weight", McpSchema.number("add, set: weight from 0 to 1, stored in steps of 0.05.", 0,
                                1))
                        .opt("additive", McpSchema.bool("add, set: true adds to the layers below, false replaces"
                                + " them (not for the base)."))
                        .opt("mute", McpSchema.bool("add, set: layer ignored when true."))
                        .opt("mask", McpSchema.array("add, set: bones the layer acts on; empty array = all bones.",
                                McpSchema.pattern("", 48, NAME), 0, 64)), false, AtelierClipTools::layer),
                tool("atelier_event", "Clip events of the clip being edited, played in game when the clip reaches"
                        + " their tick: a sound of the mod, a visual effect (flash, shockwave, sparks, smoke, glow)"
                        + " or a camera shake (light, medium, strong). 'list' returns the events and the allowed"
                        + " ids; anything outside that white list is refused, here and by the server. At most "
                        + AnimJson.MAX_EVENTS + " events per clip; chests do not play events. Example: {op:'add',"
                        + " tick:8, type:'shake', id:'medium'}.", McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", "list", "add", "remove"))
                        .opt("tick", McpSchema.integer("add, remove: time in ticks ('remove' deletes every event at"
                                + " that tick).", 0, AnimJson.MAX_LENGTH))
                        .opt("type", McpSchema.choice("add: kind of event.", AnimEvents.SOUND, AnimEvents.FX,
                                AnimEvents.SHAKE))
                        .opt("id", McpSchema.pattern("add: sound id such as arcadia_dungeon:boss_slam, effect id (or"
                                + " fx:<data effect>[@feet|head|weapon|target|bone:<name>]) or shake strength.", 96,
                                "[A-Za-z0-9_.:/@-]{1,96}")), false, AtelierClipTools::event),
                tool("atelier_key_curve", "Reads or sets how the clip moves between keys, on the edited layer:"
                        + " interpolation after the key (step, linear, bezier) and its Bezier handles. Handle"
                        + " types: auto_clamped (default, no overshoot), auto, vector (straight), free and aligned"
                        + " (manual). 'left' and 'right' are the handle ends as [ticks, value] offsets from the"
                        + " key (left ticks <= 0, right ticks >= 0); giving one switches the key to 'free' unless"
                        + " 'handle' is given. Without interp, handle, left or right the key is only read."
                        + " Example: {bone:'arm_r', tick:10, channel:'rx', interp:'bezier', right:[4, 30]}."
                        + " Channel ty is in the game's bone frame: positive = DOWN (geometry y is up).",
                        McpSchema.object()
                                .req("bone", McpSchema.pattern("Bone name.", 48, NAME))
                                .req("tick", McpSchema.integer("Tick of an existing key.", 0, AnimJson.MAX_LENGTH))
                                .opt("channel", McpSchema.choice("Channel; omit for every channel keyed at that"
                                        + " tick.", AnimClip.CHANNELS))
                                .opt("interp", McpSchema.choice("Interpolation from this key to the next.",
                                        AnimCurve.INTERP))
                                .opt("handle", McpSchema.choice("Handle type.", AnimCurve.HANDLES))
                                .opt("left", McpSchema.array("Left handle [ticks <= 0, value offset].",
                                        McpSchema.number("", -4096, 4096), 2, 2))
                                .opt("right", McpSchema.array("Right handle [ticks >= 0, value offset].",
                                        McpSchema.number("", -4096, 4096), 2, 2)), false, AtelierClipTools::curve),
                tool("atelier_keys", "Keys of one bone in bulk, on the clip being edited: 'copy' the keys at the"
                        + " given ticks, 'paste' them from 'tick' on (same bone or another), 'move' them by 'delta'"
                        + " ticks, 'delete' them, or 'stretch' the whole clip to a new 'length' (every key is"
                        + " rescaled; atelier_clip changes the length without moving keys). copy and paste use the"
                        + " edited layer; move and delete act on every layer. Example: {op:'move', bone:'head',"
                        + " ticks:[10], delta:5}.", McpSchema.object()
                        .req("op", McpSchema.choice("Operation.", "copy", "paste", "move", "delete", "stretch"))
                        .opt("bone", McpSchema.pattern("Bone name (all but stretch).", 48, NAME))
                        .opt("ticks", ticks)
                        .opt("tick", McpSchema.integer("paste: tick where the first copied key lands.", 0,
                                AnimJson.MAX_LENGTH))
                        .opt("delta", McpSchema.integer("move: offset in ticks, negative = earlier.",
                                -AnimJson.MAX_LENGTH, AnimJson.MAX_LENGTH))
                        .opt("length", McpSchema.integer("stretch: new clip length in ticks.", 1,
                                AnimJson.MAX_LENGTH)), false, AtelierClipTools::keys),
                tool("atelier_pose", "Whole-body poses on the clip being edited: 'copy' the pose shown at the"
                        + " playhead, 'paste' it at 'tick' as keys, 'paste_mirrored' pastes it with left and right"
                        + " swapped (bones named *_l / *_r), 'mirror' swaps the sides of the pose at 'tick'."
                        + " Useful for walk cycles: pose one step, paste it mirrored half a cycle later.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "copy", "paste", "paste_mirrored",
                                        "mirror"))
                                .opt("tick", McpSchema.integer("Playhead position for the operation (default: where"
                                        + " it is).", 0, AnimJson.MAX_LENGTH)), false, AtelierClipTools::pose));
    }

    /** Onglet Animer ouvert sur un clip ; échec expliqué sinon. */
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

    private static int needInt(JsonObject args, String key, String op) {
        need(args, key, op);
        return args.get(key).getAsInt();
    }

    private static void bone(AtelierScreen screen, String name) {
        if (screen.doc().model().bone(name) == null) {
            throw fail("Unknown bone '" + name + "'. Read atelier_tree for the bone names.");
        }
    }

    // ---------------------------------------------------------------- états

    private static McpResult state(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierAnim anim = screen.anim();
        screen.tab(2);
        String op = args.get("op").getAsString();
        if (!op.equals("create") && args.has("state")) {
            AtelierAnimTools.choose(screen, args.get("state").getAsString());
        }
        String problem = switch (op) {
            case "create" -> anim.newState(need(args, "name", op));
            case "rename" -> anim.renameState(need(args, "name", op));
            default -> anim.deleteState(args.has("confirm_published")
                    && args.get("confirm_published").getAsBoolean());
        };
        if (problem.equals("anim.state.confirm")) {
            throw fail("State not deleted: it has a published clip, which every player sees. Deleting the state"
                    + " removes that clip from the server and cannot be undone. Call again with"
                    + " confirm_published:true to do it.");
        }
        if (!problem.isEmpty()) {
            throw fail("State not changed: " + STATE_REFUSALS.getOrDefault(problem, readable("arcadia_dungeon.atelier.", problem)) + ".");
        }
        JsonObject out = AtelierAnimTools.clips(screen);
        String old = anim.pendingRemoval(anim.state());
        if (op.equals("rename") && !old.isEmpty()) {
            out.addProperty("server", "The clip is still published as '" + old + "'. It will be removed once '"
                    + anim.state() + "' is published (atelier_publish target 'clip') and accepted.");
        } else if (op.equals("rename")) {
            out.addProperty("server", "Nothing changed on the server (no published clip under the old name).");
        } else if (op.equals("delete")) {
            out.addProperty("server", anim.lastRemoved().isEmpty() ? "Nothing removed from the server (the state"
                    + " had no published clip)." : "Removal of the published clip(s) " + anim.lastRemoved()
                    + " requested from the server.");
        }
        return McpResult.json(out);
    }

    // ---------------------------------------------------------------- couches

    private static McpResult layer(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierAnim anim = editing(screen);
        AnimClip clip = anim.clip();
        String op = args.get("op").getAsString();
        if (args.has("index") && !op.equals("add")) {
            int index = args.get("index").getAsInt();
            if (index >= clip.layers.size()) {
                throw fail("Layer " + index + " does not exist: the clip has " + clip.layers.size() + " layers.");
            }
            anim.pickLayer(index);
        } else if (op.equals("select")) {
            throw fail("'index' is required for op 'select'.");
        }
        List<String> mask = new ArrayList<>();
        if (args.has("mask")) {
            for (JsonElement name : args.getAsJsonArray("mask")) {
                bone(screen, name.getAsString());
                mask.add(name.getAsString());
            }
        }
        boolean settings = args.has("weight") || args.has("additive") || args.has("mute") || args.has("mask");
        switch (op) {
            case "add" -> {
                if (!anim.addLayer()) {
                    throw fail("The clip already has " + AnimJson.MAX_LAYERS + " layers.");
                }
            }
            case "remove" -> {
                if (!anim.removeLayer()) {
                    throw fail("The base layer (index 0) cannot be removed.");
                }
            }
            case "set" -> {
                if (!settings) {
                    throw fail("op 'set' needs at least one of weight, additive, mute, mask.");
                }
            }
            default -> { }
        }
        if (settings && (op.equals("add") || op.equals("set"))) {
            if (args.has("additive") && anim.layerIndex() == 0) {
                throw fail("The base layer has no mode; 'additive' is for the layers above it.");
            }
            anim.begin();
            AnimClip.Layer layer = clip.layers.get(anim.layerIndex());
            if (args.has("weight")) {
                layer.weight = Math.round(args.get("weight").getAsDouble() * 20) / 20.0;
            }
            layer.additive = flag(args, "additive", layer.additive);
            layer.mute = flag(args, "mute", layer.mute);
            if (args.has("mask")) {
                layer.mask.clear();
                layer.mask.addAll(mask);
            }
            anim.changed();
        }
        return McpResult.json(AtelierAnimTools.clips(screen));
    }

    // ---------------------------------------------------------------- événements

    private static McpResult event(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierAnim anim = editing(screen);
        AnimClip clip = anim.clip();
        String op = args.get("op").getAsString();
        if (op.equals("add")) {
            String type = need(args, "type", op);
            String id = need(args, "id", op);
            int tick = needInt(args, "tick", op);
            String problem = AnimEvents.problem(type, id);
            if (problem != null) {
                throw fail("Event refused (" + problem + "). Allowed ids: call atelier_event with op 'list'.");
            }
            if (tick > clip.length) {
                throw fail("Tick " + tick + " is past the clip length (" + clip.length + ").");
            }
            if (clip.events.size() >= AnimJson.MAX_EVENTS) {
                throw fail("The clip already has " + AnimJson.MAX_EVENTS + " events.");
            }
            anim.playhead(tick);
            if (!anim.addEvent(type, id)) {
                throw fail("Event refused by the editor: " + screen.status());
            }
        } else if (op.equals("remove")) {
            anim.playhead(needInt(args, "tick", op));
            if (anim.clearEvents() == 0) {
                throw fail("No event at tick " + args.get("tick").getAsInt() + ".");
            }
        }
        JsonObject out = new JsonObject();
        out.addProperty("state", anim.state());
        out.add("events", AtelierAnimTools.clips(screen).get("events"));
        if (op.equals("list")) {
            List<String> sounds = new ArrayList<>();
            for (ResourceLocation id : BuiltInRegistries.SOUND_EVENT.keySet()) {
                if (id.getNamespace().equals(AnimEvents.SOUND_SPACE) && AnimEvents.sound(id.toString())) {
                    sounds.add(id.toString());
                }
            }
            sounds.sort(null);
            JsonObject allowed = new JsonObject();
            allowed.add(AnimEvents.SOUND, McpKit.array(sounds));
            allowed.add(AnimEvents.FX, McpKit.array(com.arcadia.dungeon.client.fx.FxBinds.clipFxIds()));
            allowed.add(AnimEvents.SHAKE, McpKit.array(AnimEvents.SHAKE_IDS));
            out.add("allowed", allowed);
        }
        return McpResult.json(out);
    }

    // ---------------------------------------------------------------- courbes

    private static McpResult curve(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierAnim anim = editing(screen);
        String bone = args.get("bone").getAsString();
        bone(screen, bone);
        int tick = args.get("tick").getAsInt();
        int channel = args.has("channel") ? List.of(AnimClip.CHANNELS).indexOf(args.get("channel").getAsString()) : -1;
        AnimCurve[] curves = anim.clip().layers.get(anim.layerIndex()).bones.get(bone);
        List<Integer> found = new ArrayList<>();
        for (int ch = 0; curves != null && ch < AnimClip.CHANNEL_COUNT; ch++) {
            if ((channel < 0 || channel == ch) && curves[ch] != null && curves[ch].at(tick) != null) {
                found.add(ch);
            }
        }
        if (found.isEmpty()) {
            throw fail("No key at tick " + tick + " on bone '" + bone + "' in the edited layer. Set it with"
                    + " atelier_key first.");
        }
        double[] left = pair(args, "left"), right = pair(args, "right");
        if (left != null && left[0] > 0 || right != null && right[0] < 0) {
            throw fail("left[0] must be <= 0 and right[0] must be >= 0 (offsets in ticks from the key).");
        }
        boolean change = args.has("interp") || args.has("handle") || left != null || right != null;
        if (change) {
            anim.begin();
            for (int ch : found) {
                AnimCurve.Key key = curves[ch].at(tick);
                if (args.has("interp")) {
                    key.interp = List.of(AnimCurve.INTERP).indexOf(args.get("interp").getAsString());
                }
                if (args.has("handle")) {
                    key.handle = List.of(AnimCurve.HANDLES).indexOf(args.get("handle").getAsString());
                } else if (left != null || right != null) {
                    key.handle = AnimCurve.FREE;
                }
                if (left != null) {
                    key.lt = left[0];
                    key.lv = left[1];
                }
                if (right != null) {
                    key.rt = right[0];
                    key.rv = right[1];
                }
                curves[ch].recalc();
            }
            anim.changed();
        }
        JsonArray keys = new JsonArray();
        for (int ch : found) {
            AnimCurve.Key key = curves[ch].at(tick);
            JsonObject k = new JsonObject();
            k.addProperty("channel", AnimClip.CHANNELS[ch]);
            k.addProperty("tick", key.tick);
            k.addProperty("value", McpKit.round(key.value));
            k.addProperty("interp", AnimCurve.INTERP[Math.max(0, Math.min(2, key.interp))]);
            k.addProperty("handle", AnimCurve.HANDLES[Math.max(0, Math.min(4, key.handle))]);
            k.add("left", offsets(key.lt, key.lv));
            k.add("right", offsets(key.rt, key.rv));
            keys.add(k);
        }
        JsonObject out = new JsonObject();
        out.addProperty("state", anim.state());
        out.addProperty("layer", anim.layerIndex());
        out.addProperty("changed", change);
        out.add("keys", keys);
        return McpResult.json(out);
    }

    private static double[] pair(JsonObject args, String key) {
        if (!args.has(key)) {
            return null;
        }
        JsonArray a = args.getAsJsonArray(key);
        return new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble()};
    }

    private static JsonArray offsets(double ticks, double value) {
        JsonArray out = new JsonArray();
        out.add(McpKit.round(ticks));
        out.add(McpKit.round(value));
        return out;
    }

    // ---------------------------------------------------------------- clés en lot, poses

    private static McpResult keys(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierAnim anim = editing(screen);
        AnimClip clip = anim.clip();
        String op = args.get("op").getAsString();
        JsonObject out = new JsonObject();
        if (op.equals("stretch")) {
            anim.stretch(needInt(args, "length", op));
        } else {
            String bone = need(args, "bone", op);
            bone(screen, bone);
            anim.selectBone(bone);
            TreeSet<Integer> ticks = new TreeSet<>();
            if (!op.equals("paste")) {
                if (!args.has("ticks")) {
                    throw fail("'ticks' is required for op '" + op + "'.");
                }
                args.getAsJsonArray("ticks").forEach(t -> ticks.add(t.getAsInt()));
                boolean first = true;
                for (int tick : ticks) {
                    anim.selectKey(tick, !first);
                    first = false;
                }
            }
            int before = clip.keyCount();
            switch (op) {
                case "copy" -> {
                    int copied = anim.copyKeys();
                    if (copied == 0) {
                        throw fail("No key of bone '" + bone + "' at these ticks in the edited layer.");
                    }
                    out.addProperty("copied", copied);
                }
                case "paste" -> {
                    anim.playhead(integer(args, "tick", Math.round(anim.playhead())));
                    int pasted = anim.pasteKeys();
                    if (pasted == 0) {
                        throw fail("Nothing to paste: call atelier_keys with op 'copy' first.");
                    }
                    out.addProperty("pasted", pasted);
                }
                case "move" -> {
                    int delta = needInt(args, "delta", op);
                    if (ticks.first() + delta < 0 || ticks.last() + delta > clip.length) {
                        throw fail("The keys would leave the clip (0.." + clip.length + ").");
                    }
                    anim.begin();
                    anim.moveKeys(delta);
                }
                default -> {
                    anim.deleteKeys();
                    if (clip.keyCount() == before) {
                        throw fail("No key of bone '" + bone + "' at these ticks.");
                    }
                }
            }
        }
        out.addProperty("state", anim.state());
        out.addProperty("length", clip.length);
        out.addProperty("key_count", clip.keyCount());
        return McpResult.json(out);
    }

    private static McpResult pose(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierAnim anim = editing(screen);
        if (args.has("tick")) {
            int tick = args.get("tick").getAsInt();
            if (tick > anim.clip().length) {
                throw fail("Tick " + tick + " is past the clip length (" + anim.clip().length + ").");
            }
            anim.playhead(tick);
        }
        int before = anim.clip().keyCount();
        switch (string(args, "op", "copy")) {
            case "copy" -> anim.copyPose();
            case "paste" -> anim.pastePose(false);
            case "paste_mirrored" -> anim.pastePose(true);
            default -> anim.mirrorPose();
        }
        JsonObject out = new JsonObject();
        out.addProperty("state", anim.state());
        out.addProperty("playhead", McpKit.round(anim.playhead()));
        out.addProperty("key_count", anim.clip().keyCount());
        out.addProperty("keys_added", anim.clip().keyCount() - before);
        return McpResult.json(out);
    }
}
