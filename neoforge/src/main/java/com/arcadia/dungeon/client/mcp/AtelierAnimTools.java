package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierAnim;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.anim.AnimClip;
import com.arcadia.dungeon.core.anim.AnimCurve;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;

import static com.arcadia.dungeon.client.mcp.McpKit.NAME;
import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.flag;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;

/**
 * Outils de l'onglet Animer de l'Atelier : états et clips, clés, lecture. Un clip appartient à un état du modèle
 * (repos, marche, attaque…) ; « créer un clip » revient à choisir un état et à y poser des clés. Les clés vont sur
 * le calque de base ; chaque modification est une étape d'annulation de l'onglet.
 */
final class AtelierAnimTools {

    /** Durée maximale d'un clip en ticks (20 par seconde). */
    private static final int MAX_LENGTH = 1200;

    private AtelierAnimTools() {}

    static List<McpTool> all() {
        return List.of(
                tool("atelier_clips", "Lists the animation states of the open model (free: created by"
                        + " atelier_state) and the clip being edited: length (ticks, 20 per second, at most 1200),"
                        + " end mode, layers (mode, weight, bone mask), events, and every key of the edited layer"
                        + " per bone and channel as [tick, value] (plus interpolation and handle type when they"
                        + " are not the default bezier / auto_clamped).", McpSchema.object(), true, args -> McpResult.json(clips(atelier()))),
                tool("atelier_clip", "Selects the animation state to edit (its clip is created empty if the state"
                        + " has none) and optionally sets the clip length and end mode. Switches to the animate tab.",
                        McpSchema.object()
                                .req("state", McpSchema.pattern("State name from atelier_clips.", 48, NAME))
                                .opt("length", McpSchema.integer("Clip length in ticks (keys are not rescaled).", 1,
                                        MAX_LENGTH))
                                .opt("end", McpSchema.choice("What happens at the end.", AnimClip.ENDS)), false,
                        AtelierAnimTools::clip),
                tool("atelier_key", "Sets or deletes a key of the clip being edited, on the edited layer"
                        + " (atelier_layer). Channels: rx, ry, rz (rotation, degrees), tx, ty, tz (offset, model"
                        + " pixels; ty: positive = DOWN, the game's bone frame, unlike geometry where y is up), sx, sy, sz (scale, 1 = rest). Example: {op:'set', bone:'head', channel:'ry',"
                        + " tick:10, value:25}. New keys are bezier with automatic handles: atelier_key_curve"
                        + " changes that. At most 8192 keys per clip.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "set", "delete"))
                                .req("bone", McpSchema.pattern("Bone name.", 48, NAME))
                                .req("tick", McpSchema.integer("Time in ticks, within the clip length.", 0, MAX_LENGTH))
                                .opt("channel", McpSchema.choice("Channel; for 'delete', omit to remove the keys of"
                                        + " every channel at that tick.", AnimClip.CHANNELS))
                                .opt("value", McpSchema.number("op 'set': value of the key.", -4096, 4096)), false,
                        AtelierAnimTools::key),
                tool("atelier_play", "Plays or pauses the clip of a state in the editor preview, or moves the"
                        + " playhead to a tick. Switches to the animate tab.", McpSchema.object()
                        .opt("state", McpSchema.pattern("State to show (default: the current one).", 48, NAME))
                        .opt("playing", McpSchema.bool("Play (true) or pause (false, default)."))
                        .opt("tick", McpSchema.number("Playhead position in ticks.", 0, MAX_LENGTH)), false,
                        AtelierAnimTools::play));
    }

    static void choose(AtelierScreen screen, String state) {
        AtelierAnim anim = screen.anim();
        if (!anim.states().contains(state)) {
            throw fail("Unknown state '" + state + "'. States of this model: " + anim.states());
        }
        screen.tab(2);
        if (!state.equals(anim.state())) {
            anim.state(state);
        }
    }

