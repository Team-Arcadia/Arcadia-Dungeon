package com.arcadia.dungeon.core.trap;

/**
 * Géométrie d'un piège, commune au serveur (coups) et au client (dessin) : position du noyau, zone dangereuse,
 * ligne devant le noyau, positions de la lame, de la scie et des bouches selon l'âge du coup. Calcul pur, sans
 * allocation après construction.
 *
 * <p>Repère : le noyau est au centre de son bloc ({@code x + 0.5}, {@code z + 0.5}), {@code coreY} au niveau des
 * pieds. Une zone ({@link TrapKind.Shape#ZONE}) est centrée sur le noyau ; une ligne part du noyau dans la
 * direction {@code (fx, fz)} (un axe horizontal) sur {@code length} blocs.
 */
public final class TrapGeometry {

    public final TrapKind kind;
    public final double coreX;
    public final double coreY;
    public final double coreZ;
    /** Direction de la ligne (un axe : -1, 0 ou 1). */
    public final int fx;
    public final int fz;
    /** Taille de la zone en blocs (zones) ; longueur de la ligne (lignes). */
    public final int sizeX;
    public final int sizeZ;
    public final int length;
    public final double radius;
    /** Début de la ligne le long de la direction, demi-largeur et hauteur de la part dangereuse. */
    public final double start;
    public final double halfWidth;
    public final double height;

    public TrapGeometry(TrapKind kind, int fx, int fz, double coreX, double coreY, double coreZ, int sizeX, int sizeZ,
                        int length, double radius) {
        this.kind = kind;
        this.fx = fx == 0 && fz == 0 ? 0 : Integer.signum(fx);
        this.fz = fx == 0 && fz == 0 ? -1 : fx != 0 ? 0 : Integer.signum(fz);
        this.coreX = coreX;
        this.coreY = coreY;
        this.coreZ = coreZ;
        this.sizeX = Math.max(1, sizeX);
        this.sizeZ = Math.max(1, sizeZ);
        this.length = Math.max(kind == TrapKind.TESLA_COILS ? 2 : 1, length);
        this.radius = radius;
        this.start = kind == TrapKind.PISTON_WALL ? -0.2 : -0.5;
        this.halfWidth = switch (kind) {
            case PISTON_WALL -> 1.5;
            case PENDULUM, TESLA_COILS -> 0.7;
            default -> 0.5;
        };
        this.height = switch (kind) {
            case PISTON_WALL -> 2.0;
            case SAW_RAIL -> 1.4;
            case STEAM_VENTS -> 2.6;
            default -> 2.3;
        };
    }

    // ---------------------------------------------------------------- repère de la ligne

    /** Distance le long de la ligne depuis le noyau. */
    public double along(double x, double z) {
        return (x - coreX) * fx + (z - coreZ) * fz;
    }

    /** Écart latéral à la ligne (signé). */
    public double lateral(double x, double z) {
        return -(x - coreX) * fz + (z - coreZ) * fx;
    }

    /** Point du monde à {@code s} le long de la ligne et {@code lat} sur le côté : x. */
    public double lineX(double s, double lat) {
        return coreX + fx * s - fz * lat;
    }

    /** Point du monde à {@code s} le long de la ligne et {@code lat} sur le côté : z. */
    public double lineZ(double s, double lat) {
        return coreZ + fz * s + fx * lat;
    }

    /** Fin de la ligne. */
    public double end() {
        return start + length;
    }

    // ---------------------------------------------------------------- zones

    /** Vrai si des pieds en {@code (x, y, z)} sont dans la part dangereuse (zone ou ligne). */
    public boolean feetIn(double x, double y, double z) {
        if (y < coreY - 0.6 || y > coreY + height) {
            return false;
        }
        return switch (kind.shape()) {
            case ZONE -> Math.abs(x - coreX) <= sizeX / 2.0 && Math.abs(z - coreZ) <= sizeZ / 2.0;
            case LINE -> {
                double s = along(x, z);
                yield s >= start && s <= end() && Math.abs(lateral(x, z)) <= halfWidth;
            }
            case POINT -> dist2(x, y, z) <= radius * radius;
        };
    }

