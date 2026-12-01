package com.arcadia.dungeon.fragment;

import com.arcadia.dungeon.player.PlayerData;
import com.arcadia.dungeon.player.PlayerSection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Fragments de récit découverts par chaque joueur (ids), dans son fichier ({@link PlayerData}), à part du reste :
 * gardés à la mort, entre les parties et à la reconnexion. Écrits seulement quand ils changent.
 */
public final class FragmentStore {

    /** Borne de lecture : des données abîmées ne font jamais grossir la mémoire. */
    static final int MAX = 512;

    public static final PlayerSection<Set<String>> SECTION = new PlayerSection<>("fragments", FragmentStore::read,
            FragmentStore::write, LinkedHashSet::new);

    private static FragmentStore cached;

    private final PlayerData data;

    private FragmentStore(PlayerData data) {
        this.data = data;
    }

    /** Vue sur d'autres données des joueurs (tests). */
    public static FragmentStore of(PlayerData data) {
        return new FragmentStore(data);
    }

    public static FragmentStore get(MinecraftServer server) {
        PlayerData data = PlayerData.get(server);
        FragmentStore store = cached;
        if (store == null || store.data != data) {
            store = new FragmentStore(data);
            cached = store;
        }
        return store;
    }

    public boolean has(UUID player, String fragment) {
        return data.read(player, SECTION).contains(fragment);
    }

    /** Fragments découverts (vue en lecture seule, dans l'ordre des découvertes). */
    public Set<String> discovered(UUID player) {
        return java.util.Collections.unmodifiableSet(data.read(player, SECTION));
    }

    /** @return vrai si le fragment est nouveau pour ce joueur */
    public boolean add(UUID player, String fragment) {
        Set<String> set = data.read(player, SECTION);
        if (set.size() >= MAX || !set.add(fragment)) {
            return false;
        }
        data.changed(player);
        return true;
    }

    /** Oublie un fragment (administration, tests). */
    public boolean remove(UUID player, String fragment) {
        boolean removed = data.read(player, SECTION).remove(fragment);
        if (removed) {
            data.changed(player);
        }
        return removed;
    }

    private static Set<String> read(CompoundTag tag) {
        Set<String> set = new LinkedHashSet<>();
        ListTag list = tag.getList("ids", Tag.TAG_STRING);
        for (int i = 0; i < list.size() && set.size() < MAX; i++) {
            String id = list.getString(i);
            if (!id.isEmpty() && id.length() <= 128) {
                set.add(id);
            }
        }
        return set;
    }

    private static CompoundTag write(Set<String> set) {
        if (set.isEmpty()) {
            return null;
        }
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        set.forEach(id -> list.add(StringTag.valueOf(id)));
        tag.put("ids", list);
        return tag;
    }
}
