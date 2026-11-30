package com.arcadia.dungeon.net;

import com.arcadia.dungeon.core.gear.GearPiece;
import com.arcadia.dungeon.core.gear.GearSlot;
import com.arcadia.dungeon.core.gear.GearSpecial;
import com.arcadia.dungeon.core.gear.GearStat;
import com.arcadia.dungeon.core.gear.Rarity;
import com.arcadia.dungeon.core.gear.StatRoll;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/** Écriture et lecture bornées d'une pièce d'équipement (état de l'équipement, écran de résultat). */
public final class GearWire {

    /** Valeur d'une statistique ou d'un effet au plus (bien au-delà des plafonds). */
    private static final int MAX_VALUE = 10_000;

    private GearWire() {}

    public static void write(FriendlyByteBuf buf, GearPiece piece) {
        buf.writeVarInt(piece.id());
        Wire.text(buf, piece.baseId());
        Wire.text(buf, piece.nameKey());
        buf.writeByte(piece.slot().ordinal());
        Wire.text(buf, piece.classId());
        buf.writeByte(piece.rarity().ordinal());
        buf.writeByte(piece.itemLevel());
        buf.writeByte(piece.stats().size());
        for (StatRoll roll : piece.stats()) {
            buf.writeByte(roll.stat().ordinal());
            buf.writeVarInt(roll.value());
        }
        buf.writeByte(piece.special() == null ? 255 : piece.special().ordinal());
        buf.writeVarInt(piece.specialValue());
        buf.writeBoolean(piece.fresh());
    }

    public static GearPiece read(FriendlyByteBuf buf) {
        int id = buf.readVarInt();
        String base = Wire.text(buf);
        String name = Wire.text(buf);
        GearSlot slot = GearSlot.byOrdinal(buf.readUnsignedByte());
        String classId = Wire.text(buf);
        Rarity rarity = Rarity.byOrdinal(buf.readUnsignedByte());
        int level = buf.readUnsignedByte();
        int count = buf.readUnsignedByte();
        if (count > GearPiece.MAX_STATS) {
            throw new DecoderException("Trop de statistiques : " + count);
        }
        List<StatRoll> stats = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            GearStat stat = GearStat.byOrdinal(buf.readUnsignedByte());
            int value = buf.readVarInt();
            if (stat == null || value < 0 || value > MAX_VALUE) {
                throw new DecoderException("Statistique invalide");
            }
            stats.add(new StatRoll(stat, value));
        }
        int specialIndex = buf.readUnsignedByte();
        GearSpecial special = specialIndex == 255 ? null : GearSpecial.byOrdinal(specialIndex);
        int specialValue = buf.readVarInt();
        boolean fresh = buf.readBoolean();
        if ((special == null && specialIndex != 255) || specialValue < 0 || specialValue > MAX_VALUE) {
            throw new DecoderException("Effet spécial invalide");
        }
        try {
            return new GearPiece(id, base, name, slot, classId, rarity, level, stats, special, specialValue, fresh);
        } catch (IllegalArgumentException e) {
            throw new DecoderException(e.getMessage());
        }
    }
}
