package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.ChestTableJson;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : une demande de l'écran Butin du menu d'administration (opérateurs). Valeurs brutes, bornées au décodage ;
 * le serveur vérifie la permission, la fréquence et chaque valeur.
 *
 * @param id      table visée (écrire, supprimer, rendre, simuler)
 * @param json    table au format de {@code dungeon_chest_loot} ({@link #SAVE} ; {@link #SIMULATE} : brouillon non
 *                enregistré, vide : la table {@code id})
 * @param dungeon donjon dont la source {@code chest} est simulée
 * @param style   allure du coffre simulé, profondeur de sa salle, joueurs, ouvertures
 */
public record LootAdminAction(int action, String id, String json, String dungeon, int style, int depth, int players,
                              int count) implements CustomPacketPayload {

    public static final int REQUEST = 0;
    public static final int SAVE = 1;
    public static final int DELETE = 2;
    public static final int RESTORE = 3;
    public static final int SIMULATE = 4;
    /** Relit le fichier du monde (modifié à la main). */
    public static final int RELOAD = 5;

    public static final Type<LootAdminAction> TYPE = new Type<>(ArcadiaDungeon.id("loot_admin_action"));
    public static final StreamCodec<FriendlyByteBuf, LootAdminAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.action);
                Wire.text(buf, value.id);
                buf.writeUtf(value.json, ChestTableJson.MAX_JSON);
                Wire.text(buf, value.dungeon);
                buf.writeVarInt(value.style);
                buf.writeVarInt(value.depth);
                buf.writeVarInt(value.players);
                buf.writeVarInt(value.count);
            },
            buf -> new LootAdminAction(buf.readVarInt(), Wire.text(buf), buf.readUtf(ChestTableJson.MAX_JSON),
                    Wire.text(buf), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));

    public static LootAdminAction of(int action) {
        return new LootAdminAction(action, "", "", "", 0, 0, 1, 0);
    }

    public static LootAdminAction on(int action, String id) {
        return new LootAdminAction(action, id, "", "", 0, 0, 1, 0);
    }

    public static LootAdminAction save(String id, String json) {
        return new LootAdminAction(SAVE, id, json, "", 0, 0, 1, 0);
    }

    @Override
    public Type<LootAdminAction> type() {
        return TYPE;
    }
}
