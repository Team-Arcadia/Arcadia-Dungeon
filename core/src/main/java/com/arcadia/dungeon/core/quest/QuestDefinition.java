package com.arcadia.dungeon.core.quest;

import java.util.Locale;

/**
 * Quête lue dans {@code dungeon_quest/<nom>.json}.
 *
 * @param kind   quotidienne (tirée chaque jour dans le pool) ou permanente (donnée par un personnage, une fois)
 * @param weight poids dans le tirage quotidien (0 pour une quête permanente)
 */
public record QuestDefinition(String id, String titleKey, String descriptionKey, Kind kind, int weight,
                              QuestObjective objective, QuestReward reward) {

    public static final int MAX_WEIGHT = 1000;

    public enum Kind {
        DAILY, PERMANENT;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Kind byId(String id) {
            for (Kind kind : values()) {
                if (kind.id().equals(id)) {
                    return kind;
                }
            }
            return null;
        }
    }

    public boolean daily() {
        return kind == Kind.DAILY;
    }
}
