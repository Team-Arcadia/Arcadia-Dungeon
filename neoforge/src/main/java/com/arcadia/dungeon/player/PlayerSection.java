package com.arcadia.dungeon.player;

import net.minecraft.nbt.CompoundTag;

import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Une partie des données d'un joueur, rangée sous {@code key} dans son fichier. Le format d'une partie est celui d'une
 * entrée de l'ancien fichier global du même système : la migration recopie les entrées telles quelles.
 *
 * @param reader lit la partie (jamais appelé avec une partie absente)
 * @param writer écrit la partie ; {@code null} ou vide quand il n'y a rien à garder
 * @param empty  valeur d'un joueur qui n'a encore rien
 */
public record PlayerSection<T>(String key, Function<CompoundTag, T> reader, Function<T, CompoundTag> writer,
                               Supplier<T> empty) {
}
