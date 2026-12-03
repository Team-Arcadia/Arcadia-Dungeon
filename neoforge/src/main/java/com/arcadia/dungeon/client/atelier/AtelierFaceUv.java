package com.arcadia.dungeon.client.atelier;

import com.arcadia.dungeon.core.model.ModelDefinition.Cube;
import com.arcadia.dungeon.core.model.ModelDefinition.Face;
import com.arcadia.dungeon.core.model.ModelDefinition.FaceUv;

import java.util.EnumMap;
import java.util.Map;

/**
 * UV par face : passage d'un cube de l'UV boîte à six rectangles libres (et retour), puis réglage d'une face
 * (déplacer, redimensionner, tourner par quarts de tour, masquer). Fonctions pures sur un cube ; l'écran les applique
 * à la sélection en une étape d'annulation.
 */
final class AtelierFaceUv {

    private AtelierFaceUv() {}

    private static int px(double size) {
        return Math.max(1, (int) Math.ceil(size - 1e-6));
    }

    /** Les six rectangles du dépliage en boîte du cube, tels que la boîte les place ; déjà par face : inchangé. */
    static Cube toFaces(Cube c) {
        if (!c.boxUv()) {
            return c;
        }
        int w = px(c.size().x()), h = px(c.size().y()), d = px(c.size().z());
        int u = c.boxU(), v = c.boxV();
        Map<Face, FaceUv> faces = new EnumMap<>(Face.class);
        faces.put(Face.EAST, new FaceUv(u, v + d, u + d, v + d + h, 0));
        faces.put(Face.NORTH, new FaceUv(u + d, v + d, u + d + w, v + d + h, 0));
        faces.put(Face.WEST, new FaceUv(u + d + w, v + d, u + d + w + d, v + d + h, 0));
        faces.put(Face.SOUTH, new FaceUv(u + d + w + d, v + d, u + d + w + d + w, v + d + h, 0));
        faces.put(Face.UP, new FaceUv(u + d + w, v + d, u + d, v, 0));
        faces.put(Face.DOWN, new FaceUv(u + d + w + w, v, u + d + w, v + d, 0));
        return with(c, -1, -1, faces);
    }

    /** Retour à l'UV boîte, au coin haut-gauche des faces (les pixels ne sont pas déplacés). */
    static Cube toBox(Cube c, int textureWidth, int textureHeight) {
        if (c.boxUv()) {
            return c;
        }
        double u = Double.MAX_VALUE, v = Double.MAX_VALUE;
        for (FaceUv f : c.faces().values()) {
            u = Math.min(u, Math.min(f.u0(), f.u1()));
            v = Math.min(v, Math.min(f.v0(), f.v1()));
        }
        int w = px(c.size().x()), h = px(c.size().y()), d = px(c.size().z());
        int bu = c.faces().isEmpty() ? 0 : (int) Math.max(0, Math.min(u, textureWidth - 2 * (w + d)));
        int bv = c.faces().isEmpty() ? 0 : (int) Math.max(0, Math.min(v, textureHeight - (d + h)));
        return with(c, Math.max(0, bu), Math.max(0, bv), Map.of());
    }

    /**
     * Règle une face d'un cube en UV par face : rectangle déplacé de ({@code du}, {@code dv}) pixels, agrandi de
     * ({@code dw}, {@code dh}), tourné de {@code turns} quarts de tour ; le tout reste dans la texture.
     */
    static Cube adjust(Cube c, Face face, int du, int dv, int dw, int dh, int turns, int textureWidth,
            int textureHeight) {
        FaceUv f = c.faces().get(face);
        if (c.boxUv() || f == null) {
            return c;
        }
        double su = f.u1() >= f.u0() ? 1 : -1, sv = f.v1() >= f.v0() ? 1 : -1;
        double u0 = f.u0() + du, v0 = f.v0() + dv;
        double u1 = f.u1() + du + su * dw, v1 = f.v1() + dv + sv * dh;
        if (Math.abs(u1 - u0) < 1 || Math.abs(v1 - v0) < 1 || Math.min(u0, u1) < 0 || Math.min(v0, v1) < 0
                || Math.max(u0, u1) > textureWidth || Math.max(v0, v1) > textureHeight) {
            return c;
        }
        Map<Face, FaceUv> faces = new EnumMap<>(c.faces());
        faces.put(face, new FaceUv(u0, v0, u1, v1, Math.floorMod(f.rotation() + turns * 90, 360)));
        return with(c, -1, -1, faces);
    }

    /**
     * Déplace les quatre bords du rectangle d'une face (gauche, haut, droite, bas, en pixels de texture) ; le sens du
     * rectangle (retourné ou non) et sa rotation sont gardés. Refusé hors de la texture ou sous un pixel de côté.
     */
    static Cube edges(Cube c, Face face, double left, double top, double right, double bottom, int textureWidth,
            int textureHeight) {
        FaceUv f = c.faces().get(face);
        if (c.boxUv() || f == null) {
            return c;
        }
        boolean flipU = f.u1() < f.u0(), flipV = f.v1() < f.v0();
        double l = Math.min(f.u0(), f.u1()) + left, r = Math.max(f.u0(), f.u1()) + right;
        double t = Math.min(f.v0(), f.v1()) + top, b = Math.max(f.v0(), f.v1()) + bottom;
        if (r - l < 1 || b - t < 1 || l < 0 || t < 0 || r > textureWidth || b > textureHeight) {
            return c;
        }
        Map<Face, FaceUv> faces = new EnumMap<>(c.faces());
        faces.put(face, new FaceUv(flipU ? r : l, flipV ? b : t, flipU ? l : r, flipV ? t : b, f.rotation()));
        return with(c, -1, -1, faces);
    }

    /** Pose le rectangle exact d'une face (créée si elle était masquée) ; refusé hors de la texture. */
    static Cube set(Cube c, Face face, double u0, double v0, double u1, double v1, int rotation, int textureWidth,
            int textureHeight) {
        if (c.boxUv() || Math.min(u0, u1) < 0 || Math.min(v0, v1) < 0 || Math.max(u0, u1) > textureWidth
                || Math.max(v0, v1) > textureHeight || Math.floorMod(rotation, 90) != 0) {
            return c;
        }
        Map<Face, FaceUv> faces = new EnumMap<>(Face.class);
        faces.putAll(c.faces());
        faces.put(face, new FaceUv(u0, v0, u1, v1, Math.floorMod(rotation, 360)));
        return with(c, -1, -1, faces);
    }

    /** Masque la face (elle n'est plus dessinée) ou la rend, sur un pixel en haut à gauche de la texture. */
    static Cube toggle(Cube c, Face face) {
        if (c.boxUv()) {
            return c;
        }
        Map<Face, FaceUv> faces = new EnumMap<>(Face.class);
        faces.putAll(c.faces());
        if (faces.remove(face) == null) {
            faces.put(face, new FaceUv(0, 0, 1, 1, 0));
        }
        return with(c, -1, -1, faces);
    }

    private static Cube with(Cube c, int boxU, int boxV, Map<Face, FaceUv> faces) {
        return new Cube(c.name(), c.from(), c.size(), c.inflate(), c.pivot(), c.rotation(), c.mirror(), boxU, boxV,
                faces);
    }
}
