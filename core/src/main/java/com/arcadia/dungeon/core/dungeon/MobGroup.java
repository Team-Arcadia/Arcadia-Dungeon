package com.arcadia.dungeon.core.dungeon;

/**
 * Un groupe de mobs qu'une salle peut recevoir.
 *
 * @param entity identifiant d'entité ; son existence est vérifiée côté serveur
 * @param count  quantité pour un joueur à profondeur 0
 * @param weight chance relative d'être tiré
 */
public record MobGroup(String entity, int count, int weight) {}
