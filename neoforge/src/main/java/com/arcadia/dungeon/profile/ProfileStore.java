package com.arcadia.dungeon.profile;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/** Progression des joueurs (classe choisie, expérience par classe, records), enregistrée avec le monde. */
public final class ProfileStore extends SavedData {

    private static final String NAME = "arcadia_dungeon_profiles";

    private final Map<UUID, PlayerProgress> profiles = new HashMap<>();

    private ProfileStore() {}

    public static ProfileStore get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(ProfileStore::new, ProfileStore::load), NAME);
    }

    /** Lecture du NBT sauvegardé (publique pour les tests d'aller-retour). */
    public static ProfileStore load(CompoundTag tag, HolderLookup.Provider registries) {
        ProfileStore store = new ProfileStore();
        for (String key : tag.getAllKeys()) {
            try {
                CompoundTag profile = tag.getCompound(key);
                Map<String, Integer> xp = new HashMap<>();
                CompoundTag xpTag = profile.getCompound("xp");
                xpTag.getAllKeys().forEach(id -> xp.put(id, Math.max(0, xpTag.getInt(id))));
                Map<String, Long> records = new HashMap<>();
                CompoundTag recordTag = profile.getCompound("records");
                recordTag.getAllKeys().forEach(id -> records.put(id, Math.max(0, recordTag.getLong(id))));
                String selected = profile.contains("class") ? profile.getString("class") : null;
                store.profiles.put(UUID.fromString(key), new PlayerProgress(selected, xp, records));
            } catch (IllegalArgumentException e) {
                ArcadiaDungeon.LOGGER.error("Profil {} illisible, ignoré : {}", key, e.getMessage());
            }
        }
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        profiles.forEach((player, progress) -> {
            CompoundTag profile = new CompoundTag();
            progress.selected().ifPresent(id -> profile.putString("class", id));
            CompoundTag xp = new CompoundTag();
            progress.classXp().forEach(xp::putInt);
            profile.put("xp", xp);
            CompoundTag records = new CompoundTag();
            progress.records().forEach(records::putLong);
            profile.put("records", records);
            tag.put(player.toString(), profile);
        });
        return tag;
    }

    public PlayerProgress get(UUID player) {
        return profiles.getOrDefault(player, PlayerProgress.EMPTY);
    }

    public PlayerProgress update(UUID player, UnaryOperator<PlayerProgress> change) {
        PlayerProgress updated = change.apply(get(player));
        profiles.put(player, updated);
        setDirty();
        return updated;
    }
}
