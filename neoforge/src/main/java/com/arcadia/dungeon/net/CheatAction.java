package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : une triche du menu d'administration (opérateurs). Valeurs brutes, bornées au décodage ; le serveur vérifie
 * la permission, la fréquence, le joueur visé et chaque valeur.
 *
 * @param kind    {@link #TARGET}, {@link #LEVEL_SET}…
 * @param target  joueur en ligne visé (UUID), vide : soi
 * @param classId classe visée (niveau, expérience, talents, choix de classe), vide : la classe active
 * @param arg     modèle de pièce ({@link #GEAR})
 * @param amount  niveau, expérience, pièces, points ou rareté (rang)
 */
public record CheatAction(int kind, String target, String classId, String arg, int amount)
        implements CustomPacketPayload {

    /** Choisit le joueur visé (état renvoyé avec ce joueur). */
    public static final int TARGET = 0;
    public static final int LEVEL_SET = 1;
    public static final int XP_ADD = 2;
    public static final int COINS_ADD = 3;
    public static final int COINS_TAKE = 4;
    public static final int COINS_SET = 5;
    public static final int TALENT_POINTS = 6;
    public static final int TALENT_RESET = 7;
    public static final int GEAR = 8;
    public static final int QUESTS_COMPLETE = 9;
    public static final int QUESTS_RESET = 10;
    public static final int HEAL = 11;
    public static final int CLASS = 12;
    public static final int MAX_KIND = CLASS;

    public static final Type<CheatAction> TYPE = new Type<>(ArcadiaDungeon.id("cheat_action"));
    public static final StreamCodec<FriendlyByteBuf, CheatAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.kind);
                Wire.text(buf, value.target);
                Wire.text(buf, value.classId);
                Wire.text(buf, value.arg);
                buf.writeVarInt(value.amount);
            },
            buf -> new CheatAction(buf.readVarInt(), Wire.text(buf), Wire.text(buf), Wire.text(buf),
                    buf.readVarInt()));

    public static CheatAction of(int kind, String target, int amount) {
        return new CheatAction(kind, target, "", "", amount);
    }

    @Override
    public Type<CheatAction> type() {
        return TYPE;
    }
}
