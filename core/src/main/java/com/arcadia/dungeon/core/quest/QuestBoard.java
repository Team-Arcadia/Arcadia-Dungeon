package com.arcadia.dungeon.core.quest;

import com.arcadia.dungeon.core.generation.SeededRandom;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Tirage des quêtes du jour : le jour commence à une heure fixe (fuseau donné), et un joueur tire toujours les mêmes
 * quêtes un même jour, quel que soit l'ordre de chargement du pool.
 */
public final class QuestBoard {

    public static final int MAX_DAILY = 6;

    private QuestBoard() {}

    /** Numéro du jour (jours depuis 1970) à l'instant {@code epochMillis}, le jour changeant à {@code resetHour}. */
    public static long day(long epochMillis, ZoneId zone, int resetHour) {
        return Instant.ofEpochMilli(epochMillis).atZone(zone).minusHours(resetHour).toLocalDate().toEpochDay();
    }

    /** Instant du prochain changement de jour, en millisecondes. */
    public static long nextReset(long epochMillis, ZoneId zone, int resetHour) {
        LocalDate date = LocalDate.ofEpochDay(day(epochMillis, zone, resetHour) + 1);
        ZonedDateTime reset = date.atStartOfDay(zone).plusHours(resetHour);
        return reset.toInstant().toEpochMilli();
    }

    /**
     * Tire {@code count} quêtes quotidiennes différentes, au poids, sans remise.
     *
     * @return identifiants dans l'ordre du tirage (moins si le pool est trop petit)
     */
    public static List<String> draw(List<QuestDefinition> pool, long day, UUID player, int count) {
        List<QuestDefinition> left = new ArrayList<>();
        for (QuestDefinition quest : pool) {
            if (quest.daily() && quest.weight() > 0) {
                left.add(quest);
            }
        }
        left.sort(Comparator.comparing(QuestDefinition::id));
        long seed = day * 0x9E3779B97F4A7C15L ^ player.getMostSignificantBits() ^ Long.rotateLeft(
                player.getLeastSignificantBits(), 17);
        SeededRandom random = SeededRandom.stream(seed, "quest_daily", 0);
        List<String> drawn = new ArrayList<>();
        int wanted = Math.min(Math.max(0, count), MAX_DAILY);
        while (drawn.size() < wanted && !left.isEmpty()) {
            int total = 0;
            for (QuestDefinition quest : left) {
                total += quest.weight();
            }
            int roll = random.nextInt(total);
            for (int i = 0; i < left.size(); i++) {
                roll -= left.get(i).weight();
                if (roll < 0) {
                    drawn.add(left.remove(i).id());
                    break;
                }
            }
        }
        return drawn;
    }
}
