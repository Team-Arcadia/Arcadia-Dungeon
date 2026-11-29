package com.arcadia.dungeon.core;

import com.arcadia.dungeon.core.clazz.ClassDefinition;
import com.arcadia.dungeon.core.clazz.ClassParser;
import com.arcadia.dungeon.core.dungeon.DungeonDefinition;
import com.arcadia.dungeon.core.dungeon.DungeonParser;
import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.function.Executable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Les classes et les donjons livrés avec le mod. */
public final class TestData {

    private TestData() {}

    public static Path directory(String name) {
        return Path.of(System.getProperty("arcadia.testData"), name);
    }

    public static String read(String path) {
        try {
            return Files.readString(Path.of(System.getProperty("arcadia.testData"), path));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String classJson(String name) {
        return read("dungeon_class/" + name + ".json");
    }

    public static ClassDefinition bundledClass(String name) {
        return ClassParser.parse("arcadia_dungeon:" + name, classJson(name));
    }

    public static String dungeonJson() {
        return read("dungeon/test.json");
    }

    public static DungeonDefinition dungeon(String json) {
        return DungeonParser.parse("arcadia_dungeon:test", json);
    }

    public static DungeonDefinition bundledDungeon() {
        return dungeon(dungeonJson());
    }

    /** Remplace un texte qui doit exister : un test ne passe pas parce que rien n'a changé. */
    public static String edit(String json, String from, String to) {
        assertTrue(json.contains(from), "texte absent : " + from);
        return json.replace(from, to);
    }

    /** Le refus nomme ce qui ne va pas. */
    public static void assertRejected(String expected, Executable action) {
        DataException error = assertThrows(DataException.class, action);
        assertTrue(error.getMessage().contains(expected), error.getMessage());
    }
}
