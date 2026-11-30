package com.arcadia.dungeon.core.gear;

import com.arcadia.dungeon.core.TestData;
import com.arcadia.dungeon.core.json.DataException;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GearTest {

    private static final String[] BASES = {"class_weapon", "copper_coat", "cog_talisman", "focus_ring"};
    private static final String MAGE = "arcadia_dungeon:mage";

    private static Function<String, Optional<GearBase>> bases() {
        Map<String, GearBase> all = new HashMap<>();
        for (String name : BASES) {
            String id = "arcadia_dungeon:" + name;
            all.put(id, GearParser.base(id, TestData.read("dungeon_gear/" + name + ".json")));
        }
        return id -> Optional.ofNullable(all.get(id));
    }

    private static DungeonLoot loot(String dungeon) {
        return GearParser.loot("arcadia_dungeon:" + dungeon, TestData.read("dungeon_loot/" + dungeon + ".json"));
    }

    @Test
    void readsBundledGearAndLoot() {
        GearBase weapon = bases().apply("arcadia_dungeon:class_weapon").orElseThrow();
        assertTrue(weapon.classBound());
        assertEquals(GearSlot.WEAPON, weapon.slot());
        assertEquals(GearStat.DAMAGE, weapon.primary());
        for (String dungeon : List.of("sanctum", "test")) {
            DungeonLoot loot = loot(dungeon);
            for (LootSource source : LootSource.values()) {
                LootTable table = loot.table(source).orElseThrow();
                for (LootTable.Entry entry : table.entries()) {
                    assertTrue(bases().apply(entry.gear()).isPresent(), dungeon + " " + entry.gear());
                }
            }
        }
    }

    @Test
    void sameSeedSameLoot() {
        LootTable boss = loot("sanctum").table(LootSource.BOSS).orElseThrow();
        UUID player = new UUID(1, 2);
        long seed = GearRoller.seed(42, LootSource.BOSS, 0, player);
        List<GearPiece> first = GearRoller.roll(boss, bases(), seed, MAGE, 5);
        List<GearPiece> second = GearRoller.roll(boss, bases(), seed, MAGE, 5);
        assertEquals(2, first.size());
        assertEquals(first, second);
        // Une autre graine (joueur, partie, numéro) change le tirage.
        boolean differs = false;
        for (int i = 1; i < 8 && !differs; i++) {
            differs = !first.equals(GearRoller.roll(boss, bases(), GearRoller.seed(42, LootSource.BOSS, i, player),
                    MAGE, 5));
        }
        assertTrue(differs);
        assertNotEquals(seed, GearRoller.seed(42, LootSource.BOSS, 0, new UUID(3, 4)));
        assertNotEquals(seed, GearRoller.seed(43, LootSource.BOSS, 0, player));
    }

    @Test
    void eachDrawSaltsTheSeed() {
        UUID player = new UUID(1, 2);
        long base = GearRoller.seed(42, LootSource.CHEST, 5, player);
        assertEquals(base, GearRoller.seed(42, 0, LootSource.CHEST, 5, player));
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (long draw = 0; draw < 64; draw++) {
            assertTrue(seen.add(GearRoller.seed(42, draw, LootSource.CHEST, 5, player)), "graine répétée : " + draw);
        }
        // Rejouer la même seed avec un autre tirage change les pièces.
        LootTable boss = loot("sanctum").table(LootSource.BOSS).orElseThrow();
        List<GearPiece> first = GearRoller.roll(boss, bases(), GearRoller.seed(42, 0, LootSource.BOSS, 0, player),
                MAGE, 5);
        boolean differs = false;
        for (long draw = 1; draw < 8 && !differs; draw++) {
            differs = !first.equals(GearRoller.roll(boss, bases(),
                    GearRoller.seed(42, draw, LootSource.BOSS, 0, player), MAGE, 5));
        }
        assertTrue(differs);
    }

    @Test
    void piecesFollowTheirRarity() {
        LootTable chest = loot("sanctum").table(LootSource.CHEST).orElseThrow();
        UUID player = new UUID(7, 7);
        for (int i = 0; i < 300; i++) {
            for (GearPiece piece : GearRoller.roll(chest, bases(), GearRoller.seed(9, LootSource.CHEST, i, player),
                    MAGE, 10)) {
                assertTrue(piece.stats().size() <= piece.rarity().statCount());
                assertEquals(piece.rarity().hasSpecial(), piece.special() != null);
                assertEquals(11, piece.itemLevel());
                assertTrue(piece.fresh());
                if (piece.slot() == GearSlot.WEAPON) {
                    assertEquals(MAGE, piece.classId());
                    assertEquals("arcadia_dungeon.gear.class_weapon.mage", piece.nameKey());
                    assertEquals(GearStat.DAMAGE, piece.stats().get(0).stat());
                } else {
                    assertEquals("", piece.classId());
                }
                piece.stats().forEach(roll -> assertTrue(roll.value() >= 1));
            }
        }
    }

    @Test
    void chanceZeroNeverDrops() {
        LootTable table = new LootTable(0, 1, 0, Map.of(Rarity.COMMON, 1.0),
                List.of(new LootTable.Entry("arcadia_dungeon:focus_ring", 1)));
        for (int i = 0; i < 50; i++) {
            assertTrue(GearRoller.roll(table, bases(), i, MAGE, 1).isEmpty());
        }
        LootTable unknown = new LootTable(1, 1, 0, Map.of(Rarity.COMMON, 1.0),
                List.of(new LootTable.Entry("arcadia_dungeon:missing", 1)));
        assertTrue(GearRoller.roll(unknown, bases(), 1, MAGE, 1).isEmpty());
    }

    @Test
    void bagEquipsDiscardsAndKeepsIds() {
        GearBag bag = new GearBag();
        GearPiece ring = bag.add(piece(GearSlot.RING, "", GearStat.CRIT, 5)).orElseThrow();
        GearPiece other = bag.add(piece(GearSlot.RING, "", GearStat.CRIT, 9)).orElseThrow();
        assertEquals(1, ring.id());
        assertEquals(2, other.id());
        assertTrue(bag.equip(ring.id()).ok());
        assertTrue(bag.equip(other.id()).ok());
        assertEquals(other.id(), bag.worn(GearSlot.RING).orElseThrow().id());
        assertEquals(GearBag.Answer.WORN, bag.discard(other.id()));
        assertTrue(bag.discard(ring.id()).ok());
        assertEquals(GearBag.Answer.UNKNOWN, bag.equip(ring.id()));
        GearPiece third = bag.add(piece(GearSlot.ARMOR, "", GearStat.HEALTH, 4)).orElseThrow();
        assertEquals(3, third.id());
        assertTrue(bag.unequip(GearSlot.RING).ok());
        assertEquals(GearBag.Answer.UNKNOWN, bag.unequip(GearSlot.RING));
        assertTrue(bag.markSeen());
        assertFalse(bag.markSeen());
        GearBag copy = GearBag.restore(bag.nextId(), bag.pieces(), bag.wornIds());
        assertEquals(bag.pieces(), copy.pieces());
        assertEquals(4, copy.add(piece(GearSlot.CHARM, "", GearStat.ENERGY, 3)).orElseThrow().id());
    }

    @Test
    void fullBagRefusesWithoutLosingPieces() {
        GearBag bag = new GearBag();
        for (int i = 0; i < GearBag.CAPACITY; i++) {
            assertTrue(bag.add(piece(GearSlot.CHARM, "", GearStat.ENERGY, 1)).isPresent());
        }
        assertTrue(bag.isFull());
        assertTrue(bag.add(piece(GearSlot.CHARM, "", GearStat.ENERGY, 1)).isEmpty());
        assertEquals(GearBag.CAPACITY, bag.size());
    }

    @Test
    void bonusesCountOnlyFittingPiecesAndAreCapped() {
        GearBag bag = new GearBag();
        bag.equip(bag.add(piece(GearSlot.WEAPON, MAGE, GearStat.DAMAGE, 30)).orElseThrow().id());
        bag.equip(bag.add(piece(GearSlot.ARMOR, "", GearStat.COOLDOWN, 50)).orElseThrow().id());
        assertEquals(30, bag.bonuses(MAGE).damage());
        assertEquals(0, bag.bonuses("arcadia_dungeon:guardian").damage());
        assertEquals(GearStat.COOLDOWN.cap(), bag.bonuses(MAGE).cooldown());
        assertEquals(65, bag.bonuses(MAGE).cooldownTicks(100));
        assertEquals(1, bag.bonuses(MAGE).cooldownTicks(1));
        assertEquals(1.3, bag.bonuses(MAGE).damageFactor(), 1e-9);
    }

    @Test
    void rejectsBadData() {
        assertThrows(DataException.class, () -> GearParser.base("a:b",
                "{\"schema_version\":1,\"slot\":\"hat\",\"name\":\"x\",\"stats\":[\"damage\"]}"));
        assertThrows(DataException.class, () -> GearParser.base("a:b",
                "{\"schema_version\":1,\"slot\":\"ring\",\"name\":\"x\",\"stats\":[\"luck\"]}"));
        assertThrows(DataException.class, () -> GearParser.base("a:b",
                "{\"schema_version\":1,\"slot\":\"ring\",\"name\":\"x\",\"stats\":[\"crit\",\"crit\"]}"));
        assertThrows(DataException.class, () -> GearParser.loot("a:b", "{\"schema_version\":1,\"sources\":{\"enemy\":"
                + "{\"chance\":2,\"rolls\":1,\"item_level_bonus\":0,\"rarity\":{\"common\":1},"
                + "\"entries\":[{\"gear\":\"a:b\",\"weight\":1}]}}}"));
        assertThrows(DataException.class, () -> GearParser.loot("a:b", "{\"schema_version\":1,\"sources\":{\"enemy\":"
                + "{\"chance\":1,\"rolls\":1,\"item_level_bonus\":0,\"rarity\":{\"mythic\":1},"
                + "\"entries\":[{\"gear\":\"a:b\",\"weight\":1}]}}}"));
    }

    static GearPiece piece(GearSlot slot, String classId, GearStat stat, int value) {
        return new GearPiece(0, "arcadia_dungeon:test", "arcadia_dungeon.gear.focus_ring", slot, classId,
                Rarity.COMMON, 1, List.of(new StatRoll(stat, value)), null, 0, true);
    }
}
