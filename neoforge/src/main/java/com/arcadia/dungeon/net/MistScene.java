package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * S → C : étape du voyage dans la brume (cinématique purement visuelle, le serveur décide et téléporte seul).
 *
 * @param kind {@link #DEPART} (brume qui monte), {@link #ARRIVE} (arrivée, vol de caméra), {@link #LEAVE} (départ de
 *             la salle), {@link #BACK} (retour fait), {@link #TINT} (teinte de la boule), {@link #ABORT} (annulé),
 *             {@link #SYNC} (teinte seule, silencieuse)
 * @param tint index de la teinte de la boule (0 à 3)
 */
public record MistScene(int kind, int tint) implements CustomPacketPayload {

    public static final int DEPART = 0;
    public static final int ARRIVE = 1;
    public static final int LEAVE = 2;
    public static final int BACK = 3;
    public static final int TINT = 4;
    public static final int ABORT = 5;
    /** Teinte connue sans mise en scène ni son (connexion, changement vu hors de la salle) : couleur du sceptre. */
    public static final int SYNC = 6;
    public static final int MAX_TINT = 3;

    public static final Type<MistScene> TYPE = new Type<>(ArcadiaDungeon.id("mist_scene"));
    public static final StreamCodec<FriendlyByteBuf, MistScene> CODEC = StreamCodec.of(MistScene::write, MistScene::read);

    @Override
    public Type<MistScene> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, MistScene scene) {
        buf.writeByte(scene.kind);
        buf.writeByte(scene.tint);
    }

    private static MistScene read(FriendlyByteBuf buf) {
        int kind = buf.readUnsignedByte();
        int tint = buf.readUnsignedByte();
        if (kind > SYNC || tint > MAX_TINT) {
            throw new IllegalArgumentException("Étape de brume hors bornes : " + kind + "/" + tint);
        }
        return new MistScene(kind, tint);
    }
}
