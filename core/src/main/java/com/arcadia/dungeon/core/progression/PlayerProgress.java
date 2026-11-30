package com.arcadia.dungeon.core.progression;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Progression d'un joueur. Immuable : chaque changement rend une nouvelle valeur, que le serveur
 * enregistre.
 *
 * @param selectedClass classe choisie, {@code null} tant que le joueur n'en a pas choisi
 * @param classXp       expérience totale par identifiant de classe
 * @param records       meilleur temps de victoire en ticks, par identifiant de donjon
 */
public record PlayerProgress(String selectedClass, Map<String, Integer> classXp, Map<String, Long> records) {

    public static final PlayerProgress EMPTY = new PlayerProgress(null, Map.of(), Map.of());

    public PlayerProgress {
        classXp = Map.copyOf(classXp);
        records = Map.copyOf(records);
        if (classXp.values().stream().anyMatch(xp -> xp < 0)) {
            throw new IllegalArgumentException("Expérience négative");
        }
        if (records.values().stream().anyMatch(ticks -> ticks < 0)) {
            throw new IllegalArgumentException("Record négatif");
        }
    }

    public Optional<String> selected() {
        return Optional.ofNullable(selectedClass);
    }

    public PlayerProgress select(String classId) {
        return new PlayerProgress(classId, classXp, records);
    }

    public int xp(String classId) {
        return classXp.getOrDefault(classId, 0);
    }

    public int level(String classId) {
        return Levels.levelFor(xp(classId));
    }

    /** Fixe l'expérience d'une classe (menu d'administration), bornée de 0 au seuil du niveau maximal. */
    public PlayerProgress withXp(String classId, int amount) {
        Map<String, Integer> updated = new HashMap<>(classXp);
        updated.put(classId, Math.max(0, Math.min(amount, Levels.MAX_XP)));
        return new PlayerProgress(selectedClass, updated, records);
    }

    /** Ajoute de l'expérience à une classe, plafonnée au seuil du niveau maximal. */
    public PlayerProgress addXp(String classId, int amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Gain d'expérience négatif : " + amount);
        }
        if (amount == 0) {
            return this;
        }
        // Un total déjà au-dessus du plafond n'est jamais réduit.
        int current = xp(classId);
        long capped = Math.max(current, Math.min((long) current + amount, Levels.MAX_XP));
        Map<String, Integer> updated = new HashMap<>(classXp);
        updated.put(classId, (int) capped);
        return new PlayerProgress(selectedClass, updated, records);
    }

    public OptionalLong record(String dungeonId) {
        Long best = records.get(dungeonId);
        return best == null ? OptionalLong.empty() : OptionalLong.of(best);
    }

    /** Enregistre le temps d'une victoire. Un temps égal au record ne le bat pas. */
    public RecordUpdate recordVictory(String dungeonId, long ticks) {
        OptionalLong previous = record(dungeonId);
        if (previous.isPresent() && previous.getAsLong() <= ticks) {
            return new RecordUpdate(this, previous, false);
        }
        Map<String, Long> updated = new HashMap<>(records);
        updated.put(dungeonId, ticks);
        return new RecordUpdate(new PlayerProgress(selectedClass, classXp, updated), previous, true);
    }
}
