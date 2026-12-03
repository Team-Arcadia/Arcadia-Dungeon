package com.arcadia.dungeon.core.mcp;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Protocole et garde-fous du serveur de pilotage, sur un vrai port de la boucle locale. */
class McpServerTest {

    private final HttpClient http = HttpClient.newHttpClient();
    private final AtomicInteger calls = new AtomicInteger();
    private String token;
    private McpHttpServer server;

    @BeforeEach
    void start() throws Exception {
        token = McpToken.generate();
        McpTool echo = new McpTool("echo", "Echoes a text.", McpSchema.object()
                .req("text", McpSchema.string("Text to echo.", 20))
                .opt("times", McpSchema.integer("Repeat count.", 1, 3)).build(), true, args -> {
            calls.incrementAndGet();
            return McpResult.text(args.get("text").getAsString());
        });
        McpTool broken = new McpTool("broken", "Always fails.", McpSchema.object().build(), false, args -> {
            throw new McpToolException("nope");
        });
        server = McpHttpServer.start(0, token, new McpProtocol("test", "1", "hi", List.of(echo, broken)));
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    private HttpRequest.Builder post(String body) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/mcp"))
                .header("Content-Type", "application/json")
                .header("Accept", "application/json, text/event-stream")
                .POST(HttpRequest.BodyPublishers.ofString(body));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> rpc(String body) throws Exception {
        return send(post(body).header("Authorization", "Bearer " + token));
    }

    private static JsonObject json(HttpResponse<String> response) {
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    private static final String LIST = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}";

    // ---------------------------------------------------------------- sécurité

    @Test
    void withoutTokenIsRefused() throws Exception {
        HttpResponse<String> response = send(post(LIST));
        assertEquals(401, response.statusCode());
        assertEquals("Bearer", response.headers().firstValue("WWW-Authenticate").orElse(""));
        assertFalse(response.body().contains("tools"));
    }

    @Test
    void wrongTokenIsRefused() throws Exception {
        assertEquals(401, send(post(LIST).header("Authorization", "Bearer " + McpToken.generate())).statusCode());
        assertEquals(401, send(post(LIST).header("Authorization", "Bearer " + token + "0")).statusCode());
        assertEquals(401, send(post(LIST).header("Authorization", "Bearer " + token.substring(1))).statusCode());
        assertEquals(401, send(post(LIST).header("Authorization", "Basic " + token)).statusCode());
        assertEquals(401, send(post(LIST).header("Authorization", "Bearer ")).statusCode());
        assertEquals(0, calls.get());
    }

    @Test
    void tokenComparison() {
        assertTrue(McpToken.matches(token, "Bearer " + token));
        assertTrue(McpToken.matches(token, "bearer " + token));
        assertFalse(McpToken.matches(token, token));
        assertFalse(McpToken.matches(token, null));
        assertFalse(McpToken.matches("", "Bearer "));
        assertEquals(64, token.length());
        assertNotEquals(token, McpToken.generate());
    }

    @Test
    void foreignOriginIsRefusedEvenWithTheToken() throws Exception {
        for (String origin : List.of("https://example.com", "http://evil.localhost.example.com", "null",
                "http://192.168.1.10:8080", "file://")) {
            assertEquals(403, send(post(LIST).header("Authorization", "Bearer " + token).header("Origin", origin))
                    .statusCode(), origin);
        }
        assertEquals(200, send(post(LIST).header("Authorization", "Bearer " + token)
                .header("Origin", "http://localhost:3000")).statusCode());
        assertEquals(200, send(post(LIST).header("Authorization", "Bearer " + token)
                .header("Origin", "http://127.0.0.1:" + server.port())).statusCode());
    }

    @Test
    void hostHeaderMustBeLocal() {
        assertTrue(McpHttpServer.localHost("127.0.0.1:24484"));
        assertTrue(McpHttpServer.localHost("localhost"));
        assertTrue(McpHttpServer.localHost("[::1]:80"));
        assertFalse(McpHttpServer.localHost("example.com"));
        assertFalse(McpHttpServer.localHost("127.0.0.1.example.com:80"));
        assertFalse(McpHttpServer.localHost("localhost:80@example.com"));
        assertFalse(McpHttpServer.localHost(null));
    }

    @Test
    void tooLargeRequestIsRefused() throws Exception {
        String big = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\",\"pad\":\""
                + "x".repeat(McpHttpServer.MAX_BODY + 10) + "\"}";
        assertEquals(413, rpc(big).statusCode());
        // Sans longueur annoncée (envoi par morceaux), la lecture s'arrête aussi à la limite.
        HttpRequest.Builder chunked = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/mcp"))
                .header("Content-Type", "application/json").header("Authorization", "Bearer " + token)
                .POST(HttpRequest.BodyPublishers.ofInputStream(() ->
                        new java.io.ByteArrayInputStream(big.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        assertEquals(413, send(chunked).statusCode());
        assertEquals(200, rpc(LIST).statusCode());
    }

    @Test
    void onlyPostOnTheMcpPath() throws Exception {
        URI uri = URI.create("http://127.0.0.1:" + server.port() + "/mcp");
        HttpRequest.Builder get = HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + token).GET();
        assertEquals(405, send(get).statusCode());
        HttpRequest.Builder delete = HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + token).DELETE();
        assertEquals(405, send(delete).statusCode());
        HttpRequest.Builder other = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/"))
                .header("Authorization", "Bearer " + token).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(LIST));
        assertEquals(404, send(other).statusCode());
        assertEquals(415, send(HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + token)
                .header("Content-Type", "text/plain").POST(HttpRequest.BodyPublishers.ofString(LIST))).statusCode());
    }

