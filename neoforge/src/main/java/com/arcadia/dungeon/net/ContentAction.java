package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : une demande des sections Ennemis et Donjons du menu d'administration (opérateurs). Valeurs brutes, bornées
 * au décodage : le serveur vérifie la permission, la fréquence et relit le JSON avec la lecture stricte du datapack.
 *
 * @param id   ennemi (identifiant de l'entité) ou donjon visé
 * @param json définition entière au format du datapack ({@link #SAVE_ENEMY}, {@link #SAVE_DUNGEON})
 */
public record ContentAction(int action, String id, String json) implements CustomPacketPayload {

    public static final int REQUEST = 0;
    public static final int SAVE_ENEMY = 1;
    public static final int RESTORE_ENEMY = 2;
    public static final int SAVE_DUNGEON = 3;
    public static final int RESTORE_DUNGEON = 4;
    /** Fait apparaître l'ennemi près de l'opérateur, pour l'essayer (retiré seul après un temps). */
    public static final int SPAWN_TEST = 5;
    /** Retire les ennemis d'essai de l'opérateur. */
    public static final int CLEAR_TESTS = 6;
    /** Règle l'allure d'un personnage du lieu central ({@code id} : son rôle ; modèle, échelle, boîte). */
    public static final int SAVE_NPC = 7;
    public static final int RESTORE_NPC = 8;

    /** Définition d'un ennemi ou d'un donjon, au format JSON. */
    public static final int MAX_JSON = 4096;

    public static final Type<ContentAction> TYPE = new Type<>(ArcadiaDungeon.id("content_action"));
    public static final StreamCodec<FriendlyByteBuf, ContentAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.action);
                Wire.text(buf, value.id);
                buf.writeUtf(value.json, MAX_JSON);
            },
            buf -> new ContentAction(buf.readVarInt(), Wire.text(buf), buf.readUtf(MAX_JSON)));

    public static ContentAction of(int action) {
        return new ContentAction(action, "", "");
    }

    public static ContentAction on(int action, String id) {
        return new ContentAction(action, id, "");
    }

    @Override
    public Type<ContentAction> type() {
        return TYPE;
    }
}