    /** Vrai si les pieds sont sur la plaque du piège (zone ou ligne, sinon tout près du noyau). */
    public boolean onPlate(double x, double y, double z) {
        if (kind.shape() == TrapKind.Shape.POINT) {
            return y >= coreY - 0.6 && y <= coreY + 1.5 && (x - coreX) * (x - coreX) + (z - coreZ) * (z - coreZ) <= 2.25;
        }
        return feetIn(x, y, z);
    }

    public double dist2(double x, double y, double z) {
        double dx = x - coreX;
        double dy = y - coreY;
        double dz = z - coreZ;
        return dx * dx + dy * dy + dz * dz;
    }

    /**
     * Rayon arcanique de déclenchement : de {@code start} à {@code end()} le long de la ligne, à 0,4 bloc du sol.
     * Vrai si la boîte {@code [x0..x1] x [y0..y1] x [z0..z1]} le coupe.
     */
    public boolean cutsBeam(double x0, double y0, double z0, double x1, double y1, double z1) {
        double by = coreY + 0.4;
        if (by < y0 || by > y1) {
            return false;
        }
        double ax = lineX(start, 0);
        double az = lineZ(start, 0);
        double bx = lineX(end(), 0);
        double bz = lineZ(end(), 0);
        return Math.max(ax, bx) >= x0 && Math.min(ax, bx) <= x1 && Math.max(az, bz) >= z0 && Math.min(az, bz) <= z1;
    }

    // ---------------------------------------------------------------- pièces mobiles

    /** Lame pendulaire : position le long de la ligne au tick {@code age} du coup (deux passages). */
    public double pendulum(float age) {
        double center = start + length / 2.0;
        double amplitude = Math.max(0.5, length / 2.0 - 0.5);
        return center + amplitude * Math.cos(Math.PI * age / 20.0);
    }

    /** Angle de la lame pendulaire (radians) pour une hauteur de pivot {@code pivot}. */
    public double pendulumAngle(float age, double pivot) {
        double center = start + length / 2.0;
        return Math.atan2(pendulum(age) - center, pivot);
    }

    /** Scie : position le long du rail (aller puis retour). */
    public double saw(float age) {
        double pass = (double) length * TrapKind.SAW_TICKS_PER_BLOCK;
        double t = Math.max(0, Math.min(2 * pass, age)) / pass;
        double from = start + 0.5;
        double to = end() - 0.5;
        return t <= 1 ? from + (to - from) * t : to - (to - from) * (t - 1);
    }

    /** Passage de la scie (0 aller, 1 retour). */
    public int sawPass(float age) {
        return age < (double) length * TrapKind.SAW_TICKS_PER_BLOCK ? 0 : 1;
    }

    /** Centre de la bouche de vapeur {@code i} le long de la ligne. */
    public double vent(int i) {
        return start + 0.5 + i;
    }

    /** Vrai si la bouche {@code i} crache au tick {@code age} du coup. */
    public static boolean ventActive(int i, float age) {
        float local = age - i * TrapKind.VENT_STEP;
        return local >= 0 && local < TrapKind.VENT_BURST;
    }

    /** Deuxième bobine : position le long de la ligne. */
    public double coilB() {
        return end() - 0.5;
    }

    /** Distance au carré du point au segment d'arc entre les bobines (à 1,2 bloc du sol). */
    public double arcDist2(double x, double y, double z) {
        double s = Math.max(start + 0.5, Math.min(coilB(), along(x, z)));
        double lat = lateral(x, z);
        double dy = y - (coreY + 1.2);
        double over = along(x, z) - s;
        return lat * lat + dy * dy + over * over;
    }
}
