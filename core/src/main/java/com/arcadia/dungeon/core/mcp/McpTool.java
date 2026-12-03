package com.arcadia.dungeon.core.mcp;

import com.google.gson.JsonObject;

/**
 * Outil exposé à l'assistant. {@code schema} est un schéma JSON strict ({@link McpSchema}) : les arguments sont
 * validés avant l'appel. {@code readOnly} : l'outil ne change rien au jeu ; {@code destructive} : il supprime ou
 * écrase quelque chose qui ne se rattrape pas par une annulation (les deux sont annoncés au client MCP).
 */
public record McpTool(String name, String description, JsonObject schema, boolean readOnly, boolean destructive,
                      Handler handler) {

    public McpTool(String name, String description, JsonObject schema, boolean readOnly, Handler handler) {
        this(name, description, schema, readOnly, false, handler);
    }

    /** Le même outil, annoncé comme destructif. */
    public McpTool asDestructive() {
        return new McpTool(name, description, schema, false, true, handler);
    }

    @FunctionalInterface
    public interface Handler {
        /** Appelé sur un thread du serveur HTTP ; {@link McpToolException} pour un échec attendu. */
        McpResult call(JsonObject arguments) throws Exception;
    }

    public JsonObject describe() {
        JsonObject out = new JsonObject();
        out.addProperty("name", name);
        out.addProperty("description", description);
        out.add("inputSchema", schema);
        JsonObject hints = new JsonObject();
        hints.addProperty("readOnlyHint", readOnly);
        hints.addProperty("destructiveHint", destructive);
        hints.addProperty("openWorldHint", false);
        out.add("annotations", hints);
        return out;
    }
}
