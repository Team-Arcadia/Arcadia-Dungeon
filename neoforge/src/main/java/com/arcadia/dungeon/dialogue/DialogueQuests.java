package com.arcadia.dungeon.dialogue;

import net.minecraft.server.level.ServerPlayer;

/**
 * Les quêtes vues par les dialogues (conditions et actions). Par défaut, {@link #STORE} : quêtes simples retenues par
 * {@link DialogueStore} ; un système de quêtes peut se brancher à la place ({@link DialogueService#useQuests}).
 */
public interface DialogueQuests {

    boolean active(ServerPlayer player, String quest);

    boolean done(ServerPlayer player, String quest);

    /** Vrai si la quête a atteint son but et attend d'être réclamée ; les quêtes simples n'ont pas d'objectif. */
    default boolean ready(ServerPlayer player, String quest) {
        return active(player, quest);
    }

    /** Donne la quête ; faux si refusé (déjà active ou terminée...). */
    boolean give(ServerPlayer player, String quest);

    /** Valide la quête ; faux si refusé (pas active, objectifs non remplis...). */
    boolean complete(ServerPlayer player, String quest);

    DialogueQuests STORE = new DialogueQuests() {
        @Override
        public boolean active(ServerPlayer player, String quest) {
            return DialogueStore.get(player.server).questActive(player.getUUID(), quest);
        }

        @Override
        public boolean done(ServerPlayer player, String quest) {
            return DialogueStore.get(player.server).questDone(player.getUUID(), quest);
        }

        @Override
        public boolean give(ServerPlayer player, String quest) {
            return DialogueStore.get(player.server).giveQuest(player.getUUID(), quest);
        }

        @Override
        public boolean complete(ServerPlayer player, String quest) {
            return DialogueStore.get(player.server).completeQuest(player.getUUID(), quest);
        }
    };
}
