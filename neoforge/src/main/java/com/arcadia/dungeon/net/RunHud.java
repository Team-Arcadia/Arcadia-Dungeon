package com.arcadia.dungeon.net;

import com.arcadia.dungeon.ArcadiaDungeon;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import java.util.List;

/**
 * S → C : état de la partie vu par un joueur, pour le HUD de combat.
 *
 * @param elapsedTicks   durée de la phase active
 * @param remainingTicks temps restant avant la durée maximale
 * @param cooldowns      recharge restante par emplacement, en ticks
 * @param cooldownMax    recharge complète par emplacement, en ticks
 * @param respawnTicks   délai avant réapparition si le joueur est à terre, 0 sinon
 * @param bossProgress   vie du boss entre 0 et 1, négatif si pas de boss
 */
public record RunHud(int lives, int maxLives, int elapsedTicks, int remainingTicks, int roomsCleared,
                     int roomsTotal, float energy, float maxEnergy, List<String> skillKeys, List<Integer> cooldowns,
                     List<Integer> cooldownMax, int respawnTicks, List<Mate> party, String bossNameKey,
                     float bossProgress, boolean bossPhaseTwo) implements CustomPacketPayload {

    public static final Type<RunHud> TYPE = new Type<>(ArcadiaDungeon.id("run_hud"));
    public static final StreamCodec<FriendlyByteBuf, RunHud> CODEC = StreamCodec.of(RunHud::write, RunHud::read);

    public RunHud {
        skillKeys = List.copyOf(skillKeys);
        cooldowns = List.copyOf(cooldowns);
        cooldownMax = List.copyOf(cooldownMax);
        party = List.copyOf(party);
    }

    public record Mate(String name, float health, float maxHealth, boolean downed) {}

    public boolean hasBoss() {
        return bossProgress >= 0;
    }

    @Override
    public Type<RunHud> type() {
        return TYPE;
    }

    private static void write(FriendlyByteBuf buf, RunHud hud) {
        buf.writeVarInt(hud.lives);
        buf.writeVarInt(hud.maxLives);
        buf.writeVarInt(hud.elapsedTicks);
        buf.writeVarInt(hud.remainingTicks);
        buf.writeVarInt(hud.roomsCleared);
        buf.writeVarInt(hud.roomsTotal);
        buf.writeFloat(hud.energy);
        buf.writeFloat(hud.maxEnergy);
        Wire.list(buf, hud.skillKeys, Wire::text);
        Wire.list(buf, hud.cooldowns, FriendlyByteBuf::writeVarInt);
        Wire.list(buf, hud.cooldownMax, FriendlyByteBuf::writeVarInt);
        buf.writeVarInt(hud.respawnTicks);
        Wire.list(buf, hud.party, (b, mate) -> {
            Wire.text(b, mate.name);
            b.writeFloat(mate.health);
            b.writeFloat(mate.maxHealth);
            b.writeBoolean(mate.downed);
        });
        Wire.text(buf, hud.bossNameKey);
        buf.writeFloat(hud.bossProgress);
        buf.writeBoolean(hud.bossPhaseTwo);
    }

    private static RunHud read(FriendlyByteBuf buf) {
        return new RunHud(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readFloat(), buf.readFloat(), Wire.list(buf, Wire::text),
                Wire.list(buf, FriendlyByteBuf::readVarInt), Wire.list(buf, FriendlyByteBuf::readVarInt),
                buf.readVarInt(),
                Wire.list(buf, b -> new Mate(Wire.text(b), b.readFloat(), b.readFloat(), b.readBoolean())),
                Wire.text(buf), buf.readFloat(), buf.readBoolean());
    }
}
