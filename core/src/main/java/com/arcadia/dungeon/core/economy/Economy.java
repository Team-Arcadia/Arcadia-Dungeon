package com.arcadia.dungeon.core.economy;

import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.LootTable;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.run.Outcome;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Économie du lieu central ({@code dungeon_economy/default.json}) : rouages gagnés en partie, prix de rachat des
 * pièces par rareté et niveau, offres du marchand.
 *
 * @param perRoom     rouages par salle nettoyée
 * @param victory     rouages de plus à la victoire
 * @param defeatShare part gardée à la défaite (0 à 1) ; rien à l'abandon
 * @param sellBase    rachat d'une pièce par rareté
 * @param sellPerLevel rachat de plus par niveau d'objet
 */
public record Economy(int perRoom, int victory, double defeatShare, Map<Rarity, Integer> sellBase, int sellPerLevel,
                      List<ShopOffer> offers) {

    /** Plafond d'une bourse : bien au-delà de tout prix, jamais de débordement. */
    public static final int MAX_BALANCE = 1_000_000;
    public static final int MAX_PRICE = 100_000;
    public static final int MAX_OFFERS = 12;
    /** Rien à gagner ni à acheter : économie absente ou illisible. */
    public static final Economy NONE = new Economy(0, 0, 0, Map.of(), 0, List.of());

    public Economy {
        sellBase = sellBase.isEmpty() ? Map.of() : new EnumMap<>(sellBase);
        offers = List.copyOf(offers);
    }

    /** Rouages gagnés par un joueur présent à la fin d'une partie. */
    public int earned(Outcome outcome, int roomsCleared) {
        long rooms = (long) Math.max(0, roomsCleared) * perRoom;
        long amount = switch (outcome) {
            case VICTORY -> rooms + victory;
            case DEFEAT -> (long) Math.floor(rooms * defeatShare);
            case ABANDON -> 0;
        };
        return (int) Math.min(MAX_BALANCE, amount);
    }

    /** Prix de rachat d'une pièce : base de sa rareté et part par niveau d'objet. */
    public int sellPrice(GearPiece piece) {
        long price = sellBase.getOrDefault(piece.rarity(), 0) + (long) sellPerLevel * piece.itemLevel();
        return (int) Math.min(MAX_PRICE, Math.max(0, price));
    }

    /**
     * Offres dont une pièce, revendue au niveau d'objet maximal, rapporterait autant ou plus que son prix d'achat
     * (boucle d'argent d'un réglage de données) ; vide si aucune.
     */
    public List<String> moneyLoops() {
        List<String> loops = new java.util.ArrayList<>();
        for (ShopOffer offer : offers) {
            long resale = sellBase.getOrDefault(offer.rarity(), 0) + (long) sellPerLevel * GearPiece.MAX_ITEM_LEVEL;
            if (resale >= offer.price()) {
                loops.add(offer.gear() + " " + offer.rarity().id() + " : achat " + offer.price() + ", revente jusqu'à "
                        + Math.min(MAX_PRICE, resale));
            }
        }
        return loops;
    }

    /** L'offre {@code index}, ou {@code null} hors liste. */
    public ShopOffer offer(int index) {
        return index >= 0 && index < offers.size() ? offers.get(index) : null;
    }

    /** Table d'un seul tirage sûr pour une offre : sa pièce, sa rareté. */
    static LootTable table(ShopOffer offer) {
        return new LootTable(1, 1, offer.itemLevelBonus(), Map.of(offer.rarity(), 1.0),
                List.of(new LootTable.Entry(offer.gear(), 1)));
    }
}
