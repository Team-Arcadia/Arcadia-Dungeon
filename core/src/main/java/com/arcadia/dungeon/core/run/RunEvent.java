package com.arcadia.dungeon.core.run;

import java.util.UUID;

/** Ce que la partie demande ou annonce au serveur. */
public sealed interface RunEvent {

    /** Un joueur a rejoint le lobby ; l'hôte, présent dès la création, n'est pas annoncé. */
    record PlayerJoined(UUID player) implements RunEvent {}

    /** Le joueur n'est plus dans la partie : lui rendre inventaire et position s'il était entré. */
    record PlayerLeft(UUID player, LeaveReason reason) implements RunEvent {}

    record HostChanged(UUID host) implements RunEvent {}

    record CountdownStarted(int ticks) implements RunEvent {}

    record CountdownCancelled() implements RunEvent {}

    /** Construire le donjon, puis appeler {@code buildSucceeded} ou {@code buildFailed}. */
    record BuildRequested(long seed) implements RunEvent {}

    /** La phase active commence : faire entrer les joueurs. */
    record Started() implements RunEvent {}

    /**
     * Un joueur est à terre.
     *
     * @param livesLeft vies restantes ; à 0, {@link Ended} suit et le joueur ne réapparaît pas
     */
    record PlayerDowned(UUID player, int livesLeft) implements RunEvent {}

    /** Renvoyer le joueur au départ. */
    record PlayerRespawned(UUID player) implements RunEvent {}

    /** Faire apparaître la vague de la salle. */
    record RoomDiscovered(int room) implements RunEvent {}

    record RoomCleared(int room) implements RunEvent {}

    /** Faire apparaître le boss. */
    record BossStarted() implements RunEvent {}

    record BossPhaseTwo() implements RunEvent {}

    /**
     * La partie est finie : rendre à chaque joueur de {@code result.rewards()} son état, puis donner
     * ses récompenses, et nettoyer l'instance.
     */
    record Ended(RunResult result) implements RunEvent {}
}
