package com.arcadia.dungeon.client.mcp;

import com.arcadia.dungeon.client.ClientState;
import com.arcadia.dungeon.client.ServerReplies;
import com.arcadia.dungeon.client.model.ModelLibrary;
import com.arcadia.dungeon.core.anim.AnimEvents;
import com.arcadia.dungeon.core.anim.AnimJson;
import com.arcadia.dungeon.core.anim.ClipNames;
import com.arcadia.dungeon.core.mcp.McpResult;
import com.arcadia.dungeon.core.mcp.McpSchema;
import com.arcadia.dungeon.core.mcp.McpTool;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.ModelTemplates;
import com.arcadia.dungeon.entity.enemy.EnemyAttackNames;
import com.arcadia.dungeon.net.AdminState;
import com.arcadia.dungeon.net.ContentAction;
import com.arcadia.dungeon.net.ContentState;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

import static com.arcadia.dungeon.client.mcp.McpKit.client;
import static com.arcadia.dungeon.client.mcp.McpKit.fail;
import static com.arcadia.dungeon.client.mcp.McpKit.mc;
import static com.arcadia.dungeon.client.mcp.McpKit.string;

/**
 * Aide intégrée et configurateur : conventions d'os des gabarits, états attendus par type de contenu, limites ;
 * liste des ennemis et des personnages ; attribution d'un modèle, d'une échelle et d'une boîte de collision. La
 * liste et l'attribution passent par le paquet du menu d'administration ({@link ContentAction}), comme les sections
 * Ennemis et Personnages du hub : le serveur de jeu vérifie la permission, relit et valide la définition.
 */
final class ContentTools {

    private static final String ENTRY = "[a-z0-9_.-]{1,64}(:[a-z0-9_./-]{1,64})?";

    private ContentTools() {}

    static List<McpTool> all() {
        return List.of(
                new McpTool("help", "Reference for working with this server, generated from the running mod:"
                        + " 'overview' (typical workflows, units), 'templates' (bone names of each atelier_new"
                        + " template and the bones the coded animations look for), 'states' (animation states"
                        + " expected per kind of content, and free states), 'events' (clip event white list),"
                        + " 'limits' (every bound enforced), 'play_a_run' (class_choose, lobby, start a real run, debug aids). Default: everything.", McpSchema.object()
                        .opt("topic", McpSchema.choice("Section wanted.", "all", "overview", "templates", "states",
                                "events", "limits", "play_a_run")).build(), true, args -> McpResult.json(help(string(args, "topic",
                        "all")))),
                new McpTool("content_list", "Admin only. Lists the enemies and the characters (NPCs of the central"
                        + " place) as the administration menu shows them: id, where the definition comes from"
                        + " (datapack, world override, set aside), and their look: model ('' = the original one),"
                        + " scale, collision box; for an enemy also attacks: slot, attack id, clip state (attack_<id>) and fallback"
                        + " (attack<slot>). Asks the game server, like opening the Enemies section of the"
                        + " hub.", McpSchema.object().build(), true, args -> McpResult.json(list(request()))),
                new McpTool("content_assign", "Admin only. Gives an enemy or a character a model of the Atelier,"
                        + " and optionally a scale and a collision box, through the administration menu's own"
                        + " packet; the game server validates and its refusal comes back as a tool error. model ''"
                        + " goes back to the original model. scale and the box are accepted only with a custom"
                        + " model. Bounds: scale 0.25 to 4, box width 0.2 to 4, box height 0.2 to 6 (1.5 below is only"
                        + " an example). The box is multiplied by the scale (scale 4 with a 4 x 6 box gives up to"
                        + " 16 x 24 blocks), and a dungeon's boss.scale multiplies the enemy's own scale in a run"
                        + " (scale 3 on a boss of scale 1.8 gives 5.4; the game caps the product at 16)."
                        + " Takes effect for the next enemies spawned; characters in place change at once."
                        + " Example: {kind:'enemy', id:'arcadia_dungeon:sanctum_soldier', model:'my_knight',"
                        + " scale:1.5}.", McpSchema.object()
                        .req("kind", McpSchema.choice("What to dress.", "enemy", "npc"))
                        .req("id", McpSchema.pattern("Id from content_list.", 129, ENTRY))
                        .opt("model", McpSchema.pattern("Model id (built-in or published custom), or '' for the"
                                + " original model.", 48, "[a-z0-9_]{0,48}"))
                        .opt("scale", McpSchema.number("Size factor, 0.25 to 4 (1 = unchanged).", 0.25, 4))
                        .opt("box_width", McpSchema.number("Collision box width in blocks: 0 (the kind's own) or"
                                + " 0.2 to 4.", 0, 4))
                        .opt("box_height", McpSchema.number("Collision box height in blocks: 0 (the kind's own) or"
                                + " 0.2 to 6.", 0, 6)).build(), false, ContentTools::assign));
    }

