package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.TestKits;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KitParserTest {

    @Test
    void readsTheBundledKit() {
        Kit kit = TestKits.bundled();
        assertEquals(13, kit.pieces().size());
        assertEquals(PieceKind.BOSS, kit.piece("boss_room").kind());
        assertEquals(2, kit.piece("stairs").size().y());
    }

    @Test
    void rejectsBrokenJson() {
        assertThrows(KitException.class, () -> KitParser.parse("{ pas du json"));
        assertThrows(KitException.class, () -> KitParser.parse("[]"));
    }

    @Test
    void rejectsAnUnknownSchema() {
        String json = TestKits.json().replace("\"schema_version\": 2", "\"schema_version\": 9");
        assertTrue(!json.equals(TestKits.json()), "schema_version introuvable dans le kit livré");
        assertThrows(KitException.class, () -> KitParser.parse(json));
        assertThrows(KitException.class, () -> KitParser.parse(TestKits.json().replace("\"schema_version\": 2", "\"schema_version\": 0")));
    }

    @Test
    void rejectsAnExitInsideThePiece() {
        // La seconde porte de l'escalier ne peut pas être au nord de l'étage d'une pièce d'une cellule.
        String json = TestKits.json().replaceFirst("\"size\": \\[\\s*1,\\s*2,\\s*1\\s*]", "\"size\": [1, 1, 1]");
        KitException error = assertThrows(KitException.class, () -> KitParser.parse(json));
        assertTrue(error.getMessage().contains("stairs"), error.getMessage());
    }

    @Test
    void requiresAnUnlimitedDeadEnd() {
        String json = TestKits.json().replace("\"id\": \"dead_end\"", "\"id\": \"dead_end_x\"")
                .replaceFirst("(\"id\": \"dead_end_x\"[\\s\\S]*?\"max_count\": )0", "$11");
        KitException error = assertThrows(KitException.class, () -> KitParser.parse(json));
        assertTrue(error.getMessage().contains("dead_end"), error.getMessage());
    }
}
