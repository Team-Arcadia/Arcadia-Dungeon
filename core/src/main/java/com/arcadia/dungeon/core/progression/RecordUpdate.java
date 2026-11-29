package com.arcadia.dungeon.core.progression;

import java.util.OptionalLong;

/**
 * Effet d'une victoire sur le record personnel.
 *
 * @param progress     progression à enregistrer
 * @param previousBest ancien record, vide à la première victoire
 */
public record RecordUpdate(PlayerProgress progress, OptionalLong previousBest, boolean newRecord) {}
