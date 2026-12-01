package com.arcadia.dungeon.core.gear;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChestStyleTest {

    @Test
    void askedStyleWins() {
        assertEquals(ChestStyle.EPIC, ChestStyle.choose("epic", 1, 2, 0, true));
        assertEquals(ChestStyle.BOSS, ChestStyle.choose(ChestStyle.AUTO, 1, 2, 0, true));
        assertEquals(ChestStyle.BOSS, ChestStyle.choose(null, 1, 2, 0, true));
        assertNull(ChestStyle.byId("auto"));
        assertEquals(ChestStyle.LEGENDARY, ChestStyle.byOrdinal(3));
        assertNull(ChestStyle.byOrdinal(9));
    }

    @Test
    void autoIsDeterministicAndRicherDeeper() {
        assertEquals(ChestStyle.choose(null, 42, 1234, 3, false), ChestStyle.choose(null, 42, 1234, 3, false));
        Map<ChestStyle, Integer> shallow = new EnumMap<>(ChestStyle.class);
        Map<ChestStyle, Integer> deep = new EnumMap<>(ChestStyle.class);
        for (int i = 0; i < 20_000; i++) {
            shallow.merge(ChestStyle.choose(null, i, i * 31L + 7, 0, false), 1, Integer::sum);
            deep.merge(ChestStyle.choose(null, i, i * 31L + 7, 8, false), 1, Integer::sum);
        }
        assertTrue(shallow.get(ChestStyle.COMMON) > 10_000, "commun d'abord : " + shallow);
        assertTrue(shallow.getOrDefault(ChestStyle.LEGENDARY, 0) > 200, "légendaire possible : " + shallow);
        assertTrue(deep.get(ChestStyle.COMMON) < shallow.get(ChestStyle.COMMON), "plus beau en profondeur");
        assertNull(shallow.get(ChestStyle.BOSS), "boss réservé à sa salle");
    }
}
