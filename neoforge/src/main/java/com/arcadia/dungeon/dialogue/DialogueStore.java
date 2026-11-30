package com.arcadia.dungeon.dialogue;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Ce que les dialogues retiennent de chaque joueur, gardé avec le monde : dialogues déjà finis (première visite),
 * drapeaux, quêtes données par dialogue (actives ou terminées, à défaut d'un système de quêtes branché) et préférence
 * « aller droit au but ». Au plus {@value #MAX_ENTRIES} entrées par ensemble.
 */
public final class DialogueStore extends SavedData {

    private static final String NAME = "arcadia_dungeon_dialogues";
    static final int MAX_ENTRIES = 512;

    /** Mémoire d'un joueur. */
    private static final class Memory {
        final Set<String> visited = new TreeSet<>();
        final Set<String> flags = new TreeSet<>();
        final Set<String> questsActive = new TreeSet<>();
        final Set<String> questsDone = new TreeSet<>();
        boolean direct;

        boolean empty() {
            return visited.isEmpty() && flags.isEmpty() && questsActive.isEmpty() && questsDone.isEmpty() && !direct;
        }
    }

    private static final Memory EMPTY = new Memory();

    private final Map<UUID, Memory> players = new HashMap<>();

    private DialogueStore() {}

    public static DialogueStore get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(DialogueStore::new, DialogueStore::load), NAME);
    }

    private Memory read(UUID player) {
        return players.getOrDefault(player, EMPTY);
    }

    private Memory write(UUID player) {
        setDirty();
        return players.computeIfAbsent(player, id -> new Memory());
    }

    public boolean visited(UUID player, String tree) {
        return read(player).visited.contains(tree);
    }

    public void visit(UUID player, String tree) {
        if (!visited(player, tree) && read(player).visited.size() < MAX_ENTRIES) {
            write(player).visited.add(tree);
        }
    }

    public boolean flag(UUID player, String flag) {
        return read(player).flags.contains(flag);
    }

    public void flag(UUID player, String flag, boolean value) {
        if (value == flag(player, flag)) {
            return;
        }
        if (!value) {
            write(player).flags.remove(flag);
        } else if (read(player).flags.size() < MAX_ENTRIES) {
            write(player).flags.add(flag);
        }
    }

    public boolean questActive(UUID player, String quest) {
        return read(player).questsActive.contains(quest);
    }

    public boolean questDone(UUID player, String quest) {
        return read(player).questsDone.contains(quest);
    }

    /** Donne la quête ; faux si elle est déjà active ou terminée. */
    public boolean giveQuest(UUID player, String quest) {
        Memory memory = read(player);
        if (memory.questsActive.contains(quest) || memory.questsDone.contains(quest)
                || memory.questsActive.size() >= MAX_ENTRIES) {
            return false;
        }
        write(player).questsActive.add(quest);
        return true;
    }

    /** Valide une quête active ; faux sinon. */
    public boolean completeQuest(UUID player, String quest) {
        if (!questActive(player, quest) || read(player).questsDone.size() >= MAX_ENTRIES) {
            return false;
        }
        Memory memory = write(player);
        memory.questsActive.remove(quest);
        memory.questsDone.add(quest);
        return true;
    }

    public boolean direct(UUID player) {
        return read(player).direct;
    }

    public void direct(UUID player, boolean value) {
        if (value != direct(player)) {
            write(player).direct = value;
        }
    }

    /** Oublie tout d'un joueur (tests). */
    public void reset(UUID player) {
        if (players.remove(player) != null) {
            setDirty();
        }
    }

    // ---------------------------------------------------------------- NBT

    /** Lecture du NBT sauvegardé (publique pour les tests d'aller-retour). */
    public static DialogueStore load(CompoundTag tag, HolderLookup.Provider registries) {
        DialogueStore store = new DialogueStore();
        for (String key : tag.getAllKeys()) {
            try {
                UUID id = UUID.fromString(key);
                CompoundTag entry = tag.getCompound(key);
                Memory memory = new Memory();
                readSet(entry, "visited", memory.visited);
                readSet(entry, "flags", memory.flags);
                readSet(entry, "quests_active", memory.questsActive);
                readSet(entry, "quests_done", memory.questsDone);
                memory.direct = entry.getBoolean("direct");
                if (!memory.empty()) {
                    store.players.put(id, memory);
                }
            } catch (IllegalArgumentException e) {
                ArcadiaDungeon.LOGGER.error("Mémoire de dialogue {} illisible, ignorée : {}", key, e.getMessage());
            }
        }
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        players.forEach((player, memory) -> {
            if (memory.empty()) {
                return;
            }
            CompoundTag entry = new CompoundTag();
            writeSet(entry, "visited", memory.visited);
            writeSet(entry, "flags", memory.flags);
            writeSet(entry, "quests_active", memory.questsActive);
            writeSet(entry, "quests_done", memory.questsDone);
            entry.putBoolean("direct", memory.direct);
            tag.put(player.toString(), entry);
        });
        return tag;
    }

    private static void readSet(CompoundTag entry, String name, Set<String> into) {
        ListTag list = entry.getList(name, Tag.TAG_STRING);
        for (int i = 0; i < list.size() && into.size() < MAX_ENTRIES; i++) {
            into.add(list.getString(i));
        }
    }

    private static void writeSet(CompoundTag entry, String name, Set<String> values) {
        ListTag list = new ListTag();
        values.forEach(value -> list.add(StringTag.valueOf(value)));
        entry.put(name, list);
    }
}
