package com.arcadia.dungeon.core.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Protocole MCP sur JSON-RPC 2.0, sans état : une requête, une réponse JSON. Deux générations sont servies :
 * la révision {@value #MODERN} (pas de poignée de main, version dans l'en-tête {@code MCP-Protocol-Version} et
 * dans {@code params._meta}, {@code server/discover}) et les précédentes ({@code initialize} puis
 * {@code tools/list} et {@code tools/call}). Seuls les outils sont exposés : ni ressources, ni invites, ni flux.
 */
public final class McpProtocol {

    public static final String MODERN = "2026-07-28";
    /** Révisions à poignée de main acceptées, la plus récente d'abord. */
    public static final List<String> LEGACY = List.of("2025-11-25", "2025-06-18", "2025-03-26");
    private static final String META_VERSION = "io.modelcontextprotocol/protocolVersion";
    private static final String META_SERVER = "io.modelcontextprotocol/serverInfo";

    public static final int PARSE_ERROR = -32700;
    public static final int INVALID_REQUEST = -32600;
    public static final int METHOD_NOT_FOUND = -32601;
    public static final int INVALID_PARAMS = -32602;
    public static final int HEADER_MISMATCH = -32020;
    public static final int UNSUPPORTED_VERSION = -32022;

    /** Réponse HTTP : code et corps JSON ({@code null} : pas de corps). */
    public record Reply(int status, String body) {}

    private final String name;
    private final String version;
    private final String instructions;
    private final Map<String, McpTool> tools = new LinkedHashMap<>();

    public McpProtocol(String name, String version, String instructions, List<McpTool> tools) {
        this.name = name;
        this.version = version;
        this.instructions = instructions;
        for (McpTool tool : tools) {
            if (this.tools.put(tool.name(), tool) != null) {
                throw new IllegalArgumentException("outil en double : " + tool.name());
            }
        }
    }

    public List<String> toolNames() {
        return List.copyOf(tools.keySet());
    }

