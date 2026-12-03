package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Vec3;

/**
 * Conversion du repère de l'atelier (y vers le haut, positions absolues, degrés) vers celui des pièces de modèle du
 * jeu (y vers le bas, position relative au pivot du parent, radians) : x et y inversés, racine décalée de 24 pixels,
 * rotations x et y inversées. C'est la même conversion que celle des générateurs de géométrie compilée.
 */
public final class GameSpace {

    /** Pivot fictif du parent d'un os racine. */
    public static final Vec3 ROOT_PARENT = new Vec3(0, 24, 0);

    /** Pose de repos d'une pièce : décalage en pixels, rotation en radians. */
    public record Pose(float x, float y, float z, float rx, float ry, float rz) {}

    /** Boîte d'une pièce : coin et taille, dans le repère de la pièce. */
    public record Box(float x, float y, float z, float w, float h, float d) {}

    private GameSpace() {}

    /** Pose d'une pièce de pivot {@code pivot} dont le parent a le pivot {@code parent} ({@link #ROOT_PARENT}). */
    public static Pose pose(Vec3 pivot, Vec3 rotation, Vec3 parent) {
        return new Pose(round(-(pivot.x() - parent.x())), round(-(pivot.y() - parent.y())),
                round(pivot.z() - parent.z()), round(-Math.toRadians(rotation.x())),
                round(-Math.toRadians(rotation.y())), round(Math.toRadians(rotation.z())));
    }

    /** Boîte du cube dans une pièce de pivot {@code pivot}. */
    public static Box box(Cube cube, Vec3 pivot) {
        Vec3 f = cube.from();
        Vec3 s = cube.size();
        return new Box(round(pivot.x() - (f.x() + s.x())), round(pivot.y() - (f.y() + s.y())),
                round(f.z() - pivot.z()), round(s.x()), round(s.y()), round(s.z()));
    }

    /**
     * Quatre décimales, comme les générateurs de géométrie compilée : un modèle par défaut cuit depuis la donnée
     * donne ainsi, au bit près, les mêmes sommets que sa classe Java (captures identiques).
     */
    private static float round(double value) {
        double rounded = Math.rint(value * 10_000.0) / 10_000.0;
        return (float) (rounded == 0 ? 0 : rounded);
    }
}