    static JsonObject clips(AtelierScreen screen) {
        AtelierAnim anim = screen.anim();
        JsonObject out = new JsonObject();
        out.addProperty("model", screen.doc().id);
        JsonArray states = new JsonArray();
        for (String state : anim.states()) {
            JsonObject s = new JsonObject();
            s.addProperty("state", state);
            s.addProperty("edited", anim.edited(state));
            states.add(s);
        }
        out.add("states", states);
        out.addProperty("current", anim.state());
        AnimClip clip = anim.clip();
        if (clip != null) {
            out.addProperty("length", clip.length);
            out.addProperty("end", AnimClip.ENDS[Math.max(0, Math.min(2, clip.end))]);
            out.addProperty("key_count", clip.keyCount());
            out.addProperty("playhead", McpKit.round(anim.playhead()));
            out.addProperty("playing", anim.playing());
            out.addProperty("undo_steps", anim.undoSize());
            String warning = anim.warning();
            if (!warning.isEmpty()) {
                out.addProperty("warning", warning);
            }
            JsonObject bones = new JsonObject();
            JsonArray layers = new JsonArray();
            for (AnimClip.Layer layer : clip.layers) {
                JsonObject l = new JsonObject();
                l.addProperty("index", layers.size());
                l.addProperty("name", layer.name);
                l.addProperty("mode", layers.isEmpty() ? "base" : layer.additive ? "additive" : "replace");
                l.addProperty("weight", McpKit.round(layer.weight));
                l.addProperty("mute", layer.mute);
                l.add("mask", McpKit.array(List.copyOf(layer.mask)));
                l.addProperty("keyed_bones", layer.bones.size());
                layers.add(l);
            }
            out.add("layers", layers);
            out.addProperty("layer", anim.layerIndex());
            JsonArray events = new JsonArray();
            for (AnimClip.Event event : clip.events) {
                JsonObject e = new JsonObject();
                e.addProperty("tick", event.at());
                e.addProperty("type", event.type());
                e.addProperty("id", event.id());
                events.add(e);
            }
            out.add("events", events);
            // Clés de la couche éditée (celle que atelier_key écrit) ; les autres se lisent en la choisissant.
            for (Map.Entry<String, AnimCurve[]> entry : clip.layers.get(anim.layerIndex()).bones.entrySet()) {
                JsonObject channels = new JsonObject();
                for (int ch = 0; ch < AnimClip.CHANNEL_COUNT; ch++) {
                    AnimCurve curve = entry.getValue()[ch];
                    if (curve == null || curve.isEmpty()) {
                        continue;
                    }
                    JsonArray keys = new JsonArray();
                    for (AnimCurve.Key key : curve.keys()) {
                        JsonArray pair = new JsonArray();
                        pair.add(key.tick);
                        pair.add(McpKit.round(key.value));
                        if (key.interp != AnimCurve.BEZIER || key.handle != AnimCurve.AUTO_CLAMPED) {
                            // Interpolation ou poignées réglées à la main : voir atelier_key_curve.
                            pair.add(AnimCurve.INTERP[Math.max(0, Math.min(2, key.interp))]);
                            pair.add(AnimCurve.HANDLES[Math.max(0, Math.min(4, key.handle))]);
                        }
                        keys.add(pair);
                    }
                    channels.add(AnimClip.CHANNELS[ch], keys);
                }
                bones.add(entry.getKey(), channels);
            }
            out.add("keys", bones);
        }
        return out;
    }

    private static McpResult clip(JsonObject args) {
        AtelierScreen screen = atelier();
        choose(screen, args.get("state").getAsString());
        AtelierAnim anim = screen.anim();
        if (args.has("length") || args.has("end")) {
            anim.begin();
            AnimClip clip = anim.clip();
            clip.length = McpKit.integer(args, "length", clip.length);
            if (args.has("end")) {
                clip.end = List.of(AnimClip.ENDS).indexOf(args.get("end").getAsString());
            }
            anim.playhead(Math.min(anim.playhead(), clip.length));
            anim.changed();
        }
        return McpResult.json(clips(screen));
    }

    private static McpResult key(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierAnim anim = screen.anim();
        AnimClip clip = anim.clip();
        if (clip == null || anim.state().isEmpty()) {
            throw fail("No clip is being edited. Call atelier_clip with a state first.");
        }
        screen.tab(2);
        AnimClip.Layer layer = clip.layers.get(anim.layerIndex());
        String bone = args.get("bone").getAsString();
        if (screen.doc().model().bone(bone) == null) {
            throw fail("Unknown bone '" + bone + "'. Read atelier_tree for the bone names.");
        }
        int tick = args.get("tick").getAsInt();
        if (tick > clip.length) {
            throw fail("Tick " + tick + " is past the clip length (" + clip.length + "). Extend it with atelier_clip.");
        }
        int channel = args.has("channel") ? List.of(AnimClip.CHANNELS).indexOf(args.get("channel").getAsString()) : -1;
        int before = clip.keyCount();
        if (args.get("op").getAsString().equals("set")) {
            if (channel < 0 || !args.has("value")) {
                throw fail("op 'set' needs 'channel' and 'value'.");
            }
            anim.begin();
            anim.selectBone(bone);
            anim.playhead(tick);
            anim.key(bone, channel, args.get("value").getAsDouble());
            anim.changed();
        } else {
            AnimCurve[] curves = layer.bones.get(bone);
            boolean any = false;
            for (int ch = 0; curves != null && ch < AnimClip.CHANNEL_COUNT; ch++) {
                any |= (channel < 0 || channel == ch) && curves[ch] != null && curves[ch].at(tick) != null;
            }
            if (!any) {
                throw fail("No key at tick " + tick + " on bone '" + bone + "'.");
            }
            anim.begin();
            for (int ch = 0; ch < AnimClip.CHANNEL_COUNT; ch++) {
                if ((channel < 0 || channel == ch) && curves[ch] != null) {
                    curves[ch].remove(tick);
                }
            }
            layer.prune();
            anim.changed();
        }
        JsonObject out = new JsonObject();
        out.addProperty("state", anim.state());
        out.addProperty("key_count", clip.keyCount());
        out.addProperty("keys_added", clip.keyCount() - before);
        return McpResult.json(out);
    }

    private static McpResult play(JsonObject args) {
        AtelierScreen screen = atelier();
        AtelierAnim anim = screen.anim();
        if (args.has("state")) {
            choose(screen, args.get("state").getAsString());
        } else {
            screen.tab(2);
        }
        if (args.has("tick")) {
            anim.playhead((float) args.get("tick").getAsDouble());
        }
        anim.play(flag(args, "playing", false));
        JsonObject out = new JsonObject();
        out.addProperty("state", anim.state());
        out.addProperty("playing", anim.playing());
        out.addProperty("playhead", McpKit.round(anim.playhead()));
        return McpResult.json(out);
    }
}
