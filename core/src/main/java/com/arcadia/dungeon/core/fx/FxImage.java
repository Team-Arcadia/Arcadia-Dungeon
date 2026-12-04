package com.arcadia.dungeon.core.fx;

import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;

import java.util.List;

/**
 * Image dessinée par un calque « image » ou par les particules d'un émetteur libre : une forme intégrée (case de
 * l'atlas des effets, {@link #SPRITES}) ou un motif peint de l'effet ({@code motif} &ge; 0), découpé en planche de
 * {@code cols} &times; {@code rows} images jouées à {@code fps} images par seconde (0 : sur toute la durée du calque,
 * ou sur la vie de la particule). Mélange additif (lumière) ou normal (fumée, objets opaques). Immuable.
 *
 * @param motif  rang du motif peint, -1 : forme intégrée
 * @param sprite forme intégrée ({@link #SPRITES})
 * @param cols   colonnes de la planche
 * @param rows   rangées de la planche
 * @param frames images jouées (lues ligne par ligne), au plus {@code cols * rows}
 * @param fps    images par seconde, 0 : étalées sur la durée
 * @param additive mélange additif (sinon normal)
 * @param random première image tirée au hasard (particules)
 */
public record FxImage(int motif, String sprite, int cols, int rows, int frames, float fps, boolean additive,
                      boolean random) {

    /** Formes intégrées, dans l'ordre des cases de l'atlas des effets (4 &times; 4). */
    public static final List<String> SPRITES = List.of("halo", "ring", "star", "runes", "sacred", "gear", "streak",
            "flare", "shard", "glyph", "hex", "cracks", "smoke", "shock", "dot", "rays");
    public static final List<String> BLENDS = List.of("additive", "normal");
    public static final int MAX_GRID = 16;
    public static final float MAX_FPS = 60;

    public static final FxImage DEFAULT = new FxImage(-1, "dot", 1, 1, 1, 0, true, false);

    /** Réglages numériques (nom JSON, bornes, entier), dans l'ordre de l'éditeur. */
    public static final List<FxPresets.Param> NUMBERS = List.of(new FxPresets.Param("motif", -1,
            FxEffectLimits.MAX_MOTIFS - 1, true), new FxPresets.Param("cols", 1, MAX_GRID, true),
            new FxPresets.Param("rows", 1, MAX_GRID, true), new FxPresets.Param("frames", 1, MAX_GRID * MAX_GRID, true),
            new FxPresets.Param("fps", 0, MAX_FPS, false));

    public FxImage {
        motif = Math.max(-1, Math.min(FxEffectLimits.MAX_MOTIFS - 1, motif));
        // Un motif peint remplace la forme intégrée : elle reprend sa valeur par défaut (écriture sans perte).
        sprite = motif >= 0 || sprite == null || !SPRITES.contains(sprite) ? "dot" : sprite;
        cols = Math.max(1, Math.min(MAX_GRID, cols));
        rows = Math.max(1, Math.min(MAX_GRID, rows));
        frames = frames <= 0 || frames > cols * rows ? cols * rows : frames;
        fps = Float.isFinite(fps) ? Math.max(0, Math.min(MAX_FPS, fps)) : 0;
    }

    /** Case de l'atlas de la forme intégrée. */
    public int cell() {
        return SPRITES.indexOf(sprite);
    }

    /**
     * Image jouée : {@code fps} &gt; 0 : à {@code age} ticks, en boucle ; sinon étalée sur {@code part} (0 à 1).
     * {@code first} : décalage de départ (image tirée).
     */
    public int frame(float age, float part, int first) {
        if (frames <= 1) {
            return 0;
        }
        int f = fps > 0 ? (int) (age * fps / 20f) : (int) (Math.max(0, Math.min(0.9999f, part)) * frames);
        return Math.floorMod(f + first, frames);
    }

    /** Valeur d'un réglage numérique par son nom. */
    public float number(String name) {
        return switch (name) {
            case "motif" -> motif;
            case "cols" -> cols;
            case "rows" -> rows;
            case "frames" -> frames;
            case "fps" -> fps;
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Réglage numérique changé (borné) ; changer la planche remet toutes ses images. */
    public FxImage with(String name, float value) {
        int i = Math.round(value);
        return switch (name) {
            case "motif" -> new FxImage(i, sprite, cols, rows, frames, fps, additive, random);
            case "cols" -> new FxImage(motif, sprite, i, rows, 0, fps, additive, random);
            case "rows" -> new FxImage(motif, sprite, cols, i, 0, fps, additive, random);
            case "frames" -> new FxImage(motif, sprite, cols, rows, Math.max(1, i), fps, additive, random);
            case "fps" -> new FxImage(motif, sprite, cols, rows, frames, value, additive, random);
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Choix changé : {@code sprite}, {@code blend} ({@link #BLENDS}) ou {@code random} ({@code on}/{@code off}). */
    public FxImage with(String name, String value) {
        return switch (name) {
            case "sprite" -> new FxImage(-1, value, cols, rows, frames, fps, additive, random);
            case "blend" -> new FxImage(motif, sprite, cols, rows, frames, fps, !"normal".equals(value), random);
            case "random" -> new FxImage(motif, sprite, cols, rows, frames, fps, additive, "on".equals(value)
                    || "true".equals(value));
            default -> throw new IllegalArgumentException(name);
        };
    }

    /** Lecture stricte de l'objet {@code image} ; {@code motifs} : motifs de l'effet. */
    static FxImage read(JsonFields f, int motifs) {
        int motif = f.has("motif") ? FxEffectJson.bounded(f, "motif", 0, -1, FxEffectLimits.MAX_MOTIFS - 1) : -1;
        if (motif >= motifs) {
            throw f.error("motif", Problem.of("fx_motif_missing", motif));
        }
        String sprite = f.has("sprite") ? f.string("sprite") : DEFAULT.sprite;
        if (!SPRITES.contains(sprite)) {
            throw f.error("sprite", Problem.of("fx_choice", sprite, String.join(", ", SPRITES)));
        }
        int cols = FxEffectJson.bounded(f, "cols", 1, 1, MAX_GRID);
        int rows = FxEffectJson.bounded(f, "rows", 1, 1, MAX_GRID);
        int frames = FxEffectJson.bounded(f, "frames", cols * rows, 1, cols * rows);
        float fps = FxEffectJson.real(f, "fps", 0, 0, MAX_FPS);
        String blend = f.has("blend") ? f.string("blend") : "additive";
        if (!BLENDS.contains(blend)) {
            throw f.error("blend", Problem.of("fx_choice", blend, String.join(", ", BLENDS)));
        }
        boolean random = f.has("random") && f.bool("random");
        return new FxImage(motif, sprite, cols, rows, frames, fps, blend.equals("additive"), random);
    }

    /** Écriture : les valeurs par défaut sont omises. */
    com.google.gson.JsonObject json() {
        com.google.gson.JsonObject out = new com.google.gson.JsonObject();
        if (motif >= 0) {
            out.addProperty("motif", motif);
        } else if (!sprite.equals(DEFAULT.sprite)) {
            out.addProperty("sprite", sprite);
        }
        if (cols > 1) {
            out.addProperty("cols", cols);
        }
        if (rows > 1) {
            out.addProperty("rows", rows);
        }
        if (frames != cols * rows) {
            out.addProperty("frames", frames);
        }
        if (fps > 0) {
            out.addProperty("fps", fps);
        }
        if (!additive) {
            out.addProperty("blend", "normal");
        }
        if (random) {
            out.addProperty("random", true);
        }
        return out;
    }
}
