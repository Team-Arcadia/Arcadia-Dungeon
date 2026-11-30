package com.arcadia.dungeon.core.dialogue;

import java.util.List;
import java.util.Locale;

/**
 * Condition simple d'un dialogue, éventuellement inversée ({@code "not": true}).
 *
 * @param value  classe, quête ou drapeau selon le type ({@code "none"} : aucune classe)
 * @param number niveau pour {@link Type#LEVEL_MIN} et {@link Type#LEVEL_MAX}
 */
public record DialogueCondition(Type type, String value, int number, boolean negate) {

    public static final String NO_CLASS = "none";

    public enum Type {
        LEVEL_MIN, LEVEL_MAX, CLASS, QUEST_ACTIVE, QUEST_READY, QUEST_DONE, FIRST_VISIT, FLAG;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Type byId(String id) {
            for (Type type : values()) {
                if (type.id().equals(id)) {
                    return type;
                }
            }
            return null;
        }
    }

    public boolean test(DialogueFacts facts) {
        boolean result = switch (type) {
            case LEVEL_MIN -> facts.level() >= number;
            case LEVEL_MAX -> facts.level() <= number;
            case CLASS -> NO_CLASS.equals(value) ? facts.classId() == null : value.equals(facts.classId());
            case QUEST_ACTIVE -> facts.questActive(value);
            case QUEST_READY -> facts.questReady(value);
            case QUEST_DONE -> facts.questDone(value);
            case FIRST_VISIT -> facts.firstVisit();
            case FLAG -> facts.flag(value);
        };
        return result != negate;
    }

    /** Vrai si toutes tiennent (liste vide : toujours). */
    public static boolean all(List<DialogueCondition> conditions, DialogueFacts facts) {
        for (DialogueCondition condition : conditions) {
            if (!condition.test(facts)) {
                return false;
            }
        }
        return true;
    }
}
