package com.arcadia.dungeon.economy;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.economy.Economy;
import com.arcadia.dungeon.core.economy.Wallet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Bourses des joueurs (rouages et nombre d'achats), enregistrées avec le monde, à part de l'inventaire et de son
 * isolation. Chaque changement passe par {@link #put} et marque les données à sauvegarder.
 */
public final class WalletStore extends SavedData {

    private static final String NAME = "arcadia_dungeon_wallets";

    private final Map<UUID, Wallet> wallets = new HashMap<>();

    private WalletStore() {}

    public static WalletStore get(MinecraftServer server) {
        return server.overworld().getDataStorage()
                .computeIfAbsent(new SavedData.Factory<>(WalletStore::new, WalletStore::load), NAME);
    }

    public Wallet wallet(UUID player) {
        return wallets.getOrDefault(player, Wallet.EMPTY);
    }

    public void put(UUID player, Wallet wallet) {
        if (wallet.equals(Wallet.EMPTY)) {
            wallets.remove(player);
        } else {
            wallets.put(player, wallet);
        }
        setDirty();
    }

    public void credit(UUID player, int amount) {
        if (amount > 0) {
            put(player, wallet(player).credit(amount));
        }
    }

    // ---------------------------------------------------------------- NBT

    /** Lecture du NBT sauvegardé (publique pour les tests d'aller-retour). */
    public static WalletStore load(CompoundTag tag, HolderLookup.Provider registries) {
        WalletStore store = new WalletStore();
        for (String key : tag.getAllKeys()) {
            try {
                CompoundTag entry = tag.getCompound(key);
                int balance = Math.clamp(entry.getInt("balance"), 0, Economy.MAX_BALANCE);
                store.wallets.put(UUID.fromString(key), new Wallet(balance, Math.max(0, entry.getInt("purchases"))));
            } catch (IllegalArgumentException e) {
                ArcadiaDungeon.LOGGER.error("Bourse {} illisible, ignorée : {}", key, e.getMessage());
            }
        }
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        wallets.forEach((player, wallet) -> {
            CompoundTag entry = new CompoundTag();
            entry.putInt("balance", wallet.balance());
            entry.putInt("purchases", wallet.purchases());
            tag.put(player.toString(), entry);
        });
        return tag;
    }
}
