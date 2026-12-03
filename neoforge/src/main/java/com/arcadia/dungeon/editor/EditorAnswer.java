package com.arcadia.dungeon.editor;

import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Réponse du serveur à une action de l'éditeur de salles ; la clé est {@code arcadia_dungeon.editor.answer.<nom>}. */
public enum EditorAnswer {
    OPENED,
    CLOSED,
    UPDATED,
    SAVED,
    TRAP_TESTED,
    SPAWN_TESTED,
    /** Essai de vague en difficulté paisible : les monstres disparaîtraient aussitôt. */
    PEACEFUL,
    NOT_ALLOWED,
    RATE_LIMITED,
    NO_SESSION,
    ALREADY_EDITING,
    PIECE_BUSY,
    WORKSHOP_FULL,
    UNKNOWN_KIT,
    UNKNOWN_PIECE,
    NO_STRUCTURE,
    NO_DIMENSION,
    BAD_REQUEST,
    OUTSIDE,
    INVALID_MARKER,
    UNKNOWN_MARKER,
    TOO_MANY_MARKERS,
    LINK_REFUSED,
    SAVE_REFUSED,
    SAVE_FAILED,
    UNSAVED,
    /** Pièce de l'atelier en préparation (chunks chargés puis pose étalés) : la session s'ouvre ensuite. */
    PREPARING,
    PREPARE_FAILED;

    public boolean ok() {
        return this == OPENED || this == CLOSED || this == UPDATED || this == SAVED || this == TRAP_TESTED
                || this == SPAWN_TESTED || this == PREPARING;
    }

    public String key() {
        return "arcadia_dungeon.editor.answer." + name().toLowerCase(Locale.ROOT);
    }

    public Component message(String detail) {
        return detail == null || detail.isEmpty()
                ? Component.translatable(key())
                : Component.translatable(key()).append(" : ").append(com.arcadia.dungeon.model.Problems.list(detail));
    }
}
