package com.arcadia.dungeon.core.quest;

import com.arcadia.dungeon.core.gear.Rarity;

import java.util.Locale;

/**
 * Objectif d'une quête : {@code count} fois un événement qui convient.
 *
 * @param target     entité, donjon ou compétence visés ; {@link #ANY} : n'importe lequel
 * @param noDeath    donjon : fini sans tomber
 * @param maxMinutes donjon : fini en moins de ce nombre de minutes, 0 sans limite
 * @param minPlayers donjon : au moins ce nombre de joueurs à la fin (la difficulté monte avec le groupe)
 * @param rarity     butin : rareté minimale ({@code null} pour les autres types)
 */
public record QuestObjective(Type type, String target, int count, boolean noDeath, int maxMinutes, int minPlayers,
                             Rarity rarity) {

    public static final String ANY = "any";
    public static final int MAX_COUNT = 10_000;
    public static final int MAX_MINUTES = 240;
    public static final int MAX_PLAYERS = 8;
    private static final long TICKS_PER_MINUTE = 1200;

    public enum Type {
        KILL, DUNGEON, LOOT, SKILL;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Type byId(String id) {
            for (Type type : values()) {
                if (type.id().equals(id)) {
                    return type;
                }
            }
            return null;
        }
    }

    public QuestObjective {
        if (count < 1 || count > MAX_COUNT) {
            throw new IllegalArgumentException("count hors bornes : " + count);
        }
        if (type == Type.LOOT && rarity == null) {
            throw new IllegalArgumentException("rareté attendue pour un objectif de butin");
        }
    }

    /** Vrai si l'événement compte pour cet objectif. */
    public boolean matches(QuestEvent event) {
        return switch (type) {
            case KILL -> event instanceof QuestEvent.Kill kill && targets(kill.entity());
            case SKILL -> event instanceof QuestEvent.Skill skill && targets(skill.skill());
            case LOOT -> event instanceof QuestEvent.Loot loot && loot.rarity().ordinal() >= rarity.ordinal();
            case DUNGEON -> event instanceof QuestEvent.DungeonEnd end && end.victory() && targets(end.dungeon())
                    && (!noDeath || !end.died())
                    && (maxMinutes == 0 || end.ticks() <= maxMinutes * TICKS_PER_MINUTE)
                    && end.players() >= minPlayers;
        };
    }

    private boolean targets(String value) {
        return ANY.equals(target) || target.equals(value);
    }
}
