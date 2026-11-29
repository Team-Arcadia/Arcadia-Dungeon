package com.arcadia.dungeon.core.clazz;

/**
 * Un objet de l'équipement d'une classe.
 *
 * @param item identifiant d'objet ; son existence est vérifiée côté serveur
 */
public record KitEntry(String item, int count, ItemSlot slot) {}