    // ---------------------------------------------------------------- configurateur

    /** Demande l'état au serveur de jeu et attend sa réponse (les opérateurs seuls en reçoivent une). */
    static ContentState request() {
        return exchange(ContentAction.of(ContentAction.REQUEST));
    }

    /**
     * Un échange à la fois avec le configurateur : deux appels concurrents liraient chacun la réponse de l'autre
     * (l'état reçu ne porte pas de numéro de demande).
     */
    static final Object EXCHANGES = new Object();

    static ContentState exchange(ContentAction action) {
        synchronized (EXCHANGES) {
            return exchangeAlone(action);
        }
    }

    private static ContentState exchangeAlone(ContentAction action) {
        long mark = ServerReplies.mark();
        ContentState before = client(() -> {
            if (mc().player == null || mc().player.connection == null) {
                throw fail("The player is not in a world.");
            }
            ContentState known = ClientState.INSTANCE.content();
            PacketDistributor.sendToServer(action);
            return known;
        });
        if (!McpKit.await(4000, mark, () -> ClientState.INSTANCE.content() != before)) {
            throw fail("The game server did not answer: the player lacks the admin permission, or the request was"
                    + " rate limited (retry in a second).");
        }
        return client(() -> ClientState.INSTANCE.content());
    }

    private static JsonObject list(ContentState state) {
        JsonObject out = new JsonObject();
        out.add("enemies", entries(state.enemies(), true));
        out.add("npcs", entries(state.npcs(), false));
        // Le registre des modèles n'est lu que sur le thread client (cet outil répond depuis un thread HTTP).
        out.add("custom_models", McpKit.array(client(() -> List.copyOf(ModelLibrary.customIds()))));
        return out;
    }

    private static JsonArray entries(List<ContentState.Entry> entries, boolean enemy) {
        JsonArray out = new JsonArray();
        for (ContentState.Entry entry : entries) {
            JsonObject e = new JsonObject();
            e.addProperty("id", entry.id());
            e.addProperty("source", entry.source() == ContentState.OVERRIDDEN ? "world"
                    : entry.source() == ContentState.SET_ASIDE ? "set_aside" : "datapack");
            JsonObject json = parse(entry);
            e.addProperty("model", json != null && json.has("model") ? json.get("model").getAsString() : "");
            for (String key : new String[] {"scale", "box_width", "box_height"}) {
                if (json != null && json.has(key) && json.get(key).isJsonPrimitive()) {
                    e.add(key, json.get(key));
                }
            }
            if (enemy) {
                e.add("attacks", attackTable(entry.id().substring(entry.id().indexOf(':') + 1)));
            }
            out.add(e);
        }
        return out;
    }

    /**
     * Table « rang → attaque → état de clip » d'un type d'ennemi (identifiant sans espace de noms) : l'état nommé
     * {@code attack_<attaque>} est joué en premier, l'état numéroté {@code attack<rang>} sert de repli.
     */
    private static JsonArray attackTable(String type) {
        JsonArray out = new JsonArray();
        for (ClipNames.Row row : ClipNames.table(EnemyAttackNames.of(type))) {
            JsonObject a = new JsonObject();
            a.addProperty("slot", row.slot());
            a.addProperty("attack", row.attack());
            a.addProperty("state", row.state());
            a.addProperty("fallback_state", row.fallback());
            out.add(a);
        }
        return out;
    }

