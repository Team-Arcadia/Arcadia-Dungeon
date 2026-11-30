package com.arcadia.dungeon.quest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.quest.QuestLog;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Journaux de quêtes des joueurs, gardés avec le monde. Le service marque les données à sauvegarder
 * ({@link #setDirty()}) après chaque changement.
 */
public final class QuestStore extends SavedData {

    private static final String NAME = "arcadia_dungeon_quests";

    private final Map<UUID, QuestLog> logs = new HashMap<>();

    private QuestStore() {}

    public static QuestStore get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(QuestStore::new, QuestStore::load), NAME);
    }

    public QuestLog log(UUID player) {
        return logs.computeIfAbsent(player, id -> new QuestLog());
    }

    /** Journaux gardés, par joueur (renouvellement forcé, menu d'administration). */
    public Map<UUID, QuestLog> logs() {
        return java.util.Collections.unmodifiableMap(logs);
    }

    /** Journal d'un joueur s'il en a un, sans en créer. */
    public java.util.Optional<QuestLog> find(UUID player) {
        return java.util.Optional.ofNullable(logs.get(player));
    }

    /** Oublie le journal d'un joueur (menu d'administration, tests, auto-test). */
    public void reset(UUID player) {
        if (logs.remove(player) != null) {
            setDirty();
        }
    }

    // ---------------------------------------------------------------- NBT

    /** Lecture du NBT sauvegardé (publique pour les tests d'aller-retour). */
    public static QuestStore load(CompoundTag tag, HolderLookup.Provider registries) {
        QuestStore store = new QuestStore();
        for (String key : tag.getAllKeys()) {
            try {
                UUID id = UUID.fromString(key);
                CompoundTag entry = tag.getCompound(key);
                QuestLog log = new QuestLog();
                ListTag titles = entry.getList("titles", Tag.TAG_STRING);
                List<String> names = new ArrayList<>();
                for (int i = 0; i < titles.size(); i++) {
                    names.add(titles.getString(i));
                }
                log.restore(entry.contains("day") ? entry.getLong("day") : Long.MIN_VALUE,
                        entry.getBoolean("accepted"), entries(entry, "dailies"), entries(entry, "permanents"), names,
                        entry.getString("title"));
                store.logs.put(id, log);
            } catch (IllegalArgumentException e) {
                ArcadiaDungeon.LOGGER.error("Journal de quêtes {} illisible, ignoré : {}", key, e.getMessage());
            }
        }
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        logs.forEach((player, log) -> {
            if (log.empty()) {
                return;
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
            tag.put(player.toString(), entry);
        });
        return tag;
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
