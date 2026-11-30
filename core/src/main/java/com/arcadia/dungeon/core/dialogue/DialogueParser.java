package com.arcadia.dungeon.core.dialogue;

import com.arcadia.dungeon.core.json.Identifiers;
import com.arcadia.dungeon.core.json.JsonFields;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Lit un arbre de dialogue ({@code dungeon_dialogue/<id>.json}). Tout est vérifié au chargement : nœuds suivis
 * existants, nombres de répliques et de choix, types de conditions et d'actions, écrans connus, longueurs des textes.
 */
public final class DialogueParser {

    private static final int SCHEMA_VERSION = 1;
    /** Portrait, nœud, drapeau : identifiant simple. */
    private static final Pattern SIMPLE = Pattern.compile("[a-z0-9_]{1,48}");
    private static final Pattern KEY = Pattern.compile("[a-z0-9_.-]{1,128}");
    private static final Pattern QUEST = Pattern.compile("[a-z0-9_.:/-]{1,64}");
    private static final int MAX_LEVEL = 1000;
    private static final String NONE = "none";

    private DialogueParser() {}

    public static DialogueTree parse(String id, String json) {
        return JsonFields.document(json, SCHEMA_VERSION, root -> {
            String speaker = simple(root, "speaker");
            String name = key(root, "name");
            DialogueVoice voice = root.has("voice") ? root.object("voice", DialogueParser::voice) : DialogueVoice.NONE;
            List<DialogueTree.Entry> start = root.objects("start", o -> new DialogueTree.Entry(
                    o.has("when") ? o.objects("when", DialogueParser::condition) : List.of(), simple(o, "node")));
            List<DialogueNode> list = root.objects("nodes", DialogueParser::node);
            if (start.isEmpty()) {
                throw root.error("start", "au moins une entrée");
            }
            if (list.isEmpty() || list.size() > DialogueTree.MAX_NODES) {
                throw root.error("nodes", "entre 1 et " + DialogueTree.MAX_NODES + " nœuds");
            }
            Map<String, DialogueNode> nodes = new LinkedHashMap<>();
            for (DialogueNode node : list) {
                if (nodes.put(node.id(), node) != null) {
                    throw root.error("nodes", "nœud en double « " + node.id() + " »");
                }
            }
            Set<String> missing = new TreeSet<>();
            start.forEach(entry -> require(nodes, entry.node(), missing));
            for (DialogueNode node : list) {
                require(nodes, node.next(), missing);
                node.choices().forEach(choice -> require(nodes, choice.next(), missing));
            }
            if (!missing.isEmpty()) {
                throw root.error("nodes", "nœuds inconnus : " + missing);
            }
            return new DialogueTree(id, speaker, name, voice, start, nodes);
        });
    }

    private static void require(Map<String, DialogueNode> nodes, String id, Set<String> missing) {
        if (id != null && !nodes.containsKey(id)) {
            missing.add(id);
        }
    }

    private static DialogueNode node(JsonFields o) {
        String id = simple(o, "id");
        String speaker = o.has("speaker") ? simple(o, "speaker") : null;
        String name = o.has("name") ? key(o, "name") : null;
        DialogueVoice voice = o.has("voice") ? o.object("voice", DialogueParser::voice) : null;
        List<DialogueLine> lines = o.objects("lines", DialogueParser::line);
        if (lines.isEmpty() || lines.size() > DialogueTree.MAX_LINES) {
            throw o.error("lines", "entre 1 et " + DialogueTree.MAX_LINES + " répliques");
        }
        List<DialogueChoice> choices = o.has("choices") ? o.objects("choices", DialogueParser::choice) : List.of();
        if (choices.size() > DialogueTree.MAX_CHOICES) {
            throw o.error("choices", "au plus " + DialogueTree.MAX_CHOICES + " choix");
        }
        String next = o.has("next") ? simple(o, "next") : null;
        if (next != null && !choices.isEmpty()) {
            throw o.error("next", "un nœud à choix n'a pas de suite directe");
        }
        List<DialogueAction> actions = o.has("do") ? o.objects("do", DialogueParser::action) : List.of();
        if (actions.stream().anyMatch(action -> action.type() == DialogueAction.Type.OPEN)) {
            throw o.error("do", "un écran s'ouvre par un choix, pas à l'arrivée d'un nœud");
        }
        return new DialogueNode(id, speaker, name, voice, lines, choices, next, actions);
    }

