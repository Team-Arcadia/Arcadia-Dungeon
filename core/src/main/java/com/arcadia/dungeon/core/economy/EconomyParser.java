package com.arcadia.dungeon.core.economy;

import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.json.JsonFields;

import com.arcadia.dungeon.core.model.Problem;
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
                    throw o.error("defeat_share", Problem.of("gear_value_between", 0, 1, share));
                }
                return new double[] {bounded(o, "room", MAX_EARN), bounded(o, "victory", MAX_EARN), share};
            });
            Map<Rarity, Integer> sellBase = new EnumMap<>(Rarity.class);
            int perLevel = root.object("sell", o -> {
                for (Map.Entry<String, Double> entry : o.numbers("rarity").entrySet()) {
                    Rarity rarity = Rarity.byId(entry.getKey());
                    double value = entry.getValue();
                    if (rarity == null) {
                        throw o.error("rarity", Problem.of("gear_rarity_unknown", entry.getKey()));
                    }
                    if (value < 0 || value > Economy.MAX_PRICE || value != Math.rint(value)) {
                        throw o.error("rarity", Problem.of("economy_price_expected", Economy.MAX_PRICE,
                                entry.getKey()));
                    }
                    sellBase.put(rarity, (int) value);
                }
                return bounded(o, "per_level", Economy.MAX_PRICE / GearPiece.MAX_ITEM_LEVEL);
            });
            List<ShopOffer> offers = root.objects("shop", o -> {
                String gear = o.string("gear");
                if (!Identifiers.isNamespaced(gear)) {
                    throw o.error("gear", Problem.of("gear_id_expected", gear));
                }
                Rarity rarity = Rarity.byId(o.string("rarity"));
                if (rarity == null) {
                    throw o.error("rarity", Problem.of("gear_rarity_unknown", o.string("rarity")));
                }
                int bonus = bounded(o, "item_level_bonus", GearPiece.MAX_ITEM_LEVEL);
                int price = o.integer("price");
                if (price < 1 || price > Economy.MAX_PRICE) {
                    throw o.error("price", Problem.of("gear_value_between", 1, Economy.MAX_PRICE, price));
                }
                return new ShopOffer(gear, rarity, bonus, price);
            });
            if (offers.size() > Economy.MAX_OFFERS) {
                throw root.error("shop", Problem.of("economy_offers_max", Economy.MAX_OFFERS));
            }
            return new Economy((int) earn[0], (int) earn[1], earn[2], sellBase, perLevel, offers);
        });
    }

    private static int bounded(JsonFields o, String name, int max) {
        int value = o.integer(name);
        if (value < 0 || value > max) {
            throw o.error(name, Problem.of("gear_value_between", 0, max, value));
        }
        return value;
    }
}
