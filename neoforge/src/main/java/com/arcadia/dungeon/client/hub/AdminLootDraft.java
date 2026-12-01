package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.core.gear.ChestStyle;
import com.arcadia.dungeon.core.gear.ChestTable;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import com.arcadia.dungeon.core.gear.Rarity;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Table de butin en cours d'édition dans l'écran Butin : valeurs telles que saisies (texte), changées en JSON au format
 * de {@code dungeon_chest_loot} à l'envoi. Une saisie qui n'est pas un nombre part telle quelle : le serveur la refuse
 * en nommant le champ.
 */
final class AdminLootDraft {

    static final int STYLES = ChestStyle.values().length;
    static final int RARITIES = Rarity.values().length;

    /** Une entrée en cours d'édition. */
    static final class Entry {
        ChestTable.Kind kind = ChestTable.Kind.ITEM;
        String target = "minecraft:bread";
        String weight = "1";
        String countMin = "1";
        String countMax = "1";
        int rarityMin;
        int rarityMax = RARITIES - 1;
        String depthMin = "0";
        String depthMax = String.valueOf(ChestTable.MAX_DEPTH);
        String playersMin = "1";
        String playersMax = String.valueOf(ChestTable.MAX_PLAYERS);
        int styles;

        Entry copy() {
            Entry e = new Entry();
            e.kind = kind;
            e.target = target;
            e.weight = weight;
            e.countMin = countMin;
            e.countMax = countMax;
            e.rarityMin = rarityMin;
            e.rarityMax = rarityMax;
            e.depthMin = depthMin;
            e.depthMax = depthMax;
            e.playersMin = playersMin;
            e.playersMax = playersMax;
            e.styles = styles;
            return e;
        }
    }

    String id = "";
    boolean dungeonGear = true;
    boolean markerItems = true;
    String rollsMin = "0";
    String rollsMax = "0";
    String bonus = "0";
    final String[] rarity = new String[RARITIES];
    final String[] coinsMin = new String[STYLES];
    final String[] coinsMax = new String[STYLES];
    final String[] xp = new String[STYLES];
    final List<Entry> entries = new ArrayList<>();

    /** Brouillon d'une table neuve : le butin d'avant les tables. */
    static AdminLootDraft blank() {
        return of(ChestTable.legacy(""));
    }

    static AdminLootDraft of(ChestTable table) {
        AdminLootDraft d = new AdminLootDraft();
        d.id = table.id();
        d.dungeonGear = table.dungeonGear();
        d.markerItems = table.markerItems();
        d.rollsMin = String.valueOf(table.rollsMin());
        d.rollsMax = String.valueOf(table.rollsMax());
        d.bonus = String.valueOf(table.itemLevelBonus());
        for (Rarity r : Rarity.values()) {
            d.rarity[r.ordinal()] = number(table.rarityWeight(r));
        }
        for (ChestStyle s : ChestStyle.values()) {
            d.coinsMin[s.ordinal()] = String.valueOf(table.coins().get(s.ordinal()).min());
            d.coinsMax[s.ordinal()] = String.valueOf(table.coins().get(s.ordinal()).max());
            d.xp[s.ordinal()] = String.valueOf(table.xp(s));
        }
        for (ChestTable.Entry entry : table.entries()) {
            Entry e = new Entry();
            e.kind = entry.kind();
            e.target = entry.target();
            e.weight = number(entry.weight());
            e.countMin = String.valueOf(entry.count().min());
            e.countMax = String.valueOf(entry.count().max());
            e.rarityMin = entry.rarity().min();
            e.rarityMax = entry.rarity().max();
            e.depthMin = String.valueOf(entry.when().depth().min());
            e.depthMax = String.valueOf(entry.when().depth().max());
            e.playersMin = String.valueOf(entry.when().players().min());
            e.playersMax = String.valueOf(entry.when().players().max());
            e.styles = entry.when().styles();
            d.entries.add(e);
        }
        return d;
    }

