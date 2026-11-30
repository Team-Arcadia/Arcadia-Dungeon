package com.arcadia.dungeon.core.dialogue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Arbre de dialogue d'un personnage ({@code dungeon_dialogue/<id>.json}) : entrées essayées dans l'ordre (la première
 * dont les conditions tiennent donne le nœud de départ), nœuds nommés.
 *
 * @param speaker portrait par défaut (identifiant simple, ex. {@code dungeon_master})
 * @param name    clé de traduction du nom affiché dans le cartouche
 * @param voice   voix par défaut ({@link DialogueVoice#NONE} : muet)
 */
public record DialogueTree(String id, String speaker, String name, DialogueVoice voice, List<Entry> start,
                           Map<String, DialogueNode> nodes) {

    public static final int MAX_CHOICES = 4;
    public static final int MAX_LINES = 6;
    public static final int MAX_NODES = 64;
    /** Texte de repli d'une réplique ou d'un choix. */
    public static final int MAX_FALLBACK = 320;
    /** Répliques d'une scène jouée sans choix (intro de boss). */
    public static final int MAX_SCENE_LINES = 8;

    /** Entrée : nœud de départ si toutes les conditions tiennent. */
    public record Entry(List<DialogueCondition> when, String node) {
        public Entry {
            when = List.copyOf(when);
        }
    }

    public DialogueTree {
        voice = voice == null ? DialogueVoice.NONE : voice;
        start = List.copyOf(start);
        nodes = Map.copyOf(nodes);
    }

    /** Voix d'un nœud : la sienne, sinon celle de l'arbre. */
    public DialogueVoice voiceOf(DialogueNode node) {
        return node != null && node.voice() != null ? node.voice() : voice;
    }

    public DialogueNode node(String nodeId) {
        return nodeId == null ? null : nodes.get(nodeId);
    }

    /** Nœud de départ pour ce joueur : la première entrée dont les conditions tiennent. */
    public Optional<DialogueNode> begin(DialogueFacts facts) {
        for (Entry entry : start) {
            if (DialogueCondition.all(entry.when(), facts)) {
                return Optional.ofNullable(nodes.get(entry.node()));
            }
        }
        return Optional.empty();
    }

    /** Numéros des choix du nœud montrés à ce joueur, dans l'ordre. */
    public static List<Integer> visibleChoices(DialogueNode node, DialogueFacts facts) {
        List<Integer> visible = new ArrayList<>(node.choices().size());
        for (int i = 0; i < node.choices().size(); i++) {
            if (DialogueCondition.all(node.choices().get(i).when(), facts)) {
                visible.add(i);
            }
        }
        return visible;
    }

    /**
     * Scène sans choix (intro de boss) : les répliques du départ puis des nœuds suivants, tant qu'un nœud n'a pas de
     * choix, {@link #MAX_SCENE_LINES} au plus. Vide si aucune entrée ne tient.
     */
    public List<DialogueLine> scene(DialogueFacts facts) {
        List<DialogueLine> lines = new ArrayList<>();
        DialogueNode node = begin(facts).orElse(null);
        int hops = 0;
        while (node != null && hops++ < MAX_NODES) {
            for (DialogueLine line : node.lines()) {
                if (lines.size() == MAX_SCENE_LINES) {
                    return lines;
                }
                lines.add(line);
            }
            if (!node.choices().isEmpty()) {
                break;
            }
            node = node(node.next());
        }
        return lines;
    }
}
