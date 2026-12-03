package com.arcadia.dungeon.selftest;

import com.arcadia.dungeon.client.atelier.AtelierClient;
import com.arcadia.dungeon.client.atelier.AtelierDoc;
import com.arcadia.dungeon.client.atelier.AtelierScreen;
import com.arcadia.dungeon.client.fx.FxConfig;
import com.arcadia.dungeon.client.mcp.McpClient;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

import static com.arcadia.dungeon.selftest.McpScenarioDebug.*;

/**
 * Serveur de pilotage MCP (docs/MCP.md), {@code -Pselftest=mcp} : éteint par défaut ; une fois allumé, un client
 * HTTP du test (sur son propre thread, comme un assistant) parle le protocole, se voit refuser sans jeton, puis
 * crée un modèle dans l'Atelier, y ajoute deux cubes, peint, pose une clé et prend une capture ; le résultat est
 * vérifié dans l'éditeur. Puis le débogage du donjon : outils refusés tant que l'option du serveur est éteinte, partie
 * des Cimes lancée, acte lu dans {@code game_state}, téléportation dans une salle, ennemis apparus, phase puis mort
 * du boss. Enfin le jeton : le même d'une activation à l'autre, remplacé sur demande seulement. Les appels attendent
 * le thread client : ils ne partent jamais de ce thread.
 */
final class McpScenario {

    static final String ID = "sf_mcp";
    static final int PORT_DEFAULT = 24484;
    static final HttpClient HTTP = HttpClient.newHttpClient();
    /** Résultat de chaque suite d'appels : vide si tout va bien, sinon ce qui cloche ; absent tant qu'elle tourne. */
    static final Map<String, String> DONE = new ConcurrentHashMap<>();
    static volatile String state = "";
    static volatile int toolCount;
    static volatile int shotW, shotH, shotBytes;
    static volatile String firstToken = "";
    static volatile String act = "";
    static volatile int enemies;
    static volatile net.minecraft.world.Difficulty difficulty;
    /** Outils appelés par le scénario : comparés à tools/list, aucun ne doit manquer. */
    static final Map<String, String> CALLED = new ConcurrentHashMap<>();
    /** Suite d'appels en cours (une seule à la fois) : l'étape notée pour chaque outil. */
    static volatile String step = "";

    private McpScenario() {}

    static AtelierScreen screen() {
        return Scenarios.mc().screen instanceof AtelierScreen s ? s : null;
    }

    // ---------------------------------------------------------------- client HTTP du test

