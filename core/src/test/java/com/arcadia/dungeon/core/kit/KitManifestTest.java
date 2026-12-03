package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.TestKits;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.grid.Cell;
import com.arcadia.dungeon.core.grid.Side;
import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerParser;
import com.arcadia.dungeon.core.kit.marker.MarkerWriter;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Écriture des marqueurs et réécriture d'un manifeste par l'éditeur de salles. */
class KitManifestTest {

    @Test
    void writtenMarkersReadBackIdentical() {
        Kit kit = TestKits.bundled();
        for (PieceDefinition piece : kit.pieces()) {
            List<Marker> again = MarkerParser.parse(MarkerWriter.write(piece.markers()), piece.id());
            assertEquals(piece.markers(), again, piece.id());
        }
    }

    @Test
    void secondsAndDefaultsSurviveTheRoundTrip() {
        String json = """
                [ { "id": "zone", "type": "trigger_zone", "box": { "min": [1, 5, 1], "max": [2, 5, 2] },
                    "params": { "once": false, "cooldown_seconds": 0.3 }, "links": ["jet"] },
                  { "id": "jet", "type": "fire_jet", "pos": [0, 6, 7], "facing": "east", "params": { "trigger": "linked" } } ]
                """;
        List<Marker> markers = MarkerParser.parse(JsonParser.parseString(json), "p");
        JsonObject zone = MarkerWriter.write(markers.getFirst());
        assertEquals(0.3, zone.getAsJsonObject("params").get("cooldown_seconds").getAsDouble(), 1e-9);
        // Les défauts ne sont pas écrits : interval_seconds d'un piège linked serait refusé.
        assertFalse(MarkerWriter.write(markers.get(1)).getAsJsonObject("params").has("interval_seconds"));
        assertEquals(markers, MarkerParser.parse(MarkerWriter.write(markers), "p"));
    }

    @Test
    void manifestKeepsEverythingButTheMarkersAndBumpsTheVersion() {
        JsonObject manifest = JsonParser.parseString(TestKits.json()).getAsJsonObject();
        Kit before = KitParser.parse(TestKits.json());
        PieceDefinition treasure = before.piece("treasure");
        List<Marker> markers = new ArrayList<>(treasure.markers());
        markers.removeLast();
        JsonObject after = KitManifest.withMarkers(manifest, "treasure", markers);
        Kit kit = KitParser.parse(KitManifest.format(after));
        assertEquals(before.version() + 1, kit.version());
        assertEquals(markers, kit.piece("treasure").markers());
        assertEquals(before.pieces().size(), kit.pieces().size());
        for (int i = 0; i < before.pieces().size(); i++) {
            PieceDefinition a = before.pieces().get(i);
            PieceDefinition b = kit.pieces().get(i);
            assertEquals(a.id(), b.id());
            assertEquals(a.weight(), b.weight());
            assertEquals(a.exits(), b.exits());
            if (!a.id().equals("treasure")) {
                assertEquals(a.markers(), b.markers());
            }
        }
        // Le manifeste d'origine n'est pas modifié.
        assertEquals(before.version(), manifest.get("version").getAsInt());
    }

    @Test
    void invalidResultIsRefusedWithTheReason() {
        JsonObject manifest = JsonParser.parseString(TestKits.json()).getAsJsonObject();
        List<Marker> lonelyLever = MarkerParser.parse(JsonParser.parseString(
                "[ { \"id\": \"lever\", \"type\": \"lever\", \"pos\": [4, 6, 7] } ]"), "treasure");
        KitException e = assertThrows(KitException.class,
                () -> KitManifest.withMarkers(manifest, "treasure", lonelyLever));
        assertTrue(e.getMessage().contains("marker_needs_link"), e.getMessage());
        assertThrows(KitException.class, () -> KitManifest.withMarkers(manifest, "nope", List.of()));
    }

    @Test
    void doorOpeningFollowsTheContract() {
        List<BlockPoint> north = Doors.opening(new Exit(Side.NORTH, Cell.ZERO));
        assertEquals(30, north.size());
        assertTrue(north.contains(new BlockPoint(5, 5, 0)));
        assertTrue(north.contains(new BlockPoint(10, 9, 0)));
        List<BlockPoint> east = Doors.opening(new Exit(Side.EAST, new Cell(1, 1, 0)));
        assertTrue(east.contains(new BlockPoint(31, 21, 5)));
        assertTrue(east.stream().allMatch(p -> p.x() == 31 && p.y() >= 21 && p.y() <= 25));
    }
}
