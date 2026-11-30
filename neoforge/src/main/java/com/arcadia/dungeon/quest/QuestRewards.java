package com.arcadia.dungeon.quest;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dungeon.ItemReward;
import com.arcadia.dungeon.core.progression.PlayerProgress;
import com.arcadia.dungeon.core.quest.QuestDefinition;
import com.arcadia.dungeon.core.quest.QuestReward;
import com.arcadia.dungeon.economy.WalletStore;
import com.arcadia.dungeon.net.HubState;
import com.arcadia.dungeon.net.HubStates;
import com.arcadia.dungeon.profile.ProfileStore;
import com.arcadia.dungeon.run.RunRewards;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Donne la récompense d'une quête réclamée : rouages, expérience de la classe choisie, objets, titre. */
final class QuestRewards {

    private QuestRewards() {}

    static boolean hasClass(ServerPlayer player) {
        return ProfileStore.get(player.server).get(player.getUUID()).selected().isPresent();
    }

    static void give(ServerPlayer player, QuestDefinition quest) {
        QuestReward reward = quest.reward();
        if (reward.coins() > 0) {
            WalletStore.get(player.server).credit(player.getUUID(), reward.coins());
        }
        boolean levelUp = false;
        if (reward.xp() > 0) {
            ProfileStore profiles = ProfileStore.get(player.server);
            PlayerProgress before = profiles.get(player.getUUID());
            String classId = before.selected().orElse(null);
            if (classId != null) {
                PlayerProgress after = profiles.update(player.getUUID(), progress -> progress.addXp(classId,
                        reward.xp()));
                levelUp = after.level(classId) > before.level(classId);
            }
        }
        for (ItemReward item : reward.items()) {
            RunRewards.giveItem(player, item);
        }
        player.displayClientMessage(Component.translatable("arcadia_dungeon.quest.claimed",
                Component.translatable(quest.titleKey())), false);
        if (reward.hasTitle()) {
            player.displayClientMessage(Component.translatable("arcadia_dungeon.quest.title_earned",
                    Component.translatable(reward.title())), false);
        }
        // Rouages et expérience affichés par le hub ; un niveau gagné donne des points de talent.
        ArcadiaDungeon.net().send(player, HubStates.build(ArcadiaDungeon.runs(), player, HubState.OPEN_NONE));
        if (levelUp) {
            ArcadiaDungeon.net().sendTalents(player);
        }
    }
}
