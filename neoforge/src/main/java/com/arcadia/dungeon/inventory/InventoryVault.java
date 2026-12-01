package com.arcadia.dungeon.inventory;

import com.arcadia.dungeon.player.PlayerData;
import com.arcadia.dungeon.player.PlayerSection;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;

import java.util.Optional;
import java.util.UUID;

/**
 * États des joueurs entrés en donjon, dans le fichier de chaque joueur ({@link PlayerData}), écrits tout de suite
 * (hors thread) à chaque changement. Un enregistrement n'est jamais écrasé ; il n'est effacé qu'après une restauration
 * réussie.
 */
public final class InventoryVault {

    /** Pas d'enregistrement : composé vide (jamais écrit). */
    public static final PlayerSection<CompoundTag> SECTION = new PlayerSection<>("vault", CompoundTag::copy,
            CompoundTag::copy, CompoundTag::new);

    private static InventoryVault cached;

    private final PlayerData data;

    private InventoryVault(PlayerData data) {
        this.data = data;
    }

    /** Vue sur d'autres données des joueurs (tests de migration). */
    public static InventoryVault of(PlayerData data) {
        return new InventoryVault(data);
    }

    public static InventoryVault get(MinecraftServer server) {
        PlayerData data = PlayerData.get(server);
        InventoryVault vault = cached;
        if (vault == null || vault.data != data) {
            vault = new InventoryVault(data);
            cached = vault;
        }
        return vault;
    }

    /** Coffres à l'ancien format {uuid: état}, détachés en mémoire (tests d'aller-retour). */
    public static InventoryVault load(CompoundTag tag, HolderLookup.Provider registries) {
        return new InventoryVault(PlayerData.detached(SECTION, tag));
    }

    /** Coffres des joueurs en mémoire à l'ancien format (tests d'aller-retour). */
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return data.export(SECTION, tag);
    }

    /** @return faux si un enregistrement existait déjà : il est gardé tel quel */
    public boolean store(UUID player, CompoundTag state) {
        if (has(player) || state.isEmpty()) {
            return false;
        }
        data.put(player, SECTION, state.copy());
        data.saveNow(player);
        return true;
    }

    public boolean has(UUID player) {
        return !data.read(player, SECTION).isEmpty();
    }

    public Optional<CompoundTag> get(UUID player) {
        CompoundTag state = data.read(player, SECTION);
        return state.isEmpty() ? Optional.empty() : Optional.of(state.copy());
    }

    /** À n'appeler qu'après une restauration réussie. */
    public void remove(UUID player) {
        if (data.put(player, SECTION, new CompoundTag())) {
            data.saveNow(player);
        }
    }
}