    static JsonObject parse(ContentState.Entry entry) {
        try {
            JsonElement root = JsonParser.parseString(entry.json());
            return root.isJsonObject() ? root.getAsJsonObject() : null;
        } catch (JsonParseException e) {
            return null;
        }
    }

    /** Lecture puis écriture d'une entrée, d'un seul tenant pour les appels de ce serveur de pilotage. */
    private static McpResult assign(JsonObject args) {
        synchronized (EXCHANGES) {
            return assignAlone(args);
        }
    }

    private static McpResult assignAlone(JsonObject args) {
        boolean enemy = args.get("kind").getAsString().equals("enemy");
        String id = args.get("id").getAsString();
        if (!args.has("model") && !args.has("scale") && !args.has("box_width") && !args.has("box_height")) {
            throw fail("Give at least one of model, scale, box_width, box_height.");
        }
        ContentState state = request();
        ContentState.Entry found = null;
        for (ContentState.Entry entry : enemy ? state.enemies() : state.npcs()) {
            if (entry.id().equals(id)) {
                found = entry;
            }
        }
        JsonObject json = found == null ? null : parse(found);
        if (json == null) {
            throw fail("Unknown " + (enemy ? "enemy" : "character") + " '" + id + "'. Call content_list.");
        }
        if (args.has("model")) {
            json.addProperty("model", args.get("model").getAsString());
        }
        for (String key : new String[] {"scale", "box_width", "box_height"}) {
            if (args.has(key)) {
                json.add(key, args.get(key));
            }
        }
        String text = json.toString();
        if (text.length() > ContentAction.MAX_JSON) {
            throw fail("The definition is too long for the administration packet (" + text.length() + " characters).");
        }
        // Le serveur limite la fréquence des actions d'administration : on laisse passer la demande d'état.
        McpKit.pause(300);
        ContentState after = exchange(new ContentAction(enemy ? ContentAction.SAVE_ENEMY : ContentAction.SAVE_NPC, id,
                text));
        // L'état reçu ne porte pas de numéro de demande : une poussée due à un autre admin peut arriver avant la
        // réponse. Si l'entrée ne porte pas ce qui vient d'être envoyé, on attend l'état suivant (la vraie réponse).
        if (!carries(after, enemy, id, args)) {
            ContentState seen = after;
            if (McpKit.await(2000, () -> ClientState.INSTANCE.content() != seen)) {
                after = client(() -> ClientState.INSTANCE.content());
            }
        }
        if (after.answer() != AdminState.SAVED && after.answer() != AdminState.APPLIED) {
            throw fail("The game server refused: " + (after.message().isEmpty() ? "answer " + after.answer()
                    + (after.answer() == AdminState.LIMITED ? " (rate limited, retry in a second)" : "")
                    : after.message()));
        }
        JsonObject out = new JsonObject();
        out.addProperty("saved", id);
        for (JsonElement entry : entries(enemy ? after.enemies() : after.npcs(), enemy)) {
            if (entry.getAsJsonObject().get("id").getAsString().equals(id)) {
                out.add("entry", entry);
            }
        }
        // Os requis par les animations codées de ce type que le modèle porté n'a pas (os vides, immobiles).
        if (enemy) {
            String host = id.substring(id.indexOf(':') + 1);
            String model = modelOf(after, id);
            out.add("missing_bones", McpKit.array(model.isEmpty() ? List.<String>of() : client(() -> {
                com.arcadia.dungeon.core.model.ModelDefinition def = ModelLibrary.definition(model);
                return def == null ? List.<String>of() : List.copyOf(ModelLibrary.missingBones(host, def));
            })));
        }
        return McpResult.json(out);
    }