    AdminLootDraft copy(String newId) {
        AdminLootDraft d = new AdminLootDraft();
        d.id = newId;
        d.dungeonGear = dungeonGear;
        d.markerItems = markerItems;
        d.rollsMin = rollsMin;
        d.rollsMax = rollsMax;
        d.bonus = bonus;
        System.arraycopy(rarity, 0, d.rarity, 0, RARITIES);
        System.arraycopy(coinsMin, 0, d.coinsMin, 0, STYLES);
        System.arraycopy(coinsMax, 0, d.coinsMax, 0, STYLES);
        System.arraycopy(xp, 0, d.xp, 0, STYLES);
        entries.forEach(e -> d.entries.add(e.copy()));
        return d;
    }

    /** Identifiant tel que le serveur le comprendra : {@code nom} seul devient {@code arcadia_dungeon:nom}. */
    static String normalized(String raw) {
        String id = raw == null ? "" : raw.strip().toLowerCase(java.util.Locale.ROOT);
        return id.isEmpty() || id.indexOf(':') >= 0 ? id : "arcadia_dungeon:" + id;
    }

    private static String number(double value) {
        return value == Math.rint(value) && Math.abs(value) < 1e9 ? String.valueOf((long) value)
                : String.valueOf(value);
    }

    /** JSON à envoyer au serveur (une ligne). */
    String json() {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", ChestTableJson.SCHEMA_VERSION);
        root.addProperty("dungeon_gear", dungeonGear);
        root.addProperty("marker_items", markerItems);
        root.add("rolls", range(rollsMin, rollsMax));
        put(root, "item_level_bonus", bonus);
        JsonObject weights = new JsonObject();
        for (Rarity r : Rarity.values()) {
            String value = rarity[r.ordinal()];
            if (value != null && !value.isBlank() && !value.strip().equals("0")) {
                put(weights, r.id(), value);
            }
        }
        root.add("rarity", weights);
        JsonObject coins = new JsonObject();
        JsonObject xps = new JsonObject();
        for (ChestStyle s : ChestStyle.values()) {
            coins.add(s.id(), range(coinsMin[s.ordinal()], coinsMax[s.ordinal()]));
            put(xps, s.id(), xp[s.ordinal()]);
        }
        root.add("coins", coins);
        root.add("xp", xps);
        JsonArray list = new JsonArray();
        for (Entry e : entries) {
            JsonObject o = new JsonObject();
            o.addProperty(e.kind.id(), e.target.strip());
            put(o, "weight", e.weight);
            o.add("count", range(e.countMin, e.countMax));
            if (e.kind != ChestTable.Kind.ITEM) {
                JsonObject r = new JsonObject();
                r.addProperty("min", Rarity.byOrdinal(e.rarityMin).id());
                r.addProperty("max", Rarity.byOrdinal(e.rarityMax).id());
                o.add("rarity", r);
            }
            JsonObject when = new JsonObject();
            when.add("depth", range(e.depthMin, e.depthMax));
            when.add("players", range(e.playersMin, e.playersMax));
            if (e.styles != 0) {
                JsonArray styles = new JsonArray();
                for (ChestStyle s : ChestStyle.values()) {
                    if ((e.styles & (1 << s.ordinal())) != 0) {
                        styles.add(s.id());
                    }
                }
                when.add("styles", styles);
            }
            o.add("when", when);
            list.add(o);
        }
        root.add("entries", list);
        return new GsonBuilder().disableHtmlEscaping().create().toJson(root);
    }

    private static JsonObject range(String min, String max) {
        JsonObject o = new JsonObject();
        put(o, "min", min);
        put(o, "max", max);
        return o;
    }

    /** Nombre si la saisie en est un, texte sinon (refusé par le serveur, qui nomme le champ). */
    private static void put(JsonObject o, String name, String raw) {
        String text = raw == null ? "" : raw.strip().replace(',', '.');
        try {
            if (text.contains(".")) {
                o.addProperty(name, Double.parseDouble(text));
            } else {
                o.addProperty(name, Long.parseLong(text));
            }
        } catch (NumberFormatException ex) {
            o.addProperty(name, text);
        }
    }
}
