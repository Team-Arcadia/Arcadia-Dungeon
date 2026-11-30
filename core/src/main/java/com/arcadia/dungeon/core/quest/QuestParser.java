package com.arcadia.dungeon.core.quest;

import com.arcadia.dungeon.core.dungeon.ItemReward;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.json.DataException;
import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.json.JsonFields;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Lit une quête ({@code dungeon_quest/<nom>.json}) ; titre, description et titre gagné : clé de traduction ou texte
 * libre (quêtes écrites par le menu d'administration) :
 *
 * <pre>{@code
 * { "schema_version": 1, "kind": "daily", "weight": 10,
 *   "title": "clé", "description": "clé (%s : nombre visé)",
 *   "objective": { "type": "kill", "target": "arcadia_dungeon:sanctum_soldier", "count": 12 },
 *   "reward": { "coins": 40, "xp": 120, "items": [ { "item": "minecraft:bread", "count": 4 } ], "title": "clé" } }
 * }</pre>
 *
 * Objectifs : {@code kill} (entité), {@code dungeon} (donjon, {@code no_death}, {@code max_minutes},
 * {@code min_players}), {@code loot} ({@code rarity} minimale), {@code skill} (effet de la compétence) ;
 * {@code target} absent ou {@code "any"} : n'importe lequel.
 */
public final class QuestParser {

    private static final int SCHEMA_VERSION = 1;
    /** Identifiant que les dialogues peuvent nommer. */
    private static final Pattern ID = Pattern.compile("[a-z0-9_.:/-]{1,64}");
    private static final Pattern KEY = Pattern.compile("[a-z0-9_.]{1,96}");
    /** Titre d'une quête : clé de traduction ou texte libre (menu d'administration). */
    public static final int MAX_TITLE = 64;
    /** Description : clé de traduction ou texte libre, {@code %s} pour le nombre visé. */
    public static final int MAX_DESCRIPTION = 128;
    private static final Pattern SKILL = Pattern.compile("[a-z0-9_]{1,32}");

    private QuestParser() {}

    public static QuestDefinition parse(String id, String json) {
        if (!ID.matcher(id).matches() || QuestLog.DAILY.equals(id)) {
            throw new DataException("identifiant de quête invalide : " + id);
        }
        return JsonFields.document(json, SCHEMA_VERSION, root -> {
            QuestDefinition.Kind kind = QuestDefinition.Kind.byId(root.string("kind"));
            if (kind == null) {
                throw root.error("kind", "daily ou permanent attendu");
            }
            int weight = root.has("weight") ? root.integer("weight") : kind == QuestDefinition.Kind.DAILY ? 10 : 0;
            if (kind == QuestDefinition.Kind.DAILY ? weight < 1 || weight > QuestDefinition.MAX_WEIGHT : weight != 0) {
                throw root.error("weight", kind == QuestDefinition.Kind.DAILY
                        ? "attendu entre 1 et " + QuestDefinition.MAX_WEIGHT : "pas de poids pour une quête permanente");
            }
            String title = text(root, "title", MAX_TITLE);
            String description = text(root, "description", MAX_DESCRIPTION);
            QuestObjective objective = root.object("objective", QuestParser::objective);
            QuestReward reward = root.object("reward", QuestParser::reward);
            return new QuestDefinition(id, title, description, kind, weight, objective, reward);
        });
    }

    private static QuestObjective objective(JsonFields o) {
        QuestObjective.Type type = QuestObjective.Type.byId(o.string("type"));
        if (type == null) {
            throw o.error("type", "kill, dungeon, loot ou skill attendu");
        }
        int count = bounded(o, "count", 1, QuestObjective.MAX_COUNT, 1);
        String target = QuestObjective.ANY;
        Rarity rarity = null;
        boolean noDeath = false;
        int maxMinutes = 0;
        int minPlayers = 1;
        switch (type) {
            case KILL, DUNGEON -> target = target(o, true);
            case SKILL -> target = target(o, false);
            case LOOT -> {
                rarity = Rarity.byId(o.string("rarity"));
                if (rarity == null) {
                    throw o.error("rarity", "rareté inconnue");
                }
            }
        }
        if (type == QuestObjective.Type.DUNGEON) {
            noDeath = o.has("no_death") && o.bool("no_death");
            maxMinutes = bounded(o, "max_minutes", 0, QuestObjective.MAX_MINUTES, 0);
            minPlayers = bounded(o, "min_players", 1, QuestObjective.MAX_PLAYERS, 1);
        }
        return new QuestObjective(type, target, count, noDeath, maxMinutes, minPlayers, rarity);
    }

    private static String target(JsonFields o, boolean namespaced) {
        if (!o.has("target")) {
            return QuestObjective.ANY;
        }
        String target = o.string("target");
        if (!QuestObjective.ANY.equals(target)
                && !(namespaced ? Identifiers.isNamespaced(target) : SKILL.matcher(target).matches())) {
            throw o.error("target", (namespaced ? "identifiant complet" : "effet de compétence")
                    + " ou « any » attendu, reçu « " + target + " »");
        }
        return target;
    }

    private static QuestReward reward(JsonFields o) {
        int coins = bounded(o, "coins", 0, QuestReward.MAX_COINS, 0);
        int xp = bounded(o, "xp", 0, QuestReward.MAX_XP, 0);
        List<ItemReward> items = o.has("items") ? o.objects("items", item -> {
            String id = item.string("item");
            if (!Identifiers.isNamespaced(id)) {
                throw item.error("item", "identifiant complet attendu, reçu « " + id + " »");
            }
            return new ItemReward(id, bounded(item, "count", 1, 64, 1));
        }) : List.of();
        if (items.size() > QuestReward.MAX_ITEMS) {
            throw o.error("items", "au plus " + QuestReward.MAX_ITEMS + " objets");
        }
        String title = o.has("title") ? text(o, "title", MAX_TITLE) : "";
        if (coins == 0 && xp == 0 && items.isEmpty() && title.isEmpty()) {
            throw o.error("coins", "récompense vide");
        }
        return new QuestReward(coins, xp, items, title);
    }

    /**
     * Clé de traduction ({@code a.b_c}) ou texte libre : non vide, sans espace au bord, sans caractère de contrôle
     * ni code de couleur, {@code max} caractères au plus.
     */
    private static String text(JsonFields o, String name, int max) {
        String value = o.string(name);
        if (KEY.matcher(value).matches()) {
            return value;
        }
        if (!isText(value, max)) {
            throw o.error(name, "clé de traduction ou texte de 1 à " + max + " caractères attendu");
        }
        return value;
    }

    /** Vrai pour un texte libre acceptable (voir {@link #text}). */
    public static boolean isText(String value, int max) {
        if (value.isEmpty() || value.length() > max || !value.strip().equals(value)) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (Character.isISOControl(c) || c == 0xA7) {
                return false;
            }
        }
        return true;
    }

    private static int bounded(JsonFields o, String name, int min, int max, int fallback) {
        if (!o.has(name)) {
            return fallback;
        }
        int value = o.integer(name);
        if (value < min || value > max) {
            throw o.error(name, "attendu entre " + min + " et " + max + ", reçu " + value);
        }
        return value;
    }
}