    static HttpResponse<String> post(String body, String authorization, String origin) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + McpClient.port() + "/mcp"))
                .header("Content-Type", "application/json").header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        if (origin != null) {
            request.header("Origin", origin);
        }
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    static String token() throws Exception {
        return Files.readString(McpClient.tokenFile()).trim();
    }

    static JsonObject rpc(String method, JsonObject params) throws Exception {
        JsonObject message = new JsonObject();
        message.addProperty("jsonrpc", "2.0");
        message.addProperty("id", 1);
        message.addProperty("method", method);
        if (params != null) {
            message.add("params", params);
        }
        HttpResponse<String> response = post(message.toString(), "Bearer " + token(), null);
        if (response.statusCode() != 200) {
            throw new IllegalStateException(method + " : HTTP " + response.statusCode() + " " + response.body());
        }
        JsonObject reply = JsonParser.parseString(response.body()).getAsJsonObject();
        if (reply.has("error")) {
            throw new IllegalStateException(method + " : " + reply.get("error"));
        }
        return reply.getAsJsonObject("result");
    }

    /** Appelle un outil ; échec si l'outil rend une erreur. Rend le contenu de la réponse. */
    static JsonArray call(String tool, String arguments) throws Exception {
        CALLED.putIfAbsent(tool, step);
        JsonObject params = new JsonObject();
        params.addProperty("name", tool);
        params.add("arguments", JsonParser.parseString(arguments));
        JsonObject result = rpc("tools/call", params);
        if (result.get("isError").getAsBoolean()) {
            throw new IllegalStateException(tool + " " + arguments + " : " + result.get("content"));
        }
        return result.getAsJsonArray("content");
    }

    static JsonObject json(JsonArray content) {
        for (JsonElement item : content) {
            if (item.getAsJsonObject().get("type").getAsString().equals("text")) {
                return JsonParser.parseString(item.getAsJsonObject().get("text").getAsString()).getAsJsonObject();
            }
        }
        throw new IllegalStateException("pas de texte dans " + content);
    }

    /** Texte de l'erreur rendue par un outil, ou {@code null} s'il a réussi. */
    static String error(String tool, String arguments) throws Exception {
        CALLED.putIfAbsent(tool, step);
        JsonObject params = new JsonObject();
        params.addProperty("name", tool);
        params.add("arguments", JsonParser.parseString(arguments));
        JsonObject result = rpc("tools/call", params);
        return result.get("isError").getAsBoolean() ? result.get("content").toString() : null;
    }

    /** Ligne JSON rendue par la commande {@code debug state} (outil {@code dungeon_debug_state}). */
    static JsonObject debugState() throws Exception {
        JsonObject reply = json(call("dungeon_debug_state", "{}"));
        for (JsonElement message : reply.getAsJsonArray("messages")) {
            String text = message.getAsString();
            if (text.startsWith("{")) {
                return JsonParser.parseString(text).getAsJsonObject();
            }
        }
        throw new IllegalStateException("pas d'état dans " + reply);
    }

    static JsonObject runState() throws Exception {
        return json(call("game_state", "{}")).getAsJsonObject("dungeon_run");
    }

    static boolean debugVisible() {
        var player = Scenarios.mc().player;
        var root = player == null ? null : player.connection.getCommands().getRoot().getChild("arcadia_dungeon");
        return root != null && root.getChild("debug") != null;
    }

    /** Option serveur de débogage (allumée ou éteinte), puis commandes renvoyées au joueur. */
    static void debugOption(boolean on) {
        Scenarios.server(server -> {
            com.arcadia.dungeon.server.ServerSettings.testDebugCommands(on);
            server.getPlayerList().getPlayers().forEach(server.getCommands()::sendCommands);
            return null;
        });
    }

    static void async(Scenario s, String name, Callable<String> work) {
        async(s, name, 600, work);
    }

    /** Lance une suite d'appels sur un thread à part, attend sa fin, puis en fait un contrôle. */
    static void async(Scenario s, String name, int timeoutTicks, Callable<String> work) {
        s.act(name + " (appels lancés)", () -> {
            DONE.remove(name);
            Thread thread = new Thread(() -> {
                step = name;
                String problem;
                try {
                    problem = work.call();
                } catch (Exception e) {
                    problem = e.toString();
                }
                DONE.put(name, problem == null ? "" : problem);
            }, "selftest mcp");
            thread.setDaemon(true);
            thread.start();
        }).until(name + " (réponses reçues)", timeoutTicks, () -> DONE.containsKey(name))
                .check(name, () -> DONE.get(name).isEmpty() ? null : DONE.get(name));
    }

    // ---------------------------------------------------------------- scénario

    static Scenario build() {
        Scenario s = new Scenario("mcp");
        s.expect("serveur éteint par défaut", () -> !FxConfig.mcpEnabled() && !McpClient.running(),
                () -> "option=" + FxConfig.mcpEnabled() + " actif=" + McpClient.running());
        async(s, "éteint : rien n'écoute sur le port", () -> {
            try {
                HTTP.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + PORT_DEFAULT + "/mcp"))
                        .POST(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.ofString());
                return "une réponse est arrivée alors que le serveur est éteint";
            } catch (ConnectException e) {
                return null;
            }
        });
        s.act("restes d'un essai précédent retirés, option allumée", () -> {
            CALLED.clear();
            Scenarios.mc().setScreen(null);
            AtelierClient.dropDraft(ID);
            AtelierClient.dropDraft(McpToolsScenario.COPY);
            McpToolsScenario.wipeClips();
            McpToolsScenario.undress();
            Scenarios.cmd("arcadia_dungeon model reset " + ID);
            AtelierScreen.resetPrefs();
            AtelierScreen.scalePref(1);
            FxConfig.setMcpEnabled(true);
        }).until("serveur actif", 100, McpClient::running)
                .check("jeton écrit dans le dossier de config, 64 caractères", () -> {
                    try {
                        String token = token();
                        firstToken = token;
                        return token.matches("[0-9a-f]{64}") ? null : "jeton inattendu (" + token.length() + " car.)";
                    } catch (Exception e) {
                        return e.toString();
                    }
                }).waitTicks(10).shot("pastille en jeu");
        async(s, "refus : sans jeton 401, mauvais jeton 401, Origin externe 403, trop gros 413", () -> {
            String list = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}";
            int none = post(list, null, null).statusCode();
            int wrong = post(list, "Bearer " + "0".repeat(64), null).statusCode();
            int origin = post(list, "Bearer " + token(), "https://example.com").statusCode();
            int big = post("{\"pad\":\"" + "x".repeat(300_000) + "\"}", "Bearer " + token(), null).statusCode();
            return none == 401 && wrong == 401 && origin == 403 && big == 413 ? null
                    : "codes " + none + " " + wrong + " " + origin + " " + big;
        });
        async(s, "initialize puis tools/list", () -> {
            JsonObject params = new JsonObject();
            params.addProperty("protocolVersion", "2025-06-18");
            params.add("capabilities", new JsonObject());
            JsonObject init = rpc("initialize", params);
            if (!init.get("protocolVersion").getAsString().equals("2025-06-18")
                    || !init.getAsJsonObject("capabilities").has("tools")) {
                return "initialize : " + init;
            }
            JsonArray tools = rpc("tools/list", null).getAsJsonArray("tools");
            toolCount = tools.size();
            List<String> names = new ArrayList<>();
            tools.forEach(t -> names.add(t.getAsJsonObject().get("name").getAsString()));
            for (String wanted : List.of("game_state", "screenshot", "atelier_new", "atelier_add_cube",
                    "atelier_paint", "atelier_key", "atelier_publish", "model_spawn", "model_play_at",
                    "model_detach", "content_export", "dungeon_generate",
                    "dungeon_teleport_room", "dungeon_spawn_enemy", "boss_control", "dungeon_debug_state")) {
                if (!names.contains(wanted)) {
                    return "outil absent : " + wanted;
                }
            }
            for (String forbidden : List.of("run_command", "execute", "eval", "read_file", "write_file")) {
                if (names.contains(forbidden)) {
                    return "outil interdit : " + forbidden;
                }
            }
            return null;
        });
        async(s, "outil inconnu et arguments hors schéma refusés", () -> {
            JsonObject params = new JsonObject();
            params.addProperty("name", "run_command");
            params.add("arguments", new JsonObject());
            try {
                rpc("tools/call", params);
                return "run_command accepté";
            } catch (IllegalStateException expected) {
                // attendu
            }
            params.addProperty("name", "model_spawn");
            params.add("arguments", JsonParser.parseString("{\"id\":\"x; op @a\"}"));
            try {
                rpc("tools/call", params);
                return "identifiant hors motif accepté";
            } catch (IllegalStateException expected) {
                return null;
            }
        });
        async(s, "état du jeu, Atelier ouvert, modèle créé", () -> {
            JsonObject game = json(call("game_state", "{}"));
            if (!game.get("in_world").getAsBoolean() || !game.getAsJsonObject("player").get("admin").getAsBoolean()) {
                return "état : " + game;
            }
            call("atelier_open", "{}");
            JsonObject tree = json(call("atelier_new", "{\"id\":\"" + ID + "\",\"name\":\"Essai MCP\","
                    + "\"template\":\"empty\",\"texture\":64}"));
            return tree.get("id").getAsString().equals(ID) && tree.get("cube_count").getAsInt() == 0 ? null
                    : "arbre : " + tree;
        });
        async(s, "deux cubes, peinture, clé, vue", () -> {
            call("atelier_add_bone", "{\"name\":\"head\",\"parent\":\"root\",\"pivot\":[0,12,0]}");
            JsonObject body = json(call("atelier_add_cube", "{\"bone\":\"root\",\"name\":\"corps\","
                    + "\"from\":[-4,0,-3],\"size\":[8,12,6],\"uv\":[0,0]}"));
            JsonObject head = json(call("atelier_add_cube", "{\"bone\":\"head\",\"name\":\"tete\","
                    + "\"from\":[-3,12,-3],\"size\":[6,6,6],\"uv\":[0,32]}"));
            if (body.get("cube").getAsInt() != 0 || head.get("cube_count").getAsInt() != 2) {
                return "cubes : " + body + " " + head;
            }
            call("atelier_paint", "{\"op\":\"rect\",\"color\":\"#3C6FD9\",\"from\":[0,0],\"to\":[27,17]}");
            call("atelier_paint", "{\"op\":\"rect\",\"color\":\"#FFD08A\",\"from\":[0,32],\"to\":[23,43]}");
            call("atelier_paint", "{\"op\":\"pixels\",\"color\":\"#070A11\",\"points\":[[8,40],[9,40],[14,40],[15,40]]}");
            call("atelier_paint", "{\"op\":\"line\",\"color\":\"#C8874A\",\"from\":[0,9],\"to\":[27,9]}");
            JsonObject clips = json(call("atelier_clips", "{}"));
            state = clips.getAsJsonArray("states").get(0).getAsJsonObject().get("state").getAsString();
            call("atelier_clip", "{\"state\":\"" + state + "\",\"length\":20,\"end\":\"loop\"}");
            call("atelier_key", "{\"op\":\"set\",\"bone\":\"head\",\"channel\":\"ry\",\"tick\":0,\"value\":-25}");
            JsonObject key = json(call("atelier_key",
                    "{\"op\":\"set\",\"bone\":\"head\",\"channel\":\"ry\",\"tick\":10,\"value\":25}"));
            if (key.get("key_count").getAsInt() != 2) {
                return "clés : " + key;
            }
            call("atelier_view", "{\"tab\":\"model\",\"yaw\":215,\"pitch\":20,\"frame\":true}");
            return null;
        });
        s.waitTicks(15);
        s.check("résultat vu dans l'Atelier : modèle, deux cubes, pixels peints, clé posée", () -> {
            AtelierScreen a = screen();
            if (a == null) {
                return "l'Atelier n'est pas ouvert";
            }
            AtelierDoc doc = a.doc();
            if (!doc.id.equals(ID) || doc.model().cubeCount() != 2 || doc.model().bone("head") == null) {
                return "modèle " + doc.id + ", " + doc.model().cubeCount() + " cubes";
            }
            int body = doc.pixels()[2 * doc.width() + 2];
            int eye = doc.pixels()[40 * doc.width() + 8];
            if (body != 0xFF3C6FD9 || eye != 0xFF070A11) {
                return String.format("pixels %08X %08X", body, eye);
            }
            return a.anim().clip().keyCount() == 2 && a.anim().clip().length == 20 ? null
                    : "clip : " + a.anim().clip().keyCount() + " clés";
        }).shot("modèle créé et peint par MCP");
        async(s, "capture renvoyée par l'outil screenshot, annulation", () -> {
            JsonArray content = call("screenshot", "{\"max_width\":640}");
            JsonObject image = content.get(0).getAsJsonObject();
            byte[] png = Base64.getDecoder().decode(image.get("data").getAsString());
            JsonObject info = json(content);
            shotW = info.get("width").getAsInt();
            shotH = info.get("height").getAsInt();
            shotBytes = png.length;
            boolean signature = png.length > 8 && (png[0] & 255) == 0x89 && png[1] == 'P' && png[2] == 'N' && png[3] == 'G';
            if (!signature || !image.get("mimeType").getAsString().equals("image/png") || shotW > 640 || shotW < 320
                    || !info.get("screen").getAsString().equals("AtelierScreen")) {
                return "capture : " + info + ", " + png.length + " octets";
            }
            Files.write(Scenarios.mc().gameDirectory.toPath().resolve("selftest-shots").resolve("mcp-outil-screenshot.png"),
                    png);
            // Une étape de trop puis son annulation : l'arbre revient à deux cubes.
            call("atelier_add_cube", "{\"bone\":\"root\"}");
            JsonObject undone = json(call("atelier_undo", "{}"));
            JsonObject tree = json(call("atelier_tree", "{}"));
            if (undone.get("undone").getAsInt() != 1 || tree.get("cube_count").getAsInt() != 2) {
                return "annulation : " + undone + " " + tree.get("cube_count");
            }
            call("atelier_play", "{\"state\":\"" + state + "\",\"tick\":10}");
            return null;
        });
        s.waitTicks(15).shot("clé posée par MCP, onglet Animer");
        McpToolsScenarioAtelier.atelier(s);
        debugging(s);
        McpE4Scenario.add(s);
        McpToolsScenario.runs(s);
        McpToolsScenario.coverage(s);
        s.act("option éteinte", () -> FxConfig.setMcpEnabled(false))
                .until("serveur arrêté", 100, () -> !McpClient.running())
                .check("jeton gardé dans son fichier à l'arrêt", () -> {
                    try {
                        return token().equals(firstToken) ? null : "le jeton a changé ou manque";
                    } catch (Exception e) {
                        return e.toString();
                    }
                });
        s.act("option rallumée", () -> FxConfig.setMcpEnabled(true)).until("serveur de nouveau actif", 100,
                McpClient::running);
        async(s, "même jeton après une nouvelle activation", () -> {
            if (!token().equals(firstToken)) {
                return "le jeton a changé entre deux activations";
            }
            int code = post("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}", "Bearer " + firstToken, null)
                    .statusCode();
            return code == 200 ? null : "ancien jeton refusé : " + code;
        });
        s.act("jeton régénéré sur demande", () -> {
            if (!McpClient.regenerateToken()) {
                throw new IllegalStateException("jeton non régénéré");
            }
        }).until("serveur reparti avec le nouveau jeton", 100, McpClient::running);
        async(s, "nouveau jeton accepté, ancien refusé", () -> {
            String list = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}";
            String fresh = token();
            int now = post(list, "Bearer " + fresh, null).statusCode();
            int old = post(list, "Bearer " + firstToken, null).statusCode();
            return !fresh.equals(firstToken) && fresh.matches("[0-9a-f]{64}") && now == 200 && old == 401 ? null
                    : "codes " + now + " " + old + ", jeton changé : " + !fresh.equals(firstToken);
        });
        s.act("nettoyage", () -> {
            FxConfig.setMcpEnabled(false);
            Scenarios.mc().setScreen(null);
            AtelierClient.dropDraft(ID);
            AtelierClient.dropDraft(McpToolsScenario.COPY);
            McpToolsScenario.wipeClips();
            AtelierScreen.resetPrefs();
            if (Scenarios.mc().getSingleplayerServer() != null) {
                McpToolsScenario.undress();
                Scenarios.cmd("arcadia_dungeon model despawn");
                Scenarios.cmd("arcadia_dungeon model reset " + ID);
                net.minecraft.world.Difficulty back = difficulty;
                Scenarios.server(server -> {
                    com.arcadia.dungeon.server.ServerSettings.testDebugCommands(false);
                    server.getPlayerList().getPlayers().forEach(player -> {
                        com.arcadia.dungeon.ArcadiaDungeon.runs().stop(player.getUUID());
                        server.getCommands().sendCommands(player);
                    });
                    if (back != null) {
                        server.setDifficulty(back, true);
                    }
                    return null;
                });
            }
            SelfTest.note("mcp : " + toolCount + " outils, capture " + shotW + "x" + shotH + " (" + shotBytes
                    + " octets), acte « " + act + " », " + enemies + " ennemis apparus");
        }).always();
        return s;
    }
}
