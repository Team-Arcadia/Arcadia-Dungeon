package com.arcadia.dungeon.core.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.Base64;

/** Résultat d'un outil : contenus MCP (texte, image) et drapeau d'erreur. */
public final class McpResult {

    private final JsonArray content = new JsonArray();
    private JsonObject structured;
    private boolean error;

    private McpResult() {}

    public static McpResult text(String text) {
        McpResult out = new McpResult();
        out.addText(text);
        return out;
    }

    /** Objet JSON : rendu en texte (lisible par tout client) et en contenu structuré. */
    public static McpResult json(JsonObject value) {
        McpResult out = text(value.toString());
        out.structured = value;
        return out;
    }

    public static McpResult error(String message) {
        McpResult out = text(message);
        out.error = true;
        return out;
    }

    /** Image PNG suivie d'une ligne d'informations. */
    public static McpResult png(byte[] png, JsonObject info) {
        McpResult out = new McpResult();
        JsonObject image = new JsonObject();
        image.addProperty("type", "image");
        image.addProperty("data", Base64.getEncoder().encodeToString(png));
        image.addProperty("mimeType", "image/png");
        out.content.add(image);
        out.addText(info.toString());
        return out;
    }

    private void addText(String text) {
        JsonObject item = new JsonObject();
        item.addProperty("type", "text");
        item.addProperty("text", text);
        content.add(item);
    }

    public boolean isError() {
        return error;
    }

    public JsonObject toJson() {
        JsonObject out = new JsonObject();
        out.add("content", content);
        if (structured != null) {
            out.add("structuredContent", structured);
        }
        out.addProperty("isError", error);
        return out;
    }
}
