package com.arcadia.dungeon.core.archive;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArchiveTest {

    @Test
    void packNamesRefuseUnsafeValues() {
        assertEquals("mon_pack-2", ArchiveNames.packName(" Mon_Pack-2 "));
        for (String bad : List.of("", "../x", "..", "a/b", "a\\b", "C:x", "nom avec espace", "con", "COM1",
                "arcadia_dungeon_kits", "-x", "x".repeat(49), "é", "%2e%2e", "a.b")) {
            assertNull(ArchiveNames.packName(bad), bad);
        }
        assertEquals("my.ns", ArchiveNames.namespace("my.ns"));
        assertNull(ArchiveNames.namespace("minecraft"));
        assertNull(ArchiveNames.namespace("a..b"));
        assertNull(ArchiveNames.namespace("a:b"));
    }

    @Test
    void entriesStayInside(@TempDir Path dir) {
        assertTrue(ArchiveNames.safeEntry("data/ns/dungeon_quest/a.json"));
        for (String bad : List.of("../a", "/abs", "data/../../x", "data//x", "data\\x", "Data/x", "./x")) {
            assertFalse(ArchiveNames.safeEntry(bad), bad);
        }
        assertThrows(IllegalArgumentException.class, () -> ArchiveNames.inside(dir, "../evil"));
        assertThrows(IllegalArgumentException.class, () -> ArchiveNames.inside(dir, "."));
        assertTrue(ArchiveNames.inside(dir, "ok").startsWith(dir.toAbsolutePath().normalize()));
    }

    @Test
    void removalsRoundTrip() {
        PackRemovals removals = new PackRemovals(Set.of("a:b"), Set.of("c:d/e"));
        assertEquals(removals, PackRemovals.parse("x:y", removals.write()));
        assertThrows(DataException.class, () -> PackRemovals.parse("x:y", "{\"schema_version\":1,\"other\":[]}"));
        assertThrows(DataException.class, () -> PackRemovals.parse("x:y", "{\"schema_version\":1,\"quests\":[\"bad\"]}"));
    }

    @Test
    void historyRotatesAndReloads(@TempDir Path dir) throws Exception {
        HistoryLog log = new HistoryLog(dir, "h", 3);
        for (int i = 0; i < 8; i++) {
            log.append(i, "op", i % 2 == 0 ? "quest" : "loot", "t" + i, "save", "", "v" + i, true, 0);
        }
        assertTrue(log.dirty());
        assertFalse(Files.exists(log.live()));
        log.flush();
        assertFalse(log.dirty());
        // 8 entrées, 3 par fichier : le courant en a 2, le .1 en a 3, les 3 plus anciennes sont oubliées.
        assertEquals(5, log.size());
        assertTrue(Files.exists(log.old()));
        assertEquals(2, Files.readAllLines(log.live()).size());
        HistoryLog reread = new HistoryLog(dir, "h", 3);
        assertEquals(0, reread.load());
        assertEquals(log.all(), reread.all());
        HistoryEntry next = reread.append(9, "op2", "quest", "x", "save", "a", "b", true, 0);
        assertEquals(9, next.id());
        HistoryLog.Page page = reread.page("quest", "", 0, 2);
        assertEquals(2, page.entries().size());
        assertEquals(9, page.entries().get(0).id());
        assertEquals(List.of("op", "op2"), reread.authors());
        assertNotNull(reread.find(4).orElse(null));
        HistoryEntry big = reread.append(10, "op", "quest", "y", "save", "", "x".repeat(HistoryLog.MAX_STATE + 1),
                true, 0);
        assertFalse(big.undoable());
    }
}
