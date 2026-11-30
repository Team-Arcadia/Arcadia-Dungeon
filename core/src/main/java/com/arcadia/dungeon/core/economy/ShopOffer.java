package com.arcadia.dungeon.core.economy;

import com.arcadia.dungeon.core.gear.Rarity;

/**
 * Une offre du marchand : un modèle de pièce, sa rareté, le bonus de niveau d'objet (ajouté au niveau de la classe,
 * comme pour le butin) et son prix en rouages.
 */
public record ShopOffer(String gear, Rarity rarity, int itemLevelBonus, int price) {}
