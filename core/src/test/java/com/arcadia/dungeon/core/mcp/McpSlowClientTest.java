package com.arcadia.dungeon.core.mcp;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * I24 (audit Atelier, passe 4) : des connexions locales qui commencent une requête puis se taisent ne doivent pas
 * priver l'assistant légitime de réponse. Sockets brutes sur la boucle locale, autant que de fils du serveur.
 */
class McpSlowClientTest {

    private static final String LIST = "{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}";
    /** Délai de lecture donné au serveur du test ; la requête valide doit être servie bien avant {@link #ANSWER}. */
    private static final long READ_TIMEOUT_MS = 400;
    private static final Duration ANSWER = Duration.ofSeconds(4);

    private final List<Socket> sockets = new ArrayList<>();
    private String token;
    private McpHttpServer server;

    @BeforeEach
    void start() throws Exception {
        token = McpToken.generate();
        McpTool echo = new McpTool("echo", "Echoes a text.", McpSchema.object().build(), true,
                args -> McpResult.text("ok"));
        server = McpHttpServer.start(0, token, new McpProtocol("test", "1", "hi", List.of(echo)), READ_TIMEOUT_MS);
    }

    @AfterEach
    void stop() throws Exception {
        for (Socket socket : sockets) {
            socket.close();
        }
        server.stop();
    }

    /** Ouvre une connexion par fil du serveur, y écrit {@code start}, puis la laisse ouverte et muette. */
    private void stall(String start) throws Exception {
        for (int i = 0; i < 4; i++) {
            Socket socket = new Socket(InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), server.port());
            sockets.add(socket);
            OutputStream out = socket.getOutputStream();
            out.write(start.getBytes(StandardCharsets.US_ASCII));
            out.flush();
        }
        // Le temps que chaque connexion soit prise par un fil du serveur.
        Thread.sleep(300);
    }

    private void validRequestIsAnswered() throws Exception {
        long begin = System.nanoTime();
        HttpResponse<String> response = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.port() + "/mcp"))
                        .timeout(ANSWER)
                        .header("Content-Type", "application/json")
                        .header("Accept", "application/json, text/event-stream")
                        .header("Authorization", "Bearer " + token)
                        .POST(HttpRequest.BodyPublishers.ofString(LIST)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("echo"));
        assertTrue(System.nanoTime() - begin < ANSWER.toNanos());
    }

    @Test
    void enTetesIncompletsNeBloquentPasLeServeur() throws Exception {
        stall("POST /mcp HTTP/1.1\r\n");
        validRequestIsAnswered();
    }

    @Test
    void corpsAnnonceJamaisEnvoyeNeBloquePasLeServeur() throws Exception {
        stall("POST /mcp HTTP/1.1\r\nHost: 127.0.0.1:" + server.port() + "\r\nContent-Type: application/json\r\n"
                + "Authorization: Bearer " + token + "\r\nContent-Length: 1000\r\n\r\n0123456789");
        validRequestIsAnswered();
    }

    @Test
    void uneRequeteLenteMaisDansLeDelaiEstServie() throws Exception {
        Socket socket = new Socket(InetAddress.getByAddress(new byte[] {127, 0, 0, 1}), server.port());
        sockets.add(socket);
        OutputStream out = socket.getOutputStream();
        String head = "POST /mcp HTTP/1.1\r\nHost: 127.0.0.1:" + server.port() + "\r\nContent-Type: application/json\r\n"
                + "Authorization: Bearer " + token + "\r\nConnection: close\r\nContent-Length: " + LIST.length()
                + "\r\n\r\n";
        out.write(head.substring(0, 30).getBytes(StandardCharsets.US_ASCII));
        out.flush();
        Thread.sleep(100);
        out.write((head.substring(30) + LIST).getBytes(StandardCharsets.US_ASCII));
        out.flush();
        String reply = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(reply.startsWith("HTTP/1.1 200"), reply);
    }
}
