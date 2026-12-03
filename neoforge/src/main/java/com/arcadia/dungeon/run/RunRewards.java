package com.arcadia.dungeon.run;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dungeon.ItemReward;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.core.progression.RecordUpdate;
import com.arcadia.dungeon.core.run.Outcome;
import com.arcadia.dungeon.core.run.PlayerReward;
import com.arcadia.dungeon.core.run.RunResult;
import com.arcadia.dungeon.profile.ProfileStore;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.OptionalLong;
import java.util.UUID;

/** Donne les récompenses d'une partie finie : expérience de classe, record, objets. */
public final class RunRewards {

    private RunRewards() {}

    /**
     * Met à jour le profil ; donne les objets si le joueur est là, après sa restauration. Ce qui ne
     * rentre pas dans l'inventaire tombe à ses pieds.
     */
    static RewardSummary give(MinecraftServer server, UUID playerId, ServerPlayer player,
                              RunResult result, PlayerReward reward) {
        return give(server, playerId, player, result, reward, false);
    }

    /**
     * {@code forced} : fin forcée par une commande de débogage (option {@code debugLoot} éteinte) ; rien n'est donné
     * ni enregistré (ni expérience, ni record, ni objet), le résumé le dit par des valeurs nulles.
     */
    static RewardSummary give(MinecraftServer server, UUID playerId, ServerPlayer player,
                              RunResult result, PlayerReward reward, boolean forced) {
        ProfileStore profiles = ProfileStore.get(server);
        if (forced) {
            PlayerProgress now = profiles.get(playerId);
            int level = now.level(reward.classId());
            return new RewardSummary(reward.classId(), 0, level, level, java.util.List.of(),
                    now.record(result.dungeonId()), false);
        }
        PlayerProgress before = profiles.get(playerId);
        PlayerProgress after = before.addXp(reward.classId(), reward.xp());
        OptionalLong previous = after.record(result.dungeonId());
        boolean newRecord = false;
        if (result.outcome() == Outcome.VICTORY) {
            RecordUpdate update = after.recordVictory(result.dungeonId(), result.durationTicks());
            after = update.progress();
            previous = update.previousBest();
            newRecord = update.newRecord();
        }
        PlayerProgress saved = after;
        profiles.update(playerId, current -> saved);
        if (player != null) {
            for (ItemReward item : reward.items()) {
                giveItem(player, item);
            }
        } else if (!reward.items().isEmpty()) {
            ArcadiaDungeon.LOGGER.warn("Récompenses en objets perdues : {} absent à la fin de la partie", playerId);
        }
        return new RewardSummary(reward.classId(), reward.xp(), before.level(reward.classId()),
                after.level(reward.classId()), reward.items(), previous, newRecord);
    }

    /** Donne un objet au joueur ; ce qui ne rentre pas tombe à ses pieds. */
    public static void giveItem(ServerPlayer player, ItemReward item) {
        ResourceLocation id = ResourceLocation.tryParse(item.item());
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) {
            ArcadiaDungeon.LOGGER.error("Récompense inconnue : {}", item.item());
            return;
        }
        int left = item.count();
        while (left > 0) {
            ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
            int amount = Math.min(left, stack.getMaxStackSize());
            stack.setCount(amount);
            left -= amount;
            if (!player.getInventory().add(stack) || !stack.isEmpty()) {
                player.drop(stack, false);
            }
        }
    }
}
