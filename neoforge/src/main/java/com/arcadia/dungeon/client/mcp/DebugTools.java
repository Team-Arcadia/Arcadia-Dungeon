package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import net.minecraft.client.player.LocalPlayer;

import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.mc;

/**
 * Outils de débogage du donjon : ils tapent les commandes {@code /arcadia_dungeon debug …} comme le joueur
 * (docs/MCP.md, « Débogage du donjon »). Liste fermée, arguments validés par schéma. Le serveur de jeu ne montre ces
 * commandes qu'avec son option {@code debugCommands} et la permission {@code arcadia_dungeon.debug} : sans elles,
 * il refuse la commande et l'outil échoue en disant quoi activer. Quand l'option ou la permission change, le serveur
 * renvoie l'arbre de commandes au joueur dans la seconde : aucune reconnexion.
 */
final class DebugTools {

    static final String UNAVAILABLE = "Dungeon debug commands are not available to this player. On the game server,"
            + " set debugCommands = true in section [debug] of serverconfig/arcadia_dungeon-server.toml (off by"
            + " default) and give the player the permission arcadia_dungeon.debug (operators have it by default)."
            + " No reconnection is needed: the game server checks both on every call and sends the updated"
            + " command list to the player within a second of the change.";
    private static final String ROOM = "[a-z0-9_]{1,48}";
    private static final String ENEMY = "[a-z0-9_.-]{1,64}(:[a-z0-9_./-]{1,64})?";

    private DebugTools() {}

    static List<McpTool> all() {
        return List.of(
                debug("dungeon_teleport_room", "Debug. Teleports the player into a room of their current dungeon run"
                                + " (command 'debug tp room'). Needs the server option debugCommands and the permission"
                                + " arcadia_dungeon.debug. With safe=true the enemies of the run (not the boss) are removed"
                                + " without loot and the player is invulnerable for 10 seconds, to arrive in a room full"
                                + " of reinforcements alive.",
                        McpSchema.object().req("room", McpSchema.pattern("Room index in the layout (0 is the start),"
                                + " a piece id such as captain_hall, or 'boss' for the boss room.", 48, ROOM))
                                .opt("safe", McpSchema.bool("Clear the enemies and be invulnerable for 10 s (default"
                                        + " false).")),
                        args -> "tp room " + args.get("room").getAsString()
                                + (McpKit.flag(args, "safe", false) ? " safe" : "")),
                debug("dungeon_spawn_enemy", "Debug. Spawns enemies of the mod's catalog next to the player, tracked"
                                + " and cleaned up like the other enemies of the run and counted in its cap of living"
                                + " enemies (command 'debug spawn'). Loot: with the server option debugLoot off (the"
                                + " default) they drop no loot and count for no quest; with debugLoot on they give"
                                + " REAL loot and quest progress.",
                        McpSchema.object().req("enemy", McpSchema.pattern("Enemy id, e.g."
                                + " arcadia_dungeon:peaks_squire.", 129, ENEMY))
                                .opt("count", McpSchema.integer("How many (default 1).", 1, 8)),
                        args -> "spawn " + args.get("enemy").getAsString() + " " + McpKit.integer(args, "count", 1)),
                debug("boss_control", "Debug. Acts on the boss of the current run once it is there (teleport to"
                                + " room 'boss' first): replays its intro, forces a later phase, or kills it. Action"
                                + " 'kill' is destructive: it ends the run in victory through the normal path (not"
                                + " undoable). Loot: with the server option debugLoot off (the default) that victory"
                                + " gives no loot, experience, record or quest progress; with debugLoot on it gives"
                                + " the REAL rewards. Command 'debug boss'.",
                        McpSchema.object().req("action", McpSchema.choice("What to do.", "intro", "phase", "kill"))
                                .opt("phase", McpSchema.integer("Phase to force, for action 'phase' (phases only go"
                                        + " forward).", 1, 3)),
                        args -> {
                            String action = args.get("action").getAsString();
                            if (action.equals("phase") != args.has("phase")) {
                                throw fail("'phase' is required with action 'phase', and only with it.");
                            }
                            return "boss " + action + (args.has("phase") ? " " + args.get("phase").getAsInt() : "");
                        }).asDestructive(),
                debug("debug_god", "Debug. God mode for the player during the current run (command 'debug god"
                                + " on|off'): invulnerable to everything but the void, to test a room without dying."
                                + " It ends by itself when the player leaves the run, when the run ends and on"
                                + " disconnection. Marks the run as forced (no loot or progression unless debugLoot"
                                + " is on). Needs the server option debugCommands and the permission"
                                + " arcadia_dungeon.debug.",
                        McpSchema.object().req("on", McpSchema.bool("true to turn it on, false to turn it off.")),
                        args -> "god " + (args.get("on").getAsBoolean() ? "on" : "off")),
                debug("debug_clear", "Debug. Removes the run's enemies without loot or experience, reinforcements"
                                + " included but never the boss (command 'debug clear'): scope 'all' (default) or"
                                + " 'room' (only those in the room where the player stands). Marks the run as forced."
                                + " Needs the server option debugCommands and the permission arcadia_dungeon.debug.",
                        McpSchema.object().opt("scope", McpSchema.choice("Which enemies (default all).", "all", "room")),
                        args -> "clear " + McpKit.string(args, "scope", "all")),
                debug("dungeon_debug_state", "Debug. One JSON line from the game server about the player's run:"
                                + " dungeon, seed, difficulty, act, room, boss phase, living enemies (command 'debug"
                                + " state'). game_state already gives the act without it.",
                        McpSchema.object(), args -> "state"));
    }

    /**
     * La commande part toujours : le serveur de jeu juge l'option et la permission à chaque appel, donc un réglage
     * changé en cours de session vaut aussitôt, avant même que la liste de commandes renvoyée par le serveur arrive. Refus
     * alors que le client ne connaît pas la branche {@code debug} : l'erreur dit quoi activer.
     */
    private static McpTool debug(String name, String description, McpSchema schema, GameTools.Line line) {
        return new McpTool(name, description, schema.build(), false, args -> McpResult.json(GameTools.send(args,
                false, a -> "arcadia_dungeon debug " + line.of(a),
                McpKit.client(DebugTools::listed) ? "" : UNAVAILABLE)));
    }

    /** Vrai si la liste de commandes du joueur (tenue à jour par le serveur) contient la branche {@code debug}. */
    private static boolean listed() {
        LocalPlayer player = mc().player;
        if (player == null || player.connection == null) {
            return false;
        }
        var root = player.connection.getCommands().getRoot().getChild("arcadia_dungeon");
        return root != null && root.getChild("debug") != null;
    }
}
