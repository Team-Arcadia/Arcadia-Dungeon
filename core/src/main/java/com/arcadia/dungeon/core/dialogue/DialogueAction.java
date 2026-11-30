package com.arcadia.dungeon.core.dialogue;

import java.util.Locale;

/**
 * Action d'un dialogue, faite par le serveur : ouvrir un écran (le dialogue se ferme), donner ou valider une quête,
 * poser ou retirer un drapeau.
 *
 * @param value écran ({@link Screen#id()}), quête ou drapeau selon le type
 */
public record DialogueAction(Type type, String value) {

    public enum Type {
        OPEN, GIVE_QUEST, COMPLETE_QUEST, SET_FLAG, CLEAR_FLAG;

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

    /** Écrans qu'un dialogue peut ouvrir. */
    public enum Screen {
        DUNGEONS, CLASSES, TALENTS, MERCHANT, QUESTS;

        public String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Screen byId(String id) {
            for (Screen screen : values()) {
                if (screen.id().equals(id)) {
                    return screen;
                }
            }
            return null;
        }
    }

    /** Écran à ouvrir, {@code null} pour une autre action. */
    public Screen screen() {
        return type == Type.OPEN ? Screen.byId(value) : null;
    }
}
