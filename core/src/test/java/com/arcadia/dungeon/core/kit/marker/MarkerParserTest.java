package com.arcadia.dungeon.core.kit.marker;

import com.arcadia.dungeon.core.TestKits;
import com.arcadia.dungeon.core.grid.BlockPoint;
import com.arcadia.dungeon.core.kit.Kit;
import com.arcadia.dungeon.core.kit.KitException;
import com.arcadia.dungeon.core.kit.KitParser;
import com.arcadia.dungeon.core.kit.PieceDefinition;
import com.arcadia.dungeon.core.kit.Points;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarkerParserTest {

    /** Un marqueur de chaque type, tous valides ensemble dans une pièce de 16 blocs. */
    private static final String ALL = """
            [
              { "id": "mobs", "type": "mob_spawn", "pos": [3, 5, 3], "params": { "group": "minecraft:skeleton", "weight": 3 } },
              { "id": "mobs_b", "type": "mob_spawn", "pos": [12, 5, 3] },
              { "id": "chest", "type": "chest", "pos": [7, 5, 14], "facing": "north",
                "params": { "items": [ { "item": "minecraft:bread", "count": 3 }, { "item": "minecraft:emerald" } ] } },
              { "id": "rest", "type": "rest_point", "pos": [8, 5, 8], "params": { "radius": 3, "safe": false } },
              { "id": "arrows", "type": "arrow_trap", "pos": [0, 6, 7], "facing": "east",
                "params": { "interval_seconds": 1.5, "damage": 3 } },
              { "id": "spikes", "type": "spike_trap", "box": { "min": [4, 5, 4], "max": [6, 5, 6] }, "params": { "trigger": "linked" } },
              { "id": "flames", "type": "fire_jet", "pos": [15, 5, 9], "facing": "west", "params": { "trigger": "linked", "length": 5 } },
              { "id": "pit", "type": "pit", "box": { "min": [9, 4, 9], "max": [10, 4, 10] }, "params": { "restore_seconds": 0 } },
              { "id": "door", "type": "hidden_door", "box": { "min": [6, 5, 15], "max": [9, 8, 15] },
                "params": { "sound": "minecraft:block.stone.break", "close_after_seconds": 10 } },
              { "id": "lever", "type": "lever", "pos": [4, 6, 14], "facing": "north", "links": ["door"] },
              { "id": "plate", "type": "trigger_zone", "box": { "min": [7, 5, 7], "max": [8, 5, 8] },
                "links": ["spikes", "flames", "wave", "door"] },
              { "id": "wave", "type": "wave_trigger", "pos": [8, 5, 2], "params": { "count": 4 }, "links": ["mobs", "mobs_b"] },
              { "id": "rift", "type": "trap", "box": { "min": [11, 5, 11], "max": [13, 5, 13] },
                "params": { "kind": "collapse_rift", "trigger": "plate", "power": 1.5 } },
              { "id": "stele", "type": "fragment", "pos": [2, 5, 12], "facing": "south",
                "params": { "fragment": "arcadia_dungeon:peaks_fragment_1" } },
              { "id": "chain", "type": "decor", "pos": [8, 12, 8], "params": { "kind": "chain", "length": 5 } },
              { "id": "slide", "type": "collapse", "box": { "min": [1, 5, 8], "max": [3, 5, 9] }, "params": { "hits": 4 } }
            ]""";

    @Test
    void readsEveryTypeWithTypedParamsAndDefaults() {
        List<Marker> markers = parse(ALL);
        // Chaque type sauf boss_spawn (réservé aux salles de boss), mob_spawn deux fois.
        assertEquals(16, markers.size());
        for (MarkerType type : MarkerType.values()) {
            assertEquals(type != MarkerType.BOSS_SPAWN, markers.stream().anyMatch(m -> m.type() == type), type.id());
        }
        assertTrue(MarkerValidator.problems("p", markers, 16, 16, 16).isEmpty(),
                MarkerValidator.problems("p", markers, 16, 16, 16).toString());

        Marker mobs = markers.getFirst();
        assertEquals("minecraft:skeleton", mobs.params().text("group"));
        assertEquals(3, mobs.params().integer("weight"));
        assertEquals(1, markers.get(1).params().integer("weight"));

        Marker arrows = find(markers, "arrows");
        assertEquals(Facing.EAST, arrows.facing());
        assertEquals(30, arrows.params().ticks("interval_seconds"));
        assertEquals(3.0, arrows.params().number("damage"));
        assertEquals(1.6, arrows.params().number("speed"));
        assertEquals("cyclic", arrows.params().text("trigger"));

        Marker spikes = find(markers, "spikes");
        assertTrue(spikes.isBox());
        assertEquals(new BlockPoint(4, 5, 4), spikes.min());
        assertEquals(9, spikes.volume());
        assertEquals(10, spikes.params().ticks("delay_seconds"));

        Marker chest = find(markers, "chest");
        assertEquals(List.of(new ParamSpec.ItemSpec("minecraft:bread", 3), new ParamSpec.ItemSpec("minecraft:emerald", 1)),
                chest.params().items("items"));
        assertNull(chest.params().text("loot_table"));

        assertEquals(List.of("door"), find(markers, "lever").links());
        assertTrue(find(markers, "plate").params().bool("once"));
        assertEquals("step", find(markers, "pit").params().text("trigger"));
        assertFalse(find(markers, "rest").params().bool("safe"));
    }

    @Test
    void rejectsUnknownTypeFieldOrParam() {
        assertReason("type inconnu « catapult »", "[{ \"id\": \"a\", \"type\": \"catapult\", \"pos\": [1, 1, 1] }]");
        assertReason("champ inconnu « colour »", "[{ \"id\": \"a\", \"type\": \"lever\", \"pos\": [1, 1, 1], \"colour\": 1 }]");
        assertReason("paramètre inconnu « speed »",
                "[{ \"id\": \"a\", \"type\": \"spike_trap\", \"pos\": [1, 1, 1], \"params\": { \"speed\": 2 } }]");
        assertReason("id « Bad Id » invalide", "[{ \"id\": \"Bad Id\", \"type\": \"lever\", \"pos\": [1, 1, 1] }]");
    }

    @Test
    void rejectsInvalidParams() {
        assertReason("paramètre damage invalide : hors limites",
                "[{ \"id\": \"a\", \"type\": \"spike_trap\", \"pos\": [1, 1, 1], \"params\": { \"damage\": 500 } }]");
        assertReason("paramètre length invalide : un entier est attendu",
                "[{ \"id\": \"a\", \"type\": \"fire_jet\", \"pos\": [1, 1, 1], \"facing\": \"up\", \"params\": { \"length\": 2.5 } }]");
        assertReason("paramètre trigger invalide : valeur « step » inconnue",
                "[{ \"id\": \"a\", \"type\": \"arrow_trap\", \"pos\": [1, 1, 1], \"facing\": \"up\", \"params\": { \"trigger\": \"step\" } }]");
        assertReason("paramètre loot_table invalide : identifiant complet attendu",
                "[{ \"id\": \"a\", \"type\": \"chest\", \"pos\": [1, 1, 1], \"params\": { \"loot_table\": \"chests\" } }]");
        assertReason("count de minecraft:bread : entier de 1 à 64 attendu",
                "[{ \"id\": \"a\", \"type\": \"chest\", \"pos\": [1, 1, 1], \"params\": { \"items\": [ { \"item\": \"minecraft:bread\", \"count\": 99 } ] } }]");
        assertReason("demande facing", "[{ \"id\": \"a\", \"type\": \"arrow_trap\", \"pos\": [1, 1, 1] }]");
        assertReason("facing ne sert pas pour pit", "[{ \"id\": \"a\", \"type\": \"pit\", \"pos\": [1, 1, 1], \"facing\": \"up\" }]");
        assertReason("facing de chest doit être horizontal",
                "[{ \"id\": \"a\", \"type\": \"chest\", \"pos\": [1, 1, 1], \"facing\": \"up\" }]");
        assertReason("est un point, pos est attendu",
                "[{ \"id\": \"a\", \"type\": \"lever\", \"box\": { \"min\": [1, 1, 1], \"max\": [2, 2, 2] } }]");
        assertReason("box.min doit être inférieur",
                "[{ \"id\": \"a\", \"type\": \"pit\", \"box\": { \"min\": [3, 1, 1], \"max\": [2, 2, 2] } }]");
        assertReason("pos ou box est attendu", "[{ \"id\": \"a\", \"type\": \"pit\" }]");
    }

    @Test
    void validatorExplainsEachProblem() {
        assertProblem("position hors de la pièce", "[{ \"id\": \"a\", \"type\": \"mob_spawn\", \"pos\": [16, 5, 3] }]");
        assertProblem("position hors de la pièce",
                "[{ \"id\": \"a\", \"type\": \"pit\", \"box\": { \"min\": [0, -1, 0], \"max\": [2, 0, 2] } }]");
        assertProblem("lien cassé vers « ghost »",
                "[{ \"id\": \"a\", \"type\": \"lever\", \"pos\": [1, 1, 1], \"links\": [\"ghost\"] }]");
        assertProblem("lever ne peut pas se lier à chest",
                "[{ \"id\": \"a\", \"type\": \"lever\", \"pos\": [1, 1, 1], \"links\": [\"c\"] },"
                        + " { \"id\": \"c\", \"type\": \"chest\", \"pos\": [2, 1, 1], \"params\": { \"loot_table\": \"minecraft:x\" } }]");
        assertProblem("sans lien ne déclenche rien", "[{ \"id\": \"a\", \"type\": \"lever\", \"pos\": [1, 1, 1] }]");
        assertProblem("identifiant de marqueur en double",
                "[{ \"id\": \"a\", \"type\": \"mob_spawn\", \"pos\": [1, 1, 1] }, { \"id\": \"a\", \"type\": \"mob_spawn\", \"pos\": [2, 1, 1] }]");
        assertProblem("aucune trigger_zone ne le déclenche",
                "[{ \"id\": \"a\", \"type\": \"spike_trap\", \"pos\": [1, 1, 1], \"params\": { \"trigger\": \"linked\" } }]");
        assertProblem("doit avoir trigger: linked",
                "[{ \"id\": \"z\", \"type\": \"trigger_zone\", \"pos\": [1, 1, 1], \"links\": [\"s\"] },"
                        + " { \"id\": \"s\", \"type\": \"spike_trap\", \"pos\": [2, 1, 1] }]");
        assertProblem("loot_table ou items, pas les deux ni aucun", "[{ \"id\": \"c\", \"type\": \"chest\", \"pos\": [1, 1, 1] }]");
        assertProblem("interval_seconds ne sert qu'avec trigger: cyclic",
                "[{ \"id\": \"z\", \"type\": \"trigger_zone\", \"pos\": [1, 1, 1], \"links\": [\"f\"] },"
                        + " { \"id\": \"f\", \"type\": \"fire_jet\", \"pos\": [2, 1, 1], \"facing\": \"up\","
                        + " \"params\": { \"trigger\": \"linked\", \"interval_seconds\": 2 } }]");
        assertProblem("zone de 1100 blocs",
                "[{ \"id\": \"d\", \"type\": \"hidden_door\", \"box\": { \"min\": [0, 0, 0], \"max\": [10, 9, 9] } }]");
        assertProblem("un marqueur ne peut pas se lier à lui-même",
                "[{ \"id\": \"z\", \"type\": \"trigger_zone\", \"pos\": [1, 1, 1], \"links\": [\"z\"] }]");
    }

    @Test
    void theKitRefusesABrokenMarkerAndNamesIt() {
        String json = TestKits.json().replace("\"links\": [\n            \"vault_door\"", "\"links\": [\n            \"vault_dor\"");
        assertTrue(!json.equals(TestKits.json()), "le kit livré a changé : adapter le test");
        KitException error = assertThrows(KitException.class, () -> KitParser.parse(json));
        assertTrue(error.getMessage().contains("treasure, marqueur vault_lever : lien cassé vers « vault_dor »"),
                error.getMessage());
    }

    @Test
    void schemaOneIsStillReadWithoutMarkers() {
        JsonObject root = JsonParser.parseString(TestKits.json()).getAsJsonObject();
        root.addProperty("schema_version", 1);
        for (JsonElement element : root.getAsJsonArray("pieces")) {
            JsonObject piece = element.getAsJsonObject();
            piece.remove("markers");
            piece.add("markers", piece.remove("points"));
        }
        Kit old = KitParser.parse(root.toString());
        Kit current = TestKits.bundled();
        assertEquals(current.pieces().size(), old.pieces().size());
        for (PieceDefinition piece : old.pieces()) {
            assertTrue(piece.markers().isEmpty(), piece.id());
            assertEquals(current.piece(piece.id()).points(), piece.points(), piece.id());
        }
        assertEquals(2, old.piece("entrance").points(Points.PLAYER_SPAWNS).size());
    }

    @Test
    void schemaTwoRefusesPointsInsideMarkers() {
        String json = TestKits.json().replaceFirst("\"points\"", "\"markers\"");
        KitException error = assertThrows(KitException.class, () -> KitParser.parse(json));
        assertTrue(error.getMessage().contains("markers doit être une liste"), error.getMessage());
    }

    @Test
    void theBundledKitCarriesItsMarkers() {
        Kit kit = TestKits.bundled();
        assertEquals(3, kit.version());
        PieceDefinition treasure = kit.piece("treasure");
        assertTrue(treasure.hasMarker(MarkerType.HIDDEN_DOOR) && treasure.hasMarker(MarkerType.LEVER)
                && treasure.hasMarker(MarkerType.CHEST));
        assertTrue(kit.piece("trap_room").hasMarker(MarkerType.ARROW_TRAP));
        assertTrue(kit.piece("pillar_room").hasMarker(MarkerType.MOB_SPAWN));
        assertTrue(kit.piece("pillar_room").points(Points.WAVE_SPAWNS).isEmpty());
    }

    // ---------------------------------------------------------------- outils

    static List<Marker> parse(String json) {
        return MarkerParser.parse(JsonParser.parseString(json), "p");
    }

    private static Marker find(List<Marker> markers, String id) {
        return markers.stream().filter(m -> m.id().equals(id)).findFirst().orElseThrow();
    }

    private static void assertReason(String expected, String json) {
        KitException error = assertThrows(KitException.class, () -> parse(json));
        assertTrue(error.getMessage().contains(expected), error.getMessage());
        assertTrue(error.getMessage().startsWith("p, marqueur") || error.getMessage().startsWith("p :"), error.getMessage());
    }

    private static void assertProblem(String expected, String json) {
        List<String> problems = MarkerValidator.problems("p", parse(json), 16, 16, 16);
        assertTrue(problems.stream().anyMatch(p -> p.contains(expected)), problems.toString());
    }
}