    /** Traite le corps d'un POST. {@code header} rend la valeur d'un en-tête HTTP (nom en minuscules) ou {@code null}. */
    public Reply handle(String body, Function<String, String> header) {
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(body);
        } catch (RuntimeException | StackOverflowError e) {
            return error(400, JsonNull.INSTANCE, PARSE_ERROR, "Parse error", null);
        }
        if (!parsed.isJsonObject()) {
            // Les lots JSON-RPC ne font plus partie du transport depuis 2025-06-18.
            return error(400, JsonNull.INSTANCE, INVALID_REQUEST, "A single JSON-RPC message is expected", null);
        }
        JsonObject message = parsed.getAsJsonObject();
        if (!message.has("jsonrpc") || !"2.0".equals(string(message.get("jsonrpc")))) {
            return error(400, JsonNull.INSTANCE, INVALID_REQUEST, "jsonrpc must be \"2.0\"", null);
        }
        String method = string(message.get("method"));
        JsonElement id = message.get("id");
        if (method == null || id == null || id.isJsonNull()) {
            // Réponse ou notification du client : rien à renvoyer.
            return new Reply(202, null);
        }
        if (!id.isJsonPrimitive()) {
            return error(400, JsonNull.INSTANCE, INVALID_REQUEST, "id must be a string or a number", null);
        }
        JsonObject params = message.has("params") && message.get("params").isJsonObject()
                ? message.getAsJsonObject("params") : new JsonObject();
        String wanted = header.apply("mcp-protocol-version");
        if (wanted != null && !wanted.equals(MODERN) && !LEGACY.contains(wanted)) {
            return unsupported(id, wanted);
        }
        boolean modern = MODERN.equals(wanted);
        if (modern) {
            JsonObject meta = params.has("_meta") && params.get("_meta").isJsonObject()
                    ? params.getAsJsonObject("_meta") : new JsonObject();
            if (!MODERN.equals(string(meta.get(META_VERSION)))) {
                return error(400, id, HEADER_MISMATCH, "MCP-Protocol-Version header and _meta version differ", null);
            }
            if (!method.equals(header.apply("mcp-method"))) {
                return error(400, id, HEADER_MISMATCH, "Mcp-Method header missing or different from the method", null);
            }
            if (method.equals("tools/call") && !string(params.get("name"), "").equals(decode(header.apply("mcp-name")))) {
                return error(400, id, HEADER_MISMATCH, "Mcp-Name header missing or different from the tool name", null);
            }
        }
        return switch (method) {
            case "initialize" -> modern ? error(400, id, INVALID_REQUEST, "initialize does not exist in " + MODERN, null)
                    : result(id, initialize(params), false);
            case "ping" -> result(id, new JsonObject(), modern);
            case "server/discover" -> result(id, discover(), modern);
            case "tools/list" -> result(id, list(modern), modern);
            case "tools/call" -> call(id, params, modern);
            default -> error(modern ? 404 : 200, id, METHOD_NOT_FOUND, "Method not found: " + clip(method), null);
        };
    }

    private JsonObject serverInfo() {
        JsonObject info = new JsonObject();
        info.addProperty("name", name);
        info.addProperty("title", "Arcadia Dungeon");
        info.addProperty("version", version);
        return info;
    }

    private JsonObject capabilities() {
        JsonObject capabilities = new JsonObject();
        capabilities.add("tools", new JsonObject());
        return capabilities;
    }

    private JsonObject initialize(JsonObject params) {
        String asked = string(params.get("protocolVersion"), "");
        JsonObject out = new JsonObject();
        // Version demandée si elle est connue, sinon la plus récente des nôtres : au client de décider.
        out.addProperty("protocolVersion", LEGACY.contains(asked) ? asked : LEGACY.get(0));
        out.add("capabilities", capabilities());
        out.add("serverInfo", serverInfo());
        out.addProperty("instructions", instructions);
        return out;
    }

    private JsonObject discover() {
        JsonObject out = new JsonObject();
        JsonArray versions = new JsonArray();
        versions.add(MODERN);
        LEGACY.forEach(versions::add);
        out.add("supportedVersions", versions);
        out.add("capabilities", capabilities());
        out.addProperty("instructions", instructions);
        cache(out, 3_600_000);
        return out;
    }

    private JsonObject list(boolean modern) {
        JsonArray array = new JsonArray();
        for (McpTool tool : tools.values()) {
            array.add(tool.describe());
        }
        JsonObject out = new JsonObject();
        out.add("tools", array);
        if (modern) {
            cache(out, 300_000);
        }
        return out;
    }

    private static void cache(JsonObject result, int ttlMs) {
        result.addProperty("ttlMs", ttlMs);
        result.addProperty("cacheScope", "private");
    }

    private Reply call(JsonElement id, JsonObject params, boolean modern) {
        String toolName = string(params.get("name"));
        McpTool tool = toolName == null ? null : tools.get(toolName);
        if (tool == null) {
            return error(200, id, INVALID_PARAMS, "Unknown tool: " + clip(String.valueOf(toolName)), null);
        }
        JsonElement arguments = params.has("arguments") && !params.get("arguments").isJsonNull()
                ? params.get("arguments") : new JsonObject();
        String problem = McpSchema.problem(tool.schema(), arguments, "arguments");
        if (problem != null) {
            return error(200, id, INVALID_PARAMS, "Invalid arguments for " + toolName + ": " + problem, null);
        }
        McpResult outcome;
        try {
            outcome = tool.handler().call(arguments.getAsJsonObject());
        } catch (McpToolException e) {
            outcome = McpResult.error(e.getMessage());
        } catch (Exception | LinkageError | StackOverflowError e) {
            outcome = McpResult.error("Tool failed: " + e);
        }
        return result(id, outcome.toJson(), modern);
    }

    private Reply result(JsonElement id, JsonObject result, boolean modern) {
        if (modern) {
            result.addProperty("resultType", "complete");
            JsonObject meta = new JsonObject();
            meta.add(META_SERVER, serverInfo());
            result.add("_meta", meta);
        }
        JsonObject out = new JsonObject();
        out.addProperty("jsonrpc", "2.0");
        out.add("id", id);
        out.add("result", result);
        return new Reply(200, out.toString());
    }

    private Reply unsupported(JsonElement id, String wanted) {
        JsonObject data = new JsonObject();
        JsonArray versions = new JsonArray();
        versions.add(MODERN);
        LEGACY.forEach(versions::add);
        data.add("supported", versions);
        data.addProperty("requested", clip(wanted));
        return error(400, id, UNSUPPORTED_VERSION, "Unsupported protocol version", data);
    }

    /** Erreur JSON-RPC ; sert aussi au serveur HTTP pour ses propres refus ({@code id} nul). */
    public static Reply error(int status, JsonElement id, int code, String message, JsonObject data) {
        JsonObject error = new JsonObject();
        error.addProperty("code", code);
        error.addProperty("message", message);
        if (data != null) {
            error.add("data", data);
        }
        JsonObject out = new JsonObject();
        out.addProperty("jsonrpc", "2.0");
        out.add("id", id == null ? JsonNull.INSTANCE : id);
        out.add("error", error);
        return new Reply(status, out.toString());
    }

    /** Valeur de {@code Mcp-Name} : telle quelle, ou décodée de la forme {@code =?base64?…?=}. */
    private static String decode(String header) {
        if (header == null) {
            return null;
        }
        if (header.startsWith("=?base64?") && header.endsWith("?=")) {
            try {
                return new String(Base64.getDecoder().decode(header.substring(9, header.length() - 2)),
                        StandardCharsets.UTF_8);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
        return header;
    }

    private static String string(JsonElement element) {
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : null;
    }

    private static String string(JsonElement element, String fallback) {
        String value = string(element);
        return value == null ? fallback : value;
    }

    private static String clip(String text) {
        return text.length() > 60 ? text.substring(0, 60) + "…" : text;
    }
}
