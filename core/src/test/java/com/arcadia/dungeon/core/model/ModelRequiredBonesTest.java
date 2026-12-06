package com.arcadia.dungeon.core.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelRequiredBonesTest {

    @Test
    void listeLesOsRequisAbsentsSansDoublon() {
        assertEquals(List.of("gear", "core"),
                RequiredBones.placeholders(List.of("body", "gear", "arm_r", "core", "gear"), List.of("body", "arm_r")));
        assertEquals(List.of(), RequiredBones.placeholders(List.of("body"), List.of("body", "head")));
    }

    @Test
    void rattacheAuParentDuGabaritSinonALaRacine() {
        Map<String, String> template = Map.of("body", "", "gear", "body", "plate_r", "gear", "core", "chest");
        Map<String, String> out = RequiredBones.placeholders(List.of("plate_r", "gear", "core"), List.of("body"),
                template);
        assertEquals(List.of("gear", "plate_r", "core"), List.copyOf(out.keySet()));
        assertEquals("body", out.get("gear"));
        assertEquals("gear", out.get("plate_r"));
        assertEquals("", out.get("core"));
    }

    @Test
    void remonteLaChaineJusquAuPremierOsPresent() {
        Map<String, String> template = Map.of("plate_l", "gear", "gear", "body");
        assertEquals(Map.of("plate_l", "body"),
                RequiredBones.placeholders(List.of("plate_l"), List.of("body"), template));
    }
}
