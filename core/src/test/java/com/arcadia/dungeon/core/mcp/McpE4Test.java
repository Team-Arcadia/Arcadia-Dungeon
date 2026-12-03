package com.arcadia.dungeon.core.mcp;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Audit Atelier passe 4, mineurs du lot MCP : entiers du schéma (m47), jeton (m46), file d'actions (m51). */
class McpE4Test {

    // ---------------------------------------------------------------- m47 : entiers jugés sur leur valeur exacte

    private static String problem(String json) {
        JsonObject schema = McpSchema.object().opt("frames", McpSchema.integer("Frames.", 2, 16)).build();
        return McpSchema.problem(schema, JsonParser.parseString(json), "arguments");
    }

    @Test
    void unEntierPresqueEntierEstRefuse() {
        // En double il vaut 2.0 (dans les bornes), mais getAsInt le lit 1 : division par zéro en aval.
        JsonObject parsed = JsonParser.parseString("{\"frames\":1.9999999999999999999}").getAsJsonObject();
        assertEquals(1, parsed.get("frames").getAsInt());
        assertNotNull(problem("{\"frames\":1.9999999999999999999}"));
        assertNotNull(problem("{\"frames\":16.000000000000000001}"));
        assertNotNull(problem("{\"frames\":2.5}"));
        assertNotNull(problem("{\"frames\":1}"));
        assertNotNull(problem("{\"frames\":17}"));
        assertNotNull(problem("{\"frames\":1e999}"));
        assertNotNull(problem("{\"frames\":99999999999999999999999999}"));
    }

    @Test
    void unEntierEcritAutrementResteAccepte() {
        for (String ok : new String[] {"2", "16", "2.0", "1.6e1", "3.000"}) {
            assertNull(problem("{\"frames\":" + ok + "}"), ok);
            int read = JsonParser.parseString("{\"frames\":" + ok + "}").getAsJsonObject().get("frames").getAsInt();
            assertTrue(read >= 2 && read <= 16, ok + " lu " + read);
        }
    }

    // ---------------------------------------------------------------- m46 : fichier de jeton abîmé

    @Test
    void unFichierDeJetonAvecBomOuOctetNonAsciiEstRegenere(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("mcp-token.txt");
        String token = McpToken.generate();
        byte[] ascii = token.getBytes(StandardCharsets.US_ASCII);
        byte[] bom = new byte[ascii.length + 3];
        bom[0] = (byte) 0xEF;
        bom[1] = (byte) 0xBB;
        bom[2] = (byte) 0xBF;
        System.arraycopy(ascii, 0, bom, 3, ascii.length);
        byte[] accent = ascii.clone();
        accent[5] = (byte) 0xE9;
        for (byte[] bad : new byte[][] {bom, accent, {(byte) 0xFF, (byte) 0xFE, 0, 0}}) {
            Files.write(file, bad);
            String fresh = McpToken.loadOrCreate(file);
            assertTrue(McpToken.valid(fresh));
            assertFalse(fresh.equals(token));
            assertEquals(fresh, Files.readString(file, StandardCharsets.US_ASCII));
            assertEquals(fresh, McpToken.loadOrCreate(file));
        }
        assertFalse(Files.exists(file.resolveSibling("mcp-token.txt.tmp")));
    }

    @Test
    void unResteDeFichierTemporaireNEmpechePasLEcriture(@TempDir Path dir) throws Exception {
        Path file = dir.resolve("mcp-token.txt");
        Files.writeString(file.resolveSibling("mcp-token.txt.tmp"), "reste");
        String token = McpToken.loadOrCreate(file);
        assertTrue(McpToken.valid(token));
        assertEquals(token, Files.readString(file));
        assertFalse(Files.exists(file.resolveSibling("mcp-token.txt.tmp")));
    }

    // ---------------------------------------------------------------- m51 : file d'actions

    @Test
    void uneTacheExpireeNeCompteePlusDansLAttente() {
        McpQueue queue = new McpQueue();
        for (int i = 0; i < McpQueue.CAPACITY + 4; i++) {
            // Personne ne vide la file : chaque appel expire ; sans retrait, la file serait dite pleine à tort.
            McpToolException error = assertThrows(McpToolException.class, () -> queue.call(() -> 1, 5));
            assertTrue(error.getMessage().startsWith("timeout"), error.getMessage());
            assertEquals(0, queue.pending());
        }
        // La file est libre : un appel servi par le fil du jeu passe.
        AtomicBoolean ran = new AtomicBoolean();
        Thread game = new Thread(() -> {
            while (!ran.get()) {
                queue.drain(1_000_000);
            }
        });
        game.start();
        assertEquals(7, queue.call(() -> {
            ran.set(true);
            return 7;
        }, 5_000));
    }

    @Test
    void uneTacheDeposeeSurUneFileFermeeEchoueToutDeSuite() {
        McpQueue queue = new McpQueue();
        queue.close();
        long begin = System.nanoTime();
        assertThrows(McpToolException.class, () -> queue.call(() -> 1, 10_000));
        assertTrue(System.nanoTime() - begin < TimeUnit.SECONDS.toNanos(2));
        assertEquals(0, queue.pending());
    }

    @Test
    void laFermetureLibereLesAppelsEnAttenteSansAttendreLeDelai() throws Exception {
        for (int round = 0; round < 50; round++) {
            McpQueue queue = new McpQueue();
            CountDownLatch started = new CountDownLatch(1);
            AtomicReference<Throwable> seen = new AtomicReference<>();
            Thread caller = new Thread(() -> {
                started.countDown();
                try {
                    queue.call(() -> 1, 10_000);
                } catch (Throwable e) {
                    seen.set(e);
                }
            });
            caller.start();
            started.await();
            // Fermeture en course avec le dépôt : dans tous les ordres, l'appelant rend la main aussitôt.
            queue.close();
            caller.join(2_000);
            assertFalse(caller.isAlive(), "appelant encore en attente après la fermeture");
            assertTrue(seen.get() instanceof McpToolException, String.valueOf(seen.get()));
            assertEquals(0, queue.pending());
        }
    }
}
