package com.arcadia.dungeon.core.model;

import com.arcadia.dungeon.core.json.JsonFields;
import com.google.gson.JsonObject;

/**
 * Corps d'un ennemi ou d'un personnage qui porte un modèle personnalisé : échelle du rendu et boîte de collision.
 * Champs JSON à plat ({@code scale}, {@code box_width}, {@code box_height}), absents quand ils valent le défaut.
 *
 * @param scale  échelle de l'entité ({@link #MIN_SCALE} à {@link #MAX_SCALE}) ; 1 : inchangée
 * @param width  largeur de la boîte en blocs ({@link #MIN_BOX} à {@link #MAX_WIDTH}) ; 0 : celle du type
 * @param height hauteur de la boîte en blocs ({@link #MIN_BOX} à {@link #MAX_HEIGHT}) ; 0 : celle du type
 */
public record BodyShape(double scale, double width, double height) {

    public static final double MIN_SCALE = 0.25;
    public static final double MAX_SCALE = 4;
    public static final double MIN_BOX = 0.2;
    public static final double MAX_WIDTH = 4;
    public static final double MAX_HEIGHT = 6;

    public static final BodyShape NONE = new BodyShape(1, 0, 0);

    public boolean isDefault() {
        return scale == 1 && width == 0 && height == 0;
    }

    /** @return raison du refus, {@code null} si le corps est dans les bornes */
    public String problem() {
        if (!(scale >= MIN_SCALE && scale <= MAX_SCALE)) {
            return Problem.of("body_scale_range", MIN_SCALE, MAX_SCALE, scale);
        }
        if (width != 0 && !(width >= MIN_BOX && width <= MAX_WIDTH)) {
            return Problem.of("body_width_range", MIN_BOX, MAX_WIDTH, width);
        }
        if (height != 0 && !(height >= MIN_BOX && height <= MAX_HEIGHT)) {
            return Problem.of("body_height_range", MIN_BOX, MAX_HEIGHT, height);
        }
        return null;
    }

    /**
     * Lit les trois champs d'un objet ; refuse un corps hors bornes, et un corps réglé sans modèle personnalisé
     * ({@code model} : identifiant du modèle porté).
     */
    public static BodyShape read(JsonFields root, String model) {
        BodyShape body = new BodyShape(root.has("scale") ? root.number("scale") : 1,
                root.has("box_width") ? root.number("box_width") : 0,
                root.has("box_height") ? root.number("box_height") : 0);
        String problem = body.problem();
        if (problem != null) {
            String field = switch (Problem.decode(problem).code()) {
                case "body_width_range" -> "box_width";
                case "body_height_range" -> "box_height";
                default -> "scale";
            };
            throw root.error(field, problem);
        }
        if (!body.isDefault() && !ModelLimits.custom(model)) {
            throw root.error("scale", Problem.of("body_custom_only"));
        }
        return body;
    }

    public void write(JsonObject root) {
        if (scale != 1) {
            root.addProperty("scale", scale);
        }
        if (width != 0) {
            root.addProperty("box_width", width);
        }
        if (height != 0) {
            root.addProperty("box_height", height);
        }
    }
}
