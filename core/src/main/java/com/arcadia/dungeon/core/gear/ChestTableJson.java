package com.arcadia.dungeon.core.gear;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.json.JsonFields;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Lecture stricte et écriture des tables de butin de coffre ({@link ChestTable}). Tout champ est facultatif (valeur par
 * défaut : celle d'avant les tables) ; un champ inconnu, un type faux ou une valeur hors bornes est refusé avec le nom
 * du champ. {@link #write} donne un JSON relu à l'identique.
 *
 * <pre>
 * { "schema_version": 1, "dungeon_gear": true, "marker_items": true, "rolls": { "min": 0, "max": 2 },
 *   "item_level_bonus": 0, "rarity": { "common": 58, ... },
 *   "coins": { "common": { "min": 3, "max": 7 }, ... }, "xp": { "common": 6, ... },
 *   "entries": [ { "item": "minecraft:bread", "weight": 5, "count": { "min": 1, "max": 3 },
 *                  "when": { "depth": { "min": 2, "max": 64 }, "styles": ["epic"], "players": { "min": 1, "max": 4 } } },
 *                { "slot": "ring", "weight": 1, "rarity": { "min": "rare", "max": "legendary" } } ] }
 * </pre>
 */
public final class ChestTableJson {

    public static final int SCHEMA_VERSION = 1;
    /** Longueur d'une table écrite au plus (menu d'administration, réseau). */
    public static final int MAX_JSON = 6000;

    private ChestTableJson() {}

    public static ChestTable parse(String id, String json) {
        if (json.length() > MAX_JSON) {
            throw new DataException("table trop longue (" + json.length() + " caractères, " + MAX_JSON + " au plus)");
        }
        return JsonFields.document(json, SCHEMA_VERSION, root -> table(id, root));
    }

    private static ChestTable table(String id, JsonFields o) {
        boolean dungeonGear = !o.has("dungeon_gear") || o.bool("dungeon_gear");
        boolean markerItems = !o.has("marker_items") || o.bool("marker_items");
        ChestTable.Range rolls = o.has("rolls") ? o.object("rolls", r -> range(r, 0, ChestTable.MAX_ROLLS))
                : new ChestTable.Range(0, 0);
        int bonus = o.has("item_level_bonus") ? o.integer("item_level_bonus") : 0;
        if (bonus < 0 || bonus > GearPiece.MAX_ITEM_LEVEL) {
            throw o.error("item_level_bonus", "attendu entre 0 et " + GearPiece.MAX_ITEM_LEVEL + ", reçu " + bonus);
        }
        Map<Rarity, Double> rarity = o.has("rarity") ? rarity(o) : ChestTable.DEFAULT_RARITY;
        List<ChestTable.Range> coins = new ArrayList<>(ChestTable.DEFAULT_COINS);
        if (o.has("coins")) {
            o.object("coins", c -> {
                for (ChestStyle style : ChestStyle.values()) {
                    if (c.has(style.id())) {
                        coins.set(style.ordinal(), c.object(style.id(), r -> range(r, 0, ChestTable.MAX_COINS)));
                    }
                }
                return null;
            });
        }
        List<Integer> xp = new ArrayList<>(ChestTable.DEFAULT_XP);
        if (o.has("xp")) {
            o.object("xp", x -> {
                for (ChestStyle style : ChestStyle.values()) {
                    if (x.has(style.id())) {
                        int value = x.integer(style.id());
                        if (value < 0 || value > ChestTable.MAX_XP) {
                            throw x.error(style.id(), "attendu entre 0 et " + ChestTable.MAX_XP + ", reçu " + value);
                        }
                        xp.set(style.ordinal(), value);
                    }
                }
                return null;
            });
        }
        List<ChestTable.Entry> entries = o.has("entries") ? o.objects("entries", ChestTableJson::entry) : List.of();
        if (entries.size() > ChestTable.MAX_ENTRIES) {
            throw o.error("entries", ChestTable.MAX_ENTRIES + " entrées au plus, reçu " + entries.size());
        }
        if (rolls.max() > 0 && entries.isEmpty()) {
            throw o.error("rolls", "des tirages sans entrée");
        }
        return new ChestTable(id, dungeonGear, markerItems, rolls.min(), rolls.max(), bonus, rarity, coins, xp,
                entries);
    }

    private static Map<Rarity, Double> rarity(JsonFields o) {
        Map<Rarity, Double> weights = new EnumMap<>(Rarity.class);
        double total = 0;
        for (Map.Entry<String, Double> entry : o.numbers("rarity").entrySet()) {
            Rarity rarity = Rarity.byId(entry.getKey());
            if (rarity == null) {
                throw o.error("rarity", "rareté inconnue « " + entry.getKey() + " »");
            }
            if (entry.getValue() < 0 || entry.getValue() > ChestTable.MAX_WEIGHT) {
                throw o.error("rarity", "poids attendu entre 0 et " + ChestTable.MAX_WEIGHT + " pour « "
                        + entry.getKey() + " »");
            }
            weights.put(rarity, entry.getValue());
            total += entry.getValue();
        }
        if (total <= 0) {
            throw o.error("rarity", "au moins un poids positif");
        }
        return weights;
    }

    private static ChestTable.Range range(JsonFields r, int low, int high) {
        int min = r.integer("min");
        int max = r.integer("max");
        if (min < low || max > high || max < min) {
            throw r.error("min", "bornes attendues entre " + low + " et " + high + " (min ≤ max), reçu " + min + ".."
                    + max);
        }
        return new ChestTable.Range(min, max);
    }

    private static ChestTable.Entry entry(JsonFields e) {
        int kinds = (e.has("item") ? 1 : 0) + (e.has("gear") ? 1 : 0) + (e.has("slot") ? 1 : 0);
        if (kinds != 1) {
            throw e.error("item", "une entrée donne « item », « gear » ou « slot », un seul");
        }
        ChestTable.Kind kind;
        String target;
        if (e.has("slot")) {
            kind = ChestTable.Kind.SLOT;
            target = e.string("slot");
            if (GearSlot.byId(target) == null) {
                throw e.error("slot", "emplacement inconnu « " + target + " »");
            }
        } else {
            kind = e.has("item") ? ChestTable.Kind.ITEM : ChestTable.Kind.GEAR;
            String name = kind == ChestTable.Kind.ITEM ? "item" : "gear";
            target = e.string(name);
            if (!Identifiers.isNamespaced(target)) {
                throw e.error(name, "identifiant complet attendu, reçu « " + target + " »");
            }
        }
        double weight = e.number("weight");
        if (weight <= 0 || weight > ChestTable.MAX_WEIGHT) {
            throw e.error("weight", "attendu entre 0 (exclu) et " + ChestTable.MAX_WEIGHT + ", reçu " + weight);
        }
        ChestTable.Range count = e.has("count") ? e.object("count", r -> range(r, 1, ChestTable.MAX_COUNT))
                : new ChestTable.Range(1, 1);
        ChestTable.Range rarity = new ChestTable.Range(0, Rarity.values().length - 1);
        if (e.has("rarity")) {
            if (kind == ChestTable.Kind.ITEM) {
                throw e.error("rarity", "seulement pour une pièce (gear ou slot)");
            }
            rarity = e.object("rarity", r -> {
                Rarity min = rarityOf(r, "min");
                Rarity max = rarityOf(r, "max");
                if (max.ordinal() < min.ordinal()) {
                    throw r.error("max", "rareté maximale sous la minimale");
                }
                return new ChestTable.Range(min.ordinal(), max.ordinal());
            });
        }
        ChestTable.Condition when = e.has("when") ? e.object("when", ChestTableJson::condition)
                : ChestTable.Condition.ALWAYS;
        return new ChestTable.Entry(kind, target, weight, count, rarity, when);
    }

    private static Rarity rarityOf(JsonFields r, String name) {
        String id = r.string(name);
        Rarity rarity = Rarity.byId(id);
        if (rarity == null) {
            throw r.error(name, "rareté inconnue « " + id + " »");
        }
        return rarity;
    }

    private static ChestTable.Condition condition(JsonFields w) {
        ChestTable.Range depth = w.has("depth") ? w.object("depth", r -> range(r, 0, ChestTable.MAX_DEPTH))
                : ChestTable.Condition.ALWAYS.depth();
        ChestTable.Range players = w.has("players") ? w.object("players", r -> range(r, 1, ChestTable.MAX_PLAYERS))
                : ChestTable.Condition.ALWAYS.players();
        int styles = 0;
        if (w.has("styles")) {
            for (String id : w.strings("styles")) {
                ChestStyle style = ChestStyle.byId(id);
                if (style == null) {
                    throw w.error("styles", "allure inconnue « " + id + " »");
                }
                styles |= 1 << style.ordinal();
            }
            if (styles == 0) {
                throw w.error("styles", "au moins une allure (ou champ absent : toutes)");
            }
        }
        return new ChestTable.Condition(depth, styles, players);
    }

    // ---------------------------------------------------------------- écriture

    public static String write(ChestTable table) {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(tree(table));
    }

    /** Sur une ligne (réseau). */
    public static String compact(ChestTable table) {
        return new GsonBuilder().disableHtmlEscaping().create().toJson(tree(table));
    }

    public static JsonObject tree(ChestTable table) {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", SCHEMA_VERSION);
        root.addProperty("dungeon_gear", table.dungeonGear());
        root.addProperty("marker_items", table.markerItems());
        root.add("rolls", range(new ChestTable.Range(table.rollsMin(), table.rollsMax())));
        root.addProperty("item_level_bonus", table.itemLevelBonus());
        JsonObject rarity = new JsonObject();
        for (Rarity value : Rarity.values()) {
            if (table.rarityWeights().containsKey(value)) {
                rarity.addProperty(value.id(), table.rarityWeight(value));
            }
        }
        root.add("rarity", rarity);
        JsonObject coins = new JsonObject();
        JsonObject xp = new JsonObject();
        for (ChestStyle style : ChestStyle.values()) {
            coins.add(style.id(), range(table.coins().get(style.ordinal())));
            xp.addProperty(style.id(), table.xp(style));
        }
        root.add("coins", coins);
        root.add("xp", xp);
        JsonArray entries = new JsonArray();
        for (ChestTable.Entry entry : table.entries()) {
            entries.add(entry(entry));
        }
        root.add("entries", entries);
        return root;
    }

    private static JsonObject entry(ChestTable.Entry entry) {
        JsonObject o = new JsonObject();
        o.addProperty(entry.kind().id(), entry.target());
        o.addProperty("weight", entry.weight());
        if (!entry.count().equals(new ChestTable.Range(1, 1))) {
            o.add("count", range(entry.count()));
        }
        if (entry.kind() != ChestTable.Kind.ITEM
                && (entry.rarity().min() > 0 || entry.rarity().max() < Rarity.values().length - 1)) {
            JsonObject rarity = new JsonObject();
            rarity.addProperty("min", Rarity.byOrdinal(entry.rarity().min()).id());
            rarity.addProperty("max", Rarity.byOrdinal(entry.rarity().max()).id());
            o.add("rarity", rarity);
        }
        ChestTable.Condition when = entry.when();
        if (!when.always()) {
            JsonObject w = new JsonObject();
            if (!when.depth().equals(ChestTable.Condition.ALWAYS.depth())) {
                w.add("depth", range(when.depth()));
            }
            if (when.styles() != 0) {
                JsonArray styles = new JsonArray();
                for (ChestStyle style : ChestStyle.values()) {
                    if ((when.styles() & (1 << style.ordinal())) != 0) {
                        styles.add(style.id());
                    }
                }
                w.add("styles", styles);
            }
            if (!when.players().equals(ChestTable.Condition.ALWAYS.players())) {
                w.add("players", range(when.players()));
            }
            o.add("when", w);
        }
        return o;
    }

    private static JsonObject range(ChestTable.Range range) {
        JsonObject o = new JsonObject();
        o.addProperty("min", range.min());
        o.addProperty("max", range.max());
        return o;
    }
}
