package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.anim.ClipLibrary;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;

/**
 * Ennemis génériques ({@code dungeon_custom_enemy}) par le pilotage : liste, lecture, création, retouche, suppression,
 * essai et choix du boss d'un donjon. Tout passe par le paquet du menu d'administration ({@link ContentAction}) : mêmes
 * droits (administration et nœud {@code enemies.edit}), même fréquence, même validation par le serveur de jeu.
 */
final class EnemyTools {

    private static final String ID = "[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,64}";

    private EnemyTools() {}

    static List<McpTool> all() {
        return List.of(
                new McpTool("enemy_list", "Admin only. Lists the generic enemies (data-defined, key 'custom:<id>'):"
                        + " id, source (datapack, world, created, set_aside), name, model, boss or not, attacks with"
                        + " slot, action and clip state, and the clip states published for the model.",
                        McpSchema.object().build(), true, args -> McpResult.json(list())),
                new McpTool("enemy_get", "Admin only. Full definition of a generic enemy, in the"
                        + " dungeon_custom_enemy format.", McpSchema.object()
                        .req("id", McpSchema.pattern("Enemy id (namespace:path).", 129, ID)).build(), true,
                        args -> McpResult.json(get(args.get("id").getAsString()))),
                new McpTool("enemy_create", "Admin only, needs arcadia_dungeon.enemies.edit. Creates (or replaces) a"
                        + " generic enemy from a whole dungeon_custom_enemy JSON (8192 characters at most). The game"
                        + " server validates bounds, model and actions; its refusal comes back as a tool error. Use it"
                        + " in a dungeon as 'custom:<id>'.", McpSchema.object()
                        .req("id", McpSchema.pattern("New enemy id (namespace:path).", 129, ID))
                        .req("json", McpSchema.string("Definition, JSON object as text.", ContentAction.MAX_CUSTOM_JSON))
                        .build(), false, args -> save(args.get("id").getAsString(), object(args, "json"))),
                new McpTool("enemy_edit", "Admin only, needs arcadia_dungeon.enemies.edit. Changes a generic enemy:"
                        + " the top-level fields of 'patch' replace the current ones (give 'attacks' or 'boss'"
                        + " whole).", McpSchema.object()
                        .req("id", McpSchema.pattern("Enemy id.", 129, ID))
                        .req("patch", McpSchema.string("JSON object as text.", ContentAction.MAX_CUSTOM_JSON))
                        .build(), false, EnemyTools::edit),
                new McpTool("enemy_delete", "Admin only, needs arcadia_dungeon.enemies.edit. Removes the world's"
                        + " version of a generic enemy (the datapack's one comes back if any). Undoable from the"
                        + " history.", McpSchema.object()
                        .req("id", McpSchema.pattern("Enemy id.", 129, ID)).build(), false, true,
                        args -> act(new ContentAction(ContentAction.DELETE_CUSTOM, args.get("id").getAsString(), ""),
                                "deleted")),
                new McpTool("enemy_test", "Admin only, needs arcadia_dungeon.enemies.edit. Spawns the generic enemy"
                        + " 4 blocks in front of the player, facing them, as a test enemy (removed by itself after a"
                        + " while, never in a run). Use debug_god first to stay alive.", McpSchema.object()
                        .req("id", McpSchema.pattern("Enemy id.", 129, ID)).build(), false,
                        args -> act(new ContentAction(ContentAction.TEST_CUSTOM, args.get("id").getAsString(), ""),
                                "spawned")),
                new McpTool("dungeon_set_boss", "Admin only. Sets the boss entity of a dungeon: a mod enemy id or"
                        + " 'custom:<id>' for a generic enemy. Takes effect for the next runs.", McpSchema.object()
                        .req("dungeon", McpSchema.pattern("Dungeon id.", 129, ID))
                        .req("enemy", McpSchema.pattern("Enemy key.", 136, "(custom:)?" + ID)).build(), false,
                        EnemyTools::setBoss));
    }

    // ---------------------------------------------------------------- lecture

