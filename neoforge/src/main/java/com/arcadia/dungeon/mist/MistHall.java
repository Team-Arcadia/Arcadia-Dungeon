package com.arcadia.dungeon.mist;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * Repères de la salle au-dessus de la brume (dimension {@code arcadia_dungeon:mist_hall}) : tout est posé autour de
 * l'axe vertical x = z = 0, sol du hall à {@link #FLOOR}. Partagé par le serveur (construction, sièges, porte) et le
 * client (caméra, effets) : ces nombres ne passent jamais sur le réseau.
 */
public final class MistHall {

    public static final ResourceKey<Level> KEY = ResourceKey.create(Registries.DIMENSION, ArcadiaDungeon.id("mist_hall"));

    /** Version du bâti : l'augmenter reconstruit la salle à la prochaine visite. */
    public static final int VERSION = 3;

    public static final int FLOOR = 120;
    /** Rayon de la plate-forme, de la colonnade, de la coupole. */
    public static final int PLATFORM_R = 31;
    public static final int COLUMN_R = 25;
    public static final int COLUMNS = 12;
    public static final int COLUMN_TOP = 157;
    public static final int DOME_BASE = 166;
    /** Tambour plein entre l'architrave et la coupole. */
    public static final int DRUM_BASE = COLUMN_TOP + 4;
    public static final int DOME_R = 27;
    public static final int DOME_H = 30;
    public static final int OCULUS_R = 5;
    /** Mer de brume : couches entre ces hauteurs (dessinées par le client). */
    public static final int MIST_LOW = 96;
    public static final int MIST_HIGH = 112;

    /** Table : x de -TABLE_HALF à TABLE_HALF, z de -1 à 1, sur FLOOR + 1. */
    public static final int TABLE_HALF = 11;
    /** Sièges latéraux (x) des deux côtés (z = ±SIDE_Z). */
    public static final int[] SIDE_SEATS = {-7, 0, 7};
    public static final int SIDE_Z = 3;

    /** Boule de cristal : centre au-dessus du milieu de la table. */
    public static final double ORB_X = 0.5;
    public static final double ORB_Y = FLOOR + 4.6;
    public static final double ORB_Z = 0.5;
    public static final float ORB_RADIUS = 1.1f;

    /** Siège du haut : sur l'estrade, au fond de l'alcôve ouest, tourné vers la table (+x). */
    public static final int HIGH_X = -19;
    public static final int HIGH_Y = FLOOR + 4;
    public static final double SEAT_X = HIGH_X + 0.5;
    public static final double SEAT_Y = HIGH_Y + 0.05;
    public static final double SEAT_Z = 0.5;
    public static final float SEAT_YAW = -90;

    /** Porte de lumière (sortie) : arche à l'est. */
    public static final int DOOR_X = 24;
    public static final int DOOR_HALF = 1;
    public static final int DOOR_H = 6;

    private MistHall() {}

    /** Vrai si le point est dans la porte de lumière (déclenche le retour). */
    public static boolean inDoor(double x, double y, double z) {
        return x >= DOOR_X - 1.2 && x <= DOOR_X + 2 && Math.abs(z - 0.5) <= DOOR_HALF + 0.6
                && y >= FLOOR + 0.5 && y <= FLOOR + 1 + DOOR_H;
    }

    /** Vrai si le regard (origine, direction unitaire) passe à moins de {@code slack} blocs du centre de la boule. */
    public static boolean looksAtOrb(double ex, double ey, double ez, double dx, double dy, double dz, double slack) {
        double ox = ORB_X - ex;
        double oy = ORB_Y - ey;
        double oz = ORB_Z - ez;
        double along = ox * dx + oy * dy + oz * dz;
        if (along <= 0 || along > 40) {
            return false;
        }
        double px = ox - dx * along;
        double py = oy - dy * along;
        double pz = oz - dz * along;
        return px * px + py * py + pz * pz <= (ORB_RADIUS + slack) * (ORB_RADIUS + slack);
    }
}
