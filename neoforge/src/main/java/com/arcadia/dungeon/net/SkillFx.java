package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.UUID;

/**
 * S → C : un effet visuel à jouer, purement décoratif (le client n'en tire aucune règle de jeu).
 *
 * @param effectId  identifiant de l'effet, par exemple {@code arcadia_dungeon:bolt}
 * @param phase     étape de l'effet ({@link #CAST}, {@link #IMPACT}, {@link #END})
 * @param seed      graine des formes aléatoires (éclairs), identique chez tous les joueurs
 * @param startTick heure de jeu du niveau au départ, pour que tous les clients voient le même âge
 */
public record SkillFx(String effectId, int phase, double x, double y, double z, float yaw, long seed, UUID casterId,
                      long startTick) implements CustomPacketPayload {

    public static final int CAST = 0;
    public static final int IMPACT = 1;
    public static final int END = 2;
    public static final int MAX_PHASE = 15;

    public static final Type<SkillFx> TYPE = new Type<>(ArcadiaDungeon.id("skill_fx"));
    public static final StreamCodec<FriendlyByteBuf, SkillFx> CODEC = StreamCodec.of(SkillFx::write, SkillFx::read);

    @Override
    public Type<SkillFx> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, SkillFx fx) {
        Wire.text(buf, fx.effectId);
        buf.writeByte(fx.phase);
        buf.writeDouble(fx.x);
        buf.writeDouble(fx.y);
        buf.writeDouble(fx.z);
        buf.writeFloat(fx.yaw);
        buf.writeLong(fx.seed);
        buf.writeUUID(fx.casterId);
        buf.writeVarLong(fx.startTick);
    }

    private static SkillFx read(FriendlyByteBuf buf) {
        String id = Wire.text(buf);
        int phase = buf.readUnsignedByte();
        if (phase > MAX_PHASE) {
            throw new IllegalArgumentException("Phase d'effet hors bornes : " + phase);
        }
        double x = buf.readDouble();
        double y = buf.readDouble();
        double z = buf.readDouble();
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
            throw new IllegalArgumentException("Position d'effet invalide");
        }
        return new SkillFx(id, phase, x, y, z, buf.readFloat(), buf.readLong(), buf.readUUID(), buf.readVarLong());
    }
}
