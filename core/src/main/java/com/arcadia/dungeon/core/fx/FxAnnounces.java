package com.arcadia.dungeon.core.fx;

import java.util.ArrayList;
import java.util.List;

/**
 * Annonces d'attaque toutes prêtes (lot FX3) : une zone au sol qui se remplit pendant la préparation puis s'allume
 * à la frappe. Dimensions exactes en blocs (cercle de rayon 4, cône de 6 blocs ouvert à 60°, ligne de 8 × 2), liées
 * au contexte : le rayon ou la portée de l'action donnés par le jeu remplacent ces valeurs (repli : celles-ci), et la
 * ligne de temps s'étire sur la durée de la préparation. Fonctions pures.
 */
public final class FxAnnounces {

    /** Noms, dans l'ordre du menu « Nouvel effet ». */
    public static final List<String> NAMES = List.of("zone_circle", "zone_cone", "zone_line");
    /**
     * Annonces livrées avec le mod (lot FX4) : les trois du menu, plus des cônes de 90 et 120° et une ligne fine,
     * pour qu'une annonce automatique ait l'ouverture et la largeur de son coup (le jeu ne donne que rayon, portée et
     * durée). Ouverture et largeur de chacune : {@link #angle}, {@link #width}.
     */
    public static final List<String> SHIPPED = List.of("zone_circle", "zone_cone", "zone_cone_90", "zone_cone_120",
            "zone_line", "zone_line_thin");

    /** Rouge d'annonce, et blanc chaud de la frappe. */
    private static final int WARN = 0xFFFF3A24;
    private static final int STRIKE = 0xFFFFE2C0;

    private FxAnnounces() {}

    /** Annonce toute prête ({@code null} si le nom n'est pas d'ici). */
    public static FxEffect of(String name) {
        return switch (name) {
            case "zone_circle" -> announce(FxZone.DEFAULT, 4, 0, "radius");
            case "zone_cone" -> announce(FxZone.DEFAULT.with("form", "cone").with("angle", 60), 6, 0, "range");
            case "zone_cone_90" -> announce(FxZone.DEFAULT.with("form", "cone").with("angle", 90), 6, 0, "range");
            case "zone_cone_120" -> announce(FxZone.DEFAULT.with("form", "cone").with("angle", 120), 6, 0, "range");
            case "zone_line" -> announce(FxZone.DEFAULT.with("form", "line"), 8, 2, "range");
            case "zone_line_thin" -> announce(FxZone.DEFAULT.with("form", "line"), 8, 1, "range");
            default -> null;
        };
    }

    /** Ouverture d'une annonce en cône livrée, en degrés ; 0 pour les autres. */
    public static float angle(String name) {
        return switch (name) {
            case "zone_cone" -> 60;
            case "zone_cone_90" -> 90;
            case "zone_cone_120" -> 120;
            default -> 0;
        };
    }

    /** Largeur d'une annonce en ligne livrée, en blocs ; 0 pour les autres. */
    public static float width(String name) {
        return switch (name) {
            case "zone_line" -> 2;
            case "zone_line_thin" -> 1;
            default -> 0;
        };
    }

    /**
     * Zone de {@code size} blocs (rayon, longueur), {@code width} blocs de large pour une ligne : remplissage
     * linéaire sur la préparation, liseré qui bat, puis frappe pleine qui s'efface.
     */
    private static FxEffect announce(FxZone zone, float size, float width, String fit) {
        int n = 40;
        int strike = n - 6;
        FxLayer fill = FxEdit.timing(zone(zone, n, size, width, fit), n, 0, strike, 1, 0);
        fill = FxEdit.track(fill, FxProp.PROGRESS, new FxTrack(new float[] {0, strike}, new float[] {0, 1},
                new FxEase[] {FxEase.LINEAR, FxEase.LINEAR}));
        fill = FxEdit.track(fill, FxProp.OPACITY, new FxTrack(new float[] {0, 4, strike}, new float[] {0, 0.9f, 1},
                new FxEase[] {FxEase.OUT, FxEase.LINEAR, FxEase.LINEAR}));
        FxLayer hit = FxEdit.timing(zone(zone.with("base", 1).with("edge", Math.max(zone.edge(), 0.15f)), n, size,
                width, fit), n, strike, n, 1, 0);
        hit = FxStarters.color(hit, STRIKE);
        hit = FxEdit.track(hit, FxProp.OPACITY, new FxTrack(new float[] {0, n - strike}, new float[] {0.9f, 0},
                new FxEase[] {FxEase.OUT, FxEase.LINEAR}));
        List<FxLayer> layers = new ArrayList<>(List.of(fill, hit));
        FxEffect e = new FxEffect("", n, false, n, 0, false, List.of(), layers, true);
        return e;
    }

    private static FxLayer zone(FxZone zone, int n, float size, float width, String fit) {
        FxLayer l = FxPresets.layer(FxLayerType.ZONE, n, "");
        l = FxEdit.extras(l, fit, zone, null);
        l = FxStarters.color(FxStarters.set(l, FxProp.SIZE, size), WARN);
        return width > 0 ? FxStarters.set(l, FxProp.WIDTH, width) : l;
    }
}
