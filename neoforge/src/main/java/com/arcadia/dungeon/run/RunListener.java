package com.arcadia.dungeon.run;

import com.arcadia.dungeon.core.run.RunResult;
import net.minecraft.server.level.ServerPlayer;

/**
 * Ce que les autres services (combat, compétences, réseau) apprennent du cycle de vie d'une partie.
 * Appelé sur le thread serveur. Pour agir sur la partie, passer par les méthodes de
 * {@link RunInstance} ({@code enterRoom}, {@code clearRoom}, {@code startBoss}…).
 */
public interface RunListener {

    /** Le donjon est posé et les joueurs y sont entrés. */
    default void started(RunInstance run) {}

    /** Chaque tick serveur pendant la phase active, avant le tick de la partie. */
    default void tick(RunInstance run) {}

    /** Le joueur est dans le donjon : inventaire vidé, mode aventure, au départ. */
    default void playerEntered(RunInstance run, ServerPlayer player) {}

    /** Un joueur est à terre (une vie perdue). */
    default void playerDowned(RunInstance run, java.util.UUID player) {}

    /** Réapparition au départ après une mort. */
    default void playerRespawned(RunInstance run, ServerPlayer player) {}

    /** Le joueur va être restauré : retirer ce qui lui a été ajouté (attributs, effets…). */
    default void playerLeaving(RunInstance run, ServerPlayer player) {}

    /** Première entrée dans une salle de combat : faire apparaître sa vague. */
    default void roomDiscovered(RunInstance run, int room) {}

    default void roomCleared(RunInstance run, int room) {}

    /** Faire apparaître le boss. */
    default void bossStarted(RunInstance run) {}

    default void bossPhaseTwo(RunInstance run) {}

    /**
     * La partie est finie, avant la restauration des joueurs et le nettoyage : retirer les mobs,
     * tourelles, barres de vie…
     */
    default void ended(RunInstance run, RunResult result) {}

    /** Après restauration et récompenses : envoyer l'écran de résultat. */
    default void rewarded(RunInstance run, ServerPlayer player, RunResult result, RewardSummary summary) {}

    /** Changement visible du lobby (membres, classe, hôte, décompte). */
    default void lobbyChanged(RunInstance run) {}
}
