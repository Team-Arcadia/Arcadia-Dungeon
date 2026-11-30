package com.arcadia.dungeon.core.gear;

import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.json.JsonFields;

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
                throw root.error("slot", "emplacement inconnu « " + slotId + " »");
            }
            List<GearStat> stats = new ArrayList<>();
            for (String name : root.strings("stats")) {
                GearStat stat = GearStat.byId(name);
                if (stat == null) {
                    throw root.error("stats", "statistique inconnue « " + name + " »");
                }
                if (stats.contains(stat)) {
                    throw root.error("stats", "statistique « " + name + " » en double");
                }
                stats.add(stat);
            }
            if (stats.isEmpty()) {
                throw root.error("stats", "au moins une statistique");
            }
            // « bound » : « class » pour l'arme de classe, absent sinon.
            boolean classBound = false;
            if (root.has("bound")) {
                String bound = root.string("bound");
                if (!bound.equals("class")) {
                    throw root.error("bound", "seule valeur possible : « class », reçu « " + bound + " »");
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
            throw o.error("chance", "attendu entre 0 et 1, reçu " + chance);
        }
        int rolls = o.integer("rolls");
        if (rolls < 1 || rolls > LootTable.MAX_ROLLS) {
            throw o.error("rolls", "attendu entre 1 et " + LootTable.MAX_ROLLS + ", reçu " + rolls);
        }
        int bonus = o.integer("item_level_bonus");
        if (bonus < 0 || bonus > GearPiece.MAX_ITEM_LEVEL) {
            throw o.error("item_level_bonus", "attendu entre 0 et " + GearPiece.MAX_ITEM_LEVEL + ", reçu " + bonus);
        }
        Map<Rarity, Double> weights = new EnumMap<>(Rarity.class);
        double total = 0;
        for (Map.Entry<String, Double> entry : o.numbers("rarity").entrySet()) {
            Rarity rarity = Rarity.byId(entry.getKey());
            if (rarity == null) {
                throw o.error("rarity", "rareté inconnue « " + entry.getKey() + " »");
            }
            if (entry.getValue() < 0) {
                throw o.error("rarity", "poids négatif pour « " + entry.getKey() + " »");
            }
            weights.put(rarity, entry.getValue());
            total += entry.getValue();
        }
        if (total <= 0) {
            throw o.error("rarity", "au moins un poids positif");
        }
        List<LootTable.Entry> entries = o.objects("entries", e -> {
            String gear = e.string("gear");
            if (!Identifiers.isNamespaced(gear)) {
                throw e.error("gear", "identifiant attendu, reçu « " + gear + " »");
            }
            double weight = e.number("weight");
            if (weight <= 0 || weight > 1000) {
                throw e.error("weight", "attendu entre 0 (exclu) et 1000, reçu " + weight);
            }
            return new LootTable.Entry(gear, weight);
        });
        if (entries.isEmpty()) {
            throw o.error("entries", "au moins une pièce");
        }
        return new LootTable(chance, rolls, bonus, weights, entries);
    }
}