    private static JsonObject list() {
        ContentState state = ContentTools.request();
        JsonArray out = new JsonArray();
        for (ContentState.Entry entry : state.customs()) {
            JsonObject json = ContentTools.parse(entry);
            JsonObject e = new JsonObject();
            e.addProperty("id", entry.id());
            e.addProperty("key", "custom:" + entry.id());
            e.addProperty("source", source(entry.source()));
            if (json == null) {
                out.add(e);
                continue;
            }
            String model = text(json, "model");
            e.addProperty("name", text(json, "name"));
            e.addProperty("model", model);
            e.addProperty("boss", json.has("boss"));
            JsonArray attacks = new JsonArray();
            if (json.has("attacks") && json.get("attacks").isJsonArray()) {
                int slot = 0;
                for (JsonElement element : json.getAsJsonArray("attacks")) {
                    if (!element.isJsonObject()) {
                        continue;
                    }
                    JsonObject attack = element.getAsJsonObject();
                    JsonObject a = new JsonObject();
                    String id = text(attack, "id");
                    a.addProperty("slot", ++slot);
                    a.addProperty("attack", id);
                    a.addProperty("action", text(attack, "action"));
                    a.addProperty("clip", attack.has("clip") ? text(attack, "clip") : "attack_" + id);
                    a.addProperty("hook", "enemy:custom:" + entry.id() + "@" + id);
                    attacks.add(a);
                }
            }
            e.add("attacks", attacks);
            e.add("clips", McpKit.array(client(() -> List.copyOf(new TreeSet<>(ClipLibrary.states(model))))));
            out.add(e);
        }
        JsonObject result = new JsonObject();
        result.add("enemies", out);
        return result;
    }

    private static JsonObject get(String id) {
        ContentState.Entry entry = find(ContentTools.request().customs(), id);
        JsonObject json = entry == null ? null : ContentTools.parse(entry);
        if (json == null) {
            throw fail("Unknown generic enemy '" + id + "'. Call enemy_list.");
        }
        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("source", source(entry.source()));
        out.add("definition", json);
        return out;
    }

    // ---------------------------------------------------------------- écriture

    private static McpResult save(String id, JsonObject json) {
        String text = json.toString();
        if (text.length() > ContentAction.MAX_CUSTOM_JSON) {
            throw fail("The definition is too long (" + text.length() + " characters, "
                    + ContentAction.MAX_CUSTOM_JSON + " at most).");
        }
        return act(new ContentAction(ContentAction.SAVE_CUSTOM, id, text), "saved");
    }

    private static McpResult edit(JsonObject args) {
        synchronized (ContentTools.EXCHANGES) {
            String id = args.get("id").getAsString();
            JsonObject patch = object(args, "patch");
            JsonObject json = get(id).getAsJsonObject("definition");
            for (Map.Entry<String, JsonElement> field : patch.entrySet()) {
                json.add(field.getKey(), field.getValue());
            }
            // Le serveur limite la fréquence des actions d'administration : on laisse passer la demande d'état.
            McpKit.pause(300);
            return save(id, json);
        }
    }

    private static McpResult setBoss(JsonObject args) {
        synchronized (ContentTools.EXCHANGES) {
            String dungeon = args.get("dungeon").getAsString();
            ContentState.Entry entry = find(ContentTools.request().dungeons(), dungeon);
            JsonObject json = entry == null ? null : ContentTools.parse(entry);
            if (json == null || !json.has("boss") || !json.get("boss").isJsonObject()) {
                throw fail("Unknown dungeon '" + dungeon + "' (or it has no boss).");
            }
            json.getAsJsonObject("boss").addProperty("entity", args.get("enemy").getAsString());
            String text = json.toString();
            if (text.length() > ContentAction.MAX_JSON) {
                throw fail("The dungeon definition is too long for the administration packet.");
            }
            McpKit.pause(300);
            return act(new ContentAction(ContentAction.SAVE_DUNGEON, dungeon, text), "saved");
        }
    }

    /** Envoie l'action et lit la réponse ; un refus du serveur de jeu devient une erreur de l'outil. */
    private static McpResult act(ContentAction action, String done) {
        ContentState after = ContentTools.exchange(action);
        if (after.answer() != AdminState.SAVED && after.answer() != AdminState.APPLIED) {
            throw fail("The game server refused: " + (after.message().isEmpty() ? "answer " + after.answer()
                    + (after.answer() == AdminState.LIMITED ? " (rate limited, retry in a second)" : "")
                    : after.message()));
        }
        JsonObject out = new JsonObject();
        out.addProperty(done, action.id());
        return McpResult.json(out);
    }

    // ---------------------------------------------------------------- outils

    private static JsonObject object(JsonObject args, String key) {
        try {
            JsonElement root = JsonParser.parseString(args.get(key).getAsString());
            if (!root.isJsonObject()) {
                throw fail("'" + key + "' must be a JSON object.");
            }
            return root.getAsJsonObject();
        } catch (JsonParseException e) {
            throw fail("'" + key + "' is not valid JSON: " + e.getMessage());
        }
    }

    private static ContentState.Entry find(List<ContentState.Entry> entries, String id) {
        for (ContentState.Entry entry : entries) {
            if (entry.id().equals(id)) {
                return entry;
            }
        }
        return null;
    }

    private static String source(int source) {
        return switch (source) {
            case ContentState.OVERRIDDEN -> "world";
            case ContentState.CREATED -> "created";
            case ContentState.SET_ASIDE -> "set_aside";
            default -> "datapack";
        };
    }

    private static String text(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : "";
    }
}
