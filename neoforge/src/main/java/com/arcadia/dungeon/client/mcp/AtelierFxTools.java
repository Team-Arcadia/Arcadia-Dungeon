package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierFxApi;
import com.arcadia.dungeon.client.atelier.AtelierFxBind;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.core.fx.FxBinding;
import com.arcadia.dungeon.core.fx.FxBindings;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
import com.arcadia.dungeon.core.fx.FxLayerType;
import com.arcadia.dungeon.core.fx.FxPresets;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.atelier;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.tool;

/**
 * Outils du mode Effets de l'Atelier (créateur d'effets en données) : les mêmes gestes que l'écran (un pas
 * d'annulation chacun), la même publication ({@code FxUpload}, permission vérifiée par le serveur). L'Atelier doit
 * être ouvert (le modèle ouvert sert de mannequin à l'aperçu).
 */
final class AtelierFxTools {

    private static final String ID = "[a-z0-9_]{1," + FxEffectLimits.MAX_ID + "}";

    private AtelierFxTools() {}

    static List<McpTool> all() {
        List<String> templates = new ArrayList<>(FxPresets.TEMPLATES);
        templates.addAll(FxEffectLimits.BUILTIN);
        return List.of(
                tool("atelier_fx_state", "Effects mode of the Atelier: the effect being edited in the data format"
                        + " of docs/EFFETS.md (layers with type, start/end ticks, repeat, params and keys), its id,"
                        + " selected layer, followed property, preview time and playback, budget problem, cost,"
                        + " hidden/locked flags per layer and the known effect ids.", McpSchema.object(), true,
                        args -> McpResult.json(AtelierFxApi.state(atelier()))),
                tool("atelier_fx_open", "Switches the open Atelier to the effects tab and opens an effect by id"
                        + " (draft, published or shipped; empty if unknown). With template, creates a new effect"
                        + " named id from that starting template (refused if the id exists).",
                        McpSchema.object()
                                .req("id", McpSchema.pattern("Effect id.", FxEffectLimits.MAX_ID, ID))
                                .opt("template", McpSchema.choice("Starting template.",
                                        templates.toArray(new String[0]))),
                        false, args -> done(AtelierFxApi.open(atelier(), args.get("id").getAsString(),
                                McpKit.string(args, "template", "")))),
                tool("atelier_fx_layer", "Layer operation on the effect: add (a layer of type, after the"
                        + " selected one), select, duplicate, delete, up, down, hide, lock (toggles). index selects"
                        + " the layer first.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "add", "select", "duplicate", "delete",
                                        "up", "down", "hide", "lock"))
                                .opt("type", McpSchema.choice("Layer type for add.",
                                        FxLayerType.names().toArray(new String[0])))
                                .opt("index", McpSchema.integer("Layer index (0 = first).", 0,
                                        FxEffectLimits.MAX_LAYERS - 1)),
                        false, args -> done(AtelierFxApi.layer(atelier(), args.get("op").getAsString(),
                                McpKit.string(args, "type", ""), McpKit.integer(args, "index", -1)))),
                tool("atelier_fx_set", "Sets a number: length, life (loop), seed (effect); start, end, repeat,"
                        + " every (selected layer, ticks); p:<setting> (segments, sides, step, count, motif, sweep,"
                        + " dash, rate, life, speed, gravity, ticks, volume, pitch); e:<emitter setting> of free"
                        + " particles (pitch, yaw, spread, outward, speed_var, life_var, drag, spin, spin_var,"
                        + " size_var, size_end, fade_in, fade_out, burst, stretch); i:<image setting> of an image"
                        + " layer or free particles (motif: -1 built-in sprite or motif index, cols, rows, frames,"
                        + " fps: 0 spreads the frames over the layer span or the particle life); k:<property> (size,"
                        + " opacity, rotation, height, x, y, z, width, progress, intensity) at the preview time: a"
                        + " constant, or a key when the property is animated; t:point (select a path point), t:x,"
                        + " t:y, t:z (move it, blocks), t:loops of the layer path; r:<trail setting> of a trail layer"
                        + " (length, width_end, fade); s:<shape setting> of a shape or model layer (sides, tile_u,"
                        + " tile_v, scroll_u, scroll_v, tilt_x, tilt_z, spin_x, spin_y, spin_z, grow, count, spacing,"
                        + " stagger); z:<zone setting> of a zone layer (angle, base, edge, inner, segments);"
                        + " spin: turns of the selected layer over its span (negative counterclockwise, 0"
                        + " stops; sets rotation keys and stretches a layer shorter than 20 ticks). Bounds:"
                        + " atelier_fx_help.",
                        McpSchema.object()
                                .req("name", McpSchema.pattern("Value name.", 24, "[a-z_:]{1,24}"))
                                .req("value", McpSchema.number("Value (clamped to the format bounds).", -36000,
                                        36000)),
                        false, args -> done(AtelierFxApi.set(atelier(), args.get("name").getAsString(),
                                (float) args.get("value").getAsDouble()))),
                tool("atelier_fx_key", "Sets or removes a key of the selected layer. prop: a property name or"
                        + " color. t: ticks from the layer start. A key within half a tick is replaced. remove:"
                        + " index of the key to remove instead.",
                        McpSchema.object()
                                .req("prop", McpSchema.pattern("Property or color.", 12, "[a-z]{1,12}"))
                                .opt("t", McpSchema.number("Time in ticks from the layer start.", 0, 600))
                                .opt("value", McpSchema.number("Value.", -36000, 36000))
                                .opt("color", McpSchema.pattern("#RRGGBB or #AARRGGBB.", 9,
                                        "#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?"))
                                .opt("ease", McpSchema.choice("Easing to the next key.", "step", "linear", "in",
                                        "out", "smooth", "back"))
                                .opt("remove", McpSchema.integer("Index of the key to remove.", 0, 63)),
                        false, args -> done(AtelierFxApi.key(atelier(), args.get("prop").getAsString(),
                                (float) McpKit.number(args, "t", 0), (float) McpKit.number(args, "value", 0),
                                McpKit.string(args, "color", ""), McpKit.string(args, "ease", ""),
                                McpKit.integer(args, "remove", -1)))),
                tool("atelier_fx_choice", "Sets a text choice: label (effect name), loop and caster (true/false,"
                        + " effect); name, text (glyphs), mode, kind (classic particles), sound, plane (ground, wall,"
                        + " camera), tint (inherit, fixed, caster) of the selected layer; emitter (on/off: free"
                        + " emitter of a particles layer), shape (point, line, circle, disc, sphere, cone, box),"
                        + " facing (camera, velocity, ground), color_end (#RRGGBB, #AARRGGBB, empty: none) of free"
                        + " particles; sprite (built-in image), blend (additive, normal), random (on/off: random"
                        + " first frame) of an image layer or free particles; path (line, arc, orbit, spiral, helix,"
                        + " none), path_points (\"x,y,z;x,y,z\", 2 to 16 points, blocks: x right, y up, z forward),"
                        + " smooth, closed, orient, target (true/false) of the layer path; source (layer, bone), bone"
                        + " (bone name), trail_color_end of a trail layer; form (cube, crystal, torus, cylinder, cone,"
                        + " tornado, cross) and texture (on/off: the layer image wraps the shape) of a shape layer;"
                        + " model (Atelier model id) of a model layer; array (circle, line) of their copies;"
                        + " fit (none, radius, range: size and path scaled by the game context) of a visible layer,"
                        + " fit_time (true/false: the effect timeline stretches over the action duration);"
                        + " zone_form (circle, cone, line) of a zone layer; spawn_fx (effect id) and spawn_at (start,"
                        + " end) of an effect layer.",
                        McpSchema.object()
                                .req("name", McpSchema.choice("Choice.", "label", "loop", "caster", "name", "text",
                                        "mode", "kind", "sound", "plane", "tint", "emitter", "shape", "facing",
                                        "color_end", "sprite", "blend", "random", "path", "path_points", "smooth",
                                        "closed", "orient", "target", "source", "bone", "trail_color_end", "form", "model",
                                        "array", "texture", "fit", "fit_time", "zone_form", "spawn_fx", "spawn_at"))
                                .req("value", McpSchema.string("Value.", 400)),
                        false, args -> done(AtelierFxApi.choice(atelier(), args.get("name").getAsString(),
                                args.get("value").getAsString()))),
                tool("atelier_fx_json", "Replaces the whole effect with a JSON document of the effect format"
                        + " (docs/EFFETS.md); motifs are kept when the document has none. One undo step.",
                        McpSchema.object().req("json", McpSchema.string("Effect JSON.", FxEffectLimits.MAX_JSON_BYTES)),
                        false, args -> done(AtelierFxApi.replace(atelier(), args.get("json").getAsString()))),
                tool("atelier_fx_play", "Preview playback: playing, time (ticks), loop, speed index (0..3:"
                        + " x0.25, x0.5, x1, x2); radius and range: action context simulated by the preview for"
                        + " layers with fit (blocks, 0: unknown, scale 1).",
                        McpSchema.object()
                                .opt("playing", McpSchema.bool("Play or pause."))
                                .opt("time", McpSchema.number("Preview time in ticks.", 0, 600))
                                .opt("loop", McpSchema.bool("Loop the preview."))
                                .opt("speed", McpSchema.integer("Speed index.", 0, 3))
                                .opt("radius", McpSchema.number("Preview context radius, blocks.", 0, 64))
                                .opt("range", McpSchema.number("Preview context range, blocks.", 0, 64)),
                        false, args -> {
                            AtelierScreen s = atelier();
                            AtelierFxApi.context(args.has("radius") ? (float) args.get("radius").getAsDouble() : null,
                                    args.has("range") ? (float) args.get("range").getAsDouble() : null);
                            AtelierFxApi.play(s, args.has("playing") ? args.get("playing").getAsBoolean() : null,
                                    args.has("time") ? (float) args.get("time").getAsDouble() : null,
                                    args.has("loop") ? args.get("loop").getAsBoolean() : null,
                                    args.has("speed") ? args.get("speed").getAsInt() : null);
                            return McpResult.json(AtelierFxApi.state(s));
                        }),
                tool("atelier_fx_undo", "Undoes (or redoes) one step of the effect being edited.",
                        McpSchema.object().opt("redo", McpSchema.bool("Redo instead.")), false,
                        args -> {
                            AtelierFxApi.undo(atelier(), McpKit.flag(args, "redo", false));
                            return McpResult.json(AtelierFxApi.state(atelier()));
                        }),
                tool("atelier_fx_publish", "Publishes the effect on the server (same packets as the screen; the"
                        + " server checks the permission and the format). The answer arrives a moment later:"
                        + " read atelier_fx_state (published) or the status bar.", McpSchema.object(), false,
                        args -> done(AtelierFxApi.publish(atelier()))),
                tool("atelier_fx_try", "Try in game: the Atelier closes, the effect plays at the player's feet on"
                        + " this client only, then the Atelier comes back on the effects tab.", McpSchema.object(),
                        false, args -> {
                            AtelierFxApi.tryInGame(atelier());
                            return McpKit.ok("trying", true);
                        }),
                tool("atelier_fx_bind", "Bindings of data effects to game hooks (docs/EFFETS.md, Liaisons):"
                        + " list returns the published table, the hooks offered per kind and the anchors; add binds"
                        + " fx (default: the open effect) to hook 'effect:<coded id>[@phase]' (skills, bosses,"
                        + " enemies, turret, familiar, chests, NPCs; mode replace allowed), 'entity:<type>[@death]'"
                        + " (no event: permanent aura), 'trap:<kind>[@telegraph|@active|@disarmed]',"
                        + " 'chest:<style>[@open]', 'decor:<kind>' or 'boss:<type>[@spawn|@phase<N>|@death]' (one"
                        + " boss only, checked before the general effect: hook; may also make the server play a"
                        + " clip state on the boss with state/state_ticks/freeze_ticks, fx then optional); remove deletes by index. The table is"
                        + " published with the same packets as an effect; the server checks the permission. Clips"
                        + " play data effects directly with the event fx:<id>[@anchor].",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "list", "add", "remove"))
                                .opt("hook", McpSchema.pattern("add: hook.", FxBindings.MAX_HOOK,
                                        "[a-z0-9_.:/@-]{1," + FxBindings.MAX_HOOK + "}"))
                                .opt("fx", McpSchema.pattern("add: data effect id.", FxEffectLimits.MAX_ID, ID))
                                .opt("mode", McpSchema.choice("add: add to or replace the coded effect.", "add",
                                        "replace"))
                                .opt("at", McpSchema.pattern("add: anchor (target, feet, head, weapon,"
                                        + " bone:<name>).", 40, "[A-Za-z0-9_.:-]{1,40}"))
                                .opt("follow", McpSchema.bool("add: follow the carrier (default: unless target)."))
                                .opt("state", McpSchema.pattern("add, boss: hooks only: clip state the server plays"
                                        + " on the boss (e.g. roar).", 32, "[a-z0-9_]{1,32}"))
                                .opt("state_ticks", McpSchema.integer("add: state duration in ticks (default 40).",
                                        1, FxBinding.MAX_STATE_TICKS))
                                .opt("freeze_ticks", McpSchema.integer("add: ticks the boss does not attack.", 0,
                                        FxBinding.MAX_STATE_TICKS))
                                .opt("index", McpSchema.integer("remove: binding index.", 0, FxBindings.MAX - 1)),
                        false, AtelierFxTools::bind));
    }

    private static McpResult bind(JsonObject args) {
        String op = args.get("op").getAsString();
        String open = AtelierFxApi.openEffect(atelier());
        if (op.equals("add")) {
            String at = McpKit.string(args, "at", FxBindings.TARGET);
            String state = McpKit.string(args, "state", "");
            String problem = AtelierFxBind.add(new FxBinding(McpKit.string(args, "hook", ""),
                    McpKit.string(args, "fx", state.isEmpty() ? open : ""),
                    "replace".equals(McpKit.string(args, "mode", "add")), at,
                    McpKit.flag(args, "follow", AtelierFxBind.follows(at)), state,
                    state.isEmpty() ? 0 : McpKit.integer(args, "state_ticks", FxBinding.DEFAULT_STATE_TICKS),
                    McpKit.integer(args, "freeze_ticks", 0)));
            if (!problem.isEmpty()) {
                throw fail(problem);
            }
        } else if (op.equals("remove")) {
            String problem = AtelierFxBind.remove(McpKit.integer(args, "index", -1));
            if (!problem.isEmpty()) {
                throw fail(problem);
            }
        }
        return McpResult.json(AtelierFxBind.state(open));
    }

    /** Refus en erreur d'outil, sinon l'état à jour. */
    private static McpResult done(String problem) {
        if (problem != null && !problem.isEmpty()) {
            throw fail(problem);
        }
        JsonObject state = AtelierFxApi.state(atelier());
        return McpResult.json(state);
    }
}
