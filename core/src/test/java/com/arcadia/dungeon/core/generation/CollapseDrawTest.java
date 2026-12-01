package com.arcadia.dungeon.core.generation;

import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.kit.marker.MarkerType;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Éboulements facultatifs ({@code collapse}, {@code chance}) tirés par la seed comme les pièges ({@link TrapDraw}). */
class CollapseDrawTest {

    private static List<Marker> markers(double chance, boolean withTrap) {
        String collapse = "{ \"id\": \"fall\", \"type\": \"collapse\", \"box\": { \"min\": [2, 4, 2], \"max\": [6, 6, 6] },"
                + " \"params\": { \"chance\": " + chance + " } }";
        String trap = "{ \"id\": \"saw\", \"type\": \"trap\", \"pos\": [8, 4, 8], \"facing\": \"north\","
                + " \"params\": { \"kind\": \"saw_rail\", \"chance\": 0.5 } }";
        String zone = "{ \"id\": \"zone\", \"type\": \"trigger_zone\", \"box\": { \"min\": [1, 4, 1], \"max\": [2, 5, 2] },"
                + " \"links\": [\"fall\"] }";
        return MarkerParser.parse(JsonParser.parseString("[" + collapse + ", " + zone + (withTrap ? ", " + trap : "")
                + "]"), "p");
    }

    private static boolean kept(List<Marker> markers) {
        return markers.stream().anyMatch(m -> m.type() == MarkerType.COLLAPSE);
    }

    @Test
    void sameSeedSameResultAndChanceIsRespected() {
        int keptCount = 0;
        int seeds = 2000;
        for (long seed = 0; seed < seeds; seed++) {
            boolean first = kept(TrapDraw.draw(markers(0.3, false), seed, 3, 0, false));
            assertEquals(first, kept(TrapDraw.draw(markers(0.3, false), seed, 3, 0, false)), "seed " + seed);
            keptCount += first ? 1 : 0;
        }
        double share = keptCount / (double) seeds;
        assertTrue(share > 0.25 && share < 0.35, "part gardée " + share);
    }

    @Test
    void certainCollapseIsAlwaysKeptAndFreeRoomsHaveNone() {
        for (long seed = 0; seed < 200; seed++) {
            assertTrue(kept(TrapDraw.draw(markers(1, false), seed, 2, 0, false)));
            assertTrue(!kept(TrapDraw.draw(markers(1, false), seed, 2, 0, true)));
        }
    }

    @Test
    void droppedCollapseTakesItsLinkingZoneAlong() {
        for (long seed = 0; seed < 200; seed++) {
            List<Marker> drawn = TrapDraw.draw(markers(0.05, false), seed, 1, 0, false);
            if (!kept(drawn)) {
                assertTrue(drawn.stream().noneMatch(m -> m.type() == MarkerType.TRIGGER_ZONE), "zone orpheline");
                return;
            }
        }
        throw new AssertionError("aucun éboulement retiré sur 200 seeds à 5 %");
    }

    @Test
    void collapsesDoNotShiftTrapDraws() {
        for (long seed = 0; seed < 300; seed++) {
            boolean withCollapse = TrapDraw.draw(markers(0.5, true), seed, 4, 0, false).stream()
                    .anyMatch(m -> m.id().equals("saw"));
            String trapOnly = "[{ \"id\": \"saw\", \"type\": \"trap\", \"pos\": [8, 4, 8], \"facing\": \"north\","
                    + " \"params\": { \"kind\": \"saw_rail\", \"chance\": 0.5 } }]";
            boolean alone = TrapDraw.draw(MarkerParser.parse(JsonParser.parseString(trapOnly), "p"), seed, 4, 0, false)
                    .stream().anyMatch(m -> m.id().equals("saw"));
            assertEquals(alone, withCollapse, "seed " + seed);
        }
    }
}
