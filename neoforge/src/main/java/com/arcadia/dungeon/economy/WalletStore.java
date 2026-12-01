package com.arcadia.dungeon.economy;

import com.arcadia.dungeon.core.economy.Economy;
import com.arcadia.dungeon.core.economy.Wallet;
import com.arcadia.dungeon.player.PlayerData;
import com.arcadia.dungeon.player.PlayerSection;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;

import java.util.UUID;

/**
 * Bourses des joueurs (rouages et nombre d'achats), dans le fichier de chaque joueur ({@link PlayerData}), à part de
 * l'inventaire et de son isolation. Chaque changement passe par {@link #put} et n'est écrit que s'il change la bourse.
 */
public final class WalletStore {

    public static final PlayerSection<Wallet> SECTION = new PlayerSection<>("wallet", WalletStore::read,
            WalletStore::write, () -> Wallet.EMPTY);

    private static WalletStore cached;

    private final PlayerData data;

    private WalletStore(PlayerData data) {
        this.data = data;
    }

    /** Vue sur d'autres données des joueurs (tests de migration). */
    public static WalletStore of(PlayerData data) {
        return new WalletStore(data);
    }

    public static WalletStore get(MinecraftServer server) {
        PlayerData data = PlayerData.get(server);
        WalletStore store = cached;
        if (store == null || store.data != data) {
            store = new WalletStore(data);
            cached = store;
        }
        return store;
    }

    public Wallet wallet(UUID player) {
        return data.read(player, SECTION);
    }

    public void put(UUID player, Wallet wallet) {
        data.put(player, SECTION, wallet);
    }

    public void credit(UUID player, int amount) {
        if (amount > 0) {
            put(player, wallet(player).credit(amount));
        }
    }

    /** Vrai si une donnée d'un joueur en mémoire attend d'être écrite. */
    public boolean isDirty() {
        return data.anyDirty();
    }

    // ---------------------------------------------------------------- NBT

    /** Bourses à l'ancien format {uuid: bourse}, détachées en mémoire (tests d'aller-retour). */
    public static WalletStore load(CompoundTag tag, HolderLookup.Provider registries) {
        return new WalletStore(PlayerData.detached(SECTION, tag));
    }

    /** Bourses des joueurs en mémoire à l'ancien format (tests d'aller-retour). */
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        return data.export(SECTION, tag);
    }

    private static Wallet read(CompoundTag entry) {
        int balance = Math.clamp(entry.getInt("balance"), 0, Economy.MAX_BALANCE);
        return new Wallet(balance, Math.max(0, entry.getInt("purchases")));
    }

    private static CompoundTag write(Wallet wallet) {
        if (wallet.equals(Wallet.EMPTY)) {
            return null;
        }
        CompoundTag entry = new CompoundTag();
        entry.putInt("balance", wallet.balance());
        entry.putInt("purchases", wallet.purchases());
        return entry;
    }
}
