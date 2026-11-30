package com.arcadia.dungeon.core.quest;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Journal de quêtes d'un joueur : quêtes du jour (tirées, puis acceptées auprès d'un personnage), quêtes permanentes
 * données une fois, titres gagnés. Les définitions viennent d'ailleurs ({@code lookup}) : une quête dont la définition
 * a disparu ne bouge plus et ne se réclame pas.
 */
public final class QuestLog {

    /** Nom que les dialogues donnent à l'ensemble des quêtes du jour. */
    public static final String DAILY = "daily";
    public static final int MAX_PERMANENT = 64;
    public static final int MAX_TITLES = 64;

    public enum Status { OFFERED, ACTIVE, READY, CLAIMED }

    /** Une quête du journal. */
    public static final class Entry {
        private final String id;
        private int progress;
        private boolean claimed;

        public Entry(String id, int progress, boolean claimed) {
            this.id = id;
            this.progress = Math.max(0, progress);
            this.claimed = claimed;
        }

        public String id() {
            return id;
        }

        public int progress() {
            return progress;
        }

        public boolean claimed() {
            return claimed;
        }
    }

    private long day = Long.MIN_VALUE;
    private boolean accepted;
    private final List<Entry> dailies = new ArrayList<>();
    private final Map<String, Entry> permanents = new LinkedHashMap<>();
    private final Set<String> titles = new TreeSet<>();
    private String activeTitle = "";

    public long day() {
        return day;
    }

    public boolean accepted() {
        return accepted;
    }

    public List<Entry> dailies() {
        return Collections.unmodifiableList(dailies);
    }

    public Collection<Entry> permanents() {
        return Collections.unmodifiableCollection(permanents.values());
    }

    public Set<String> titles() {
        return Collections.unmodifiableSet(titles);
    }

    public String activeTitle() {
        return activeTitle;
    }

    /**
     * Nouveau jour : nouvelles quêtes tirées, à accepter de nouveau ; l'avancée des anciennes est perdue.
     * Un jour qui recule (heure de renouvellement, fuseau ou horloge changés) ne renouvelle rien : sinon le
     * tirage de la veille reviendrait sans ses réclamations. {@link #redraw} force un tirage.
     *
     * @return vrai si le journal a changé
     */
    public boolean renew(long today, Supplier<List<String>> draw) {
        if (today <= day) {
            return false;
        }
        day = today;
        accepted = false;
        dailies.clear();
        for (String id : draw.get()) {
            dailies.add(new Entry(id, 0, false));
        }
        return true;
    }

    /** Renouvellement forcé (menu d'administration) : nouveau tirage même si le jour n'a pas changé. */
    public void redraw(long today, Supplier<List<String>> draw) {
        day = Long.MIN_VALUE;
        renew(today, draw);
    }

    /** Accepte les quêtes du jour ; faux si déjà fait ou s'il n'y en a pas. */
    public boolean acceptDailies() {
        if (accepted || dailies.isEmpty()) {
            return false;
        }
        accepted = true;
        return true;
    }

    /** Donne une quête permanente ; faux si elle est déjà au journal (en cours ou réclamée) ou s'il est plein. */
    public boolean give(String id) {
        if (permanents.containsKey(id) || permanents.size() >= MAX_PERMANENT) {
            return false;
        }
        permanents.put(id, new Entry(id, 0, false));
        return true;
    }

    public Optional<Entry> entry(String id) {
        Entry permanent = permanents.get(id);
        if (permanent != null) {
            return Optional.of(permanent);
        }
        return dailies.stream().filter(entry -> entry.id.equals(id)).findFirst();
    }

    public Status status(Entry entry, QuestDefinition definition) {
        if (entry.claimed) {
            return Status.CLAIMED;
        }
        if (!accepted && dailies.contains(entry)) {
            return Status.OFFERED;
        }
        return entry.progress >= definition.objective().count() ? Status.READY : Status.ACTIVE;
    }

    /**
     * Fait avancer les quêtes acceptées et non finies que l'événement concerne.
     *
     * @return quêtes qui ont avancé (celles qui viennent d'atteindre leur but comprises)
     */
    public List<Entry> record(QuestEvent event, Function<String, Optional<QuestDefinition>> lookup) {
        List<Entry> changed = new ArrayList<>();
        if (accepted) {
            dailies.forEach(entry -> advance(entry, event, lookup, changed));
        }
        permanents.values().forEach(entry -> advance(entry, event, lookup, changed));
        return changed;
    }

    private static void advance(Entry entry, QuestEvent event, Function<String, Optional<QuestDefinition>> lookup,
                                List<Entry> changed) {
        if (entry.claimed) {
            return;
        }
        QuestDefinition definition = lookup.apply(entry.id).orElse(null);
        if (definition == null || entry.progress >= definition.objective().count()
                || !definition.objective().matches(event)) {
            return;
        }
        entry.progress++;
        changed.add(entry);
    }

    /**
     * Mène au but les quêtes du journal non réclamées (menu d'administration) ; les quêtes du jour sont acceptées.
     *
     * @return nombre de quêtes changées
     */
    public int finishAll(Function<String, Optional<QuestDefinition>> lookup) {
        if (!dailies.isEmpty()) {
            accepted = true;
        }
        int changed = 0;
        List<Entry> all = new ArrayList<>(dailies);
        all.addAll(permanents.values());
        for (Entry entry : all) {
            QuestDefinition definition = entry.claimed ? null : lookup.apply(entry.id).orElse(null);
            if (definition != null && entry.progress < definition.objective().count()) {
                entry.progress = definition.objective().count();
                changed++;
            }
        }
        return changed;
    }

    /**
     * Réclame une quête finie : elle ne se réclame qu'une fois ; le titre gagné devient le titre porté.
     *
     * @return la définition à récompenser, vide si refusé
     */
    public Optional<QuestDefinition> claim(String id, Function<String, Optional<QuestDefinition>> lookup) {
        Entry entry = entry(id).orElse(null);
        QuestDefinition definition = lookup.apply(id).orElse(null);
        if (entry == null || definition == null || status(entry, definition) != Status.READY) {
            return Optional.empty();
        }
        entry.claimed = true;
        if (definition.reward().hasTitle() && titles.size() < MAX_TITLES) {
            titles.add(definition.reward().title());
            activeTitle = definition.reward().title();
        }
        return Optional.of(definition);
    }

    /** Porte un titre gagné, ou aucun ({@code ""}) ; faux si le titre n'est pas gagné. */
    public boolean wear(String title) {
        if (!title.isEmpty() && !titles.contains(title)) {
            return false;
        }
        activeTitle = title;
        return true;
    }

    // ---------------------------------------------------------------- relecture (sauvegarde)

    /** Rétablit l'état sauvegardé ; les entrées en trop sont ignorées. */
    public void restore(long savedDay, boolean savedAccepted, List<Entry> savedDailies, List<Entry> savedPermanents,
                        Collection<String> savedTitles, String savedActive) {
        day = savedDay;
        accepted = savedAccepted;
        dailies.clear();
        savedDailies.stream().limit(QuestBoard.MAX_DAILY).forEach(dailies::add);
        permanents.clear();
        savedPermanents.stream().limit(MAX_PERMANENT).forEach(entry -> permanents.putIfAbsent(entry.id, entry));
        titles.clear();
        savedTitles.stream().limit(MAX_TITLES).forEach(titles::add);
        activeTitle = titles.contains(savedActive) ? savedActive : "";
    }

    public boolean empty() {
        return day == Long.MIN_VALUE && permanents.isEmpty() && titles.isEmpty();
    }
}
