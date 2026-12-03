package com.arcadia.dungeon.archive;

import com.arcadia.dungeon.model.AnimStore;
import com.arcadia.dungeon.model.ModelStore;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Vérifications des modèles et des clips d'un pack à importer : analyse du JSON, lecture de la texture, recalcul
 * des courbes, flux compressé. Tout ce qui coûte est fait ici, sans toucher à l'état du serveur : {@link #of} peut
 * (et doit, pour un import lancé en jeu) tourner hors du thread serveur ; l'application ne fait plus que ranger.
 */
public final class ImportChecks {

    /** Modèle du pack : ses octets et le résultat de sa vérification. */
    public record Model(byte[] json, byte[] png, ModelStore.Checked checked) {}

    /** Clip du pack : ses octets et le refus de sa vérification (vide : bon). */
    public record Clip(String model, String state, byte[] json, String problem) {}

    private final Map<String, Model> models = new HashMap<>();
    private final Map<String, Clip> clips = new HashMap<>();

    private ImportChecks() {}

    /** Modèle vérifié par identifiant, ou {@code null} (texture absente du pack). */
    public Model model(String id) {
        return models.get(id);
    }

    /** Clip vérifié par chemin ({@code <id>/anim/<état>}), ou {@code null} (chemin qui n'est pas celui d'un clip). */
    public Clip clip(String path) {
        return clips.get(path);
    }

    /**
     * Vérifie les modèles et les clips de {@code files} (table rendue par {@link DatapackImport#read}). Ne lit ni ne
     * change aucun état du serveur.
     */
    public static ImportChecks of(Map<String, String> files) {
        ImportChecks out = new ImportChecks();
        Map<String, String> textures = new HashMap<>();
        Map<String, String> jsons = new HashMap<>();
        for (Map.Entry<String, String> entry : files.entrySet()) {
            String[] parts = entry.getKey().split("/", 4);
            if (parts.length < 4 || !parts[2].equals(ModelStore.FOLDER)) {
                continue;
            }
            if (parts[3].endsWith(".png")) {
                textures.put(parts[3].substring(0, parts[3].length() - ".png".length()), entry.getValue());
            } else if (parts[3].endsWith(".json")) {
                jsons.put(parts[3].substring(0, parts[3].length() - ".json".length()), entry.getValue());
            }
        }
        for (Map.Entry<String, String> entry : jsons.entrySet()) {
            String path = entry.getKey();
            byte[] json = entry.getValue().getBytes(StandardCharsets.UTF_8);
            if (path.indexOf('/') >= 0) {
                String[] parts = path.split("/");
                if (parts.length == 3 && parts[1].equals(AnimStore.FOLDER)) {
                    out.clips.put(path, new Clip(parts[0], parts[2], json, AnimStore.check(parts[0], parts[2], json)));
                }
                continue;
            }
            String texture = textures.get(path);
            if (texture == null) {
                continue;
            }
            byte[] png;
            try {
                png = Base64.getDecoder().decode(texture);
            } catch (IllegalArgumentException e) {
                png = new byte[0];
            }
            out.models.put(path, new Model(json, png, ModelStore.check(path, json, png)));
        }
        return out;
    }
}
