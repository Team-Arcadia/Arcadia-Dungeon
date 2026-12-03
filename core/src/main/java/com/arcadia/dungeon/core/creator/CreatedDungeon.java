package com.arcadia.dungeon.core.creator;

import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Un donjon enregistré par le Créateur : jouable comme ceux des datapacks. Ennemis, boss, vies et récompenses sont
 * ceux du donjon modèle ; le plan vient des réglages.
 *
 * @param id       identifiant du donjon ({@code arcadia_dungeon:created/<nom>})
 * @param name     nom montré aux joueurs (texte libre)
 * @param template donjon modèle (ennemis, boss, récompenses, butin)
 */
public record CreatedDungeon(String id, String name, String template, CreatorSpec spec) {

    public static final String PREFIX = "arcadia_dungeon:created/";
    public static final int MAX_NAME = 32;

    /** Identifiant tiré du nom : minuscules, chiffres et {@code _}. Vide si le nom n'en donne pas. */
    public static String idFor(String name) {
        StringBuilder slug = new StringBuilder();
        String lower = name == null ? "" : name.strip().toLowerCase(Locale.ROOT);
        for (int i = 0; i < lower.length() && slug.length() < MAX_NAME; i++) {
            char c = deaccent(lower.charAt(i));
            if (c >= 'a' && c <= 'z' || c >= '0' && c <= '9') {
                slug.append(c);
            } else if (!slug.isEmpty() && slug.charAt(slug.length() - 1) != '_') {
                slug.append('_');
            }
        }
        while (!slug.isEmpty() && slug.charAt(slug.length() - 1) == '_') {
            slug.setLength(slug.length() - 1);
        }
        return slug.isEmpty() ? "" : PREFIX + slug;
    }

    /** Refus codé ({@link Problem}) du nom, {@code null} s'il convient. */
    public static String nameProblem(String name) {
        if (name == null || name.isBlank()) {
            return Problem.of("cr_name_empty");
        }
        if (name.length() > MAX_NAME) {
            return Problem.of("cr_name_long", MAX_NAME);
        }
        for (int i = 0; i < name.length(); i++) {
            if (Character.isISOControl(name.charAt(i)) || name.charAt(i) == '§') {
                return Problem.of("cr_name_char");
            }
        }
        return idFor(name).isEmpty() ? Problem.of("cr_name_blank") : null;
    }

    private static char deaccent(char c) {
        return switch (c) {
            case 'à', 'â', 'ä' -> 'a';
            case 'é', 'è', 'ê', 'ë' -> 'e';
            case 'î', 'ï' -> 'i';
            case 'ô', 'ö' -> 'o';
            case 'ù', 'û', 'ü' -> 'u';
            case 'ç' -> 'c';
            default -> c;
        };
    }

    // ---------------------------------------------------------------- JSON

    public JsonObject toJson() {
        JsonObject out = new JsonObject();
        out.addProperty("id", id);
        out.addProperty("name", name);
        out.addProperty("template", template);
        out.addProperty("kit", spec.kit());
        out.addProperty("mode", spec.mode().name().toLowerCase(Locale.ROOT));
        out.addProperty("seed", spec.seed());
        out.addProperty("min_pieces", spec.minPieces());
        out.addProperty("max_pieces", spec.maxPieces());
        out.addProperty("boss_depth", spec.bossDepth());
        out.addProperty("start_piece", spec.startPiece());
        out.addProperty("boss_piece", spec.bossPiece());
        JsonArray steps = new JsonArray();
        for (CreatorSpec.Step step : spec.steps()) {
            JsonArray s = new JsonArray();
            s.add(step.parent());
            s.add(step.exit());
            s.add(step.piece());
            s.add(step.rotation());
            s.add(step.entry());
            steps.add(s);
        }
        out.add("steps", steps);
        return out;
    }

    /** Relecture tolérante : un champ absent prend sa valeur par défaut (fichiers d'une version plus ancienne). */
    public static CreatedDungeon fromJson(JsonObject json) {
        String name = string(json, "name");
        String id = string(json, "id");
        if (id.isEmpty()) {
            id = idFor(name);
        }
        CreatorSpec.Mode mode;
        try {
            mode = CreatorSpec.Mode.valueOf(string(json, "mode").toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            mode = CreatorSpec.Mode.SEED;
        }
        List<CreatorSpec.Step> steps = new ArrayList<>();
        if (json.has("steps") && json.get("steps").isJsonArray()) {
            for (JsonElement element : json.getAsJsonArray("steps")) {
                JsonArray s = element.getAsJsonArray();
                steps.add(new CreatorSpec.Step(s.get(0).getAsInt(), s.get(1).getAsInt(), s.get(2).getAsString(),
                        s.get(3).getAsInt(), s.get(4).getAsInt()));
            }
        }
        CreatorSpec spec = new CreatorSpec(string(json, "kit"), mode, number(json, "seed"),
                (int) number(json, "min_pieces"), (int) number(json, "max_pieces"), (int) number(json, "boss_depth"),
                string(json, "start_piece"), string(json, "boss_piece"), steps);
        return new CreatedDungeon(id, name, string(json, "template"), spec);
    }

    private static String string(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : "";
    }

    private static long number(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsLong() : 0;
    }
}
