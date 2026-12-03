package com.arcadia.dungeon.core.sanctuary;

import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.BodyShape;
import com.arcadia.dungeon.core.model.ModelLimits;
import com.arcadia.dungeon.core.model.Problem;
import com.google.gson.Gson;
import com.google.gson.JsonObject;

/**
 * Allure d'un personnage du lieu central, réglée par le staff : modèle de l'Atelier qui l'habille, et corps (échelle,
 * boîte de collision) quand ce modèle est personnalisé.
 *
 * @param role  rôle du personnage ({@link NpcRole#id()})
 * @param model identifiant du modèle ({@code [a-z0-9_]}) ; vide : le modèle d'origine du rôle
 */
public record NpcLook(String role, String model, BodyShape body) {

    public static final int SCHEMA_VERSION = 1;
    public static final int MAX_JSON = 512;

    public NpcLook {
        model = model == null ? "" : model;
        body = body == null ? BodyShape.NONE : body;
    }

    public static NpcLook origin(String role) {
        return new NpcLook(role, "", BodyShape.NONE);
    }

    public boolean isDefault() {
        return model.isEmpty() && body.isDefault();
    }

    /** Lecture stricte : rôle connu, modèle utilisable, corps dans les bornes. */
    public static NpcLook parse(String role, String json) {
        if (NpcRole.byId(role) == null) {
            throw new DataException(Problem.of("npc_unknown", role));
        }
        if (json == null || json.length() > MAX_JSON) {
            throw new DataException(Problem.of("npc_settings_too_long"));
        }
        return JsonFields.document(json, SCHEMA_VERSION, root -> {
            String model = root.has("model") ? root.string("model") : "";
            if (!model.isEmpty() && !ModelLimits.usable(model)) {
                throw root.error("model", Problem.of("npc_model_id_invalid", model));
            }
            return new NpcLook(role, model, BodyShape.read(root, model));
        });
    }

    public JsonObject toJson() {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", SCHEMA_VERSION);
        root.addProperty("model", model);
        body.write(root);
        return root;
    }

    /** JSON montré au configurateur : tous les champs présents, pour que chacun ait sa case. */
    public String formJson() {
        JsonObject root = new JsonObject();
        root.addProperty("schema_version", SCHEMA_VERSION);
        root.addProperty("model", model);
        root.addProperty("scale", body.scale());
        root.addProperty("box_width", body.width());
        root.addProperty("box_height", body.height());
        return new Gson().toJson(root);
    }
}
