package com.arcadia.dungeon.player;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntSupplier;

/**
 * Tailles des tables internes du serveur (joueurs en mémoire, limiteurs, parties suivies...), lues par
 * {@code /arcadia_dungeon perf} et par les tests de fuite. Lecture sur le thread serveur seulement.
 */
public final class Diagnostics {

    private static final Map<String, IntSupplier> TABLES = new LinkedHashMap<>();

    private Diagnostics() {}

    /** Ajoute (ou remplace) une table suivie. */
    public static void track(String name, IntSupplier size) {
        TABLES.put(name, size);
    }

    /** Taille de chaque table, dans l'ordre d'ajout. */
    public static Map<String, Integer> sizes() {
        Map<String, Integer> sizes = new LinkedHashMap<>();
        TABLES.forEach((name, size) -> {
            int value;
            try {
                value = size.getAsInt();
            } catch (RuntimeException e) {
                value = -1;
            }
            sizes.put(name, value);
        });
        return Collections.unmodifiableMap(sizes);
    }
}
