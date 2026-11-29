package com.arcadia.dungeon.core.dungeon;

/**
 * Le boss du donjon.
 *
 * @param entity  identifiant d'entité ; son existence est vérifiée côté serveur
 * @param nameKey clé de traduction affichée sur la barre de vie
 * @param health  points de vie pour un joueur
 * @param damage  dégâts d'une attaque pour un joueur
 * @param scale   taille relative
 */
public record BossDefinition(String entity, String nameKey, double health, double damage, double scale,
                             PhaseTwo phaseTwo) {}
