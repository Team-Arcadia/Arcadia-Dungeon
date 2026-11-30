package com.arcadia.dungeon.client.gear;

import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearSpecial;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.core.gear.Rarity;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Textes des pièces d'équipement : nom à la couleur de la rareté, statistiques, effets. */
public final class GearText {

    private static final String KEY = "arcadia_dungeon.gear.";

    private GearText() {}

    public static int color(GearPiece piece) {
        return piece.rarity().color();
    }

    public static MutableComponent name(GearPiece piece) {
        return Component.translatable(piece.nameKey());
    }

    public static Component rarity(Rarity rarity) {
        return Component.translatable(KEY + "rarity." + rarity.id());
    }

    public static Component slot(GearSlot slot) {
        return Component.translatable(KEY + "slot." + slot.id());
    }

    public static Component statName(GearStat stat) {
        return Component.translatable(KEY + "stat." + stat.id());
    }

    /** {@code +12 %} ou {@code +8}, signe compris. */
    public static String value(GearStat stat, int value) {
        String sign = value < 0 ? "-" : "+";
        return sign + Math.abs(value) + (stat.percent() ? "%" : "");
    }

    /** Valeur d'un effet : pour cent sauf l'énergie rendue. */
    public static String value(GearSpecial special, int value) {
        return "+" + value + (special == GearSpecial.ENERGY_ON_KILL ? "" : "%");
    }

    public static Component specialName(GearSpecial special) {
        return Component.translatable(KEY + "special." + special.id() + ".name");
    }

    public static Component specialDescription(GearSpecial special, int value) {
        return Component.translatable(KEY + "special." + special.id() + ".description", value);
    }
}
