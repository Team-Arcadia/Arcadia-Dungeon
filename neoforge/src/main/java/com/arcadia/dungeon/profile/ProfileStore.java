package com.arcadia.dungeon.profile;

import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.player.PlayerData;
import com.arcadia.dungeon.player.PlayerSection;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Progression des joueurs (classe choisie, expérience par classe, records), dans le fichier de chaque joueur
 * ({@link PlayerData}) ; écrite seulement quand elle change.
 */
public final class ProfileStore {

    public static final PlayerSection<PlayerProgress> SECTION = new PlayerSection<>("profile", ProfileStore::read,
            ProfileStore::write, () -> PlayerProgress.EMPTY);

    private static ProfileStore cached;

    private final PlayerData data;

    private ProfileStore(PlayerData data) {
        this.data = data;
    }

    /** Vue sur d'autres données des joueurs (tests de migration). */
    public static ProfileStore of(PlayerData data) {
        return new ProfileStore(data);
    }

    public static ProfileStore get(MinecraftServer server) {
        PlayerData data = PlayerData.get(server);
        ProfileStore store = cached;
        if (store == null || store.data != data) {
            store = new ProfileStore(data);
            cached = store;
        }
        return store;
    }

    /** Profils à l'ancien format {uuid: profil}, détachés en mémoire (tests d'aller-retour). */
    public static ProfileStore load(CompoundTag tag, HolderLookup.Provider registries) {
        return new ProfileStore(PlayerData.detached(SECTION, tag));
    }

    /** Profils des joueurs en mémoire à l'ancien format (tests d'aller-retour). */
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return data.export(SECTION, tag);
    }

    public PlayerProgress get(UUID player) {
        return data.read(player, SECTION);
    }

    public PlayerProgress update(UUID player, UnaryOperator<PlayerProgress> change) {
        PlayerProgress updated = change.apply(get(player));
        data.put(player, SECTION, updated);
        return updated;
    }

    private static PlayerProgress read(CompoundTag profile) {
        Map<String, Integer> xp = new HashMap<>();
        CompoundTag xpTag = profile.getCompound("xp");
        xpTag.getAllKeys().forEach(id -> xp.put(id, Math.max(0, xpTag.getInt(id))));
        Map<String, Long> records = new HashMap<>();
        CompoundTag recordTag = profile.getCompound("records");
        recordTag.getAllKeys().forEach(id -> records.put(id, Math.max(0, recordTag.getLong(id))));
        String selected = profile.contains("class") ? profile.getString("class") : null;
        return new PlayerProgress(selected, xp, records);
    }

    private static CompoundTag write(PlayerProgress progress) {
        if (progress.equals(PlayerProgress.EMPTY)) {
            return null;
        }
        CompoundTag profile = new CompoundTag();
        progress.selected().ifPresent(id -> profile.putString("class", id));
        CompoundTag xp = new CompoundTag();
        progress.classXp().forEach(xp::putInt);
        profile.put("xp", xp);
        CompoundTag records = new CompoundTag();
        progress.records().forEach(records::putLong);
        profile.put("records", records);
        return profile;
    }
}
