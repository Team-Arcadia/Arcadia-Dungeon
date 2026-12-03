package com.arcadia.dungeon.core.talent;

import com.arcadia.dungeon.core.clazz.ClassParser;
import com.arcadia.dungeon.core.json.JsonFields;

import com.arcadia.dungeon.core.model.Problem;
import java.util.List;

/**
 * Lit le JSON d'un arbre de talents. Champs facultatifs d'un nœud : {@code max_rank} (1), {@code requires} (aucun),
 * {@code level} (1), {@code skill}, {@code param}, {@code value} (0). Toute erreur devient une
 * {@code DataException} explicite ; un champ inconnu est refusé.
 */
public final class TalentParser {

    private static final int SCHEMA_VERSION = 1;

    private TalentParser() {}

    /** @param classId identifiant complet donné par le chemin du fichier (celui de la classe) */
    public static TalentTree parse(String classId, String json) {
        return JsonFields.document(json, SCHEMA_VERSION, root -> new TalentTree(classId,
                root.has("skills") ? root.objects("skills", ClassParser::skill) : List.of(),
                root.objects("nodes", TalentParser::node)));
    }

    private static TalentNode node(JsonFields o) {
        String effectId = o.string("effect");
        TalentEffect effect = TalentEffect.byId(effectId)
                .orElseThrow(() -> o.error("effect", Problem.of("talent_effect_unknown", effectId)));
        return new TalentNode(o.string("id"), o.integer("column"), o.integer("row"),
                o.has("max_rank") ? o.integer("max_rank") : 1,
                o.has("requires") ? o.strings("requires") : List.of(),
                o.has("level") ? o.integer("level") : 1,
                effect,
                o.has("skill") ? o.string("skill") : "",
                o.has("param") ? o.string("param") : "",
                o.has("value") ? o.number("value") : 0);
    }
}
