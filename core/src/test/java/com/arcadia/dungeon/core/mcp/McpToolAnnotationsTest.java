package com.arcadia.dungeon.core.mcp;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Annotations des outils dans {@code tools/list} : lecture seule et destructif, et échec d'outil rendu en erreur. */
class McpToolAnnotationsTest {

    private static McpProtocol protocol() {
        McpTool read = new McpTool("read", "Reads.", McpSchema.object().build(), true, args -> McpResult.text("ok"));
        McpTool write = new McpTool("write", "Writes.", McpSchema.object().build(), false,
                args -> McpResult.text("ok"));
        McpTool wipe = new McpTool("wipe", "Deletes.", McpSchema.object().build(), false, args -> {
            throw new McpToolException("The game server refused: no permission");
        }).asDestructive();
        return new McpProtocol("test", "1", "hi", List.of(read, write, wipe));
    }

    private static JsonObject result(String body) {
        McpProtocol.Reply reply = protocol().handle(body, header -> null);
        assertEquals(200, reply.status());
        return JsonParser.parseString(reply.body()).getAsJsonObject().getAsJsonObject("result");
    }

    @Test
    void toolsListCarriesReadOnlyAndDestructiveHints() {
        JsonArray tools = result("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}").getAsJsonArray("tools");
        assertEquals(3, tools.size());
        boolean[][] wanted = {{true, false}, {false, false}, {false, true}};
        for (int i = 0; i < 3; i++) {
            JsonObject hints = tools.get(i).getAsJsonObject().getAsJsonObject("annotations");
            assertEquals(wanted[i][0], hints.get("readOnlyHint").getAsBoolean());
            assertEquals(wanted[i][1], hints.get("destructiveHint").getAsBoolean());
            assertFalse(hints.get("openWorldHint").getAsBoolean());
        }
    }

    @Test
    void destructiveToolIsNeverReadOnly() {
        McpTool tool = new McpTool("x", "X.", McpSchema.object().build(), true, args -> McpResult.text("ok"))
                .asDestructive();
        assertTrue(tool.destructive());
        assertFalse(tool.readOnly());
    }

    @Test
    void refusalComesBackAsToolError() {
        JsonObject out = result("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"tools/call\",\"params\":{\"name\":"
                + "\"wipe\",\"arguments\":{}}}");
        assertTrue(out.get("isError").getAsBoolean());
        assertTrue(out.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString()
                .contains("refused"));
    }
}
