package com.arcadia.dungeon.core.mcp;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Jeton du serveur de pilotage : stable dans son fichier, remplacé seulement sur demande. */
class McpTokenTest {

    @Test
    void tokenStaysTheSameBetweenActivations(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config").resolve("mcp-token.txt");
        String first = McpToken.loadOrCreate(file);
        assertTrue(McpToken.valid(first));
        assertEquals(first, Files.readString(file));
        assertEquals(first, McpToken.loadOrCreate(file));
        assertEquals(first, McpToken.loadOrCreate(file));
        assertFalse(Files.exists(file.resolveSibling("mcp-token.txt.tmp")));
    }

    @Test
    void regenerateReplacesTheToken(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("mcp-token.txt");
        String first = McpToken.loadOrCreate(file);
        String second = McpToken.regenerate(file);
        assertTrue(McpToken.valid(second));
        assertNotEquals(first, second);
        assertEquals(second, McpToken.loadOrCreate(file));
        assertTrue(McpToken.matches(second, "Bearer " + second));
        assertFalse(McpToken.matches(second, "Bearer " + first));
    }

    @Test
    void damagedFileGetsAFreshToken(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("mcp-token.txt");
        for (String bad : new String[] {"", "abc", "g".repeat(64), "A".repeat(64), "0".repeat(63), "0".repeat(65),
                "x".repeat(5000)}) {
            Files.writeString(file, bad);
            String token = McpToken.loadOrCreate(file);
            assertTrue(McpToken.valid(token), bad);
            assertNotEquals(bad, token);
            assertEquals(token, Files.readString(file));
        }
        // Un saut de ligne ajouté à la main ne change rien.
        String kept = McpToken.loadOrCreate(file);
        Files.writeString(file, kept + "\n");
        assertEquals(kept, McpToken.loadOrCreate(file));
    }

    @Test
    void validAcceptsOnlyLowercaseHexOfTheRightLength() {
        assertTrue(McpToken.valid(McpToken.generate()));
        assertFalse(McpToken.valid(null));
        assertFalse(McpToken.valid("0".repeat(62) + "zz"));
    }
}
