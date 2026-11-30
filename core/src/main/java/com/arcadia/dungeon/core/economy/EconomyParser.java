package com.arcadia.dungeon.core.economy;

import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.json.JsonFields;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Lit l'économie du lieu central ({@code dungeon_economy/<id>.json}). */
public final class EconomyParser {

    private static final int SCHEMA_VERSION = 1;
    private static final int MAX_EARN = 10_000;

    private EconomyParser() {}

    public static Economy parse(String id, String json) {
        return JsonFields.document(json, SCHEMA_VERSION, root -> {
            double[] earn = root.object("earn", o -> {
                double share = o.number("defeat_share");
                if (share < 0 || share > 1) {
                    throw o.error("defeat_share", "attendu entre 0 et 1, reçu " + share);
                }
                return new double[] {bounded(o, "room", MAX_EARN), bounded(o, "victory", MAX_EARN), share};
            });
            Map<Rarity, Integer> sellBase = new EnumMap<>(Rarity.class);
            int perLevel = root.object("sell", o -> {
                for (Map.Entry<String, Double> entry : o.numbers("rarity").entrySet()) {
                    Rarity rarity = Rarity.byId(entry.getKey());
                    double value = entry.getValue();
                    if (rarity == null) {
                        throw o.error("rarity", "rareté inconnue « " + entry.getKey() + " »");
                    }
                    if (value < 0 || value > Economy.MAX_PRICE || value != Math.rint(value)) {
                        throw o.error("rarity", "prix entier entre 0 et " + Economy.MAX_PRICE + " attendu pour « "
                                + entry.getKey() + " »");
                    }
                    sellBase.put(rarity, (int) value);
                }
                return bounded(o, "per_level", Economy.MAX_PRICE / GearPiece.MAX_ITEM_LEVEL);
            });
            List<ShopOffer> offers = root.objects("shop", o -> {
                String gear = o.string("gear");
                if (!Identifiers.isNamespaced(gear)) {
                    throw o.error("gear", "identifiant attendu, reçu « " + gear + " »");
                }
                Rarity rarity = Rarity.byId(o.string("rarity"));
                if (rarity == null) {
                    throw o.error("rarity", "rareté inconnue");
                }
                int bonus = bounded(o, "item_level_bonus", GearPiece.MAX_ITEM_LEVEL);
                int price = o.integer("price");
                if (price < 1 || price > Economy.MAX_PRICE) {
                    throw o.error("price", "attendu entre 1 et " + Economy.MAX_PRICE + ", reçu " + price);
                }
                return new ShopOffer(gear, rarity, bonus, price);
            });
            if (offers.size() > Economy.MAX_OFFERS) {
                throw root.error("shop", "au plus " + Economy.MAX_OFFERS + " offres");
            }
            return new Economy((int) earn[0], (int) earn[1], earn[2], sellBase, perLevel, offers);
        });
    }

    private static int bounded(JsonFields o, String name, int max) {
        int value = o.integer(name);
        if (value < 0 || value > max) {
            throw o.error(name, "attendu entre 0 et " + max + ", reçu " + value);
        }
        return value;
    }
}
