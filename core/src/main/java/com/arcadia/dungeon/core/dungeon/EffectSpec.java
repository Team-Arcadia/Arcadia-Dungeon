package com.arcadia.dungeon.core.dungeon;

/**
 * Un effet de potion.
 *
 * @param effect    identifiant d'effet ; son existence est vérifiée côté serveur
 * @param amplifier 0 pour le niveau I
 */
public record EffectSpec(String effect, int amplifier) {}
