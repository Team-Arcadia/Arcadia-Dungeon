package com.arcadia.dungeon.marker;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Ce dont les mécanismes d'une instance ont besoin : le niveau, les joueurs présents (liste vivante,
 * jamais copiée au tick), de quoi lancer une vague et ce que les pièges savent des salles.
 *
 * @param seed    seed de la partie, pour le butin des coffres
 * @param rooms   bornes et difficulté des salles (pièges {@code trap})
 * @param preview essai depuis l'éditeur : les pièges se montrent mais ne blessent ni ne poussent personne
 */
public record MarkerContext(ServerLevel level, List<ServerPlayer> players, long seed, WaveSink waves, Rooms rooms,
                            boolean preview) {

    public MarkerContext(ServerLevel level, List<ServerPlayer> players, long seed, WaveSink waves) {
        this(level, players, seed, waves, Rooms.NONE, false);
    }

    /** Fait apparaître la vague d'un {@code wave_trigger}. */
    @FunctionalInterface
    public interface WaveSink {

        WaveSink NONE = (room, entity, at, count) -> 0;

        /**
         * @param entity type imposé, {@code null} : celui tiré pour la salle
         * @return le nombre de mobs apparus
         */
        int spawn(int room, String entity, List<BlockPos> at, int count);

        /**
         * Un mob d'une vague configurée (entrées, vagues, flux continu), suivi par la partie comme ceux de
         * {@link #spawn}. Appelé seulement quand un mob apparaît.
         *
         * @param entity type, {@code null} : celui tiré pour la salle
         * @param level  niveau de l'entrée (vie et dégâts, {@code core.spawn.WavePlan})
         * @param depth  vrai : vie et dégâts selon la profondeur de la salle, sinon comme une salle de départ
         * @return le mob apparu, {@code null} si refusé
         */
        default net.minecraft.world.entity.Mob spawnOne(int room, String entity, BlockPos at, int level, boolean depth) {
            return null;
        }

        /** Joueurs de la partie, pour la mise à l'échelle. */
        default int players() {
            return 1;
        }
    }

    /** Ce qu'un piège sait de sa salle. */
    public interface Rooms {

        Rooms NONE = new Rooms() {
            @Override
            public AABB box(int room) {
                return null;
            }

            @Override
            public double damage(int room) {
                return 1;
            }
        };

        /** Bornes de la salle dans le monde, {@code null} si inconnues. */
        AABB box(int room);

        /** Multiplicateur de dégâts de la salle (profondeur dans le donjon). */
        double damage(int room);
    }
}
