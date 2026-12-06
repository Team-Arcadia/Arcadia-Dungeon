package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.atelier.AtelierActApi;
import com.arcadia.dungeon.core.fx.FxAction;
import com.arcadia.dungeon.core.fx.FxActionEdit;
import com.arcadia.dungeon.core.fx.FxEffectLimits;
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
 * Outils MCP du compositeur d'actions de l'Atelier (lot FX3, docs/EFFETS.md « Actions composées ») : état, ouverture
 * depuis un modèle de départ, gestes sur les pistes et les liaisons, lecture de l'aperçu, publication sous
 * {@code action.<nom>} (paquets des effets, permission vérifiée par le serveur) et essai en jeu (le serveur revérifie et
 * joue le brouillon depuis le joueur). L'Atelier doit être ouvert ; tout passe par les mêmes gestes que l'écran.
 */
final class AtelierActionTools {

    private static final String NAME = "[a-z0-9_]{1," + FxEffectLimits.MAX_ID + "}";

    private AtelierActionTools() {}

    static List<McpTool> all() {
        List<String> tracks = new ArrayList<>(FxActionEdit.TRACKS);
        return List.of(
                tool("atelier_action_state", "Action composer of the Atelier (effects tab, Actions panel): the"
                        + " action being edited in the data format of docs/EFFETS.md (length in ticks; tracks anims,"
                        + " effects, sounds, announces, hits; binds), its name, problem, selected track and index,"
                        + " preview time and playback, undo steps, draft/published state, the preview target and"
                        + " whether the selected hit would touch it, the templates (ready_attacks: the ready-made"
                        + " attacks), the ground warning of each hit (hit_announces: none, synced or stale, the shipped"
                        + " zone that fits it, exact or closest opening/width), large_view and the hooks offered"
                        + " (skill:<id>, enemy:<ns:entity>@<attack>).", McpSchema.object(), true,
                        args -> McpResult.json(AtelierActApi.state(atelier()))),
                tool("atelier_action_open", "Switches the open Atelier to the Actions panel of the effects tab and"
                        + " opens an action by name (draft, published, or empty if unknown). With template, creates"
                        + " a new action named name from that template (refused if the name exists): empty, slash"
                        + " (cone), slam (circle), beam (line), shot (projectile), or a ready-made attack with"
                        + " animation, effects, sounds, ground warning and damage: ground_slam, cone_breath,"
                        + " bolt_volley (3 projectiles), line_thrust, bolt_rain (3 strikes marching forward), cross (four lines at 90"
                        + " degrees around the caster).",
                        McpSchema.object()
                                .req("name", McpSchema.pattern("Action name (published as action.<name>).",
                                        FxEffectLimits.MAX_ID, NAME))
                                .opt("template", McpSchema.choice("Starting template.",
                                        FxActionEdit.TEMPLATES.toArray(new String[0]))),
                        false, args -> done(AtelierActApi.open(atelier(), args.get("name").getAsString(),
                                McpKit.string(args, "template", "")))),
                tool("atelier_action_edit", "Edits the open action (one undo step each): add (an entry on track at"
                        + " tick t, default: playhead), select, remove, set (field to value on track[index]), move"
                        + " (to tick t), length (t ticks, 1 to " + FxAction.MAX_LENGTH + "), label (value), bind"
                        + " (hook in value, field add or replace), unbind (index), announce (creates or resyncs the"
                        + " ground warning of hit index from its shape and reach; a synced warning then follows the"
                        + " hit), announce_all, undo, redo. Fields: anims t, state (attack1.. = coded gesture);"
                        + " effects and announces t, fx, at (caster or hit), hit (-1 or hit index); sounds t, sound"
                        + " (arcadia_dungeon:<id>), volume 0-2, pitch 0.5-2; hits t, form (circle, cone, line,"
                        + " projectile), range 0.5-16 blocks (radius of a circle), width 0.25-8 (line, projectile),"
                        + " angle 10-360 degrees (cone), offset 0-8 (circle centre ahead of the caster), amount 0-40"
                        + " health points (or attack multiplier with scale attack), scale flat or attack, knock 0-3,"
                        + " speed 0.25-3 blocks per tick, yaw -180..180 degrees (Rotation: turns the shape around the"
                        + " caster, same sense as a Minecraft yaw, 0 = ahead; e.g. +-45 for a diagonal branch),"
                        + " both_ways true or false (a line also reaches behind the caster). Numbers are clamped; index defaults to the selection.",
                        McpSchema.object()
                                .req("op", McpSchema.choice("Operation.", "add", "select", "remove", "set", "move",
                                        "length", "label", "bind", "unbind", "announce", "announce_all", "undo",
                                        "redo"))
                                .opt("track", McpSchema.choice("Track.", tracks.toArray(new String[0])))
                                .opt("index", McpSchema.integer("Entry index (0 = first).", 0, FxAction.MAX_CUES))
                                .opt("field", McpSchema.pattern("set: field; bind: add or replace.", 16,
                                        "[a-z_]{1,16}"))
                                .opt("value", McpSchema.pattern("set: value; label: text; bind: hook.", 96,
                                        "[^\\u0000-\\u001f]{0,96}"))
                                .opt("t", McpSchema.integer("Tick (add, move) or length.", 0, FxAction.MAX_LENGTH)),
                        false, AtelierActionTools::edit),
                tool("atelier_action_play", "Preview playback of the action in the 3D view: playing, time (ticks,"
                        + " frozen when playing is false), loop. Effects and announces play at their tick, hits"
                        + " show their shape on the ground and flash when they strike.",
                        McpSchema.object()
                                .opt("playing", McpSchema.bool("Play (default true)."))
                                .opt("time", McpSchema.number("Playhead in ticks.", 0, FxAction.MAX_LENGTH
                                        + FxAction.MAX_FLIGHT))
                                .opt("loop", McpSchema.bool("Loop (default true).")),
                        false, args -> {
                            AtelierActApi.play(atelier(), McpKit.flag(args, "playing", true),
                                    (float) McpKit.number(args, "time", -1), McpKit.flag(args, "loop", true));
                            return McpResult.json(AtelierActApi.state(atelier()));
                        }),
                tool("atelier_action_view", "Composer 3D view: large (the view over the whole width with the"
                        + " timeline below; default true) and framing on the caster and every hit shape (now: at once,"
                        + " for a capture).",
                        McpSchema.object()
                                .opt("large", McpSchema.bool("Large view (default true)."))
                                .opt("now", McpSchema.bool("Frame at once (default true).")),
                        false, args -> {
                            AtelierActApi.view(atelier(), McpKit.flag(args, "large", true),
                                    McpKit.flag(args, "now", true));
                            return McpResult.json(AtelierActApi.state(atelier()));
                        }),
                tool("atelier_action_publish", "Publishes the action on the server as action.<name> (same packets"
                        + " as an effect; the server checks the permission, the bounds, that every effect is known"
                        + " and that no hook is bound to another action). Binds take effect for the bound skill or"
                        + " enemy attack. The answer arrives a moment later: read atelier_action_state.",
                        McpSchema.object(), false, args -> done(AtelierActApi.publish(atelier()))),
                tryTool());
    }

