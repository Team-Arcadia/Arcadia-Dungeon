package com.arcadia.dungeon.core.quest;

import com.arcadia.dungeon.core.dungeon.ItemReward;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

/**
 * Écrit une quête au format de {@code dungeon_quest/<nom>.json}, relu à l'identique par {@link QuestParser} : sert au
 * menu d'administration (envoi au client, sauvegarde dans la configuration du monde).
 */
public final class QuestWriter {

    private QuestWriter() {}

    public static String write(QuestDefinition quest) {
        return json(quest).toString();
    }

    public static JsonObject json(QuestDefinition quest) {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", 1);
        root.addProperty("kind", quest.kind().id());
        if (quest.daily()) {
            root.addProperty("weight", quest.weight());
        }
        root.addProperty("title", quest.titleKey());
        root.addProperty("description", quest.descriptionKey());
        root.add("objective", objective(quest.objective()));
        root.add("reward", reward(quest.reward()));
        return root;
    }

    private static JsonObject objective(QuestObjective objective) {
        JsonObject o = new JsonObject();
        o.addProperty("type", objective.type().id());
        o.addProperty("count", objective.count());
        switch (objective.type()) {
            case KILL, SKILL -> o.addProperty("target", objective.target());
            case LOOT -> o.addProperty("rarity", objective.rarity().id());
            case DUNGEON -> {
                o.addProperty("target", objective.target());
                if (objective.noDeath()) {
                    o.addProperty("no_death", true);
                }
                if (objective.maxMinutes() > 0) {
                    o.addProperty("max_minutes", objective.maxMinutes());
                }
                if (objective.minPlayers() > 1) {
                    o.addProperty("min_players", objective.minPlayers());
                }
            }
        }
        return o;
    }

    private static JsonObject reward(QuestReward reward) {
        JsonObject o = new JsonObject();
        if (reward.coins() > 0) {
            o.addProperty("coins", reward.coins());
        }
        if (reward.xp() > 0) {
            o.addProperty("xp", reward.xp());
        }
        if (!reward.items().isEmpty()) {
            JsonArray items = new JsonArray();
            for (ItemReward item : reward.items()) {
                JsonObject entry = new JsonObject();
                entry.addProperty("item", item.item());
                entry.addProperty("count", item.count());
                items.add(entry);
            }
            o.add("items", items);
        }
        if (reward.hasTitle()) {
            o.addProperty("title", reward.title());
        }
        return o;
    }
}
