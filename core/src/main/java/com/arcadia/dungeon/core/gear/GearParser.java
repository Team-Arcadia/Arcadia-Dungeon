package com.arcadia.dungeon.core.gear;

import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.json.JsonFields;

import com.arcadia.dungeon.core.model.Problem;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Lit les modèles de pièces ({@code dungeon_gear}) et les tables de butin ({@code dungeon_loot}). */
public final class GearParser {

    private static final int SCHEMA_VERSION = 1;

    private GearParser() {}

    public static GearBase base(String id, String json) {
        return JsonFields.document(json, SCHEMA_VERSION, root -> {
            String slotId = root.string("slot");
            GearSlot slot = GearSlot.byId(slotId);
            if (slot == null) {
                throw root.error("slot", Problem.of("gear_slot_unknown", slotId));
            }
            List<GearStat> stats = new ArrayList<>();
            for (String name : root.strings("stats")) {
                GearStat stat = GearStat.byId(name);
                if (stat == null) {
                    throw root.error("stats", Problem.of("gear_stat_unknown", name));
                }
                if (stats.contains(stat)) {
                    throw root.error("stats", Problem.of("gear_stat_duplicate", name));
                }
                stats.add(stat);
            }
            if (stats.isEmpty()) {
                throw root.error("stats", Problem.of("gear_stat_required"));
            }
            // « bound » : « class » pour l'arme de classe, absent sinon.
            boolean classBound = false;
            if (root.has("bound")) {
                String bound = root.string("bound");
                if (!bound.equals("class")) {
                    throw root.error("bound", Problem.of("gear_bound_value", bound));
                }
                classBound = true;
            }
            return new GearBase(id, slot, root.string("name"), classBound, stats);
        });
    }

    public static DungeonLoot loot(String id, String json) {
        return JsonFields.document(json, SCHEMA_VERSION, root -> root.object("sources", sources -> {
            Map<LootSource, LootTable> tables = new EnumMap<>(LootSource.class);
            for (LootSource source : LootSource.values()) {
                if (sources.has(source.id())) {
                    tables.put(source, sources.object(source.id(), GearParser::table));
                }
            }
            return new DungeonLoot(id, tables);
        }));
    }

    private static LootTable table(JsonFields o) {
        double chance = o.number("chance");
        if (chance < 0 || chance > 1) {
            throw o.error("chance", Problem.of("gear_value_between", 0, 1, chance));
        }
        int rolls = o.integer("rolls");
        if (rolls < 1 || rolls > LootTable.MAX_ROLLS) {
            throw o.error("rolls", Problem.of("gear_value_between", 1, LootTable.MAX_ROLLS, rolls));
        }
        int bonus = o.integer("item_level_bonus");
        if (bonus < 0 || bonus > GearPiece.MAX_ITEM_LEVEL) {
            throw o.error("item_level_bonus", Problem.of("gear_value_between", 0, GearPiece.MAX_ITEM_LEVEL, bonus));
        }
        Map<Rarity, Double> weights = new EnumMap<>(Rarity.class);
        double total = 0;
        for (Map.Entry<String, Double> entry : o.numbers("rarity").entrySet()) {
            Rarity rarity = Rarity.byId(entry.getKey());
            if (rarity == null) {
                throw o.error("rarity", Problem.of("gear_rarity_unknown", entry.getKey()));
            }
            if (entry.getValue() < 0) {
                throw o.error("rarity", Problem.of("gear_weight_negative", entry.getKey()));
            }
            weights.put(rarity, entry.getValue());
            total += entry.getValue();
        }
        if (total <= 0) {
            throw o.error("rarity", Problem.of("gear_weight_required"));
        }
        List<LootTable.Entry> entries = o.objects("entries", e -> {
            String gear = e.string("gear");
            if (!Identifiers.isNamespaced(gear)) {
                throw e.error("gear", Problem.of("gear_id_expected", gear));
            }
            double weight = e.number("weight");
            if (weight <= 0 || weight > 1000) {
                throw e.error("weight", Problem.of("gear_weight_range", 1000, weight));
            }
            return new LootTable.Entry(gear, weight);
        });
        if (entries.isEmpty()) {
            throw o.error("entries", Problem.of("gear_piece_required"));
        }
        return new LootTable(chance, rolls, bonus, weights, entries);
    }
}
