package com.arcadia.dungeon.core.economy;

import com.arcadia.dungeon.core.TestData;
import com.arcadia.dungeon.core.gear.GearBase;
import com.arcadia.dungeon.core.gear.GearParser;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.core.sanctuary.NpcRole;
import com.arcadia.dungeon.core.sanctuary.SanctuaryLayout;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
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

class EconomyTest {

    private static final String MAGE = "arcadia_dungeon:mage";

    private static Economy bundled() {
        return EconomyParser.parse("arcadia_dungeon:default", TestData.read("dungeon_economy/default.json"));
    }

    private static Function<String, Optional<GearBase>> bases() {
        Map<String, GearBase> all = new HashMap<>();
        for (String name : List.of("class_weapon", "copper_coat", "cog_talisman", "focus_ring")) {
            String id = "arcadia_dungeon:" + name;
            all.put(id, GearParser.base(id, TestData.read("dungeon_gear/" + name + ".json")));
        }
        return id -> Optional.ofNullable(all.get(id));
    }

    @Test
    void earningsFollowTheOutcome() {
        Economy economy = bundled();
        int victory = economy.earned(Outcome.VICTORY, 4);
        assertEquals(4 * economy.perRoom() + economy.victory(), victory);
        assertEquals((int) Math.floor(4 * economy.perRoom() * economy.defeatShare()), economy.earned(Outcome.DEFEAT, 4));
        assertEquals(0, economy.earned(Outcome.ABANDON, 4));
        assertEquals(0, economy.earned(Outcome.DEFEAT, -3));
        assertTrue(victory > economy.earned(Outcome.DEFEAT, 4));
    }

    @Test
    void sellPriceGrowsWithRarityAndLevel() {
        Economy economy = bundled();
        GearPiece common = piece(Rarity.COMMON, 1);
        assertTrue(economy.sellPrice(piece(Rarity.RARE, 1)) > economy.sellPrice(common));
        assertTrue(economy.sellPrice(piece(Rarity.COMMON, 10)) > economy.sellPrice(common));
        // Revendre ce qu'on achète ne rapporte jamais plus que son prix.
        for (ShopOffer offer : economy.offers()) {
            assertTrue(economy.sellPrice(piece(offer.rarity(), GearPiece.MAX_ITEM_LEVEL)) < offer.price(), offer.toString());
        }
    }

    @Test
    void shopPieceIsTheOfferAndChangesAfterAPurchase() {
        Economy economy = bundled();
        UUID player = UUID.randomUUID();
        for (int i = 0; i < economy.offers().size(); i++) {
            ShopOffer offer = economy.offers().get(i);
            GearPiece piece = Shop.piece(economy, i, bases(), player, 0, MAGE, 3).orElseThrow();
            assertEquals(offer.gear(), piece.baseId());
            assertEquals(offer.rarity(), piece.rarity());
            assertEquals(3 + offer.itemLevelBonus(), piece.itemLevel());
            assertEquals(piece, Shop.piece(economy, i, bases(), player, 0, MAGE, 3).orElseThrow(), "même graine");
        }
        assertNotEquals(Shop.seed(player, 0, 1), Shop.seed(player, 1, 1));
        assertNotEquals(Shop.seed(player, 0, 1), Shop.seed(UUID.randomUUID(), 0, 1));
        assertTrue(Shop.piece(economy, economy.offers().size(), bases(), player, 0, MAGE, 3).isEmpty());
        assertTrue(Shop.piece(economy, -1, bases(), player, 0, MAGE, 3).isEmpty());
    }

    @Test
    void moneyLoopsAreReported() {
        Economy economy = bundled();
        assertEquals(List.of(), economy.moneyLoops());
        ShopOffer cheap = new ShopOffer("arcadia_dungeon:focus_ring", Rarity.RARE, 0, 1);
        Economy loop = new Economy(economy.perRoom(), economy.victory(), economy.defeatShare(), economy.sellBase(),
                economy.sellPerLevel(), List.of(cheap));
        assertEquals(1, loop.moneyLoops().size());
    }

    @Test
    void walletNeverOverflowsNorGoesNegative() {
        Wallet wallet = Wallet.EMPTY.credit(50);
        assertTrue(wallet.canPay(50));
        assertFalse(wallet.canPay(51));
        Wallet after = wallet.buy(20);
        assertEquals(30, after.balance());
        assertEquals(1, after.purchases());
        assertThrows(IllegalStateException.class, () -> after.buy(31));
        assertEquals(Economy.MAX_BALANCE, Wallet.EMPTY.credit(Economy.MAX_BALANCE).credit(Integer.MAX_VALUE).balance());
        assertEquals(30, after.credit(-5).balance());
    }

    @Test
    void badEconomyIsRefused() {
        String good = TestData.read("dungeon_economy/default.json");
        assertThrows(DataException.class, () -> EconomyParser.parse("x:y", good.replace("\"price\": 45", "\"price\": 0")));
        assertThrows(DataException.class, () -> EconomyParser.parse("x:y",
                good.replace("\"defeat_share\": 0.5", "\"defeat_share\": 2")));
        assertThrows(DataException.class, () -> EconomyParser.parse("x:y", good.replace("\"uncommon\"", "\"mythic\"")));
        assertThrows(DataException.class, () -> EconomyParser.parse("x:y", good.replace("\"earn\"", "\"gain\"")));
    }

    @Test
    void bundledSanctuaryLayoutHasEveryRole() {
        SanctuaryLayout layout = SanctuaryLayout.parse("arcadia_dungeon:hall",
                TestData.read("dungeon_sanctuary/hall.json"));
        EnumSet<NpcRole> roles = EnumSet.noneOf(NpcRole.class);
        layout.npcs().forEach(npc -> roles.add(npc.role()));
        assertEquals(EnumSet.allOf(NpcRole.class), roles);
        SanctuaryLayout.Point arrival = layout.arrival();
        assertTrue(layout.contains(arrival.x(), arrival.y(), arrival.z()));
        assertEquals("arcadia_dungeon:sanctuary/hall", layout.structure());
        String text = TestData.read("dungeon_sanctuary/hall.json");
        assertThrows(DataException.class, () -> SanctuaryLayout.parse("x:y",
                text.replace("\"role\": \"merchant\"", "\"role\": \"dungeon_master\"")));
    }

    private static GearPiece piece(Rarity rarity, int level) {
        return new GearPiece(1, "arcadia_dungeon:focus_ring", "arcadia_dungeon.gear.focus_ring",
                com.arcadia.dungeon.core.gear.GearSlot.RING, "", rarity, level,
                List.of(new com.arcadia.dungeon.core.gear.StatRoll(com.arcadia.dungeon.core.gear.GearStat.ENERGY, 5)),
                rarity.hasSpecial() ? com.arcadia.dungeon.core.gear.GearSpecial.values()[0] : null,
                rarity.hasSpecial() ? 1 : 0, false);
    }
}
