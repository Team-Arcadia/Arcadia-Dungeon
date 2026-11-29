package com.arcadia.dungeon.marker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * Ce dont les mécanismes d'une instance ont besoin : le niveau, les joueurs présents (liste vivante,
 * jamais copiée au tick) et de quoi lancer une vague.
 *
 * @param seed seed de la partie, pour le butin des coffres
 */
public record MarkerContext(ServerLevel level, List<ServerPlayer> players, long seed, WaveSink waves) {

    /** Fait apparaître la vague d'un {@code wave_trigger}. */
    @FunctionalInterface
    public interface WaveSink {

        WaveSink NONE = (room, entity, at, count) -> 0;

        /**
         * @param entity type imposé, {@code null} : celui tiré pour la salle
         * @return le nombre de mobs apparus
         */
        int spawn(int room, String entity, List<BlockPos> at, int count);
    }
}
