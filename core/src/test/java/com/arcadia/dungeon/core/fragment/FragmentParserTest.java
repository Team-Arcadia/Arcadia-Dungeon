package com.arcadia.dungeon.core.fragment;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FragmentParserTest {

    private static String json(String extra) {
        return "{ \"schema_version\": 1, \"dungeon\": \"arcadia_dungeon:peaks\", \"order\": 3,"
                + " \"title\": \"a.title\", \"text\": \"a.text\"" + extra + " }";
    }

    @Test
    void readsFieldsWithDefaultXp() {
        FragmentDefinition f = FragmentParser.parse("x:f", json(""));
        assertEquals("arcadia_dungeon:peaks", f.dungeon());
        assertEquals(3, f.order());
        assertEquals("a.title", f.title());
        assertEquals("a.text", f.text());
        assertEquals(FragmentDefinition.DEFAULT_XP, f.xp());
        assertEquals(25, FragmentParser.parse("x:f", json(", \"xp\": 25")).xp());
    }

    @Test
    void refusesBadValues() {
        assertThrows(DataException.class, () -> FragmentParser.parse("x:f", json(", \"xp\": -1")));
        assertThrows(DataException.class, () -> FragmentParser.parse("x:f", json(", \"other\": 1")));
        assertThrows(DataException.class, () -> FragmentParser.parse("x:f",
                json("").replace("\"order\": 3", "\"order\": 0")));
        assertThrows(DataException.class, () -> FragmentParser.parse("x:f",
                json("").replace("arcadia_dungeon:peaks", "Peaks")));
        assertThrows(DataException.class, () -> FragmentParser.parse("x:f",
                json("").replace("a.text", "Some text")));
        assertThrows(DataException.class, () -> FragmentParser.parse("x:f",
                json("").replace("\"schema_version\": 1", "\"schema_version\": 2")));
    }

    @Test
    void sameOrderInADungeonIsAProblem() {
        FragmentDefinition a = FragmentParser.parse("x:a", json(""));
        FragmentDefinition b = FragmentParser.parse("x:b", json(""));
        FragmentDefinition c = FragmentParser.parse("x:c", json("").replace("\"order\": 3", "\"order\": 4"));
        assertEquals(1, FragmentParser.problems(List.of(a, b, c)).size());
        assertTrue(FragmentParser.problems(List.of(a, c)).isEmpty());
    }

    /** Les huit fragments des Cimes livrés avec le mod se lisent et se suivent de 1 à 8. */
    @Test
    void shippedPeaksFragmentsParse() throws Exception {
        Path dir = Path.of(System.getProperty("arcadia.testData"), "dungeon_fragment");
        List<FragmentDefinition> all = new ArrayList<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".json")).toList()) {
                String name = file.getFileName().toString().replace(".json", "");
                all.add(FragmentParser.parse("arcadia_dungeon:" + name, Files.readString(file)));
            }
        }
        List<FragmentDefinition> peaks = all.stream().filter(f -> f.dungeon().equals("arcadia_dungeon:peaks")).toList();
        assertEquals(8, peaks.size());
        assertTrue(FragmentParser.problems(all).isEmpty());
        for (FragmentDefinition f : peaks) {
            assertEquals("arcadia_dungeon:peaks_fragment_" + f.order(), f.id());
        }
    }
}
