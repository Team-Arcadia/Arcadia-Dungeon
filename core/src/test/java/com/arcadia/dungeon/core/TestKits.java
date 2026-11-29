package com.arcadia.dungeon.core;

import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.KitParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Le kit livré avec le mod. */
public final class TestKits {

    private TestKits() {}

    public static String json() {
        try {
            return Files.readString(Path.of(System.getProperty("arcadia.testKit")));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Kit bundled() {
        return KitParser.parse(json());
    }
}
