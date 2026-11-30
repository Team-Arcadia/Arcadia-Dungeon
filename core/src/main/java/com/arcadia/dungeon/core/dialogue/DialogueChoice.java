package com.arcadia.dungeon.core.dialogue;

import java.util.List;

/**
 * Un choix de réponse : montré si ses conditions tiennent, il fait ses actions puis mène au nœud {@code next}
 * ({@code null} : fin du dialogue).
 */
public record DialogueChoice(String text, String fallback, List<DialogueCondition> when, List<DialogueAction> actions,
                             String next) {

    public DialogueChoice {
        when = List.copyOf(when);
        actions = List.copyOf(actions);
    }

    /** Vrai si le choix ouvre un écran (le dialogue s'arrête là). */
    public boolean opensScreen() {
        return actions.stream().anyMatch(action -> action.screen() != null);
    }
}