    @Test
    void listensOnLoopbackOnly() throws Exception {
        assertTrue(server.address().getAddress().isLoopbackAddress());
        assertEquals("127.0.0.1", server.address().getAddress().getHostAddress());
        int tried = 0;
        for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!nic.isUp() || nic.isLoopback()) {
                continue;
            }
            for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                if (address.isLoopbackAddress() || !(address instanceof java.net.Inet4Address)) {
                    continue;
                }
                tried++;
                assertThrows(java.io.IOException.class, () -> {
                    try (Socket socket = new Socket()) {
                        socket.connect(new InetSocketAddress(address, server.port()), 500);
                    }
                }, "joignable par " + address);
            }
        }
        System.out.println("[mcp] adresses non locales essayées : " + tried);
    }

    @Test
    void floodIsThrottled() throws Exception {
        int limited = 0;
        for (int i = 0; i < McpHttpServer.BURST + 40; i++) {
            if (rpc(LIST).statusCode() == 429) {
                limited++;
            }
        }
        assertTrue(limited > 0, "aucune requête freinée");
    }

    @Test
    void failedAuthenticationHasItsOwnLimit() throws Exception {
        // Un programme local sans jeton vide son propre seau, pas celui de l'assistant légitime.
        int limited = 0;
        for (int i = 0; i < McpHttpServer.AUTH_BURST + McpHttpServer.BURST; i++) {
            int status = send(post(LIST).header("Authorization", "Bearer " + McpToken.generate())).statusCode();
            if (status == 429) {
                limited++;
            } else {
                assertEquals(401, status);
            }
        }
        assertTrue(limited > 0, "échecs d'authentification non freinés");
        for (int i = 0; i < 20; i++) {
            assertEquals(200, rpc(LIST).statusCode());
        }
        assertEquals(0, calls.get());
    }

    // ---------------------------------------------------------------- protocole

    @Test
    void initializeNegotiatesTheVersion() throws Exception {
        JsonObject known = json(rpc("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"initialize\",\"params\":"
                + "{\"protocolVersion\":\"2025-06-18\",\"capabilities\":{},\"clientInfo\":{\"name\":\"t\",\"version\":\"1\"}}}"));
        JsonObject result = known.getAsJsonObject("result");
        assertEquals("2025-06-18", result.get("protocolVersion").getAsString());
        assertTrue(result.getAsJsonObject("capabilities").has("tools"));
        assertEquals("test", result.getAsJsonObject("serverInfo").get("name").getAsString());
        JsonObject unknown = json(rpc("{\"jsonrpc\":\"2.0\",\"id\":2,\"method\":\"initialize\",\"params\":"
                + "{\"protocolVersion\":\"1999-01-01\"}}"));
        assertEquals(McpProtocol.LEGACY.get(0), unknown.getAsJsonObject("result").get("protocolVersion").getAsString());
        assertEquals(202, rpc("{\"jsonrpc\":\"2.0\",\"method\":\"notifications/initialized\"}").statusCode());
    }

    @Test
    void listAndCall() throws Exception {
        JsonObject list = json(rpc(LIST)).getAsJsonObject("result");
        assertEquals(2, list.getAsJsonArray("tools").size());
        JsonObject tool = list.getAsJsonArray("tools").get(0).getAsJsonObject();
        assertEquals("echo", tool.get("name").getAsString());
        assertFalse(tool.getAsJsonObject("inputSchema").get("additionalProperties").getAsBoolean());
        JsonObject called = json(rpc("{\"jsonrpc\":\"2.0\",\"id\":\"a\",\"method\":\"tools/call\",\"params\":"
                + "{\"name\":\"echo\",\"arguments\":{\"text\":\"bonjour\"}}}"));
        assertEquals("a", called.get("id").getAsString());
        JsonObject result = called.getAsJsonObject("result");
        assertFalse(result.get("isError").getAsBoolean());
        assertEquals("bonjour", result.getAsJsonArray("content").get(0).getAsJsonObject().get("text").getAsString());
        JsonObject failed = json(rpc("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"tools/call\",\"params\":"
                + "{\"name\":\"broken\"}}")).getAsJsonObject("result");
        assertTrue(failed.get("isError").getAsBoolean());
    }

    @Test
    void argumentsAreValidatedBeforeTheCall() throws Exception {
        for (String arguments : List.of("{}", "{\"text\":5}", "{\"text\":\"ok\",\"extra\":1}",
                "{\"text\":\"" + "x".repeat(21) + "\"}", "{\"text\":\"ok\",\"times\":4}",
                "{\"text\":\"ok\",\"times\":1.5}", "[]")) {
            JsonObject reply = json(rpc("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":"
                    + "{\"name\":\"echo\",\"arguments\":" + arguments + "}}"));
            assertEquals(McpProtocol.INVALID_PARAMS, reply.getAsJsonObject("error").get("code").getAsInt(), arguments);
        }
        assertEquals(0, calls.get());
        JsonObject unknown = json(rpc("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":"
                + "{\"name\":\"run_command\",\"arguments\":{}}}"));
        assertEquals(McpProtocol.INVALID_PARAMS, unknown.getAsJsonObject("error").get("code").getAsInt());
    }

    @Test
    void malformedMessages() throws Exception {
        assertEquals(400, rpc("{oops").statusCode());
        assertEquals(400, rpc("[" + LIST + "]").statusCode());
        assertEquals(400, rpc("{\"id\":1,\"method\":\"tools/list\"}").statusCode());
        JsonObject missing = json(rpc("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"resources/list\"}"));
        assertEquals(McpProtocol.METHOD_NOT_FOUND, missing.getAsJsonObject("error").get("code").getAsInt());
        HttpResponse<String> version = send(post(LIST).header("Authorization", "Bearer " + token)
                .header("MCP-Protocol-Version", "1999-01-01"));
        assertEquals(400, version.statusCode());
        assertEquals(McpProtocol.UNSUPPORTED_VERSION, json(version).getAsJsonObject("error").get("code").getAsInt());
    }

    @Test
    void modernRevisionNeedsMatchingHeaders() throws Exception {
        String meta = "\"_meta\":{\"io.modelcontextprotocol/protocolVersion\":\"" + McpProtocol.MODERN + "\"}";
        String call = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/call\",\"params\":{\"name\":\"echo\","
                + "\"arguments\":{\"text\":\"x\"}," + meta + "}}";
        HttpRequest.Builder ok = post(call).header("Authorization", "Bearer " + token)
                .header("MCP-Protocol-Version", McpProtocol.MODERN).header("Mcp-Method", "tools/call")
                .header("Mcp-Name", "echo");
        JsonObject result = json(send(ok)).getAsJsonObject("result");
        assertEquals("complete", result.get("resultType").getAsString());
        HttpResponse<String> noName = send(post(call).header("Authorization", "Bearer " + token)
                .header("MCP-Protocol-Version", McpProtocol.MODERN).header("Mcp-Method", "tools/call"));
        assertEquals(400, noName.statusCode());
        assertEquals(McpProtocol.HEADER_MISMATCH, json(noName).getAsJsonObject("error").get("code").getAsInt());
        HttpResponse<String> noMeta = send(post(LIST).header("Authorization", "Bearer " + token)
                .header("MCP-Protocol-Version", McpProtocol.MODERN).header("Mcp-Method", "tools/list"));
        assertEquals(400, noMeta.statusCode());
        String discover = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"server/discover\",\"params\":{" + meta + "}}";
        JsonObject found = json(send(post(discover).header("Authorization", "Bearer " + token)
                .header("MCP-Protocol-Version", McpProtocol.MODERN).header("Mcp-Method", "server/discover")))
                .getAsJsonObject("result");
        assertEquals(McpProtocol.MODERN, found.getAsJsonArray("supportedVersions").get(0).getAsString());
        HttpResponse<String> unknown = send(post("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"nope\",\"params\":{"
                + meta + "}}").header("Authorization", "Bearer " + token)
                .header("MCP-Protocol-Version", McpProtocol.MODERN).header("Mcp-Method", "nope"));
        assertEquals(404, unknown.statusCode());
    }

    // ---------------------------------------------------------------- file du thread du jeu

    @Test
    void queueRunsOnTheDrainingThreadAndTimesOut() throws Exception {
        McpQueue queue = new McpQueue();
        Thread game = Thread.currentThread();
        Thread[] ranOn = new Thread[1];
        Thread caller = new Thread(() -> queue.call(() -> ranOn[0] = Thread.currentThread(), 5000));
        caller.start();
        long end = System.currentTimeMillis() + 5000;
        while (ranOn[0] == null && System.currentTimeMillis() < end) {
            queue.drain(5_000_000);
            Thread.sleep(2);
        }
        caller.join();
        assertEquals(game, ranOn[0]);
        // Personne ne vide la file : délai dépassé, la tâche annulée ne s'exécutera plus.
        boolean[] ran = new boolean[1];
        McpToolException late = assertThrows(McpToolException.class, () -> queue.call(() -> ran[0] = true, 30));
        assertTrue(late.getMessage().startsWith("timeout"));
        queue.drain(5_000_000);
        assertFalse(ran[0]);
        assertEquals(0, queue.pending());
        queue.close();
        assertThrows(McpToolException.class, () -> queue.call(() -> null, 30));
        assertNull(ranOn[0] == game ? null : "autre thread");
    }
}