    /** {@code { "sound": "sage", "pitch": 1.0 }} ; {@code "sound": "none"} rend le personnage muet. */
    private static DialogueVoice voice(JsonFields o) {
        String sound = o.string("sound");
        if (NONE.equals(sound)) {
            return DialogueVoice.NONE;
        }
        if (sound.isEmpty() || sound.length() > DialogueVoice.MAX_SOUND || !SIMPLE.matcher(sound).matches()) {
            throw o.error("sound", "identifiant simple de voix attendu ou « none », reçu « " + sound + " »");
        }
        double pitch = o.has("pitch") ? o.number("pitch") : 1;
        if (!(pitch >= DialogueVoice.MIN_PITCH && pitch <= DialogueVoice.MAX_PITCH)) {
            throw o.error("pitch", "attendu entre " + DialogueVoice.MIN_PITCH + " et " + DialogueVoice.MAX_PITCH);
        }
        return new DialogueVoice(sound, (float) pitch);
    }

    private static DialogueLine line(JsonFields o) {
        String text = key(o, "text");
        String fallback = fallback(o);
        Expression expression = Expression.NEUTRAL;
        if (o.has("expression")) {
            expression = Expression.byId(o.string("expression"));
            if (expression == null) {
                throw o.error("expression", "attendu neutral, happy, serious ou angry");
            }
        }
        return new DialogueLine(text, fallback, expression);
    }

    private static DialogueChoice choice(JsonFields o) {
        String text = key(o, "text");
        String fallback = fallback(o);
        List<DialogueCondition> when = o.has("when") ? o.objects("when", DialogueParser::condition) : List.of();
        List<DialogueAction> actions = o.has("do") ? o.objects("do", DialogueParser::action) : List.of();
        String next = o.has("next") ? simple(o, "next") : null;
        DialogueChoice choice = new DialogueChoice(text, fallback, when, actions, next);
        if (choice.opensScreen() && next != null) {
            throw o.error("next", "un choix qui ouvre un écran termine le dialogue");
        }
        return choice;
    }

    private static DialogueCondition condition(JsonFields o) {
        String typeId = o.string("type");
        DialogueCondition.Type type = DialogueCondition.Type.byId(typeId);
        if (type == null) {
            throw o.error("type", "condition inconnue « " + typeId + " »");
        }
        boolean negate = o.has("not") && o.bool("not");
        return switch (type) {
            case LEVEL_MIN, LEVEL_MAX -> {
                int level = o.integer("level");
                if (level < 0 || level > MAX_LEVEL) {
                    throw o.error("level", "attendu entre 0 et " + MAX_LEVEL);
                }
                yield new DialogueCondition(type, "", level, negate);
            }
            case CLASS -> {
                String clazz = o.string("class");
                if (!DialogueCondition.NO_CLASS.equals(clazz) && !Identifiers.isNamespaced(clazz)) {
                    throw o.error("class", "identifiant de classe ou « none » attendu");
                }
                yield new DialogueCondition(type, clazz, 0, negate);
            }
            case QUEST_ACTIVE, QUEST_READY, QUEST_DONE -> new DialogueCondition(type, quest(o), 0, negate);
            case FIRST_VISIT -> new DialogueCondition(type, "", 0, negate);
            case FLAG -> new DialogueCondition(type, simple(o, "flag"), 0, negate);
        };
    }

    private static DialogueAction action(JsonFields o) {
        String typeId = o.string("type");
        DialogueAction.Type type = DialogueAction.Type.byId(typeId);
        if (type == null) {
            throw o.error("type", "action inconnue « " + typeId + " »");
        }
        return switch (type) {
            case OPEN -> {
                String screen = o.string("screen");
                if (DialogueAction.Screen.byId(screen) == null) {
                    throw o.error("screen", "écran inconnu « " + screen + " »");
                }
                yield new DialogueAction(type, screen);
            }
            case GIVE_QUEST, COMPLETE_QUEST -> new DialogueAction(type, quest(o));
            case SET_FLAG, CLEAR_FLAG -> new DialogueAction(type, simple(o, "flag"));
        };
    }

    private static String quest(JsonFields o) {
        String quest = o.string("quest");
        if (!QUEST.matcher(quest).matches()) {
            throw o.error("quest", "identifiant de quête attendu, reçu « " + quest + " »");
        }
        return quest;
    }

    private static String fallback(JsonFields o) {
        if (!o.has("fallback")) {
            return "";
        }
        String text = o.string("fallback");
        if (text.length() > DialogueTree.MAX_FALLBACK) {
            throw o.error("fallback", "au plus " + DialogueTree.MAX_FALLBACK + " caractères");
        }
        return text;
    }

    private static String simple(JsonFields o, String name) {
        String value = o.string(name);
        if (!SIMPLE.matcher(value).matches()) {
            throw o.error(name, "identifiant simple attendu (a-z, 0-9, _), reçu « " + value + " »");
        }
        return value;
    }

    private static String key(JsonFields o, String name) {
        String value = o.string(name);
        if (!KEY.matcher(value).matches()) {
            throw o.error(name, "clé de traduction attendue, reçu « " + value + " »");
        }
        return value;
    }
}
