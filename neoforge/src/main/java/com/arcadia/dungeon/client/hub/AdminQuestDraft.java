package com.arcadia.dungeon.client.hub;

import com.arcadia.dungeon.core.dungeon.ItemReward;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestObjective;
import com.arcadia.dungeon.core.quest.QuestParser;
import com.arcadia.dungeon.core.quest.QuestReward;
import com.arcadia.dungeon.net.AdminState;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Fiche d'une quête en cours d'édition, champ par champ, telle que saisie : relue d'une quête reçue, réécrite en JSON
 * au format de {@code dungeon_quest} pour le serveur, seul juge (un nombre mal tapé part tel quel et revient refusé).
 */
public final class AdminQuestDraft {

    public static final String[] TYPES = {"kill", "dungeon", "loot", "skill"};

    public String id = "";
    public boolean daily = true;
    public String weight = "10";
    public int type;
    public String target = QuestObjective.ANY;
    public String count = "1";
    public Rarity rarity = Rarity.RARE;
    public boolean noDeath;
    public String maxMinutes = "0";
    public String minPlayers = "1";
    public String coins = "0";
    public String xp = "0";
    public String items = "";
    public String rewardTitle = "";
    public String title = "";
    public String description = "";
    /** Source de la quête reçue ({@code AdminState.DATAPACK}…), -1 pour une nouvelle. */
    public int source = -1;

    public boolean isNew() {
        return source < 0;
    }

    public String type() {
        return TYPES[type];
    }

    /** Fiche d'une quête reçue ; {@code null} si son JSON est illisible. */
    static AdminQuestDraft of(AdminState.Quest quest) {
        QuestDefinition definition;
        try {
            definition = QuestParser.parse(quest.id(), quest.json());
        } catch (DataException e) {
            return null;
        }
        AdminQuestDraft d = new AdminQuestDraft();
        d.id = quest.id();
        d.source = quest.source();
        d.daily = definition.daily();
        d.weight = Integer.toString(Math.max(1, definition.weight()));
        QuestObjective o = definition.objective();
        d.type = o.type().ordinal();
        d.target = o.target();
        d.count = Integer.toString(o.count());
        d.rarity = o.rarity() == null ? Rarity.RARE : o.rarity();
        d.noDeath = o.noDeath();
        d.maxMinutes = Integer.toString(o.maxMinutes());
        d.minPlayers = Integer.toString(o.minPlayers());
        QuestReward r = definition.reward();
        d.coins = Integer.toString(r.coins());
        d.xp = Integer.toString(r.xp());
        List<String> parts = new ArrayList<>();
        for (ItemReward item : r.items()) {
            parts.add(item.count() > 1 ? item.item() + "*" + item.count() : item.item());
        }
        d.items = String.join(", ", parts);
        d.rewardTitle = r.title();
        d.title = definition.titleKey();
        d.description = definition.descriptionKey();
        return d;
    }

    /** Identifiant envoyé : « nom » seul devient {@code arcadia_dungeon:nom}. */
    public String fullId() {
        String value = id.trim();
        return value.isEmpty() || value.contains(":") ? value : "arcadia_dungeon:" + value;
    }

    public String json() {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", 1);
        root.addProperty("kind", daily ? "daily" : "permanent");
        if (daily) {
            number(root, "weight", weight);
        }
        root.addProperty("title", title.trim());
        root.addProperty("description", description.trim());
        JsonObject objective = new JsonObject();
        objective.addProperty("type", type());
        number(objective, "count", count);
        if (type().equals("loot")) {
            objective.addProperty("rarity", rarity.id());
        } else if (!target.trim().isEmpty()) {
            objective.addProperty("target", target.trim());
        }
        if (type().equals("dungeon")) {
            if (noDeath) {
                objective.addProperty("no_death", true);
            }
            number(objective, "max_minutes", maxMinutes);
            number(objective, "min_players", minPlayers);
        }
        root.add("objective", objective);
        JsonObject reward = new JsonObject();
        number(reward, "coins", coins);
        number(reward, "xp", xp);
        JsonArray list = new JsonArray();
        for (String part : items.split(",")) {
            String entry = part.trim();
            if (entry.isEmpty()) {
                continue;
            }
            JsonObject item = new JsonObject();
            int star = entry.lastIndexOf('*');
            item.addProperty("item", star > 0 ? entry.substring(0, star).trim() : entry);
            if (star > 0) {
                number(item, "count", entry.substring(star + 1));
            }
            list.add(item);
        }
        if (!list.isEmpty()) {
            reward.add("items", list);
        }
        if (!rewardTitle.trim().isEmpty()) {
            reward.addProperty("title", rewardTitle.trim());
        }
        root.add("reward", reward);
        return root.toString();
    }

    /** Un nombre lisible part en nombre, sinon tel quel (le serveur le refuse avec sa raison). */
    private static void number(JsonObject object, String name, String text) {
        String value = text.trim();
        try {
            object.addProperty(name, Integer.parseInt(value));
        } catch (NumberFormatException e) {
            object.addProperty(name, value);
        }
    }
}
