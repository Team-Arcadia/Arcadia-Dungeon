package com.arcadia.dungeon.inventory;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Optional;
import java.util.UUID;

/**
 * Met l'état d'un joueur de côté avant le donjon, et le lui rend ensuite.
 *
 * <p>L'instantané est écrit à deux endroits : le coffre (monde principal) et les données persistantes
 * du joueur. Ces dernières sont écrites avec player.dat, en même temps que l'inventaire du donjon :
 * après un crash, elles sont toujours cohérentes avec ce que le joueur porte. Un jeton relie les deux
 * copies ; le jeton de la dernière restauration réussie est gardé dans le joueur, pour ne jamais
 * rendre deux fois un instantané resté dans un coffre non sauvegardé.
 */
public final class InventoryIsolation {

    /** Instantané en attente, dans les données persistantes du joueur. */
    static final String PENDING_KEY = ArcadiaDungeon.MOD_ID + ":pending_snapshot";
    /** Jeton du dernier instantané rendu. */
    static final String RESTORED_KEY = ArcadiaDungeon.MOD_ID + ":restored_token";
    private static final String TOKEN = "token";

    private InventoryIsolation() {}

    /**
     * Enregistre l'état complet, puis vide l'inventaire et les effets, soigne et nourrit. Les menus
     * ouverts sont fermés d'abord : grille d'artisanat et objet au curseur reviennent dans
     * l'inventaire et font partie de l'instantané.
     *
     * @return faux, sans rien changer, si un enregistrement existe déjà
     */
    public static boolean isolate(ServerPlayer player) {
        if (hasPending(player)) {
            return false;
        }
        returnLooseItems(player);
        CompoundTag snapshot = PlayerSnapshot.capture(player);
        // Parti du lieu central : retour à son arrivée en fin de partie.
        com.arcadia.dungeon.sanctuary.SanctuaryStore.redirect(player, snapshot);
        snapshot.putUUID(TOKEN, UUID.randomUUID());
        if (!InventoryVault.get(player.server).store(player.getUUID(), snapshot)) {
            return false;
        }
        data(player).put(PENDING_KEY, snapshot.copy());
        player.getInventory().clearContent();
        player.removeAllEffects();
        player.clearFire();
        player.setHealth(player.getMaxHealth());
        player.getFoodData().setFoodLevel(20);
        player.getFoodData().setSaturation(5);
        player.inventoryMenu.broadcastChanges();
        return true;
    }

    public static boolean hasPending(ServerPlayer player) {
        return pending(player).isPresent();
    }

    /**
     * Rend l'état enregistré, puis efface l'enregistrement. Ce qui traîne hors de l'inventaire
     * (grille, curseur, menu ouvert) vient du donjon et est détruit.
     *
     * @return vrai si rien n'était enregistré ou si la restauration a réussi ; faux sinon,
     *         l'enregistrement étant gardé pour un nouvel essai
     */
    public static boolean restore(ServerPlayer player, PlayerSnapshot.Teleporter teleporter) {
        Optional<CompoundTag> state = pending(player);
        if (state.isEmpty()) {
            return true;
        }
        try {
            discardLooseItems(player);
            PlayerSnapshot.restore(player, state.get(), teleporter);
        } catch (RuntimeException e) {
            ArcadiaDungeon.LOGGER.error("Restauration impossible pour {} ({}), enregistrement gardé",
                    player.getGameProfile().getName(), player.getUUID(), e);
            return false;
        }
        forget(player, state.get());
        return true;
    }

    /**
     * L'instantané à rendre : celui du joueur d'abord (toujours à jour avec player.dat), sinon celui
     * du coffre s'il n'a pas déjà été rendu.
     */
    private static Optional<CompoundTag> pending(ServerPlayer player) {
        CompoundTag data = data(player);
        if (data.contains(PENDING_KEY, Tag.TAG_COMPOUND)) {
            return Optional.of(data.getCompound(PENDING_KEY).copy());
        }
        InventoryVault vault = InventoryVault.get(player.server);
        Optional<CompoundTag> stored = vault.get(player.getUUID());
        if (stored.isPresent() && alreadyRestored(data, stored.get())) {
            // Restauré avant un crash qui a perdu la sauvegarde du coffre : ne pas rendre deux fois.
            vault.remove(player.getUUID());
            return Optional.empty();
        }
        return stored;
    }

    private static boolean alreadyRestored(CompoundTag data, CompoundTag snapshot) {
        return snapshot.hasUUID(TOKEN) && data.hasUUID(RESTORED_KEY)
                && snapshot.getUUID(TOKEN).equals(data.getUUID(RESTORED_KEY));
    }

    private static void forget(ServerPlayer player, CompoundTag snapshot) {
        CompoundTag data = data(player);
        data.remove(PENDING_KEY);
        if (snapshot.hasUUID(TOKEN)) {
            data.putUUID(RESTORED_KEY, snapshot.getUUID(TOKEN));
        }
        InventoryVault.get(player.server).remove(player.getUUID());
    }

    /** Données du joueur écrites avec player.dat et gardées à la réapparition. */
    static CompoundTag data(ServerPlayer player) {
        CompoundTag root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }

    /** Ferme le menu ouvert et rend grille d'artisanat et curseur à l'inventaire (avant l'isolation). */
    private static void returnLooseItems(ServerPlayer player) {
        player.closeContainer();
        player.inventoryMenu.removed(player);
    }

    /** Ferme le menu ouvert sans rien rendre : grille et curseur sont des objets du donjon. */
    private static void discardLooseItems(ServerPlayer player) {
        player.containerMenu.setCarried(ItemStack.EMPTY);
        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        player.inventoryMenu.getCraftSlots().clearContent();
        // Un autre menu peut rendre son contenu à l'inventaire en se fermant : il est vidé juste après.
        player.closeContainer();
        player.inventoryMenu.setCarried(ItemStack.EMPTY);
        player.inventoryMenu.getCraftSlots().clearContent();
    }
}
