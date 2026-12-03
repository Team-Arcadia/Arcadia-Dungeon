package com.arcadia.dungeon.core.mcp;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class McpUploadsTest {

    @Test
    void chunksAreJoinedInOrder() {
        McpUploads uploads = new McpUploads(100);
        McpUploads.Upload u = uploads.begin("bbmodel");
        assertTrue(u.id.matches("[0-9a-f]{16}"));
        uploads.append(u.id, 0, "abc");
        uploads.append(u.id, 1, "def");
        assertThrows(McpToolException.class, () -> uploads.append(u.id, 1, "again"), "morceau rejoué");
        assertThrows(McpToolException.class, () -> uploads.append(u.id, 3, "skip"), "morceau sauté");
        McpUploads.Upload done = uploads.commit(u.id);
        assertEquals("abcdef", uploads.text(done));
        assertEquals(2, done.chunks());
        assertEquals("bbmodel", done.format);
        assertThrows(McpToolException.class, () -> uploads.commit(u.id), "envoi validé deux fois");
    }

    @Test
    void totalIsBoundedAndOpenUploadsAreCapped() {
        McpUploads uploads = new McpUploads(10);
        McpUploads.Upload a = uploads.begin("geo");
        uploads.append(a.id, 0, "12345");
        assertThrows(McpToolException.class, () -> uploads.append(a.id, 1, "123456"));
        // Un envoi trop long est jeté.
        assertThrows(McpToolException.class, () -> uploads.append(a.id, 1, "1"));
        McpUploads.Upload b = uploads.begin("geo");
        McpUploads.Upload c = uploads.begin("geo");
        assertNotEquals(b.id, c.id);
        assertThrows(McpToolException.class, () -> uploads.begin("geo"), "troisième envoi ouvert");
        assertTrue(uploads.abort(b.id));
        assertFalse(uploads.abort(b.id));
        uploads.begin("geo");
        assertEquals(McpUploads.MAX_OPEN, uploads.openCount());
    }

    @Test
    void idleUploadsExpire() {
        AtomicLong now = new AtomicLong(1000);
        McpUploads uploads = new McpUploads(10, now::get);
        McpUploads.Upload a = uploads.begin("png_base64");
        now.addAndGet(McpUploads.IDLE_MS + 1);
        assertEquals(0, uploads.openCount());
        assertThrows(McpToolException.class, () -> uploads.append(a.id, 0, "x"));
    }
}
