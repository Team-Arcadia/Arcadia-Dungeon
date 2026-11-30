package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import com.arcadia.dungeon.core.gear.GearBag;
import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearSlot;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.ArrayList;
import java.util.List;

/**
 * S → C : l'équipement de donjon du joueur (sac, pièces portées), envoyé sur demande, après chaque changement et à
 * chaque butin.
 *
 * @param worn     numéro de la pièce portée par emplacement ({@link GearSlot}), 0 si vide
 * @param classId  classe choisie, pour dire quelles pièces servent
 * @param editable faux en partie : l'équipement ne change pas en donjon
 */
public record GearState(List<GearPiece> pieces, List<Integer> worn, int capacity, String classId, boolean editable)
        implements CustomPacketPayload {

    public static final Type<GearState> TYPE = new Type<>(ArcadiaDungeon.id("gear_state"));
    public static final StreamCodec<FriendlyByteBuf, GearState> CODEC = StreamCodec.of(GearState::write,
            GearState::read);

    public GearState {
        pieces = List.copyOf(pieces);
        worn = List.copyOf(worn);
    }

    public static GearState of(GearBag bag, String classId, boolean editable) {
        List<Integer> worn = new ArrayList<>(GearSlot.count());
        for (GearSlot slot : GearSlot.values()) {
            worn.add(bag.worn(slot).map(GearPiece::id).orElse(0));
        }
        return new GearState(bag.pieces(), worn, GearBag.CAPACITY, classId, editable);
    }

    /** Pièce portée à cet emplacement, ou {@code null}. */
    public GearPiece worn(GearSlot slot) {
        int id = worn.get(slot.ordinal());
        return id == 0 ? null : piece(id);
    }

    public GearPiece piece(int id) {
        for (GearPiece piece : pieces) {
            if (piece.id() == id) {
                return piece;
            }
        }
        return null;
    }

    public boolean isWorn(int id) {
        return id != 0 && worn.contains(id);
    }

    @Override
    public Type<GearState> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, GearState state) {
        Wire.list(buf, state.pieces, GearWire::write);
        for (int id : state.worn) {
            buf.writeVarInt(id);
        }
        buf.writeVarInt(state.capacity);
        Wire.text(buf, state.classId);
        buf.writeBoolean(state.editable);
    }

    private static GearState read(FriendlyByteBuf buf) {
        List<GearPiece> pieces = Wire.list(buf, GearWire::read);
        List<Integer> worn = new ArrayList<>(GearSlot.count());
        for (int i = 0; i < GearSlot.count(); i++) {
            worn.add(buf.readVarInt());
        }
        int capacity = buf.readVarInt();
        if (capacity < 0 || capacity > Wire.MAX_LIST) {
            throw new DecoderException("Capacité invalide : " + capacity);
        }
        return new GearState(pieces, worn, capacity, Wire.text(buf), buf.readBoolean());
    }
}
