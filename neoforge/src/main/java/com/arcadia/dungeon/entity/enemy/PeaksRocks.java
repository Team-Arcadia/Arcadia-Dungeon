package com.arcadia.dungeon.entity.enemy;

import net.minecraft.server.level.ServerLevel;

/**
 * Rochers d'éboulement posés par un mécanisme du donjon (piège {@code rockfall}, événement {@code collapse}) et non par
 * un ennemi : la zone annoncée {@link HazardEntity#ROCK} (alerte, gravillons, poussière du plafond, éclats et secousse
 * à l'impact) et l'image du rocher {@link PeaksRockEntity} (ombre au sol qui grandit, puis chute droite). Aucun dégât
 * ici : le mécanisme les applique lui-même au moment exact de l'impact, bornés. Serveur seul.
 */
public final class PeaksRocks {

    /** Durée de la chute visible (ticks) : le rocher sort du plafond ce délai avant l'impact. */
    public static final int FALL = 12;

    private PeaksRocks() {}

    /**
     * Rocher qui s'écrase en ({@code x}, {@code y}, {@code z}) {@code impact} ticks après cet appel, venu de
     * {@code fromY} (plafond). L'ombre et l'alerte paraissent tout de suite.
     *
     * @return faux si le niveau a refusé les entités
     */
    public static boolean fall(ServerLevel level, double x, double y, double z, double fromY, int impact, float radius,
                               float size) {
        int warn = Math.max(1, impact);
        HazardEntity zone = ModEnemies.HAZARD.get().create(level);
        if (zone == null) {
            return false;
        }
        // Longueur d'un disque : inutilisée par la forme, elle porte la hauteur du plafond (poussière qui en tombe).
        zone.setup(null, x, y, z, HazardEntity.CIRCLE, HazardEntity.ROCK, radius, (float) Math.max(0, fromY - y), 0,
                warn, warn + 6, 0, false);
        if (!level.addFreshEntity(zone)) {
            return false;
        }
        PeaksRockEntity rock = ModEnemies.PEAKS_ROCK.get().create(level);
        if (rock == null) {
            return true;
        }
        int flight = Math.min(FALL, warn);
        rock.setup(x, fromY, z, x, y, z, flight, size);
        rock.delay(warn - flight, true);
        level.addFreshEntity(rock);
        return true;
    }
}