    /**
     * Essai en jeu. Hors du thread client : il envoie l'essai, puis attend la réponse structurée du serveur de jeu
     * ({@code CommandResult}) qui dit qui a lancé ({@code player} ou {@code dummy}).
     */
    private static McpTool tryTool() {
        return new McpTool("atelier_action_try", "Try in game: the Atelier closes, the draft goes to the server which"
                + " checks it again and plays it from a caster, real targets and damage, binds ignored; then the"
                + " Atelier comes back on the Actions panel. 'caster' picks who plays it: 'looked' (default: the"
                + " Atelier dummy the player looks at within 24 blocks, turned to the player, else the player: arm"
                + " swing only; use player_look_at to aim first), 'nearest_dummy' (the nearest living dummy within 24"
                + " blocks; refused when there is none) or the UUID of a dummy (from game_state; refused when the"
                + " entity is not a dummy of the Atelier, is dead or is farther than 24 blocks). A dummy plays the"
                + " animation track (see model_spawn). The answer says who cast: caster 'player' or 'dummy'.",
                McpSchema.object().opt("caster", McpSchema.pattern("looked, nearest_dummy or a dummy UUID.", 40,
                        "looked|nearest_dummy|[0-9a-fA-F-]{32,36}")).build(), false, args -> {
            String caster = McpKit.string(args, "caster", "");
            long[] mark = new long[1];
            McpKit.client(() -> {
                mark[0] = com.arcadia.dungeon.client.ServerReplies.mark();
                String problem = AtelierActApi.tryInGame(atelier(), caster);
                if (!problem.isEmpty()) {
                    throw fail(McpKit.readable(problem));
                }
                return Boolean.TRUE;
            });
            JsonObject out = new JsonObject();
            out.addProperty("trying", true);
            out.addProperty("caster_requested", caster.isEmpty() ? "looked" : caster);
            List<com.arcadia.dungeon.client.ServerReplies.Command> replies = GameTools.await(mark[0]);
            for (var reply : replies) {
                if (reply.code().equals("arcadia_dungeon.fx.action.tried") && !reply.args().isEmpty()) {
                    out.addProperty("caster", reply.args().get(0));
                }
            }
            if (!out.has("caster")) {
                out.addProperty("caster", "unknown");
                out.addProperty("note", "No answer from the game server yet: refused (see game_state"
                        + " 'messages') or still on its way.");
            }
            return McpResult.json(out);
        });
    }

    private static McpResult edit(JsonObject args) {
        String op = args.get("op").getAsString();
        if (op.equals("undo") || op.equals("redo")) {
            AtelierActApi.undo(atelier(), op.equals("redo"));
            return McpResult.json(AtelierActApi.state(atelier()));
        }
        return done(AtelierActApi.edit(atelier(), op, McpKit.string(args, "track", ""),
                McpKit.integer(args, "index", -1), McpKit.string(args, "field", ""), McpKit.string(args, "value", ""),
                McpKit.integer(args, "t", -1)));
    }

    /** Refus en erreur d'outil, sinon l'état à jour. */
    private static McpResult done(String problem) {
        if (problem != null && !problem.isEmpty()) {
            throw fail(McpKit.readable(problem));
        }
        return McpResult.json(AtelierActApi.state(atelier()));
    }
}
