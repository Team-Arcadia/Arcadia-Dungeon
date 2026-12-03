package com.arcadia.dungeon.core.kit;

import com.arcadia.dungeon.core.kit.marker.Marker;
import com.arcadia.dungeon.core.kit.marker.MarkerWriter;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.List;

/**
 * Réécriture d'un manifeste par l'éditeur de salles : tout ce qui n'est pas touché est gardé tel
 * quel (ordre des pièces, poids, champs écrits à la main), seuls les marqueurs d'une pièce et la
 * {@code version} changent. Un manifeste en schéma 1 passe en schéma 2 au passage.
 */
public final class KitManifest {

    private KitManifest() {}

    /**
     * @return une copie du manifeste, marqueurs de {@code pieceId} remplacés et {@code version} augmentée de 1
     * @throws KitException si la pièce n'existe pas ou si le kit obtenu est invalide
     */
    public static JsonObject withMarkers(JsonObject manifest, String pieceId, List<Marker> markers) {
        JsonObject root = manifest.deepCopy();
        if (!root.has("pieces") || !root.get("pieces").isJsonArray()) {
            throw new KitException(Problem.of("kit_manifest_no_pieces"));
        }
        int schema = root.has("schema_version") ? root.get("schema_version").getAsInt() : KitParser.SCHEMA_VERSION;
        JsonObject target = null;
        for (JsonElement element : root.getAsJsonArray("pieces")) {
            JsonObject piece = element.getAsJsonObject();
            if (schema == 1) {
                // Schéma 1 : l'objet markers tenait lieu de points.
                JsonElement points = piece.remove("markers");
                if (points != null) {
                    piece.add("points", points);
                }
            }
            if (piece.has("id") && piece.get("id").getAsString().equals(pieceId)) {
                target = piece;
            }
        }
        if (target == null) {
            throw new KitException(Problem.of("kit_piece_unknown", pieceId));
        }
        root.addProperty("schema_version", KitParser.SCHEMA_VERSION);
        if (markers.isEmpty()) {
            target.remove("markers");
        } else {
            target.add("markers", MarkerWriter.write(markers));
        }
        root.addProperty("version", (root.has("version") ? root.get("version").getAsInt() : 0) + 1);
        // Le kit obtenu doit se relire : sinon rien n'est écrit.
        KitParser.parse(root.toString());
        return root;
    }

    /** Texte du manifeste, indenté comme les fichiers écrits à la main. */
    public static String format(JsonObject manifest) {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(manifest) + "\n";
    }
}
