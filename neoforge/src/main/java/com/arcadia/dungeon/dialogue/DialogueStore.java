package com.arcadia.dungeon.dialogue;

import com.arcadia.dungeon.player.PlayerData;
import com.arcadia.dungeon.player.PlayerSection;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Ce que les dialogues retiennent de chaque joueur, dans son fichier ({@link PlayerData}) : dialogues déjà finis
 * (première visite), drapeaux, quêtes données par dialogue (actives ou terminées, à défaut d'un système de quêtes
 * branché) et préférence « aller droit au but ». Au plus {@value #MAX_ENTRIES} entrées par ensemble ; écrit seulement
 * quand quelque chose change.
 */
public final class DialogueStore {

    static final int MAX_ENTRIES = 512;

    /** Mémoire d'un joueur. */
    static final class Memory {
        final Set<String> visited = new TreeSet<>();
        final Set<String> flags = new TreeSet<>();
        final Set<String> questsActive = new TreeSet<>();
        final Set<String> questsDone = new TreeSet<>();
        boolean direct;

        boolean empty() {
            return visited.isEmpty() && flags.isEmpty() && questsActive.isEmpty() && questsDone.isEmpty() && !direct;
        }
    }

    public static final PlayerSection<Memory> SECTION = new PlayerSection<>("dialogue", DialogueStore::readMemory,
            DialogueStore::writeMemory, Memory::new);

    private static DialogueStore cached;

    private final PlayerData data;

    private DialogueStore(PlayerData data) {
        this.data = data;
    }

    /** Vue sur d'autres données des joueurs (tests de migration). */
    public static DialogueStore of(PlayerData data) {
        return new DialogueStore(data);
    }

    public static DialogueStore get(MinecraftServer server) {
        PlayerData data = PlayerData.get(server);
        DialogueStore store = cached;
        if (store == null || store.data != data) {
            store = new DialogueStore(data);
            cached = store;
        }
        return store;
    }

    private Memory memory(UUID player) {
        return data.read(player, SECTION);
    }

    public boolean visited(UUID player, String tree) {
        return memory(player).visited.contains(tree);
    }

    public void visit(UUID player, String tree) {
        Memory memory = memory(player);
        if (!memory.visited.contains(tree) && memory.visited.size() < MAX_ENTRIES) {
            memory.visited.add(tree);
            data.changed(player);
        }
    }

    public boolean flag(UUID player, String flag) {
        return memory(player).flags.contains(flag);
    }

    public void flag(UUID player, String flag, boolean value) {
        Memory memory = memory(player);
        if (value == memory.flags.contains(flag)) {
            return;
        }
        if (!value) {
            memory.flags.remove(flag);
            data.changed(player);
        } else if (memory.flags.size() < MAX_ENTRIES) {
            memory.flags.add(flag);
            data.changed(player);
        }
    }

    public boolean questActive(UUID player, String quest) {
        return memory(player).questsActive.contains(quest);
    }

    public boolean questDone(UUID player, String quest) {
        return memory(player).questsDone.contains(quest);
    }

    /** Donne la quête ; faux si elle est déjà active ou terminée. */
    public boolean giveQuest(UUID player, String quest) {
        Memory memory = memory(player);
        if (memory.questsActive.contains(quest) || memory.questsDone.contains(quest)
                || memory.questsActive.size() >= MAX_ENTRIES) {
            return false;
        }
        memory.questsActive.add(quest);
        data.changed(player);
        return true;
    }

    /** Valide une quête active ; faux sinon. */
    public boolean completeQuest(UUID player, String quest) {
        Memory memory = memory(player);
        if (!memory.questsActive.contains(quest) || memory.questsDone.size() >= MAX_ENTRIES) {
            return false;
        }
        memory.questsActive.remove(quest);
        memory.questsDone.add(quest);
        data.changed(player);
        return true;
    }

    public boolean direct(UUID player) {
        return memory(player).direct;
    }

    public void direct(UUID player, boolean value) {
        Memory memory = memory(player);
        if (value != memory.direct) {
            memory.direct = value;
            data.changed(player);
        }
    }

    /** Oublie tout d'un joueur (tests). */
    public void reset(UUID player) {
        if (!memory(player).empty()) {
            data.put(player, SECTION, new Memory());
        }
    }

    // ---------------------------------------------------------------- NBT

    /** Mémoires à l'ancien format {uuid: mémoire}, détachées en mémoire (tests d'aller-retour). */
    public static DialogueStore load(CompoundTag tag, HolderLookup.Provider registries) {
        return new DialogueStore(PlayerData.detached(SECTION, tag));
    }

    /** Mémoires des joueurs en mémoire à l'ancien format (tests d'aller-retour). */
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return data.export(SECTION, tag);
    }

    private static Memory readMemory(CompoundTag entry) {
        Memory memory = new Memory();
        readSet(entry, "visited", memory.visited);
        readSet(entry, "flags", memory.flags);
        readSet(entry, "quests_active", memory.questsActive);
        readSet(entry, "quests_done", memory.questsDone);
        memory.direct = entry.getBoolean("direct");
        return memory;
    }

    private static CompoundTag writeMemory(Memory memory) {
        if (memory.empty()) {
            return null;
        }
        CompoundTag entry = new CompoundTag();
        writeSet(entry, "visited", memory.visited);
        writeSet(entry, "flags", memory.flags);
        writeSet(entry, "quests_active", memory.questsActive);
        writeSet(entry, "quests_done", memory.questsDone);
        entry.putBoolean("direct", memory.direct);
        return entry;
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
