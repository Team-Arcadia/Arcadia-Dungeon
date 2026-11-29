package com.arcadia.dungeon.inventory;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * États des joueurs entrés en donjon, enregistrés avec le monde principal. Un enregistrement n'est
 * jamais écrasé ; il n'est effacé qu'après une restauration réussie.
 */
public final class InventoryVault extends SavedData {

    private static final String NAME = "arcadia_dungeon_vault";

    private final Map<UUID, CompoundTag> states = new HashMap<>();

    private InventoryVault() {}

    public static InventoryVault get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(InventoryVault::new, InventoryVault::load), NAME);
    }

    /** Lecture du NBT sauvegardé (publique pour les tests d'aller-retour). */
    public static InventoryVault load(CompoundTag tag, HolderLookup.Provider registries) {
        InventoryVault vault = new InventoryVault();
        for (String key : tag.getAllKeys()) {
            try {
                vault.states.put(UUID.fromString(key), tag.getCompound(key));
            } catch (IllegalArgumentException ignored) {
                // Clé illisible : rien à rendre à personne.
            }
        }
        return vault;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        states.forEach((player, state) -> tag.put(player.toString(), state));
        return tag;
    }

    /** @return faux si un enregistrement existait déjà : il est gardé tel quel */
    public boolean store(UUID player, CompoundTag state) {
        if (states.containsKey(player)) {
            return false;
        }
        states.put(player, state.copy());
        setDirty();
        return true;
    }

    public boolean has(UUID player) {
        return states.containsKey(player);
    }

    public Optional<CompoundTag> get(UUID player) {
        return Optional.ofNullable(states.get(player)).map(CompoundTag::copy);
    }

    /** À n'appeler qu'après une restauration réussie. */
    public void remove(UUID player) {
        if (states.remove(player) != null) {
            setDirty();
        }
    }
}
