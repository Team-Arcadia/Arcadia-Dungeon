package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.dialogue.DialogueTree;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * C → S : une demande du menu d'administration (opérateurs). Valeurs brutes, bornées au décodage : le serveur
 * vérifie la permission, la fréquence et chaque valeur.
 *
 * @param id     quête, joueur (UUID) ou arbre de dialogue visé
 * @param node   nœud de dialogue ({@link #VIEW_DIALOGUE}, {@link #SET_LINE})
 * @param number heure, nombre de quêtes du jour ou rang de la réplique
 * @param value  quête au format JSON ({@link #SAVE_QUEST}) ou texte de la réplique ({@link #SET_LINE}, vide : celle
 *               du datapack)
 */
public record AdminAction(int action, String id, String node, int number, String value) implements CustomPacketPayload {

    public static final int REQUEST = 0;
    public static final int SAVE_QUEST = 1;
    public static final int DELETE_QUEST = 2;
    public static final int RESTORE_QUEST = 3;
    public static final int RESET_HOUR = 4;
    public static final int DAILY_COUNT = 5;
    public static final int RENEW = 6;
    public static final int VIEW_PLAYER = 7;
    public static final int RESET_PLAYER = 8;
    public static final int VIEW_DIALOGUE = 9;
    public static final int SET_LINE = 10;
    /** Rechargement du fichier de configuration du monde (modifié à la main). */
    public static final int RELOAD = 11;

    /** Quête au format JSON. */
    public static final int MAX_JSON = 2048;
    public static final int MAX_VALUE = Math.max(MAX_JSON, DialogueTree.MAX_FALLBACK);

    public static final Type<AdminAction> TYPE = new Type<>(ArcadiaDungeon.id("admin_action"));
    public static final StreamCodec<FriendlyByteBuf, AdminAction> CODEC = StreamCodec.of(
            (buf, value) -> {
                buf.writeVarInt(value.action);
                Wire.text(buf, value.id);
                Wire.text(buf, value.node);
                buf.writeVarInt(value.number);
                buf.writeUtf(value.value, MAX_VALUE);
            },
            buf -> new AdminAction(buf.readVarInt(), Wire.text(buf), Wire.text(buf), buf.readVarInt(),
                    buf.readUtf(MAX_VALUE)));

    public static AdminAction of(int action) {
        return new AdminAction(action, "", "", 0, "");
    }

    public static AdminAction on(int action, String id) {
        return new AdminAction(action, id, "", 0, "");
    }

    public static AdminAction number(int action, int number) {
        return new AdminAction(action, "", "", number, "");
    }

    @Override
    public Type<AdminAction> type() {
        return TYPE;
    }
}
