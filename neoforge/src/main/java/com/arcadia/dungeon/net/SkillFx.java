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
 * @param radius    rayon de l'action en blocs quand le jeu le connaît (0 : inconnu), pour les calques liés au contexte
 * @param range     portée de l'action en blocs (0 : inconnue)
 * @param duration  durée de l'action en ticks (0 : inconnue), pour les effets étirés sur elle
 * @param hasTarget vrai si le jeu connaît le point visé ({@code tx, ty, tz}), suivi par les trajectoires
 */
public record SkillFx(String effectId, int phase, double x, double y, double z, float yaw, long seed, UUID casterId,
                      long startTick, float radius, float range, int duration, boolean hasTarget, double tx,
                      double ty, double tz) implements CustomPacketPayload {

    public static final int CAST = 0;
    public static final int IMPACT = 1;
    public static final int END = 2;
    public static final int MAX_PHASE = 15;
    /** Rayon et portée d'action transmis au plus, en blocs ; durée au plus, en ticks. */
    public static final float MAX_REACH = 64;
    public static final int MAX_DURATION = 600;

    /** Effet sans contexte d'action (rayon, portée, durée inconnus). */
    public SkillFx(String effectId, int phase, double x, double y, double z, float yaw, long seed, UUID casterId,
                   long startTick) {
        this(effectId, phase, x, y, z, yaw, seed, casterId, startTick, 0, 0, 0);
    }

    /** Effet avec contexte d'action, sans point visé. */
    public SkillFx(String effectId, int phase, double x, double y, double z, float yaw, long seed, UUID casterId,
                   long startTick, float radius, float range, int duration) {
        this(effectId, phase, x, y, z, yaw, seed, casterId, startTick, radius, range, duration, false, 0, 0, 0);
    }

    public SkillFx {
        // Bornes du contexte (aussi à l'envoi) : rien d'aberrant ne part vers les clients.
        radius = Float.isFinite(radius) ? Math.max(0, Math.min(MAX_REACH, radius)) : 0;
        range = Float.isFinite(range) ? Math.max(0, Math.min(MAX_REACH, range)) : 0;
        duration = Math.max(0, Math.min(MAX_DURATION, duration));
        if (!hasTarget || !Double.isFinite(tx) || !Double.isFinite(ty) || !Double.isFinite(tz)) {
            hasTarget = false;
            tx = 0;
            ty = 0;
            tz = 0;
        }
    }

    /** Même effet visant un point. */
    public SkillFx withTarget(double tx, double ty, double tz) {
        return new SkillFx(effectId, phase, x, y, z, yaw, seed, casterId, startTick, radius, range, duration, true,
                tx, ty, tz);
    }

    /** Même effet avec un contexte d'action. */
    public SkillFx withContext(float radius, float range, int duration) {
        return new SkillFx(effectId, phase, x, y, z, yaw, seed, casterId, startTick, radius, range, duration,
                hasTarget, tx, ty, tz);
    }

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
        boolean context = fx.radius > 0 || fx.range > 0 || fx.duration > 0;
        buf.writeBoolean(context);
        if (context) {
            buf.writeFloat(fx.radius);
            buf.writeFloat(fx.range);
            buf.writeVarInt(fx.duration);
        }
        buf.writeBoolean(fx.hasTarget);
        if (fx.hasTarget) {
            buf.writeDouble(fx.tx);
            buf.writeDouble(fx.ty);
            buf.writeDouble(fx.tz);
        }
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
        float yaw = buf.readFloat();
        long seed = buf.readLong();
        UUID caster = buf.readUUID();
        long start = buf.readVarLong();
        float radius = 0;
        float range = 0;
        int duration = 0;
        if (buf.readBoolean()) {
            radius = buf.readFloat();
            range = buf.readFloat();
            duration = buf.readVarInt();
        }
        if (!Float.isFinite(radius) || !Float.isFinite(range) || radius < 0 || range < 0 || radius > MAX_REACH
                || range > MAX_REACH || duration < 0 || duration > MAX_DURATION) {
            throw new IllegalArgumentException("Contexte d'effet hors bornes");
        }
        if (!buf.readBoolean()) {
            return new SkillFx(id, phase, x, y, z, yaw, seed, caster, start, radius, range, duration);
        }
        double tx = buf.readDouble();
        double ty = buf.readDouble();
        double tz = buf.readDouble();
        if (!Double.isFinite(tx) || !Double.isFinite(ty) || !Double.isFinite(tz)) {
            throw new IllegalArgumentException("Cible d'effet invalide");
        }
        return new SkillFx(id, phase, x, y, z, yaw, seed, caster, start, radius, range, duration, true, tx, ty, tz);
    }
}
