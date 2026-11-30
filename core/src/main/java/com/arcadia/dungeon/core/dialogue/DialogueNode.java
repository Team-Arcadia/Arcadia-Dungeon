package com.arcadia.dungeon.core.dialogue;

import java.util.List;

/**
 * Un nœud : répliques jouées l'une après l'autre, puis des choix (au plus {@link DialogueTree#MAX_CHOICES}) ou la
 * suite {@code next} ({@code null} : fin). Les actions du nœud sont faites à son arrivée.
 *
 * @param speaker portrait, {@code null} : celui de l'arbre
 * @param name    clé du nom affiché, {@code null} : celui de l'arbre
 * @param voice   voix, {@code null} : celle de l'arbre
 */
public record DialogueNode(String id, String speaker, String name, DialogueVoice voice, List<DialogueLine> lines,
                           List<DialogueChoice> choices, String next, List<DialogueAction> actions) {

    public DialogueNode {
        lines = List.copyOf(lines);
        choices = List.copyOf(choices);
        actions = List.copyOf(actions);
    }
}
