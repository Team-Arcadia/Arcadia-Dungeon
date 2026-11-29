package com.arcadia.dungeon.skill;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** Réponse à une demande de compétence ; chaque refus a son message traduit. */
public enum SkillAnswer {
    OK,
    /** Pas dans une partie active, ou pas encore entré, ou à terre. */
    NOT_ACTIVE,
    BAD_SLOT,
    NO_ENERGY,
    COOLDOWN,
    /** L'objet n'est pas celui de la classe du joueur (bâton tenu par un Gardien...). */
    WRONG_CLASS;

    public boolean ok() {
        return this == OK;
    }

    public Component message() {
        return Component.translatable(ArcadiaDungeon.MOD_ID + ".skill.answer." + name().toLowerCase(Locale.ROOT));
    }
}
