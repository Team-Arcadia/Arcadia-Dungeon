package com.arcadia.dungeon.core.gear;

import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChestTableTest {

    private static final GearBase RING = new GearBase("arcadia_dungeon:focus_ring", GearSlot.RING, "ring", false,
            List.of(GearStat.CRIT));
    private static final GearBase COAT = new GearBase("arcadia_dungeon:copper_coat", GearSlot.ARMOR, "coat", false,
            List.of(GearStat.HEALTH));
    private static final Function<String, Optional<GearBase>> BASES = id -> id.equals(RING.id()) ? Optional.of(RING)
            : id.equals(COAT.id()) ? Optional.of(COAT) : Optional.empty();
    private static final Function<GearSlot, List<GearBase>> SLOTS = slot -> slot == GearSlot.RING ? List.of(RING)
            : slot == GearSlot.ARMOR ? List.of(COAT) : List.of();
    private static final ChestTable.Context DEEP = new ChestTable.Context(5, ChestStyle.EPIC, 2);

    /** Ancien calcul des rouages et de l'expérience (ChestLootService avant les tables). */
    private static final int[] OLD_MIN = {3, 6, 10, 16, 24};
    private static final int[] OLD_SPAN = {4, 5, 7, 10, 14};
    private static final int[] OLD_XP = {6, 10, 16, 24, 36};

    @Test
    void shippedDefaultIsTheOldBehaviour() throws Exception {
        Path file = Path.of(System.getProperty("arcadia.testData"), "dungeon_chest_loot", "default.json");
        ChestTable table = ChestTableJson.parse(ChestTable.DEFAULT_ID, Files.readString(file));
        assertEquals(ChestTable.legacy(ChestTable.DEFAULT_ID), table);
        for (ChestStyle style : ChestStyle.values()) {
            int k = style.ordinal();
            assertEquals(OLD_XP[k], table.xp(style));
            for (long h : new long[]{0, 1, -1, 123456789L, Long.MIN_VALUE, Long.MAX_VALUE, -987654321987L}) {
                assertEquals(OLD_MIN[k] + (int) Math.floorMod(h, (long) OLD_SPAN[k] + 1), table.coins(style, h));
            }
        }
        // Aucune entrée : rien de plus que les pièces du donjon et les objets du marqueur.
        assertTrue(ChestTableRoller.roll(table, DEEP, 42, BASES, SLOTS, "c", 3).items().isEmpty());
    }

    @Test
    void writeThenParseIsIdentical() {
        String json = """
                { "schema_version": 1, "dungeon_gear": false, "marker_items": false, "rolls": { "min": 1, "max": 3 },
                  "item_level_bonus": 2, "rarity": { "rare": 5, "epic": 1 },
                  "coins": { "boss": { "min": 100, "max": 200 } }, "xp": { "common": 0 },
                  "entries": [
                    { "item": "minecraft:bread", "weight": 4, "count": { "min": 2, "max": 5 },
                      "when": { "depth": { "min": 3, "max": 10 }, "styles": ["epic", "boss"], "players": { "min": 2, "max": 4 } } },
                    { "slot": "ring", "weight": 1.5, "rarity": { "min": "rare", "max": "legendary" } },
                    { "gear": "arcadia_dungeon:copper_coat", "weight": 2 } ] }""";
        ChestTable table = ChestTableJson.parse("a:b", json);
        assertEquals(table, ChestTableJson.parse("a:b", ChestTableJson.write(table)));
        assertEquals(table, ChestTableJson.parse("a:b", ChestTableJson.compact(table)));
        assertEquals(new ChestTable.Range(100, 200), table.coins().get(ChestStyle.BOSS.ordinal()));
        assertEquals(0, table.xp(ChestStyle.COMMON));
        assertEquals(16, table.xp(ChestStyle.EPIC));
    }

    @Test
    void invalidTablesAreRefused() {
        String[] bad = {
                "{ \"schema_version\": 1, \"oops\": 1 }",
                "{ \"schema_version\": 1, \"rolls\": { \"min\": 0, \"max\": 9 }, \"entries\": [ { \"item\": \"a:b\", \"weight\": 1 } ] }",
                "{ \"schema_version\": 1, \"rolls\": { \"min\": 2, \"max\": 1 } }",
                "{ \"schema_version\": 1, \"rolls\": { \"min\": 0, \"max\": 1 } }",
                "{ \"schema_version\": 1, \"entries\": [ { \"item\": \"bread\", \"weight\": 1 } ] }",
                "{ \"schema_version\": 1, \"entries\": [ { \"item\": \"a:b\", \"gear\": \"a:c\", \"weight\": 1 } ] }",
                "{ \"schema_version\": 1, \"entries\": [ { \"item\": \"a:b\", \"weight\": 0 } ] }",
                "{ \"schema_version\": 1, \"entries\": [ { \"item\": \"a:b\", \"weight\": 1, \"count\": { \"min\": 1, \"max\": 65 } } ] }",
                "{ \"schema_version\": 1, \"entries\": [ { \"item\": \"a:b\", \"weight\": 1, \"rarity\": { \"min\": \"rare\", \"max\": \"epic\" } } ] }",
                "{ \"schema_version\": 1, \"entries\": [ { \"slot\": \"hat\", \"weight\": 1 } ] }",
                "{ \"schema_version\": 1, \"entries\": [ { \"slot\": \"ring\", \"weight\": 1, \"rarity\": { \"min\": \"epic\", \"max\": \"rare\" } } ] }",
                "{ \"schema_version\": 1, \"entries\": [ { \"slot\": \"ring\", \"weight\": 1, \"when\": { \"styles\": [\"gold\"] } } ] }",
                "{ \"schema_version\": 1, \"coins\": { \"rare\": { \"min\": -1, \"max\": 3 } } }",
                "{ \"schema_version\": 1, \"xp\": { \"rare\": 99999 } }",
                "{ \"schema_version\": 1, \"rarity\": { \"common\": 0 } }",
                "{ \"schema_version\": 2 }",
                "not json",
                "{ \"schema_version\": 1, \"entries\": [ { \"item\": \"a:b\", \"weight\": 1, \"when\": { \"players\": { \"min\": 0, \"max\": 2 } } } ] }"};
        for (String json : bad) {
            assertThrows(DataException.class, () -> ChestTableJson.parse("a:b", json), json);
        }
        assertThrows(DataException.class, () -> ChestTableJson.parse("a:b", " ".repeat(ChestTableJson.MAX_JSON + 1)));
    }

    @Test
    void rollIsDeterministicAndHonoursConditions() {
        ChestTable table = ChestTableJson.parse("a:b", """
                { "schema_version": 1, "rolls": { "min": 4, "max": 4 }, "entries": [
                  { "item": "minecraft:bread", "weight": 1, "count": { "min": 2, "max": 3 }, "when": { "styles": ["epic"] } },
                  { "slot": "ring", "weight": 1, "rarity": { "min": "epic", "max": "epic" }, "when": { "depth": { "min": 0, "max": 2 } } } ] }""");
        ChestTableRoller.Roll a = ChestTableRoller.roll(table, DEEP, 7, BASES, SLOTS, "c", 3);
        assertEquals(a, ChestTableRoller.roll(table, DEEP, 7, BASES, SLOTS, "c", 3));
        // Salle profonde : seule l'entrée du pain est ouverte, 4 tirages de 2 à 3 pains.
        assertEquals(4, a.items().size());
        assertTrue(a.pieces().isEmpty());
        a.items().forEach(item -> assertTrue(item.count() >= 2 && item.count() <= 3));
        // Salle peu profonde et coffre commun : seule la bague, épique.
        ChestTableRoller.Roll b = ChestTableRoller.roll(table, new ChestTable.Context(1, ChestStyle.COMMON, 1), 7,
                BASES, SLOTS, "c", 3);
        assertEquals(4, b.pieces().size());
        b.pieces().forEach(piece -> {
            assertEquals(Rarity.EPIC, piece.rarity());
            assertEquals(RING.id(), piece.baseId());
        });
        // Aucune entrée ouverte : rien.
        ChestTableRoller.Roll none = ChestTableRoller.roll(table, new ChestTable.Context(9, ChestStyle.RARE, 1), 7,
                BASES, SLOTS, "c", 3);
        assertTrue(none.items().isEmpty() && none.pieces().isEmpty());
    }

    @Test
    void simulationIsBoundedAndCountsEverything() {
        ChestTable table = ChestTableJson.parse("a:b", """
                { "schema_version": 1, "rolls": { "min": 1, "max": 1 }, "entries": [
                  { "gear": "arcadia_dungeon:copper_coat", "weight": 1 } ] }""");
        LootTable dungeon = new LootTable(1, 1, 0, Map.of(Rarity.RARE, 1.0), List.of(new LootTable.Entry(RING.id(), 1)));
        ChestTableRoller.Distribution d = ChestTableRoller.simulate(table, dungeon, DEEP, 100_000, 3, BASES, SLOTS,
                "c", 1);
        assertEquals(ChestTableRoller.MAX_SIMULATIONS, d.opened());
        int pieces = 0;
        for (int n : d.rarities()) {
            pieces += n;
        }
        assertEquals(2 * d.opened(), pieces);
        assertTrue(d.rarities()[Rarity.RARE.ordinal()] >= d.opened(), "bague du donjon toujours rare");
        assertEquals(d.opened(), (int) d.objects().get(COAT.id()));
        assertEquals(0, d.empty());
        assertTrue(d.coinsMin() >= 10 && d.coinsMax() <= 17, d.coinsMin() + ".." + d.coinsMax());
        assertEquals(16L * d.opened(), d.xpTotal());
        assertEquals(1, ChestTableRoller.simulate(table, null, DEEP, -5, 3, BASES, SLOTS, "c", 1).opened());
    }

    @Test
    void overridesKeepBadTablesAndApplyOverThePack() {
        ChestTableOverrides.Loaded loaded = ChestTableOverrides.parse("""
                { "schema_version": 1, "tables": {
                    "a:good": { "schema_version": 1, "xp": { "rare": 1 } },
                    "a:bad": { "schema_version": 1, "oops": true } },
                  "removed": [ "a:gone" ] }""");
        assertEquals(1, loaded.problems().size());
        ChestTableOverrides overrides = loaded.overrides();
        assertEquals(List.of("a:bad"), List.copyOf(overrides.setAside()));
        String written = overrides.write();
        assertTrue(written.contains("oops"), "table fausse gardée telle quelle");
        Map<String, ChestTable> pack = new java.util.TreeMap<>(Map.of("a:gone", ChestTable.legacy("a:gone"),
                "a:kept", ChestTable.legacy("a:kept")));
        Map<String, ChestTable> merged = overrides.apply(pack);
        assertFalse(merged.containsKey("a:gone"));
        assertTrue(merged.containsKey("a:kept") && merged.containsKey("a:good"));
        overrides.restore("a:gone");
        assertTrue(overrides.removed().isEmpty());
        assertThrows(DataException.class, () -> ChestTableOverrides.parse("{ \"schema_version\": 1, \"x\": 1 }"));
    }
}
