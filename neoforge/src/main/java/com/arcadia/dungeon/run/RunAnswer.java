package com.arcadia.dungeon.run;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.run.Refusal;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Réponse à une demande de joueur ; chaque refus a son message traduit. */
public enum RunAnswer {
    OK,
    ALREADY_IN_RUN,
    NOT_IN_RUN,
    NO_CLASS,
    UNKNOWN_CLASS,
    UNKNOWN_DUNGEON,
    NO_LOBBY,
    PENDING_RESTORE,
    NOT_IN_LOBBY,
    ALREADY_MEMBER,
    NOT_HOST,
    FULL,
    NOT_ENOUGH_PLAYERS,
    /** Un membre du lobby n'est pas prêt. */
    NOT_READY,
    /** Joueur mort (écran de mort) : il ne peut ni lancer ni entrer. */
    DEAD,
    /** En difficulté pacifique, les monstres ne peuvent pas apparaître. */
    PEACEFUL,
    /** Toutes les parties sont prises : le lobby attend son tour et partira seul. */
    QUEUED,
    /** Toutes les parties sont prises et la file d'attente est pleine. */
    SERVER_BUSY;

    public boolean ok() {
        return this == OK;
    }

    public Component message() {
        return Component.translatable(ArcadiaDungeon.MOD_ID + ".run.answer." + name().toLowerCase(Locale.ROOT));
    }

    static RunAnswer of(Refusal refusal) {
        return switch (refusal) {
            case NONE -> OK;
            case NOT_IN_LOBBY -> NOT_IN_LOBBY;
            case ALREADY_MEMBER -> ALREADY_MEMBER;
            case NOT_MEMBER -> NOT_IN_RUN;
            case NOT_HOST -> NOT_HOST;
            case FULL -> FULL;
            case NOT_ENOUGH_PLAYERS -> NOT_ENOUGH_PLAYERS;
        };
    }
}