    /** Modèle porté par l'ennemi {@code id} dans l'état reçu, vide sinon. */
    private static String modelOf(ContentState state, String id) {
        for (ContentState.Entry entry : state.enemies()) {
            if (entry.id().equals(id)) {
                JsonObject json = parse(entry);
                return json != null && json.has("model") ? json.get("model").getAsString() : "";
            }
        }
        return "";
    }

    /**
     * Vrai si l'entrée {@code id} de l'état porte les valeurs demandées. Une valeur neutre ('' pour le modèle, 0 pour
     * une boîte, 1 pour l'échelle) vaut aussi quand le serveur de jeu a retiré la propriété.
     */
    private static boolean carries(ContentState state, boolean enemy, String id, JsonObject args) {
        for (ContentState.Entry entry : enemy ? state.enemies() : state.npcs()) {
            if (!entry.id().equals(id)) {
                continue;
            }
            JsonObject json = parse(entry);
            if (json == null) {
                return false;
            }
            if (args.has("model")) {
                String wanted = args.get("model").getAsString();
                String got = json.has("model") && json.get("model").isJsonPrimitive()
                        ? json.get("model").getAsString() : "";
                if (!wanted.equals(got)) {
                    return false;
                }
            }
            for (String key : new String[] {"scale", "box_width", "box_height"}) {
                if (args.has(key)) {
                    double wanted = args.get(key).getAsDouble();
                    double neutral = key.equals("scale") ? 1 : 0;
                    boolean set = json.has(key) && json.get(key).isJsonPrimitive()
                            && json.get(key).getAsJsonPrimitive().isNumber();
                    double got = set ? json.get(key).getAsDouble() : neutral;
                    if (Math.abs(wanted - got) > 1e-4 && !(wanted == 0 && got == neutral)) {
                        return false;
                    }
                }
            }
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- aide

    private static JsonObject help(String topic) {
        JsonObject out = new JsonObject();
        boolean all = topic.equals("all");
        if (all || topic.equals("overview") || topic.equals("play_a_run")) {
            JsonObject run = new JsonObject();
            run.addProperty("start", "class_choose {id} -> dungeon_lobby_create {dungeon, seed?} ->"
                    + " dungeon_lobby_start: this is a real run (lives, rooms, boss, loot). dungeon_generate only"
                    + " puts a bare dungeon around the player (admin test): no run, no enemies, no boss, no loot.");
            run.addProperty("inspect", "game_state (run, act, lives), dungeon_debug_state (room, boss phase, living"
                    + " enemies), screenshot; world_time {time:'noon'} for light; player_look_at {entity|x,y,z}"
                    + " to aim before model_play_at or atelier_action_try.");
            run.addProperty("debug", "With the server option debugCommands and the permission arcadia_dungeon.debug:"
                    + " dungeon_teleport_room {room, safe:true} (clears the enemies and gives 10 s of invulnerability),"
                    + " debug_god {on} for the whole run, debug_clear {scope} to remove the enemies (not the boss) without"
                    + " loot. Any of them marks the run as forced: no loot, experience, record or quest progress"
                    + " (unless debugLoot is on).");
            out.add("play_a_run", run);
        }
        if (all || topic.equals("overview")) {
            JsonObject o = new JsonObject();
            o.addProperty("units", "Model pixels: 16 per block, y up for geometry (from, pivot), the model stands on y = 0 around x = z = 0."
                    + " Texture pixels from the top-left corner. Time in ticks, 20 per second. Angles in degrees (any angle is brought back into -180..180)."
                    + " Animation keys use the game's bone frame: ty positive = DOWN. Colours #RRGGBB.");
            o.addProperty("create_model", "atelier_open {} -> atelier_new {id, template} -> atelier_tree ->"
                    + " atelier_add_bone / atelier_add_cube / atelier_edit -> atelier_paint -> atelier_view_sheet"
                    + " to look -> atelier_publish. Every change is one undo step (atelier_undo).");
            o.addProperty("animate", "atelier_clip {state} -> atelier_key {op:'set', bone, channel, tick, value}"
                    + " -> atelier_key_curve for easing -> atelier_filmstrip to judge -> atelier_publish"
                    + " {target:'clip'}. A state without a published clip plays the coded animation.");
            o.addProperty("rig_and_poses", "atelier_ik {op:'list'} shows the IK chains (declare more with op"
                    + " 'declare') -> atelier_ik {op:'target'} poses a limb by its tip -> atelier_bake {source:'ik'}"
                    + " plants it over a range of ticks, {source:'code'} turns the coded animation into keys ->"
                    + " atelier_pose_library saves and reapplies whole poses.");
            o.addProperty("import", "atelier_import takes up to 250 000 characters; longer files (up to "
                    + AtelierImportTools.MAX_UPLOAD + ") go through atelier_import_chunk begin/append/commit."
                    + " atelier_texture_import replaces the texture with a PNG (base64).");
            o.addProperty("use_in_game", "content_assign gives a published model to an enemy or a character;"
                    + " model_spawn {id, state} shows a harmless dummy, model_play changes its state.");
            o.addProperty("errors", "A refusal by the game server (permission, validation, unknown id) is a tool"
                    + " error whose text is the server's reason. Command tools return result {ok, code, args,"
                    + " text}: rely on 'code' (a stable key), not on the sentence; a refused command ends its"
                    + " error with that result. Admin tools need the admin permission, judged by the game"
                    + " server (permission node, not only operators); debug tools need the server option"
                    + " debugCommands and the permission arcadia_dungeon.debug. Debug kills and debug spawns give"
                    + " no loot or progression unless the server option debugLoot is on.");
            out.add("overview", o);
        }
        if (all || topic.equals("templates")) {
            JsonObject templates = new JsonObject();
            for (ModelTemplates.Kind kind : ModelTemplates.Kind.values()) {
                int side = Math.max(64, kind.minTexture());
                JsonObject t = new JsonObject();
                JsonArray bones = new JsonArray();
                ModelTemplates.create(kind, side, side).bones().forEach(bone -> {
                    JsonObject b = new JsonObject();
                    b.addProperty("name", bone.name());
                    b.addProperty("parent", bone.parent());
                    b.add("pivot", McpKit.array(bone.pivot()));
                    bones.add(b);
                });
                t.add("bones", bones);
                t.addProperty("min_texture", kind.minTexture());
                templates.add(kind.name().toLowerCase(java.util.Locale.ROOT), t);
            }
            out.add("templates", templates);
            JsonObject required = new JsonObject();
            // Lu sur le thread client : le registre des modèles change pendant le jeu.
            // Tous les ennemis (et non deux hôtes types) : le régent, par exemple, vise aussi gear, plates et core.
            for (String host : client(com.arcadia.dungeon.client.model.ModelHosts::allEnemies)) {
                List<String> bones = client(() -> List.copyOf(ModelLibrary.requiredBones(host)));
                if (!bones.isEmpty()) {
                    required.add(host, McpKit.array(bones));
                }
            }
            out.add("bones_required_by_coded_animations", required);
            out.addProperty("bone_conventions", "Coded animations and inverse kinematics find bones by name. A"
                    + " custom model worn by an enemy plays the coded animations of that enemy; a required bone it"
                    + " lacks becomes an empty bone attached to its template parent, so only that point stays still"
                    + " (logged once as models event=missing_bones). content_assign answers missing_bones. Left/right"
                    + " pairs end in _l / _r: symmetry, mirrored poses and IK rely on it. Keep 'root' as the only"
                    + " root bone. atelier_publish lists the missing bones of a built-in model id.");
        }
        if (all || topic.equals("states")) {
            JsonObject states = new JsonObject();
            states.addProperty("enemy", "idle, walk, attack1..attackN or attack_<attack id> (one per attack of the enemy),"
                    + " death, hurt");
            states.addProperty("enemy_attacks", "An attack plays the state attack_<attack id> (for example attack_slam)"
                    + " when it has a clip, else attack<slot> (slot = rank of the attack, from 1). The slot -> attack"
                    + " -> state table of each enemy is in attack_states (and in content_list, per enemy).");
            JsonObject attackStates = new JsonObject();
            for (String host : client(com.arcadia.dungeon.client.model.ModelHosts::allEnemies)) {
                JsonArray rows = attackTable(host);
                if (!rows.isEmpty()) {
                    attackStates.add(host, rows);
                }
            }
            states.add("attack_states", attackStates);
            states.addProperty("character (npc)", "idle, walk, talk, death");
            states.addProperty("familiar (hunter_familiar)", "idle, bite, pounce, recall, walk, death");
            states.addProperty("turret (engineer_turret)", "idle, deploy, fold, shoot, walk, death");
            states.addProperty("trap (trap_*)", "idle, warn, trigger, off");
            states.addProperty("chest (chest_*)", "idle, open");
            states.addProperty("custom model", "the states of the soldier that wears it in the preview, plus free"
                    + " states");
            states.addProperty("free states", "Any name [a-z0-9_]{1,32} created with atelier_state; played by the"
                    + " preview, model_spawn <id> <state> and model_play. At most " + AnimJson.MAX_STATES
                    + " states per model.");
            states.addProperty("exact list", "atelier_clips returns the states of the open model.");
            out.add("states", states);
        }
        if (all || topic.equals("events")) {
            JsonObject events = new JsonObject();
            events.addProperty("sound", "ids of the namespace " + AnimEvents.SOUND_SPACE + " only (atelier_event"
                    + " op 'list' returns them); the same sound is not replayed within " + AnimEvents.SOUND_GAP
                    + " ticks");
            events.add("fx", McpKit.array(com.arcadia.dungeon.client.fx.FxBinds.clipFxIds()));
            events.add("shake", McpKit.array(AnimEvents.SHAKE_IDS));
            events.addProperty("max_per_clip", AnimJson.MAX_EVENTS);
            out.add("events", events);
        }
        if (all || topic.equals("limits")) {
            JsonObject limits = new JsonObject();
            limits.addProperty("bones", ModelLimits.MAX_BONES);
            limits.addProperty("cubes", ModelLimits.MAX_CUBES);
            limits.addProperty("coordinate_abs_max", ModelLimits.MAX_COORD);
            limits.addProperty("texture_side", ModelLimits.MIN_TEXTURE + " to " + ModelLimits.MAX_TEXTURE
                    + ", power of two");
            limits.addProperty("name_pattern", "[a-z0-9_], bones and cubes up to " + ModelLimits.MAX_NAME
                    + " characters, custom model ids up to " + ModelLimits.MAX_CUSTOM_ID);
            limits.addProperty("custom_models_per_world", ModelLimits.MAX_CUSTOM);
            limits.addProperty("model_json_bytes", ModelLimits.MAX_JSON_BYTES);
            limits.addProperty("texture_png_bytes", ModelLimits.MAX_PNG_BYTES);
            limits.addProperty("clip_length_ticks", AnimJson.MAX_LENGTH);
            limits.addProperty("clip_keys", AnimJson.MAX_KEYS);
            limits.addProperty("clip_layers", AnimJson.MAX_LAYERS);
            limits.addProperty("clip_json_bytes", AnimJson.MAX_JSON_BYTES);
            limits.addProperty("states_per_model", AnimJson.MAX_STATES);
            limits.addProperty("request_body_bytes", 256 * 1024);
            limits.addProperty("import_characters_per_call", 250_000);
            limits.addProperty("import_characters_per_upload", AtelierImportTools.MAX_UPLOAD);
            limits.addProperty("upload_chunk_characters", AtelierImportTools.MAX_CHUNK);
            limits.addProperty("texture_import_base64_per_call", AtelierImportTools.MAX_PNG_BASE64);
            limits.addProperty("ik_chains_per_model", com.arcadia.dungeon.core.anim.IkRig.MAX_CHAINS);
            limits.addProperty("poses_per_model", 200);
            limits.addProperty("requests_per_second", 30);
            limits.addProperty("failed_authentications_per_second", 2);
            limits.addProperty("tool_call_timeout_seconds", 10);
            out.add("limits", limits);
        }
        return out;
    }
}
