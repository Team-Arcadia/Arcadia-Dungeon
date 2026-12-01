package com.arcadia.dungeon.quest;

import com.arcadia.dungeon.core.quest.QuestLog;
import com.arcadia.dungeon.player.PlayerData;
import com.arcadia.dungeon.player.PlayerSection;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Journaux de quêtes des joueurs, dans le fichier de chaque joueur ({@link PlayerData}). Le service signale chaque
 * changement ({@link #setDirty(UUID)}) ; seul un journal changé est écrit. Le journal garde la génération du tirage
 * qu'il porte : un renouvellement forcé s'applique aux joueurs hors ligne à leur prochaine lecture.
 */
public final class QuestStore {

    /** Génération inconnue (journal d'avant ce champ ou tout neuf) : adoptée sans nouveau tirage. */
    public static final int UNKNOWN = Integer.MIN_VALUE;

    /** Journal et génération de son tirage. */
    static final class Journal {
        final QuestLog log;
        int generation = UNKNOWN;

        Journal(QuestLog log) {
            this.log = log;
        }
    }

    public static final PlayerSection<Journal> SECTION = new PlayerSection<>("quests", QuestStore::readJournal,
            QuestStore::writeJournal, () -> new Journal(new QuestLog()));

    private static QuestStore cached;

    private final PlayerData data;

    private QuestStore(PlayerData data) {
        this.data = data;
    }

    /** Vue sur d'autres données des joueurs (tests de migration). */
    public static QuestStore of(PlayerData data) {
        return new QuestStore(data);
    }

    public static QuestStore get(MinecraftServer server) {
        PlayerData data = PlayerData.get(server);
        QuestStore store = cached;
        if (store == null || store.data != data) {
            store = new QuestStore(data);
            cached = store;
        }
        return store;
    }

    /** Journal du joueur (vide s'il n'en a pas) ; à signaler par {@link #setDirty(UUID)} s'il change. */
    public QuestLog log(UUID player) {
        return data.read(player, SECTION).log;
    }

    /** Journaux des joueurs en mémoire (en ligne, ou lus récemment par l'administration). */
    public Map<UUID, QuestLog> logs() {
        Map<UUID, QuestLog> logs = new java.util.LinkedHashMap<>();
        data.loadedValues(SECTION).forEach((id, journal) -> logs.put(id, journal.log));
        return java.util.Collections.unmodifiableMap(logs);
    }

    /** Joueurs récents, du plus récent au plus ancien (liste de l'administration, sans lire leurs fichiers). */
    public List<UUID> known() {
        return data.recent();
    }

    /** Journal d'un joueur s'il en a un non vide. */
    public Optional<QuestLog> find(UUID player) {
        QuestLog log = log(player);
        return log.empty() ? Optional.empty() : Optional.of(log);
    }

    public int generation(UUID player) {
        return data.read(player, SECTION).generation;
    }

    /** Génération du tirage porté ; écrite avec le prochain changement du journal. */
    public void setGeneration(UUID player, int generation) {
        data.read(player, SECTION).generation = generation;
    }

    /** Le journal du joueur a changé : à écrire. */
    public void setDirty(UUID player) {
        data.changed(player);
    }

    /** Oublie le journal d'un joueur (menu d'administration, tests, auto-test). */
    public void reset(UUID player) {
        if (!log(player).empty()) {
            data.put(player, SECTION, new Journal(new QuestLog()));
        }
    }

    // ---------------------------------------------------------------- NBT

    /** Journaux à l'ancien format {uuid: journal}, détachés en mémoire (tests d'aller-retour). */
    public static QuestStore load(CompoundTag tag, HolderLookup.Provider registries) {
        return new QuestStore(PlayerData.detached(SECTION, tag));
    }

    /** Journaux des joueurs en mémoire à l'ancien format (tests d'aller-retour). */
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return data.export(SECTION, tag);
    }

    private static Journal readJournal(CompoundTag entry) {
        QuestLog log = new QuestLog();
        ListTag titles = entry.getList("titles", Tag.TAG_STRING);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < titles.size() && i < QuestLog.MAX_TITLES; i++) {
            names.add(titles.getString(i));
        }
        log.restore(entry.contains("day") ? entry.getLong("day") : Long.MIN_VALUE, entry.getBoolean("accepted"),
                entries(entry, "dailies"), entries(entry, "permanents"), names, entry.getString("title"));
        Journal journal = new Journal(log);
        if (entry.contains("generation", Tag.TAG_INT)) {
            journal.generation = entry.getInt("generation");
        }
        return journal;
    }

    private static CompoundTag writeJournal(Journal journal) {
        QuestLog log = journal.log;
        if (log.empty()) {
            return null;
        }
        CompoundTag entry = new CompoundTag();
        if (log.day() != Long.MIN_VALUE) {
            entry.putLong("day", log.day());
        }
        entry.putBoolean("accepted", log.accepted());
        entry.put("dailies", write(log.dailies()));
        entry.put("permanents", write(log.permanents()));
        ListTag titles = new ListTag();
        log.titles().forEach(title -> titles.add(StringTag.valueOf(title)));
        entry.put("titles", titles);
        entry.putString("title", log.activeTitle());
        if (journal.generation != UNKNOWN) {
            entry.putInt("generation", journal.generation);
        }
        return entry;
    }

    private static List<QuestLog.Entry> entries(CompoundTag tag, String name) {
        ListTag list = tag.getList(name, Tag.TAG_COMPOUND);
        List<QuestLog.Entry> entries = new ArrayList<>(list.size());
        for (int i = 0; i < list.size(); i++) {
            CompoundTag quest = list.getCompound(i);
            String id = quest.getString("id");
            if (!id.isEmpty()) {
                entries.add(new QuestLog.Entry(id, quest.getInt("progress"), quest.getBoolean("claimed")));
            }
        }
        return entries;
    }

    private static ListTag write(Collection<QuestLog.Entry> entries) {
        ListTag list = new ListTag();
        for (QuestLog.Entry entry : entries) {
            CompoundTag quest = new CompoundTag();
            quest.putString("id", entry.id());
            quest.putInt("progress", entry.progress());
            quest.putBoolean("claimed", entry.claimed());
            list.add(quest);
        }
        return list;
    }
}
