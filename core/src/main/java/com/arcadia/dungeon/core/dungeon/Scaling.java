package com.arcadia.dungeon.core.dungeon;

/** Parts ajoutées aux multiplicateurs : 0,25 ajoute un quart de la valeur de base. */
public record Scaling(double count, double health, double damage) {}
