package com.arcadia.dungeon.core.fragment;

import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.json.JsonFields;
import com.arcadia.dungeon.core.model.Problem;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Lit un fragment de récit. Titre et texte sont des clés de traduction, comme les répliques des dialogues : un
 * datapack change la clé, un pack de ressources change le texte.
 */
public final class FragmentParser {

    private static final int SCHEMA_VERSION = 1;
    private static final Pattern KEY = Pattern.compile("[a-z0-9_.-]{1,128}");

    private FragmentParser() {}

    public static FragmentDefinition parse(String id, String json) {
        return JsonFields.document(json, SCHEMA_VERSION, root -> {
            String dungeon = root.string("dungeon");
            if (!Identifiers.isNamespaced(dungeon)) {
                throw root.error("dungeon", Problem.of("frag_dungeon_id"));
            }
            int order = root.integer("order");
            if (order < 1 || order > FragmentDefinition.MAX_ORDER) {
                throw root.error("order", Problem.of("json_between", 1, FragmentDefinition.MAX_ORDER));
            }
            String title = key(root, "title");
            String text = key(root, "text");
            int xp = root.has("xp") ? root.integer("xp") : FragmentDefinition.DEFAULT_XP;
            if (xp < 0 || xp > FragmentDefinition.MAX_XP) {
                throw root.error("xp", Problem.of("json_between", 0, FragmentDefinition.MAX_XP));
            }
            return new FragmentDefinition(id, dungeon, order, title, text, xp);
        });
    }

    private static String key(JsonFields root, String name) {
        String value = root.string(name);
        if (!KEY.matcher(value).matches()) {
            throw root.error(name, Problem.of("frag_key_expected"));
        }
        return value;
    }

    /** Problèmes d'ensemble : deux fragments d'un même donjon au même rang. */
    public static List<String> problems(Collection<FragmentDefinition> all) {
        Map<String, String> seen = new HashMap<>();
        List<String> problems = new ArrayList<>();
        for (FragmentDefinition fragment : all) {
            String other = seen.putIfAbsent(fragment.dungeon() + "#" + fragment.order(), fragment.id());
            if (other != null) {
                problems.add(Problem.of("frag_same_order", fragment.id(), other, fragment.order(),
                        fragment.dungeon()));
            }
        }
        return problems;
    }
}
